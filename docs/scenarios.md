# Six demo requests

Direct local testing requires no credentials. Shared gateway calls require both x-api-key and Authorization: Bearer headers, validated by API Gateway/Lambda. Swagger contains the complete request/response schemas; all examples use fictional data.

| Case | Request | Example |
| --- | --- | --- |
| Employee joins | POST /v1/userProfile after GET returns 404 | [Complete employee and initial KYC role](examples/01-create-employee.json) |
| Contractor joins | POST /v1/userProfile; VNDLY Contractor requires supplier | [Complete contractor](examples/02-create-contractor.json) |
| Additional access | POST /v1/userProfile/WU100482/roles | [JSON array of approved roles](examples/03-add-role.json) |
| Employee profile changes | PUT /v1/userProfile/WU100482 | [Complete updated profile](examples/04-update-profile.json) |
| Temporary disable | PUT /v1/userProfile/WU100482/status | [Disable while retaining roles](examples/05-disable-account.json) |
| Final termination | DELETE /v1/userProfile/WU100482 | [Original source termination time](examples/06-terminate-account.json) |

Enable uses the same status operation with `{"userProfileStatus":"ENABLED","statusEffectiveAt":null}`. Remove roles using `DELETE /v1/userProfile/{employeeId}/roles` with `{"entitlementValues":["00gbk47m98621pqrs","00ggs68n75432uvwx"],"removedAt":null}`. These fields stay null only when the original source time is unavailable.

Use Swagger **Try it out** with the request examples above to exercise the lifecycle. Then use the restricted internal gateway with an authorized key/token pair to GET /v1/audit-events?employeeId=WU100482 and see before/after snapshots. Termination history remains visible after rehire; newly approved roles are the only ones restored.

To see who currently has a role, call `GET /v1/userProfile?roleDisplayName=KYC_ANALYST_QA&page=0&size=100`. Use the exact display name, including case, and read every page while `hasNext=true`. Disabled user profiles are included. No matches returns `userProfiles: []`. Each result contains its full profile and all its assigned roles.
