# Pharos User Access Management

Java 21 · Spring Boot · Maven · PostgreSQL · Spring Data JPA

## Run

```bash
docker compose up -d
mvn spring-boot:run
```

PostgreSQL runs all `ddl/*.sql` files in filename order when creating the database. There is one create script for the four tables. No upgrade scripts, migration tools, authentication, or special Spring profile are required.

After editing the schema, recreate the development database:

```bash
docker compose down -v
docker compose up -d
```

This removes the local database data and rebuilds the schema. A normal restart keeps existing data and does not rerun initialization scripts.

| Setting | Default |
| --- | --- |
| Database | uam |
| Username | uam |
| Password | uamLocal |
| PostgreSQL port | 5440 |
| API port | 8082 |

- Swagger: http://localhost:8082/swagger-ui.html
- Health: http://localhost:8082/actuator/health
- Postman requests: `postman/`
- Startup DDL: `ddl/01_create_schema.sql`
- Data model guide: [docs/data-model.md](docs/data-model.md)
- ER diagram: [PNG](docs/pharos-uam-erd.png) · [draw.io](docs/pharos-uam.drawio)
- Internal scenarios: [docs/scenarios.md](docs/scenarios.md)

The API and database bind to localhost. Compose uses `${VARIABLE:-default}`; Spring configuration uses `${VARIABLE:default}`. Environment variable overrides are listed in `.env.example`. The JVM does not automatically load `.env`; export the same variables when overriding defaults.

## API

| Method | Endpoint | Purpose |
| --- | --- | --- |
| POST | /api/v1/ipass/events | Provision, update, or terminate an employee |
| GET | /api/v1/employees/{employeeId} | Profile and current assignments |
| GET | /api/v1/ipass/events/{eventId} | Event processing result |

New event: new UUID. Retry: identical UUID and payload. Send complete approved `iPassRoles` for the supplied `oktaAccountId`. Omitted roles are removed for that employee; [] removes all current assignments for that employee. Missing/null role lists are rejected. Active profiles require employeeClass, oktaAccountId, manager details and jobDetails. Termination requires employee identity and TERMINATED status, closes that employee’s current assignments, and takes effect in Pharos when the notification is processed. Product permits delivery within 15 days.

Employee/assignment changes and successful event status commit together. Failures roll back and are recorded separately. Duplicate successful events make no changes. A terminated employee requires an approved USER_PROVISIONED event to restore access.

No eventVersion is used. iPass must preserve employee event order, including retries. Employee and role identifiers must be stable across source systems. No environment request field is supplied. The current API does not derive environment.

Granular permission editing and external session revocation are separate integrations.

## Tests

```bash
mvn test
```

For HTTP/PostgreSQL integration tests, start the separate disposable test database:

```bash
docker compose --profile test up -d --wait postgres-test
mvn verify
```

The test database runs the same startup DDL automatically when initialized. Tests truncate only the dedicated database whose name ends in `_test`. They never run DDL against the main database. TEST_DB_URL, TEST_DB_USER and TEST_DB_PASSWORD override test connections. The test database uses temporary storage.

## Data model

Four tables: employee, ipass_role, employee_role_assignment and ipass_event. employee.okta_account_id is unique and nullable; active profiles require it. An established employee/account link cannot be reassigned through ingestion. Entitlements are uniquely identified by entitlementValue. Use iPassRoles for the complete current role list and entitlementValue for each source role.

isAvailableForRequest and isPrivileged are stored role metadata and never activate permissions. isPrivileged is placed at role level under the agreed sample; confirm its source meaning before production integration. Existing entitlement names require review before renaming; displayName, description, flags can update normally.

Employee class is preserved as source text. Human employee/contractor ingestion still requires a Workday/VNDLY identity and profile. Robot/service-account lifecycle is not implemented by inventing employment data.

Database setup contains no triggers or stored functions. Optional query indexes are deferred until needed. Only key/uniqueness indexes are retained; updated_at is maintained only by JPA entity lifecycle callbacks when employee or role data changes. Unchanged snapshots do not advance it.

The application OpenAPI source is `src/main/resources/static/openapi/ipass.json`, served at `/openapi/ipass.json`. The Confluence attachment in `docs/ipass-handoff/` contains only the POST contract and a documentation-only server.

Assignment `first_observed_at` and `removal_observed_at` record when Pharos observed membership changes during successful processing. They are not source grant/revocation dates. Incoming roles may include assignedAt when iPass knows the original grant date; omission/null preserves an existing source date, and a supplied correction updates it. Pharos does not infer this date. Incoming roles do not contain assignmentStatus. Internal reads derive assignmentStatus and expose assignmentEventId/removalEventId; event lookup includes the stored original payload for audit.

Every HTTP response includes a Pharos-generated UUID in `X-Correlation-ID`. The same value appears in request logs and error bodies. Each retry gets a new correlation ID; keep the original eventId for duplicate protection. No correlation request header is required.

Internal role and assignment primary keys are UUIDs generated by JPA; the DDL retains gen_random_uuid() defaults for direct SQL inserts. employeeId is the employee primary key; oktaAccountId is a unique employee attribute. iPass continues to supply oktaAccountId and entitlementValue as source strings.

GET /api/v1/employees/{employeeId} returns current assignments. Add ?includeHistory=true to include removed assignments. The default is false.

Source export “Owner” identifies the employee holding the account; role-owner data is not supplied. Manager is {employeeId, firstName, middleName, lastName}; middleName may be null; employee email may be null or omitted. No home-email fallback is applied.

Each employee has one unique Okta account ID stored in employee. Each snapshot contains that employee's complete role list. Environment is not part of payload identity or role-name validation. Role env is a nullable database field reserved for future use.

## iPass integration handoff

[Concise API handoff page](docs/ipass-handoff/README.md) · [Confluence publishing instructions](docs/ipass-handoff/PUBLISHING.md)

Current profile fields use `companyName`, `businessUnit`, `city` and `employeeClass`. The `manager` object has employeeId, firstName, middleName and lastName; middleName may be null. `jobDetails` has department, jobCode, jobTitle, jobFamilyGroup and jobFamily; each value may be null. Contractor supplier is optional `user.supplier`.

Role environment: ipass_role.env is a nullable database field reserved for future environment information. The current API neither accepts nor derives env; it stays null unless populated separately. It does not default to PROD or participate in identity.

Persistence uses four JPA entities and Spring Data repositories. Hibernate validates the DDL-managed schema (`ddl-auto: validate`); it does not create or change tables. Open Session in View is disabled. Associations are lazy; assignment reads fetch role details together. Native PostgreSQL queries are limited to concurrency locks and duplicate-safe event receipt/payload comparison.
