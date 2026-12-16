# Pharos ↔ iPass — API integration guide

**Contract version:** 1.0.0 · **Updated:** 16 December 2026 · **Audience:** iPass integration team and Pharos support

iPass sends approved access changes and current employee details to Pharos. Pharos saves the account, approved business roles and audit history. iPass manages approvals and Okta application-group membership; these APIs do not call Okta.

## Access flow

- PharosUser requests a role such as `KYC_ANALYST_QA` in iPass. No separate login request is required.
- After approval, iPass checks GET account: `404` → create with initial approved roles; `200` → update the existing account. Other errors do not mean absence.
- iPass also manages the Okta application-access group: the tile remains while at least one qualifying Pharos role remains; after the last qualifying role is removed, iPass removes that membership.
- Okta signs the user in. Pharos enforces the saved business-role access and manages its granular permissions.

## API reference

Use the agreed shared HTTPS base URL for integration. It is **not yet supplied**. All paths below are relative to that base URL; no developer-local URL is needed to read the attached schemas and examples.

> **Interactive reference — setup pending:** insert the approved OpenAPI viewer here using attached `pharos-ipass.openapi.yaml`. Schemas and examples work without the application. Replace its `https://pharos-api.example.invalid` placeholder with the shared API URL before enabling live requests. See the publishing setup below.

| Method | Path | Use |
| --- | --- | --- |
| GET | `/api/v1/accounts` | Daily account aggregation; optionally filter by role display name. |
| GET | `/api/v1/accounts/{employeeId}` | Check existence and read one complete account. |
| GET | `/api/v1/roles` | Aggregate role definitions already known to Pharos. |
| POST | `/api/v1/accounts` | Create an ENABLED account with initial approved roles. |
| PUT | `/api/v1/accounts/{employeeId}/profile` | Replace the complete mutable employee profile. |
| POST | `/api/v1/accounts/{employeeId}/roles` | Add one complete approved role. |
| DELETE | `/api/v1/accounts/{employeeId}/roles/{entitlementValue}` | Remove one assignment; body contains `removedAt`. |
| PUT | `/api/v1/accounts/{employeeId}/status` | Enable or disable; body contains `accountStatus` and `statusEffectiveAt`. |
| DELETE | `/api/v1/accounts/{employeeId}/terminate` | Final deletion; body contains `terminatedAt`. |

**Pharos internal demonstration only:** `GET /api/v1/audit-events?employeeId=WU100482&page=0&size=100`. It shows retained before/after evidence, including after termination. It is not an iPass connector operation and requires a separate audit-read credential when security is enabled.

## Reading accounts and roles

- Use `page=0&size=100` (maximum `500`); continue while `hasNext=true`. Accounts sort by `employeeId`; roles by `entitlementValue`.
- Account lists use `accounts`; the catalog uses `roles`. Account reads include complete profiles and all current role details. ENABLED and DISABLED accounts are included; deleted accounts are excluded.
- `GET /api/v1/accounts?roleDisplayName=KYC_ANALYST_QA&page=0&size=100` matches the exact name and case, without trimming or wildcards. If multiple role IDs share the name, each matching account appears once with all its roles.
- No matches, including an unknown role display name, returns `200` with `accounts: []`. A supplied blank filter or a value longer than 200 characters returns `400`.
- Role aggregation includes known unused and non-requestable roles; it does not discover the full iPass catalog. Connection testing can reuse the account list with `size=1`.

## Six common flows

| Flow | iPass sends | Result in Pharos |
| --- | --- | --- |
| 1. New employee or contractor | Create with complete profile and initial approved roles after GET returns 404. | ENABLED account, roles and audit saved together. Existing accounts are rejected. |
| 2. Additional access | Add one complete approved role after confirming the account exists. | BKYC is added alongside KYC; other roles and account status stay unchanged. |
| 3. Profile change | Send the complete mutable profile, including unchanged fields. | Replace profile details; retain identity, status and roles. |
| 4. Temporary disable / renewal | Set status to DISABLED, later ENABLED while the account still exists. | Disable blocks access and retains roles. Enable requires ACTIVE employment and null terminationDate. Update the full profile first only if changed. |
| 5. Remove one role | Remove the specified entitlementValue; body: `{"removedAt":null}` or its known original time. | Other roles remain. Removing the final role leaves an account with no business-role access. |
| 6. Terminate / return later (rehired) | Final deletion with `{"terminatedAt":null}` or the original time. A later return uses fresh creation. | Delete account/assignments, retain audit. Rehire receives only newly supplied approved roles. |

