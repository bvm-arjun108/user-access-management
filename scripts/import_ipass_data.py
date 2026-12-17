#!/usr/bin/env python3
"""Import a PharosEmployees/PharosContractors JSON export through the UAM API.

Standard library only. Dry-run by default; --apply performs account creation.
Missing mandatory source data must be supplied explicitly, never guessed.
"""

import argparse
from collections import defaultdict
from datetime import date, datetime, timezone
import json
import os
from pathlib import Path
import re
import sys
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlsplit
from urllib.request import Request, HTTPRedirectHandler, build_opener


# Replace this placeholder, or supply the JSON path as the first command argument.
DEFAULT_INPUT = "REPLACE_WITH_PHAROS_JSON_PATH.json"
DEFAULT_BASE_URL = "http://127.0.0.1:8083"
SHEETS = ("PharosEmployees", "PharosContractors")
ROLE_FIELDS = (
    "entitlementValue", "entitlementType", "displayName", "roleDescription",
    "isPharosGroup", "isAvailableForRequest", "isPrivileged",
)
PROFILE_OVERRIDES = {
    "sourceSystem", "firstName", "middleName", "lastName", "email", "hireDate",
    "employeeClass", "supplier", "companyName", "country", "businessUnit", "city",
    "employeeUpdatedAt", "employeeLastSyncedAt", "jobDetails",
}


def load_json(path):
    def unique_keys(pairs):
        result = {}
        for key, value in pairs:
            if key in result:
                raise ValueError("Duplicate JSON property: " + key)
            result[key] = value
        return result

    def invalid_constant(_):
        raise ValueError("Use JSON null instead of NaN or Infinity.")

    return json.loads(Path(path).read_text(encoding="utf-8-sig"),
                      object_pairs_hook=unique_keys, parse_constant=invalid_constant)


def clean(value):
    if value is None:
        return None
    if isinstance(value, str):
        value = value.strip()
        return None if value.lower() in ("", "null", "none", "nan", "nat") else value
    return value


def text(value):
    value = clean(value)
    if value is None or isinstance(value, str):
        return value
    if isinstance(value, int) and not isinstance(value, bool):
        return str(value)
    raise ValueError("Text fields must contain strings or whole-number identifiers.")


def identifier(value, field):
    value = text(value)
    if not value or len(value) > 128 or any(c in value for c in "\r\n\t"):
        raise ValueError(field + " is missing or invalid; preserve IDs as strings.")
    return value


def boolean(value, field):
    value = clean(value)
    if isinstance(value, bool):
        return value
    if isinstance(value, str) and value.upper() in ("TRUE", "FALSE"):
        return value.upper() == "TRUE"
    raise ValueError(field + " must be true/false or the string TRUE/FALSE.")


def instant(value, field):
    value = text(value)
    if value is None:
        return None
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
        if parsed.tzinfo is None:
            raise ValueError()
        return parsed.astimezone(timezone.utc).isoformat().replace("+00:00", "Z")
    except ValueError:
        raise ValueError(field + " must be an ISO timestamp with a timezone.") from None


def index(row):
    return {re.sub(r"[^a-z0-9]", "", key.lower()): value for key, value in row.items()}


def pick(row, *names):
    for name in names:
        value = clean(row.get(re.sub(r"[^a-z0-9]", "", name.lower())))
        if value is not None:
            return value
    return None


def validate_payload(payload):
    required = ("employeeId", "oktaAccountId", "sourceSystem", "firstName", "lastName",
                "employeeClass", "hireDate", "companyName", "country", "businessUnit", "city",
                "employeeLastSyncedAt")
    missing = [field for field in required if clean(payload.get(field)) is None]
    missing += ["manager." + field for field in ("employeeId", "firstName", "lastName")
                if clean(payload["manager"].get(field)) is None]
    if missing:
        raise ValueError("Missing required data: " + ", ".join(missing))
    if payload["sourceSystem"] not in ("WORKDAY", "VNDLY"):
        raise ValueError("sourceSystem must be WORKDAY or VNDLY; Application=Okta is not an HR source.")
    if payload["terminationDate"] is not None:
        raise ValueError("ACTIVE employment cannot have a terminationDate; Planned End Date is not termination.")
    try:
        date.fromisoformat(payload["hireDate"])
    except (TypeError, ValueError):
        raise ValueError("hireDate must be YYYY-MM-DD.") from None
    if (payload["sourceSystem"] == "VNDLY" and payload["employeeClass"] == "Contractor"
            and not payload["supplier"]):
        raise ValueError("A VNDLY Contractor requires supplier.")
    limits = {"firstName": 200, "middleName": 200, "lastName": 200, "email": 254,
              "employeeClass": 100, "supplier": 300, "companyName": 200, "country": 200,
              "businessUnit": 200, "city": 200}
    for field, limit in limits.items():
        if payload[field] is not None and len(payload[field]) > limit:
            raise ValueError(field + " exceeds the API length limit.")
    identifier(payload["manager"]["employeeId"], "manager.employeeId")
    for field in ("firstName", "middleName", "lastName"):
        if payload["manager"][field] is not None and len(payload["manager"][field]) > 200:
            raise ValueError("manager." + field + " exceeds the API length limit.")
    for field, value in payload["jobDetails"].items():
        if value is not None and len(value) > 300:
            raise ValueError("jobDetails." + field + " exceeds the API length limit.")


