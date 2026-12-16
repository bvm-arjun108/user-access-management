# Database schema

`01_create_schema.sql` creates the `pharos_uam` schema, four tables, constraints, indexes and audit trigger. Docker mounts it under `/docker-entrypoint-initdb.d/` and PostgreSQL runs it when a new data volume is initialized.

```bash
docker compose up
```

An existing Docker data volume is kept; initialization files are not rerun on restart. For an existing PostgreSQL database, apply this SQL file once. The script is rerunnable for the current table structure; future column changes require explicit SQL. Spring Data JPA uses Hibernate `ddl-auto=validate` and does not create or alter tables.

There is one UAM database and one PostgreSQL container. Tests use mocked data and do not require PostgreSQL. `ipass_role.env` is nullable and database-only. Current assignments have two explicit foreign keys. Audit snapshots have no foreign keys to current data, so termination cannot erase history.