iPass owns the agreed day-1 disable/day-15 deletion timing. Pharos applies instructions when received; it does not run a grace-period timer.

## Payload rules

- **Identity:** IDs are strings. One current account per employee; an Okta ID cannot belong to another employee. Initial role IDs must not repeat.
- **Employee data:** Create/update require `employmentStatus=ACTIVE`, `terminationDate=null` and a complete profile. VNDLY Contractors require nonblank `supplier`.
- **Profile update:** replacement, not partial update. Include every schema field and complete `manager`/`jobDetails` objects. Exclude `employeeId`, `oktaAccountId`, `iPassRoles` and `accountStatus` from the body.
- **Role data:** Create takes a full `iPassRoles` array; Add takes one full role. Include the definition shown below and original `assignedAt` when known. Roles need not exist in Pharos beforehand.
- **Role identity:** `entitlementValue` is the opaque alphanumeric ID; `displayName` is its readable name. Remove by ID; filter accounts by name. Requestability flags are metadata, not assignment status.
- **JSON types:** native booleans and JSON null where allowed; no `"TRUE"`, `"NULL"` or blank placeholders. Do not fabricate missing data.
- **Environment:** there is no environment field in the API. Pharos does not infer it from sample display names. Example role names are illustrative; send the actual agreed iPass values.

<details>
<summary>Complete employee creation example — fictional data</summary>

```json
{
  "employeeId": "WU100482",
  "oktaAccountId": "00u8k3m5n7P2qRsTu0h7",
  "sourceSystem": "WORKDAY",
  "firstName": "PharosUser",
  "middleName": null,
  "lastName": "Example",
  "email": "pharos.user@example.com",
  "employmentStatus": "ACTIVE",
  "hireDate": "2026-12-01",
  "terminationDate": null,
  "employeeClass": "Employee",
  "supplier": null,
  "companyName": "Western Union",
  "country": "USA",
  "businessUnit": "North America",
  "city": "Denver",
  "employeeUpdatedAt": "2026-12-11T08:00:00Z",
  "employeeLastSyncedAt": "2026-12-11T14:00:00Z",
  "manager": {
    "employeeId": "WU100210",
    "firstName": "Maya",
    "middleName": "R",
    "lastName": "Patel"
  },
  "jobDetails": {
    "department": "Financial Crime Compliance",
    "jobCode": "2726T",
    "jobTitle": "Senior Analyst AML Compliance",
    "jobFamilyGroup": "Compliance",
    "jobFamily": "AML/CPCE Compliance Global Operations"
  },
  "iPassRoles": [
    {
      "entitlementValue": "00gh35t89786thgf",
      "entitlementType": "roles",
      "displayName": "KYC_ANALYST_QA",
      "roleDescription": "KYC Analyst access in Pharos QA",
      "isPharosGroup": true,
      "isAvailableForRequest": true,
      "isPrivileged": false,
      "assignedAt": "2026-12-11T14:00:00Z"
    }
  ]
}
```

</details>

Complete contractor, profile-update and role examples are available in the embedded reference and the Postman collection; they are not shortened payloads.

## Source timestamps and Pharos timestamps

| Field | Meaning |
| --- | --- |
| `employeeUpdatedAt` | Employee details last changed in Workday/VNDLY. Example: 8 AM UTC → `2026-12-11T08:00:00Z`. Nullable when unavailable. |
| `employeeLastSyncedAt` | iPass fetched that employee profile. Example: 2 PM UTC → `2026-12-11T14:00:00Z`. Required on create/profile update. |
| `assignedAt`, `removedAt`, `statusEffectiveAt`, `terminatedAt` | Original source assignment/removal/status/termination times, when known. These are not batch-processing times. |
| `statusChangedAt` | Pharos-generated time when the account status actually changed; returned by status and account-read APIs. |
| `processedAt` | Pharos-generated processing time retained in audit; also returned by termination. |