def make_profile(row, sheet, metadata, synced_at):
    employee_id = identifier(pick(row, "employeeId", "Owner ID"), "employeeId / Owner ID")
    manager_id = text(pick(row, "Manager ID", "managerEmployeeId"))
    manager = {"employeeId": manager_id,
               "firstName": text(pick(row, "Manager First", "managerFirstName")),
               "middleName": text(pick(row, "Manager Middle", "managerMiddleName")),
               "lastName": text(pick(row, "Manager Last", "managerLastName"))}
    manager_override = metadata.get("managers", {}).get(manager_id, {})
    if not isinstance(manager_override, dict):
        raise ValueError("Manager enrichment must be an object.")
    if "employeeId" in manager_override and text(manager_override["employeeId"]) != manager_id:
        raise ValueError("Manager enrichment cannot change the source Manager ID.")
    manager.update(manager_override)
    if set(manager) != {"employeeId", "firstName", "middleName", "lastName"}:
        raise ValueError("Manager enrichment contains unsupported fields.")
    manager = {key: text(value) for key, value in manager.items()}
    jobs = {"department": text(pick(row, "DEPARTMENT")), "jobCode": text(pick(row, "JOBCODE")),
            "jobTitle": text(pick(row, "JOBTITLE")),
            "jobFamilyGroup": text(pick(row, "jobFamilyGroup", "Job_Family_Group__c")),
            "jobFamily": text(pick(row, "jobFamily", "Job_Family__c"))}
    employee_class = text(pick(row, "employeeClass", "Employee Class"))
    if employee_class and employee_class.lower() in ("employee", "contractor"):
        employee_class = employee_class.capitalize()
    payload = {
        "employeeId": employee_id,
        "oktaAccountId": identifier(pick(row, "oktaAccountId", "Account"), "oktaAccountId / Account"),
        "sourceSystem": text(pick(row, "sourceSystem")) or metadata.get("sourceSystems", {}).get(sheet),
        "firstName": text(pick(row, "firstName", "Owner First")),
        "middleName": text(pick(row, "middleName", "Owner Middle")),
        "lastName": text(pick(row, "lastName", "Owner Last")),
        # Home_Email__c is deliberately not used as work email without an explicit mapping.
        "email": text(pick(row, "email", "Work Email", "Work_Email__c", "Company Email", "Company_Email__c")),
        "employmentStatus": "ACTIVE", "hireDate": text(pick(row, "hireDate", "HIREDATE", "Start Date")),
        "terminationDate": text(pick(row, "terminationDate", "Termination Date")),
        "employeeClass": employee_class, "supplier": text(pick(row, "supplier", "Supplier")),
        "companyName": text(pick(row, "companyName", "COMPANY_NAME")),
        "country": text(pick(row, "COUNTRY")),
        "businessUnit": text(pick(row, "businessUnit", "Business_Unit_Name__c")),
        "city": text(pick(row, "CITY")),
        "employeeUpdatedAt": pick(row, "employeeUpdatedAt"),
        "employeeLastSyncedAt": pick(row, "employeeLastSyncedAt") or synced_at,
        "manager": manager, "jobDetails": jobs,
    }
    overrides = metadata.get("employees", {}).get(employee_id, {})
    if not isinstance(overrides, dict) or set(overrides) - PROFILE_OVERRIDES:
        raise ValueError("Employee enrichment has unsupported fields; identity/status/roles cannot be overridden.")
    payload.update(overrides)
    for field in PROFILE_OVERRIDES - {"jobDetails"}:
        payload[field] = text(payload[field])
    payload["sourceSystem"] = payload["sourceSystem"].upper() if payload["sourceSystem"] else None
    if payload["employeeClass"] and payload["employeeClass"].lower() in ("employee", "contractor"):
        payload["employeeClass"] = payload["employeeClass"].capitalize()
    if not isinstance(payload["jobDetails"], dict) or set(payload["jobDetails"]) != set(jobs):
        raise ValueError("jobDetails enrichment must contain all five job fields.")
    payload["jobDetails"] = {key: text(value) for key, value in payload["jobDetails"].items()}
    payload["employeeUpdatedAt"] = instant(payload["employeeUpdatedAt"], "employeeUpdatedAt")
    payload["employeeLastSyncedAt"] = instant(payload["employeeLastSyncedAt"], "employeeLastSyncedAt")
    validate_payload(payload)
    return payload


