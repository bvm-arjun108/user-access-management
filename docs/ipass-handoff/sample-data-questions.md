Hi team, we compared the employee and contractor samples with the proposed Pharos API.

1. **Employee identity:** Is `Owner ID` the stable employee/contractor identifier? Can one Owner ID have multiple distinct Okta `Account` values?

   **Answer:** `Owner ID` is always the employee ID, including for contractors. Each employee has one Okta account per environment. The same employee ID can have different Okta account IDs across environments.

2. **Contractor details:** Can you provide `companyName`, `country`, `businessUnit` and `city` for contractors? These are currently mandatory in our API but absent from the sample. Please confirm which are unavailable so we can adjust the contract.
3. **Manager names:** Can you send the manager’s first, middle and last names separately, alongside Manager ID? The sample contains only `Manager Name`.
4. **Email:** Can iPass send the work email for full-time employees and contractors who have one? When a contractor has no work email, will iPass send their personal email or null in the API’s `email` field? The sample currently shows `Home_Email__c`.

   **Answer — current understanding:** Full-time employees will always have a work email address. Contractors may not have a work email address and may have a personal email instead. Please confirm the fallback iPass will send for contractors; using personal email in the API has not yet been agreed.
5. **HR source:** Can the payload explicitly identify `sourceSystem` as `WORKDAY` or `VNDLY`? The sample’s `Application: Okta` identifies a different system.
6. **Employment dates and status:** Does `STATUS` represent employment status, and what values can it contain? For contractors, should `Start Date` map to `hireDate`? Where will the actual termination date/time come from, separately from `Planned End Date`?
7. **Timestamps:** Can iPass provide `employeeUpdatedAt` (when the employee’s profile last changed in Workday/VNDLY) and `employeeLastSyncedAt` (when iPass fetched that profile)?
8. **Role metadata:** Can you include `roleDescription` from the iPass entitlement catalog? Please also confirm that `entitlementValue` remains stable when a role’s display name changes.
9. **Role display-name uniqueness:** Is `displayName` unique across Pharos roles, or can different role IDs (`entitlementValue`) share the same `displayName`?
