# Pharos ↔ iPass — API integration guide

**Contract version:** 1.0.0 · **Updated:** 17 December 2026 · **Audience:** iPass integration team and Pharos support

iPass sends approved access changes and current employee details to Pharos. Pharos saves the user profile, approved business roles and audit history. iPass manages approvals and Okta application-group membership; these APIs do not call Okta.

## 1. Base URL

Pharos will provide the HTTPS base URL for each shared deployment. Use it without a trailing slash, followed by the API path:

```none
<PHAROS_BASE_URL>/v1/userProfile
```

In Postman, set the collection variable `baseUrl`. The distributed collection initially points to the developer-local server; replace that value before connecting from iPass.

## 2. Environments

| Pharos target | Base URL | Availability |
| --- | --- | --- |
| Shared test / QA | To be provided by Pharos | Confirm the shared target and connectivity before connector testing. |
| Production | To be provided by Pharos | Use the approved production URL and its supplied API key. |
| Local developer instance | Not an iPass integration target | Local collection testing only; the port follows application.yml. |

The base URL selects the Pharos deployment. API paths stay the same; no environment parameter is required in the URI or payload. The list of shared deployments is still to be agreed.

## 3. Authorization and headers

External calls must include both headers below. API Gateway validates the environment API key; the Lambda authorizer validates the access token and route permissions. Invalid requests are rejected before reaching EKS. Spring Boot does not store these credentials or repeat their validation.

```none
x-api-key: <API_KEY_FOR_TARGET_ENVIRONMENT>
Authorization: Bearer <ACCESS_TOKEN>
Accept: application/json
```

| Header | Value | Validated by |
| --- | --- | --- |
| `x-api-key` | API key supplied for the target environment | API Gateway |
| `Authorization` | `Bearer <access-token>` | Lambda authorizer |

Pharos/security teams provide gateway access and token-acquisition details separately. Do not publish credentials. Send `Content-Type: application/json` with JSON bodies, including DELETE bodies.

**Swagger:** select Authorize and fill both ApiGatewayKey and GatewayAuthorization. Paste only the access-token value; Swagger adds Bearer. **Postman:** set `baseUrl`, `apiKey` and `accessToken`. Both headers are already configured. **Direct local testing:** headers are unnecessary because the call bypasses AWS; there is no Spring security flag or local key configuration.

**Internal audit:** publish this route only through the restricted Pharos internal gateway/network path, with Lambda authorizing internal callers. Do not expose it on the external iPass gateway. The Postman audit folder uses `auditBaseUrl`, `auditApiKey` and `auditAccessToken` for that separately controlled target; these are client variables, not Spring settings.

## 4. Test connectivity

Reuse account aggregation with `size=1`; no separate test-connection API is required. Replace the placeholders below with the supplied shared URL and integration credential:

```bash
curl --request GET \
  --url '<PHAROS_BASE_URL>/v1/userProfile?page=0&size=1' \
  --header 'Accept: application/json' \
  --header 'x-api-key: <API_KEY_FOR_TARGET_ENVIRONMENT>' \
  --header 'Authorization: Bearer <ACCESS_TOKEN>'
```

Expect `200`, a JSON user profile page and an `X-Correlation-ID` response header; an empty user profiles array is valid. Direct local calls omit both credentials. Gateway `401`/`403` responses may have a gateway-specific body/request ID and never appear in Pharos logs; check API Gateway/Lambda logs for rejected requests.

## Access flow

- PharosUser requests a role such as `KYC_ANALYST_QA` in iPass. No separate login request is required.
- After approval, iPass checks GET user profile: `404` → create with initial approved roles; `200` → update the existing user profile. Other errors do not mean absence.
- iPass also manages the Okta application-access group: the tile remains while at least one qualifying Pharos role remains; after the last qualifying role is removed, iPass removes that membership.
- Okta signs the user in. Pharos enforces the saved business-role access and manages its granular permissions.

## API reference

Use the agreed shared HTTPS base URL for integration. It is **not yet supplied**. All paths below are relative to that base URL; no developer-local URL is needed to read the attached schemas and examples.