def make_role(row, metadata):
    role_id = identifier(pick(row, "entitlementValue", "Entitlement Value"), "entitlementValue")
    role = {"entitlementValue": role_id, "entitlementType": pick(row, "entitlementType", "Entitlement Type"),
            "displayName": pick(row, "displayName", "Display Name"),
            "roleDescription": pick(row, "roleDescription", "Role Description"),
            "isPharosGroup": pick(row, "isPharosGroup", "Pharos Group"),
            "isAvailableForRequest": pick(row, "isAvailableForRequest", "Is Available For Request"),
            "isPrivileged": pick(row, "isPrivileged", "Is Privileged")}
    overrides = metadata.get("roles", {}).get(role_id, {})
    if not isinstance(overrides, dict) or set(overrides) - (set(ROLE_FIELDS) - {"entitlementValue"}):
        raise ValueError("Role enrichment may contain definition fields only, not an ID or assignedAt.")
    role.update(overrides)
    if not re.fullmatch(r"[A-Za-z0-9]{1,128}", role_id):
        raise ValueError("entitlementValue must be an alphanumeric role ID.")
    for field, limit in (("entitlementType", 100), ("displayName", 200), ("roleDescription", 1000)):
        role[field] = text(role[field])
        if not role[field] or len(role[field]) > limit:
            raise ValueError(field + " is missing or exceeds the API length limit.")
    for field in ("isPharosGroup", "isAvailableForRequest", "isPrivileged"):
        role[field] = boolean(role[field], field)
    if not role["isPharosGroup"]:
        raise ValueError("Only Pharos roles may be imported.")
    role["assignedAt"] = instant(pick(row, "assignedAt", "Assigned At"), "assignedAt")
    return role


