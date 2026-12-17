# UAM data model

![Physical model](pharos-uam-erd.svg)

| Table | Key | Stores |
| --- | --- | --- |
| employee | employee_id | Current complete employee profile, unique Okta identity, account status and internal lifecycle ID |
| ipass_role | entitlement_value | Complete shared role definition received from iPass; nullable database-only env |
| employee_role_assignment | employee_id + entitlement_value | Current assignments and the source assigned_at, when known |
| audit_event | event_id | Append-only changes, lifecycle identity, source/processing timestamps, caller, correlation ID and historical snapshots |

One employee has zero or many assignments. One role has zero or many assignments. Each assignment belongs to exactly one employee and one role. Both FKs use ON DELETE RESTRICT; the termination transaction explicitly removes assignments before deleting the employee. A role definition remains available for other users and aggregation.

Audit has **no FK to employee, assignment or role**. Its JSONB before/after values are historical snapshots, not live catalog joins. Deleting an employee therefore preserves all history. Rehire keeps the source employeeId but generates a new account_lifecycle_id. Account creation has before=null; termination has after=null. Records cannot be edited or deleted through the application, and an append-only database trigger rejects row UPDATE/DELETE.

Employee account_status is ENABLED or DISABLED. Current employment_status is ACTIVE; final termination removes the current row. status_changed_at is the last actual Pharos status change. Source employee_updated_at, employee_last_synced_at and assignment assigned_at have distinct meanings. Audit effective_at holds the original supplied change time, and processed_at holds Pharos commit-time evidence. Unknown source times remain null.

Manager and jobDetails are flattened source fields in employee. Manager identity is not a foreign key: a manager need not have a Pharos account. No separate Okta account, role owner or assignment-history table is needed. Audit supplies history. Only ipass_role has env because the single employee identity may span roles; the API does not populate or infer it.

The editable [draw.io diagram](pharos-uam.drawio) shows every physical field, nullability, keys and FK endpoints. [SQL initialization file](../ddl/01_create_schema.sql) is the schema source of truth. `scripts/build-erd.py` regenerates the diagram directly from it.

Gateway authentication does not change the table model. Audit caller context comes only from a server-established principal when available; otherwise `performed_by` is `unattributed`. API keys/access tokens are not stored in these tables or used by Spring to infer identity.
