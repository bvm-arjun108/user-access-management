# Pharos UAM

The iPass provisioning API for Pharos. Java 21, Spring Boot 4, Spring Data JPA and PostgreSQL 16. iPass supplies employee details and complete approved roles; Pharos stores and enforces the user profile state. Okta membership remains with iPass.

## Run locally

Prerequisites: **Java 21, Maven and PostgreSQL 16**. Docker is only needed if you use the included local PostgreSQL container.

Local database settings are configured directly in `docker-compose.yml` and `src/main/resources/application.yml`. Matching local values are already provided; no additional configuration file is required.

Start local PostgreSQL if it is not already running:

```bash
docker compose up
```

In another terminal, run the Spring Boot application:

```bash
mvn spring-boot:run
```

Open **http://127.0.0.1:8083/swagger-ui.html**. Docker initializes the schema and tables from `ddl/01_create_schema.sql` when the database volume is first created. For an existing PostgreSQL instance, run that SQL file once, update the datasource settings in `application.yml`, and skip Docker. Existing Docker volumes keep their data; initialization scripts are not rerun on each restart.

Direct local testing requires no gateway credentials. Spring Boot does not authenticate API keys or tokens and has no security-enable flag.

For shared deployments, iPass calls **API Gateway → Lambda authorizer → private EKS service** and sends both `x-api-key: <environment-api-key>` and `Authorization: Bearer <access-token>`. API Gateway validates the API key; Lambda authorizes the token and route. In Swagger **Authorize**, fill both `ApiGatewayKey` and `GatewayAuthorization`; paste the token without Bearer because Swagger adds it. Credentials and token-acquisition details come from the gateway/security team, not application.yml.

### Request logs and tracing

Logs appear in the Spring Boot console and `logs/pharos-uam.log` relative to the application's working directory. Log files rotate at 10 MB, with up to seven days of history and a 100 MB archive cap.

Every request gets a Pharos-generated `X-Correlation-ID`. SLF4J MDC includes that ID, the HTTP method and available server-established caller context. API requests reaching Pharos log start, completion, status and duration. Gateway authentication failures do not reach the application. The same ID is returned in error responses and saved with successful change audits. MDC is cleared/restored after each request so reused threads cannot mix requests.

- **Gateway 401/403:** API Gateway/Lambda rejects missing/invalid credentials or denied access before forwarding. Gateway error bodies and request IDs are gateway-owned; use gateway/Lambda logs.
- **500:** find the response's correlation ID in the log for diagnostic exception types, SQL state and stack frames. Credentials, query strings, request bodies and exception messages containing data are not logged.

Optional initial JSON loading: the [iPass import script](scripts/README.md) prepares the employee/contractor export and creates eligible user profiles through the API with audit. It is dry-run by default; the Spring Boot application does not require Python.

### Run checks

Unit tests use JUnit and Mockito with mocked repositories. They do not start Spring Boot or connect to a database.

```bash
mvn test
```

`mvn verify` also runs formatting and coverage checks.