def build_plan(document, metadata=None, synced_at=None):
    metadata = metadata or {}
    allowed = {"sourceSystems", "employees", "managers", "roles", "employeeLastSyncedAt"}
    if not isinstance(metadata, dict) or set(metadata) - allowed:
        raise ValueError("Unsupported enrichment structure; see the example file.")
    for field in allowed - {"employeeLastSyncedAt"}:
        if field in metadata and not isinstance(metadata[field], dict):
            raise ValueError(field + " enrichment must be an object.")
    if not isinstance(document, dict) or not any(sheet in document for sheet in SHEETS):
        raise ValueError("Expected an object containing PharosEmployees and/or PharosContractors arrays.")
    synced_at = instant(synced_at or metadata.get("employeeLastSyncedAt"), "employeeLastSyncedAt")
    report = {"mode": "dry-run", "sourceRows": 0, "ignoredNonPharosRows": 0,
              "readyAccounts": 0, "rejected": [], "skipped": [], "results": []}
    groups, blocked_employees = defaultdict(list), set()
    for sheet in SHEETS:
        rows = document.get(sheet, [])
        if not isinstance(rows, list):
            raise ValueError(sheet + " must be an array.")
        for number, raw in enumerate(rows):
            report["sourceRows"] += 1
            location = sheet + "[" + str(number) + "]"
            employee_id = None
            try:
                if not isinstance(raw, dict):
                    raise ValueError("Each row must be a JSON object.")
                row = index(raw)
                employee_id = identifier(pick(row, "employeeId", "Owner ID"), "Owner ID")
                if not boolean(pick(row, "isPharosGroup", "Pharos Group"), "Pharos Group"):
                    report["ignoredNonPharosRows"] += 1
                    continue
                groups[employee_id].append((sheet, row, location))
            except ValueError as error:
                issue = {"rows": [location], "reason": str(error)}
                if employee_id:
                    blocked_employees.add(employee_id)
                    issue["employeeId"] = employee_id
                report["rejected"].append(issue)
    payloads = {}
    for employee_id, rows in sorted(groups.items()):
        if employee_id in blocked_employees:
            continue
        locations = [location for _, _, location in rows]
        try:
            statuses = {text(pick(row, "employmentStatus", "STATUS")) for _, row, _ in rows}
            statuses = {value.upper() if value else None for value in statuses}
            if len(statuses) != 1:
                raise ValueError("Conflicting employment statuses across this employee's rows.")
            status = next(iter(statuses))
            if status in ("TERMINATED", "INACTIVE"):
                report["skipped"].append({"employeeId": employee_id, "reason": "Non-active employment: " + status})
                continue
            if status != "ACTIVE":
                raise ValueError("Missing/unrecognized employment STATUS; expected Active, Terminated or Inactive.")
            account_ids = {identifier(pick(row, "oktaAccountId", "Account"), "Account") for _, row, _ in rows}
            if len(account_ids) != 1:
                raise ValueError("Multiple Okta accounts for one employee; provide a single target-environment export.")
            profiles = [make_profile(row, sheet, metadata, synced_at) for sheet, row, _ in rows]
            profile = profiles[0]
            if any(other != profile for other in profiles[1:]):
                raise ValueError("Conflicting employee profile data across role rows.")
            assigned = {}
            for _, row, _ in rows:
                role = make_role(row, metadata)
                previous = assigned.get(role["entitlementValue"])
                if previous is not None and previous != role:
                    raise ValueError("Conflicting duplicate role assignment/metadata.")
                assigned[role["entitlementValue"]] = role
            profile["iPassRoles"] = [assigned[key] for key in sorted(assigned)]
            payloads[employee_id] = profile
        except (ValueError, TypeError) as error:
            report["rejected"].append({"employeeId": employee_id, "rows": locations, "reason": str(error)})
    # A shared role ID must not receive conflicting definitions from different employees.
    definitions, owners, conflicts = {}, defaultdict(set), set()
    for employee_id, payload in payloads.items():
        for role in payload["iPassRoles"]:
            role_id = role["entitlementValue"]
            definition = {key: role[key] for key in ROLE_FIELDS}
            if role_id in definitions and definitions[role_id] != definition:
                conflicts.add(role_id)
            definitions[role_id] = definition
            owners[role_id].add(employee_id)
    rejected_ids = set().union(*(owners[role_id] for role_id in conflicts)) if conflicts else set()
    for employee_id in sorted(rejected_ids):
        payloads.pop(employee_id)
        report["rejected"].append({"employeeId": employee_id, "reason": "Conflicting shared role definitions; reconcile the source/catalog metadata."})
    okta_owners = defaultdict(set)
    for employee_id, payload in payloads.items():
        okta_owners[payload["oktaAccountId"]].add(employee_id)
    for owners_for_account in okta_owners.values():
        if len(owners_for_account) > 1:
            for employee_id in sorted(owners_for_account):
                payloads.pop(employee_id)
                report["rejected"].append({"employeeId": employee_id, "reason": "The same Okta account is linked to different employees in the source."})
    report["readyAccounts"] = len(payloads)
    report["readyAssignments"] = sum(len(payload["iPassRoles"]) for payload in payloads.values())
    report["readyRoleDefinitions"] = len({role["entitlementValue"] for payload in payloads.values() for role in payload["iPassRoles"]})
    return list(payloads.values()), report


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class ApiClient:
    def __init__(self, base_url, timeout=30, api_key=None, access_token=None):
        target = urlsplit(base_url)
        if target.scheme not in ("http", "https") or not target.netloc or target.username or target.query or target.fragment:
            raise ValueError("Use an HTTP(S) server base URL without credentials, query or fragment.")
        if bool(api_key) != bool(access_token):
            raise ValueError("Gateway calls require both PHAROS_API_KEY and PHAROS_ACCESS_TOKEN.")
        if api_key and target.scheme != "https" and target.hostname not in ("localhost", "127.0.0.1", "::1"):
            raise ValueError("Send gateway credentials over HTTPS.")
        self.base_url, self.timeout = base_url.rstrip("/"), timeout
        self.headers = {"Accept": "application/json"}
        if api_key:
            self.headers.update({"x-api-key": api_key, "Authorization": "Bearer " + access_token})
        self.opener = build_opener(NoRedirect())

    def request(self, method, path, payload=None):
        headers = dict(self.headers)
        data = None
        if payload is not None:
            data = json.dumps(payload).encode("utf-8")
            headers["Content-Type"] = "application/json"
        request = Request(self.base_url + path, data=data, headers=headers, method=method)
        try:
            response = self.opener.open(request, timeout=self.timeout)
        except HTTPError as error:
            response = error
        with response:
            raw = response.read()
            try:
                body = json.loads(raw) if raw else {}
                if not isinstance(body, dict):
                    body = {}
            except (ValueError, UnicodeDecodeError):
                body = {}
            return response.status, body, response.headers.get("X-Correlation-ID")


