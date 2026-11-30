# iPass → Pharos scenarios

## Payload rules

One event identifies one employee. Provisioning and updates include that employee's single Okta ID. USER_PROVISIONED and USER_UPDATED include the full employee profile, employeeClass, flat oktaAccountId, manager, jobDetails and the complete iPassRoles list. email and supplier are optional and nullable. The role source key is entitlementValue, not roleId. Each role includes entitlementType, roleName, displayName, roleDescription, the three boolean flags. Presence in the complete snapshot means currently assigned; assignedAt is optional source data and per-role status is not sent.


Examples: [iPass POST contract](ipass-handoff/pharos-ipass.openapi.json). Extended executable scenarios: [Postman collection](../postman/Pharos-UAM.postman_collection.json).

## Lifecycle

| Scenario | Call | Database result |
| --- | --- | --- |
| Hire; non-Pharos or pending role requests | None | No Pharos changes |
| First approved Pharos access | USER_PROVISIONED | Create/update employee, roles and employee-role assignments |
| Remove GSI | USER_UPDATED | Close omitted GSI assignment for the employee; retain shared role |
| Add GDD | USER_UPDATED | Retain existing assignments and original observation times; add GDD |
| Employment termination | USER_TERMINATED | Mark employee TERMINATED and close all account assignments in this database |
| Correct wrongful termination | Approved USER_PROVISIONED | Clear termination date; keep original hire date; create new assignment periods for the employee |
| Genuine rehire | Approved USER_PROVISIONED | Update employment details and provision only newly approved roles |
| Remove last role | USER_UPDATED with iPassRoles [] | Keep employee ACTIVE; close assignments for the employee |
| Profile changes | USER_UPDATED | Update profile and retain the complete current account role list |
| Access after all roles were removed | USER_UPDATED | Create new assignment periods; keep closed history |
| VNDLY contractor | USER_PROVISIONED | Same account/assignment model |
| Identical retry | Same UUID and unchanged payload | Return SUCCESS; no repeated changes |
| Role metadata changes | USER_UPDATED with complete roles | Update shared role flags and descriptions; retain assignment times |

## Processing

Validate → record/find UUID → serialize employee changes → save profile/catalog → reconcile employee assignments → commit with APPLIED status. Failure rolls back business changes and records FAILED separately. Identical retries of APPLIED events return SUCCESS without repeated changes. Different content under the same UUID returns 400.

The same account cannot be assigned to another employee. Missing roles, malformed booleans and duplicate entitlement IDs are rejected. Role names are stored as supplied. The current API does not derive environment. A missing manager blocks provisioning/updates, never minimal termination.

## Termination and delivery

Product permits termination notification within 15 days. iPass sends USER_TERMINATED when cleanup is complete; Pharos closes current assignments when processing it. Until notified, Pharos retains the previous state. Retained memberships do not reactivate a terminated employee. USER_UPDATED cannot reactivate; USER_PROVISIONED must explicitly confirm approved access. Only the employee's currently approved roles are restored.

iPass reviews failed deliveries and may require manual retriggering; automatic retry is not a confirmed capability. Identical retrigger: same event UUID/payload. New or corrected snapshot: new UUID. Ordered employee delivery, including manual retriggers, must be agreed; no eventVersion or timestamp-based stale-event rejection is implemented.

This module stores ingestion state. Granular permission editing and external session revocation are separate integrations.

Assignment first_observed_at and removal_observed_at record when Pharos observed membership changes during successful processing. Linked event payloads preserve the submitted snapshots. terminationDate remains the actual employment termination date.

Source Owner ID/First/Last describe the employee, not role owners. Manager uses employeeId, firstName, middleName and lastName; middleName may be null. Employee email may be null or omitted.

Each employee has one unique Okta ID. Changing an established employee/account link or assigning that Okta ID to another employee is rejected.