## APIs

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/v1/userProfile` | Complete user profiles for daily aggregation; optional roleDisplayName filter |
| GET | `/v1/userProfile/{employeeId}` | Existing-account check and full profile |
| GET | `/v1/roles` | Stored full role definitions for aggregation |
| POST | `/v1/userProfile` | Create ENABLED user profile with initial approved roles |
| PUT | `/v1/userProfile/{employeeId}` | Replace complete mutable employee profile |
| POST | `/v1/userProfile/{employeeId}/roles` | Add a JSON array of approved roles |
| DELETE | `/v1/userProfile/{employeeId}/roles` | Remove roles by their entitlement IDs |
| PUT | `/v1/userProfile/{employeeId}/status` | Enable/disable; retain profile and roles |
| DELETE | `/v1/userProfile/{employeeId}` | Final deletion with retained audit; JSON body contains terminatedAt |
| GET | `/v1/audit-events` | Pharos internal audit history only |

The [Confluence handoff](docs/ipass-handoff/README.md) contains the current integration guide, Atlassian storage-format page and portable OpenAPI attachment.

Import the [Postman collection](postman/Pharos-UAM.postman_collection.json) for complete requests and saved response examples. See the [Postman instructions](postman/README.md); no environment file is required.

Swagger contains the full schemas, rules and examples. Its source of truth is [the served OpenAPI JSON](src/main/resources/static/openapi/ipass.json); [YAML](docs/pharos-uam.openapi.yaml) is the equivalent importable contract.

## Behavior

- iPass checks GET user profile first: 404 → create; 200 → the relevant update, role or status operation. Other errors do not mean the user profile is absent. Creation independently rejects every existing user profile and conflicting Okta identity.
- iPass supplies full role definitions. The stable alphanumeric entitlementValue identifies a role; displayName is its readable name. No preloaded catalog is required. `roleName` and application/environment objects are not accepted.
- Create/update require ACTIVE employment and a null terminationDate. VNDLY Contractors require a nonblank supplier. PUT profile requires every mutable field, even nullable ones, and does not accept employeeId, oktaAccountId, roles or userProfileStatus.
- Repeated add/remove/status operations return success without duplicate assignments or resetting assignedAt/statusChangedAt. Repeated creation returns 400. A successful change and its append-only audit record commit together; rejected and unchanged requests do not create change events.
- Disable retains roles. Termination deletes the current employee and assignments. Audit snapshots remain. Rehire uses fresh creation and only newly supplied roles; old access is never restored automatically.
- Original source times remain distinct from iPass snapshot refresh and Pharos processing time. Unknown source times stay null. Pharos normalizes instants to UTC with PostgreSQL microsecond precision.
- `GET /v1/userProfile?roleDisplayName=KYC_ANALYST_QA` filters by exact, case-sensitive role display name. Matching user profiles appear once with all assigned roles; disabled user profiles are included. No matches returns an empty page. Omit the filter to list all user profiles.
- List user profiles/roles use page=0, size=100 (maximum 500), hasNext and a consistent sort order. User profile reads contain current assignments only. Audit is newest-first and can be filtered by employeeId, including deleted user profiles and earlier lifecycles.

## Code and data

- `account`: DTOs, controllers, mapping and transactional application service.
- `audit`: automatic snapshots and the internal read endpoint.
- `persistence`: JPA entities and Spring Data repositories; two database foreign keys.
- `config` / `common`: strict JSON, correlation IDs, caller context and standard application errors. Authentication is owned by AWS.
- [Data model](docs/data-model.md), [ER diagram](docs/pharos-uam.drawio), [schema](ddl/01_create_schema.sql), [six examples](docs/scenarios.md).

## Deployment

For deployment, configure API Gateway to require the environment API key and the Lambda authorizer to validate the access token and route permissions. Restrict EKS ingress to trusted gateway/network paths and publish the audit endpoint only through a separately restricted internal path. This repository does not provision AWS routes, Lambda authorization or EKS ingress policy; those deployment controls must be supplied by your platform setup. Preserve DELETE JSON bodies through the gateway.

Override the local database settings through standard Spring configuration: SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME and SPRING_DATASOURCE_PASSWORD. No gateway keys or access tokens belong in application.yml. Pharos retains request validation, business rules, atomic audit writes and MDC tracing. Without a server-established principal, performedBy is `unattributed`; the application does not infer identity from credentials or arbitrary caller headers. API keys, tokens, payloads and SQL parameter values are not logged.

The included server binds to loopback for local demonstration; sharing it with iPass requires deployment to an agreed reachable environment. Source timestamps do not prevent stale request replay: the connector must serialize employee lifecycle operations and retire retries from an earlier lifecycle before rehire. Audit has no public mutation APIs, and PostgreSQL rejects UPDATE/DELETE on its records; database administrators still control retention, backups and database permissions.
