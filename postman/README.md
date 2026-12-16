# Pharos UAM Postman collection

1. In Postman, choose **Import → Files** and select `Pharos-UAM.postman_collection.json`.
2. Open the collection’s **Variables**. `baseUrl` matches the current local application port; change it if your server runs elsewhere.
3. With `spring.security.enabled=false`, leave both token variables blank. No Postman environment file or authorization setup is needed.
4. Open a request and select **Send**. Full JSON request bodies, saved response examples and response checks are included.

The collection covers all 10 API operations, with separate employee/contractor examples, enable/disable examples and the optional role display-name filter:

```http
GET {{baseUrl}}/api/v1/accounts?roleDisplayName={{roleDisplayName}}&page={{page}}&size={{pageSize}}
```

Match display names exactly, including case. Read subsequent pages while `hasNext=true`. Matching accounts include their full profile and every assigned role, including disabled accounts.

For a walkthrough, execute requests individually: **Get employee account → Create employee account if 404 → Add BKYC role → List accounts by role display name → Update employee profile → Disable → Enable → Remove BKYC role → Terminate → Read employee audit history**. Creation rejects an existing account; termination deletes the current account and assignments. Audit remains available afterward. Contractor examples use a separate employee ID and include supplier.

When `spring.security.enabled=true`, set the local Postman value of `integrationToken` for account/role operations and `auditToken` for internal audit. The pre-request script selects the appropriate token; blank values send no Authorization header. Keep real tokens out of exported collections.

Timestamp examples are fictional original source times. Change them to the actual source times, or JSON `null` where the API allows an unknown time. Identity, role IDs, display name, base URL and pagination are collection variables. No application code or database changes are required to import this collection.