> **Interactive reference — setup pending:** insert the approved OpenAPI viewer here using attached `pharos-ipass.openapi.yaml`. Schemas and examples work without the application. Replace its `https://pharos-api.example.invalid` placeholder with the shared API URL before enabling live requests. See the publishing setup below.

| Method | Path | Use |
| --- | --- | --- |
| GET | `/v1/userProfile` | Daily account aggregation; optionally filter by role display name. |
| GET | `/v1/userProfile/{employeeId}` | Check existence and read one complete user profile. |
| GET | `/v1/roles` | Aggregate role definitions already known to Pharos. |
| POST | `/v1/userProfile` | Create an ENABLED user profile with initial approved roles. |
| PUT | `/v1/userProfile/{employeeId}` | Replace the complete mutable employee profile. |
| POST | `/v1/userProfile/{employeeId}/roles` | Add an array of approved roles. |
| DELETE | `/v1/userProfile/{employeeId}/roles` | Remove roles using `entitlementValues` and a shared `removedAt`. |
| PUT | `/v1/userProfile/{employeeId}/status` | Enable or disable; body contains `userProfileStatus` and `statusEffectiveAt`. |
| DELETE | `/v1/userProfile/{employeeId}` | Final deletion; body contains `terminatedAt`. |

**Pharos internal demonstration only:** `GET /v1/audit-events?employeeId=WU100482&page=0&size=100`. It shows retained before/after evidence, including after termination. It is not an iPass connector operation and must be restricted by the internal gateway and network policy; it is not an external iPass route.

## Reading user profiles and roles

- Use `page=0&size=100` (maximum `500`); continue while `hasNext=true`. User profiles sort by first name, last name, then `employeeId`. Roles sort by `entitlementValue`.
- User profile lists use `userProfiles`; the catalog uses `roles`. User profile reads include complete profiles and all current role details. ENABLED and DISABLED user profiles are included; deleted user profiles are excluded.
- `GET /v1/userProfile?roleDisplayName=KYC_ANALYST_QA&page=0&size=100` matches the exact name and case, without trimming or wildcards. If multiple role IDs share the name, each matching user profile appears once with all its roles.
- No matches, including an unknown role display name, returns `200` with `userProfiles: []`. A supplied blank filter or a value longer than 200 characters returns `400`.
- Role aggregation includes known unused and non-requestable roles; it does not discover the full iPass catalog. Connection testing can reuse the user profile list with `size=1`.

## Six common flows

| Flow | iPass sends | Result in Pharos |
| --- | --- | --- |
| 1. New employee or contractor | Create with complete profile and initial approved roles after GET returns 404. | ENABLED user profile, roles and audit saved together. Existing user profiles are rejected. |
| 2. Additional access | Send an array of approved roles after confirming the user profile exists. | BKYC is added alongside KYC; other roles and access status stay unchanged. |
| 3. Profile change | Send the complete mutable profile, including unchanged fields. | Replace profile details; retain identity, status and roles. |
| 4. Temporary disable / renewal | Set status to DISABLED, later ENABLED while the user profile still exists. | Disable blocks access and retains roles. Enable requires ACTIVE employment and null terminationDate. Update the full profile first only if changed. |
| 5. Remove roles | Send the role IDs and a shared effective timestamp. `{"entitlementValues":["00gbk47m98621pqrs","00ggs68n75432uvwx"],"removedAt":null}`. | Other roles remain. Removing the final role leaves a user profile with no business-role access. |
| 6. Terminate / return later (rehired) | Final deletion with `{"terminatedAt":null}` or the original time. A later return uses fresh creation. | Delete user profile/assignments, retain audit. Rehire receives only newly supplied approved roles. |

iPass owns the agreed day-1 disable/day-15 deletion timing. Pharos applies instructions when received; it does not run a grace-period timer.

## Payload rules

