# iPass handoff

Use [Swagger](http://127.0.0.1:8082/swagger-ui.html) for the local demonstration, or import [the OpenAPI YAML](../pharos-uam.openapi.yaml). The agreed reachable environment URL must replace localhost when deployed for the iPass team. See the [project README](../../README.md) for setup and authentication.

The nine provisioning/aggregation operations are for iPass. GET /api/v1/audit-events is **Pharos internal only** and is present to demonstrate retained evidence. It uses separate internal authorization. Entitlement onboarding metadata and iPass approval evidence remain managed in iPass.

For Confluence Cloud, attach the YAML to your approved OpenAPI viewer app/macro. The repository does not assume a marketplace app is installed, publish a Confluence page, or embed an iframe pointing at a developer's localhost.