def apply_plan(payloads, report, client):
    report["mode"] = "apply"
    for payload in payloads:
        employee_id = payload["employeeId"]
        result = {"employeeId": employee_id}
        try:
            status, body, correlation = client.request("GET", "/api/v1/accounts/" + quote(employee_id, safe=""))
            if status == 200:
                if body.get("oktaAccountId") != payload["oktaAccountId"]:
                    result.update(result="failed", reason="Existing account has a different Okta ID; check the target environment.")
                else:
                    result.update(result="existing", reason="Existing account retained; profile, roles and status were not changed.")
            elif status == 404:
                status, body, correlation = client.request("POST", "/api/v1/accounts", payload)
                if status == 200 and body.get("employeeId") == employee_id and body.get("status") == "SUCCESS":
                    result.update(result="created")
                else:
                    result.update(result="failed", reason="Create did not return the expected success response.", httpStatus=status)
            else:
                result.update(result="failed", reason="Account lookup failed; creation was not attempted.", httpStatus=status)
            if correlation:
                result["correlationId"] = correlation
        except (URLError, OSError, TimeoutError):
            result.update(result="failed", reason="Connection/timeout failure. Check the server before retrying; no blind create retry is performed.")
        report["results"].append(result)
        if result.get("httpStatus") in (401, 403):
            report["notAttempted"] = len(payloads) - len(report["results"])
            break


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("json_file", nargs="?", default=DEFAULT_INPUT, help="JSON export path; replace DEFAULT_INPUT or pass it here.")
    parser.add_argument("--enrichment", help="Optional explicit employee/manager/role metadata JSON; see the example.")
    parser.add_argument("--synced-at", help="Actual iPass profile refresh timestamp for this export, with timezone; not the import time.")
    parser.add_argument("--base-url", default=DEFAULT_BASE_URL, help="Target UAM API server or gateway root URL.")
    parser.add_argument("--apply", action="store_true", help="Create eligible accounts through the API; default only validates/maps data.")
    parser.add_argument("--report", help="Report file; default is <input-stem>.import-report.json next to the input.")
    parser.add_argument("--timeout", type=int, default=30, help="HTTP timeout in seconds.")
    args = parser.parse_args(argv)
    try:
        if args.timeout <= 0:
            raise ValueError("timeout must be positive.")
        payloads, report = build_plan(load_json(args.json_file), load_json(args.enrichment) if args.enrichment else {}, args.synced_at)
        if args.apply:
            client = ApiClient(args.base_url, args.timeout, os.environ.get("PHAROS_API_KEY"), os.environ.get("PHAROS_ACCESS_TOKEN"))
            apply_plan(payloads, report, client)
        report_path = Path(args.report) if args.report else Path(args.json_file).with_name(Path(args.json_file).stem + ".import-report.json")
        report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        counts = {name: sum(item["result"] == name for item in report["results"]) for name in ("created", "existing", "failed")}
        print("Mode: {mode}; ready accounts: {readyAccounts}; rejected entries: {rejected}; non-active skipped: {skipped}".format(
            **{**report, "rejected": len(report["rejected"]), "skipped": len(report["skipped"])}))
        print("Ready role definitions: {readyRoleDefinitions}; assignments: {readyAssignments}".format(**report))
        if args.apply:
            print("Created: {created}; existing retained: {existing}; failed: {failed}".format(**counts))
        print("Report: " + str(report_path))
        return 1 if report["rejected"] or counts["failed"] else 0
    except (OSError, ValueError, TypeError) as error:
        print("Import error: " + str(error), file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
