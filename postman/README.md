# Pharos UAM Postman collection

1. Import `Pharos-UAM.postman_collection.json` using **Postman → Import → Files**.
2. Set `baseUrl` to the shared API Gateway URL and fill `apiKey` and `accessToken`. Both headers are already configured:

   ```http
   x-api-key: {{apiKey}}
   Authorization: Bearer {{accessToken}}
   ```

3. For direct local testing, keep the default base URL and leave credentials blank. Spring Boot does not authenticate these headers and has no local security flag.
4. Execute requests individually. Full request bodies, saved examples and response checks cover all 10 operations, including the role display-name filter.

The Lambda authorizer validates the access token and route permissions; API Gateway validates the environment API key. No real credentials are included. The security team provides token-acquisition details separately.

For the internal audit demonstration, set `auditBaseUrl`, `auditApiKey` and `auditAccessToken` to the restricted internal gateway and an authorized internal caller’s credentials. The audit route must not be published through the external iPass gateway. These variables configure the Postman client only; they are not Spring settings.

Suggested lifecycle: Get user profile → Create if 404 → Add BKYC role → Filter user profiles → Update profile → Disable → Enable → Remove BKYC role → Terminate → Read internal audit. Creation rejects existing user profiles. Profile updates replace the complete mutable profile. Termination retains audit snapshots. Caller attribution is unavailable without a server-established principal and is then recorded as unattributed.

Gateway 401/403 responses can have gateway-defined bodies and identifiers. The collection does not assume those are Pharos ApiError responses or carry X-Correlation-ID. See the [Confluence handoff](../docs/ipass-handoff/README.md) for connection details and the [six payload examples](../docs/scenarios.md).
