Hi team, we compared the employee and contractor samples with the proposed Pharos API. Could you clarify the following?

1. **Employee identity:** Is `Owner ID` the stable employee/contractor identifier? Can one Owner ID have multiple distinct Okta `Account` values?
2. **Contractor details:** Can you provide `companyName`, `country`, `businessUnit` and `city` for contractors? These are currently mandatory in our API but absent from the sample. Please confirm which are unavailable so we can adjust the contract.
3. **Manager names:** Can you send the manager’s first, middle and last names separately, alongside Manager ID? The sample contains only `Manager Name`.
4. **Email:** Can you provide company/work email separately? The employee sample contains `Home_Email__c`. We support null when a work email is unavailable.
5. **HR source:** Can the payload explicitly identify `sourceSystem` as `WORKDAY` or `VNDLY`? The sample’s `Application: Okta` identifies a different system.
6. **Employment dates and status:** Does `STATUS` represent employment status, and what values can it contain? For contractors, should `Start Date` map to `hireDate`? Where will the actual termination date/time come from, separately from `Planned End Date`?
7. **Timestamps:** Can you provide the employee’s last update time in Workday/VNDLY (`employeeUpdatedAt`) and the time iPass fetched that profile (`employeeLastSyncedAt`)? Which original assignment, removal, disable/enable and termination timestamps are available?
8. **Role metadata:** Can you include `roleDescription` from the iPass entitlement catalog? Please also confirm that `entitlementValue` remains stable when a role’s display name changes.
9. **Role membership and naming:** Does each exported row represent a role currently assigned to that user, or can it include removed/historical assignments? Will the integration use the displayed names in this sample or a new naming convention? Can different role IDs share the same display name?