- **Identity:** Owner ID is the employee ID. Each employee has one Okta account per environment; IDs may differ across environments. Send IDs as strings and select the correct deployment. An Okta ID cannot belong to another employee in that deployment. Initial role IDs must not repeat.
- **Employee data:** Create/update require `employmentStatus=ACTIVE`, `terminationDate=null` and a complete profile. VNDLY Contractors require nonblank `supplier`.
- **Profile update:** replacement, not partial update. Include every schema field and complete `manager`/`jobDetails` objects. Exclude `employeeId`, `oktaAccountId`, `iPassRoles` and `userProfileStatus` from the body.
- **Role data:** Create includes the initial roles in `iPassRoles`. Add roles takes a top-level JSON array of complete roles. Include the definition shown below and original `assignedAt` when known. Roles need not exist in Pharos beforehand.
- **Role identity:** `entitlementValue` is the opaque alphanumeric ID; `displayName` is its readable name. Remove by ID; filter user profiles by name. Requestability flags are metadata, not assignment status.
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
| `statusChangedAt` | Pharos-generated time when the access status actually changed; returned by status and user profile read endpoints. |
| `processedAt` | Pharos-generated processing time retained in audit; also returned by termination. |

Send date-times with a timezone (`Z` or a numeric offset); Pharos stores the instant in UTC. Date-only employment fields use `YYYY-MM-DD`. Timestamps belong in JSON bodies. A contractor’s planned contract end date is not an actual termination timestamp.

## Responses, retries and audit

| Status | Meaning / action |
| --- | --- |
| 200 | Operation succeeded, including an empty list. |
| 400 | Invalid input, duplicate creation/initial role IDs, conflicting identity or an ineligible enable. |
| 401 / 403 | Gateway/Lambda rejection: missing/invalid credentials or denied access. Response shape and request IDs are gateway-owned. |
| 404 | No current user profile for the requested employee. User profile list/filter misses return an empty page instead. |
| 500 | Unexpected processing/storage failure. Report the returned correlation ID to Pharos support. |

- Lost Create response: check GET user profile before retrying. Existing user profiles are rejected even for an identical payload.
- Repeated Add does not duplicate access/reset assignedAt; metadata is refreshed. Repeated Remove/status changes are safe when unchanged. Repeated termination succeeds if a prior termination record exists.
- Order requests per employee; stop old retries before rehire. Source timestamps are evidence, not sequencing keys.
- Changes and before/after audit commit together. Rejected/unchanged requests create no successful-change audit. `X-Correlation-ID` links responses, logs and audit for requests reaching Pharos. iPass retains approval evidence. Caller attribution is unattributed unless a server-established principal is available; credentials and arbitrary identity headers are not treated as identity.

## Data mapping under review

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

Prepared, not published. For native page macros, use `confluence-page.storage.xhtml` through the Confluence Cloud page API (`body.representation=storage`) or approved source editor. For an HTML import into a new space, use `pharos-confluence-html-import.zip`; see `HTML-IMPORT.md`. Normal editor paste does not import XML.

- Create the page and attach `pharos-ipass.openapi.yaml`, `Pharos-UAM.postman_collection.json` and `sample-data-questions.md`. Attach the ER image/draw.io if including the reference links.
- Replace the OpenAPI attachment’s `servers[0].url` placeholder with the agreed shared HTTPS base URL and the audit operation’s server placeholder with the restricted internal URL. The repository’s canonical local Swagger spec keeps its relative server so it works on the active application port.
- Insert the approved Cloud OpenAPI viewer at the marked section, selecting the attachment. Require OpenAPI 3.1, schema expansion and examples. Browsing needs no backend; live requests need a reachable gateway, both credentials and the browser-origin access configuration required by your viewer.
- Verify Create user profile expands manager, jobDetails and full iPassRoles; verify the user profile list roleDisplayName parameter and the separate internal audit operation. Confirm there are no localhost/relative API targets or real API keys in the published attachment.
- Configure the viewer and shared URL before publication. No third-party macro installation is assumed by the storage file.

Confluence setup references: [Atlassian page API](https://developer.atlassian.com/cloud/confluence/rest/v2/api-group-page/), [Atlassian macro guidance](https://support.atlassian.com/confluence-cloud/docs/what-are-macros/), and an [OpenAPI viewer supporting attachments, OpenAPI 3.1 and optional live requests](https://marketplace.atlassian.com/apps/2956960728/openapi-viewer-for-confluence). Use the viewer approved for your organization.

</details>