Send date-times with a timezone (`Z` or a numeric offset); Pharos stores the instant in UTC. Date-only employment fields use `YYYY-MM-DD`. Timestamps belong in JSON bodies. A contractor’s planned contract end date is not an actual termination timestamp.

## Responses, retries and audit

| Status | Meaning / action |
| --- | --- |
| 200 | Operation succeeded, including an empty list. |
| 400 | Invalid input, duplicate creation/initial role IDs, conflicting identity or an ineligible enable. |
| 401 / 403 | When security is enabled: missing/invalid credential, or insufficient permission. Do not treat these as an absent account. |
| 404 | No current account for the requested employee. Account list/filter misses return an empty page instead. |
| 500 | Unexpected processing/storage failure. Report the returned correlation ID to Pharos support. |

- Lost Create response: check GET account before retrying. Existing accounts are rejected even for an identical payload.
- Repeated Add does not duplicate access/reset assignedAt; metadata is refreshed. Repeated Remove/status changes are safe when unchanged. Repeated termination succeeds if a prior termination record exists.
- Order requests per employee; stop old retries before rehire. Source timestamps are evidence, not sequencing keys.
- Changes and before/after audit commit together. Rejected/unchanged requests create no successful-change audit. `X-Correlation-ID` links response, logs and audit. iPass retains approval evidence; Pharos records the calling service.

## Access and review items

Pharos will provide the shared HTTPS URL and service credentials separately. Internal audit uses a different credential. Never publish credentials. Locally, `spring.security.enabled=false` needs no token and records `local-test`; true restores authentication after restart. Omission defaults to true.

**Mapping pending:** the API still requires companyName, country, businessUnit and city for contractors. Their sample omits these, structured manager names, role descriptions and refresh timestamps. No nullability changes have been implemented. Resolve the [sample-data questions](sample-data-questions.md) before finalizing mapping. Home email is not work email; planned end date is not actual termination.

## Files

| File | Purpose |
| --- | --- |
| [pharos-ipass.openapi.yaml](pharos-ipass.openapi.yaml) | Confluence attachment with full schemas/examples and an explicit shared-server placeholder. Generated from the current canonical Swagger contract. |
| [Pharos-UAM.postman_collection.json](../../postman/Pharos-UAM.postman_collection.json) | 15 requests covering all operations and the role filter. Full bodies, saved responses and response checks. Set baseUrl to the shared URL; no environment file is required. |
| [sample-data-questions.md](sample-data-questions.md) | Questions to confirm source mappings and missing values with iPass. |
| [ER diagram](../pharos-uam-erd.png) · [editable draw.io](../pharos-uam.drawio) | Current Pharos data model, for reference. |

<details>
<summary>Publishing setup — Pharos page owner</summary>

Prepared, not published. Use `confluence-page.storage.xhtml` through the Confluence Cloud page API (`body.representation=storage`) or approved source editor; normal editor paste does not import XML.

- Create the page and attach `pharos-ipass.openapi.yaml`, `Pharos-UAM.postman_collection.json` and `sample-data-questions.md`. Attach the ER image/draw.io if including the reference links.
- Replace the OpenAPI attachment’s `servers[0].url` placeholder with the agreed shared HTTPS base URL. The repository’s canonical local Swagger spec keeps its relative server so it works on the active application port.
- Insert the approved Cloud OpenAPI viewer at the marked section, selecting the attachment. Require OpenAPI 3.1, schema expansion and examples. Browsing needs no backend; live requests need a reachable API, credentials and the browser-origin access configuration required by your viewer.
- Verify Create account expands manager, jobDetails and full iPassRoles; verify the account-list roleDisplayName parameter and the separate internal audit operation. Confirm there are no localhost/relative API targets or real tokens in the published attachment.
- Configure the viewer and shared URL before publication. No third-party macro installation is assumed by the storage file.

Confluence setup references: [Atlassian page API](https://developer.atlassian.com/cloud/confluence/rest/v2/api-group-page/), [Atlassian macro guidance](https://support.atlassian.com/confluence-cloud/docs/what-are-macros/), and an [OpenAPI viewer supporting attachments, OpenAPI 3.1 and optional live requests](https://marketplace.atlassian.com/apps/2956960728/openapi-viewer-for-confluence). Use the viewer approved for your organization.

</details>
