import copy
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock, patch


ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("import_ipass_data", ROOT / "scripts/import_ipass_data.py")
importer = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(importer)


class ImportIpassDataTest(unittest.TestCase):
    def setUp(self):
        self.example = json.loads((ROOT / "docs/examples/01-create-employee.json").read_text())
        role = self.example["iPassRoles"][0]
        self.row = {
            "Application": "Okta", "Account": self.example["oktaAccountId"],
            "Owner ID": self.example["employeeId"], "Owner First": self.example["firstName"],
            "Owner Last": self.example["lastName"], "Manager ID": self.example["manager"]["employeeId"],
            "Manager Name": "Maya R Patel", "Employee Class": "Employee", "STATUS": "Active",
            "Is Available For Request": "TRUE", "Is Privileged": "FALSE", "Pharos Group": True,
            "Entitlement Type": "groups", "Entitlement Value": role["entitlementValue"],
            "Display Name": role["displayName"], "COMPANY_NAME": "Western Union", "COUNTRY": "USA",
            "Business_Unit_Name__c": "North America", "CITY": "Denver", "HIREDATE": "2026-12-01",
            "Home_Email__c": "personal@example.com", "DEPARTMENT": "Compliance", "JOBCODE": "2726T",
            "JOBTITLE": "Analyst", "Job_Family_Group__c": "Compliance", "Job_Family__c": "AML",
        }
        self.metadata = {
            "sourceSystems": {"PharosEmployees": "WORKDAY", "PharosContractors": "VNDLY"},
            "employeeLastSyncedAt": "2026-12-16T14:00:00Z",
            "managers": {self.row["Manager ID"]: {"firstName": "Maya", "middleName": "R", "lastName": "Patel"}},
            "roles": {role["entitlementValue"]: {"roleDescription": role["roleDescription"]}},
        }

    def plan(self, rows=None, metadata=None, sheet="PharosEmployees"):
        return importer.build_plan({sheet: rows if rows is not None else [self.row]},
                                   metadata if metadata is not None else self.metadata)

    def second_role(self):
        row = {**self.row, "Entitlement Value": "00gbk47m98621pqrs", "Display Name": "BKYC_ANALYST_QA"}
        self.metadata["roles"][row["Entitlement Value"]] = {"roleDescription": "BKYC Analyst access"}
        return row

    def test_groups_roles_deduplicates_rows_and_parses_false_correctly(self):
        payloads, report = self.plan([self.row, copy.deepcopy(self.row), self.second_role()])
        self.assertEqual(len(payloads), 1)
        self.assertEqual(len(payloads[0]["iPassRoles"]), 2)
        self.assertFalse(payloads[0]["iPassRoles"][0]["isPrivileged"])
        self.assertTrue(payloads[0]["iPassRoles"][0]["isAvailableForRequest"])
        self.assertEqual(report["readyAssignments"], 2)
        self.assertEqual(report["rejected"], [])

    def test_terminated_accounts_are_not_recreated(self):
        payloads, report = self.plan([{**self.row, "STATUS": "Terminated"}])
        self.assertEqual(payloads, [])
        self.assertEqual(len(report["skipped"]), 1)

    def test_numeric_source_identifiers_become_strings_without_added_prefixes(self):
        row = {**self.row, "Owner ID": 303447, "Manager ID": 77953}
        metadata = copy.deepcopy(self.metadata)
        metadata["managers"] = {"77953": {"firstName": "Maya", "middleName": None, "lastName": "Patel"}}
        payloads, report = self.plan([row], metadata)
        self.assertEqual(report["rejected"], [])
        self.assertEqual(payloads[0]["employeeId"], "303447")
        self.assertEqual(payloads[0]["manager"]["employeeId"], "77953")

    def test_non_requestable_roles_remain_assignments(self):
        payloads, report = self.plan([{**self.row, "Is Available For Request": "FALSE"}])
        self.assertEqual(report["rejected"], [])
        self.assertFalse(payloads[0]["iPassRoles"][0]["isAvailableForRequest"])

    def test_okta_application_name_is_not_inferred_as_hr_source(self):
        payloads, report = self.plan(metadata={**self.metadata, "sourceSystems": {}})
        self.assertEqual(payloads, [])
        self.assertIn("sourceSystem", report["rejected"][0]["reason"])

    def test_full_manager_name_is_not_guessed(self):
        metadata = {**self.metadata, "managers": {}}
        payloads, report = self.plan(metadata=metadata)
        self.assertEqual(payloads, [])
        self.assertIn("manager.firstName", report["rejected"][0]["reason"])

    def test_missing_role_description_is_not_replaced_with_display_name(self):
        payloads, report = self.plan(metadata={**self.metadata, "roles": {}})
        self.assertEqual(payloads, [])
        self.assertIn("roleDescription", report["rejected"][0]["reason"])

    def test_contractor_needs_explicit_missing_profile_values(self):
        row = {key: value for key, value in self.row.items()
               if key not in ("COMPANY_NAME", "COUNTRY", "Business_Unit_Name__c", "CITY", "HIREDATE")}
        row.update({"Employee Class": "Contractor", "Supplier": "Example Staffing", "Start Date": "2026-12-01",
                    "Planned End Date": "2030-12-31"})
        payloads, report = self.plan([row], sheet="PharosContractors")
        self.assertEqual(payloads, [])
        self.assertIn("companyName", report["rejected"][0]["reason"])
        metadata = copy.deepcopy(self.metadata)
        metadata["employees"] = {row["Owner ID"]: {"companyName": "Western Union", "country": "USA",
                                                    "businessUnit": "North America", "city": "Denver"}}
        payloads, report = self.plan([row], metadata, "PharosContractors")
        self.assertEqual(report["rejected"], [])
        self.assertEqual(payloads[0]["sourceSystem"], "VNDLY")
        self.assertEqual(payloads[0]["hireDate"], "2026-12-01")
        self.assertIsNone(payloads[0]["terminationDate"])

    def test_personal_email_and_unknown_assignment_dates_are_not_inferred(self):
        payloads, _ = self.plan()
        self.assertIsNone(payloads[0]["email"])
        self.assertIsNone(payloads[0]["employeeUpdatedAt"])
        self.assertIsNone(payloads[0]["iPassRoles"][0]["assignedAt"])

    def test_missing_sync_time_is_not_replaced_with_import_time(self):
        metadata = copy.deepcopy(self.metadata)
        del metadata["employeeLastSyncedAt"]
        payloads, report = self.plan(metadata=metadata)
        self.assertEqual(payloads, [])
        self.assertIn("employeeLastSyncedAt", report["rejected"][0]["reason"])

    def test_multiple_environments_for_one_employee_are_rejected(self):
        payloads, report = self.plan([self.row, {**self.row, "Account": "anotherOktaAccount"}])
        self.assertEqual(payloads, [])
        self.assertIn("single target-environment", report["rejected"][0]["reason"])

    def test_bad_row_does_not_create_employee_with_a_partial_role_list(self):
        payloads, report = self.plan([self.row, {**self.second_role(), "Pharos Group": "invalid-boolean"}])
        self.assertEqual(payloads, [])
        self.assertEqual(len(report["rejected"]), 1)

    def test_conflicting_shared_role_definitions_reject_every_affected_account(self):
        other = {**self.row, "Owner ID": "WU100483", "Account": "otherOktaAccount", "Display Name": "Different Name"}
        payloads, report = self.plan([self.row, other])
        self.assertEqual(payloads, [])
        self.assertEqual(len(report["rejected"]), 2)

    def test_duplicate_display_names_do_not_merge_distinct_role_ids(self):
        other_role = self.second_role()
        other_role["Display Name"] = self.row["Display Name"]
        payloads, report = self.plan([self.row, other_role])
        self.assertEqual(len(payloads[0]["iPassRoles"]), 2)
        self.assertEqual(report["rejected"], [])

    def test_okta_account_cannot_be_linked_to_two_employees_in_the_export(self):
        payloads, report = self.plan([self.row, {**self.row, "Owner ID": "WU100483"}])
        self.assertEqual(payloads, [])
        self.assertEqual(len(report["rejected"]), 2)

    def test_create_uses_complete_grouped_payload_after_404(self):
        payloads, report = self.plan()
        client = Mock()
        client.request.side_effect = [(404, {}, "lookup-id"),
                                      (200, {"employeeId": self.row["Owner ID"], "status": "SUCCESS"}, "create-id")]
        importer.apply_plan(payloads, report, client)
        self.assertEqual(report["results"][0]["result"], "created")
        self.assertEqual(client.request.call_args.args, ("POST", "/v1/userProfile", payloads[0]))

    def test_existing_accounts_are_not_overwritten_or_reenabled(self):
        payloads, report = self.plan()
        client = Mock()
        client.request.return_value = (200, {"oktaAccountId": self.row["Account"], "userProfileStatus": "DISABLED"}, "read-id")
        importer.apply_plan(payloads, report, client)
        self.assertEqual(report["results"][0]["result"], "existing")
        self.assertEqual(client.request.call_count, 1)

    def test_lookup_error_never_causes_create_and_auth_failure_stops_the_batch(self):
        payloads, report = self.plan()
        client = Mock()
        client.request.return_value = (401, {}, None)
        importer.apply_plan(payloads + payloads, report, client)
        self.assertEqual(client.request.call_count, 1)
        self.assertEqual(report["notAttempted"], 1)
        self.assertEqual(report["results"][0]["result"], "failed")

    def test_default_mode_is_offline_and_writes_only_a_report(self):
        with tempfile.TemporaryDirectory() as directory:
            source, metadata = Path(directory) / "source.json", Path(directory) / "enrichment.json"
            source.write_text(json.dumps({"PharosEmployees": [self.row]}))
            metadata.write_text(json.dumps(self.metadata))
            with patch.object(importer, "ApiClient") as client, patch("builtins.print"):
                result = importer.main([str(source), "--enrichment", str(metadata)])
            client.assert_not_called()
            self.assertEqual(result, 0)
            report = json.loads((Path(directory) / "source.import-report.json").read_text())
            self.assertEqual(report["mode"], "dry-run")
            self.assertEqual(report["readyAccounts"], 1)


if __name__ == "__main__":
    unittest.main()
