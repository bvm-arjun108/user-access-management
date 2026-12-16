-- PostgreSQL initialization for the UAM database.
BEGIN;
CREATE SCHEMA IF NOT EXISTS pharos_uam;
CREATE TABLE IF NOT EXISTS pharos_uam.employee (
    employee_id                    TEXT PRIMARY KEY,
    okta_account_id                TEXT NOT NULL,
    account_lifecycle_id           UUID NOT NULL,
    account_status                 TEXT NOT NULL,
    status_changed_at              TIMESTAMPTZ NOT NULL,
    source_system                  TEXT NOT NULL,
    first_name                     TEXT NOT NULL,
    middle_name                    TEXT,
    last_name                      TEXT NOT NULL,
    email                          TEXT,
    employment_status              TEXT NOT NULL,
    hire_date                      DATE NOT NULL,
    termination_date               DATE,
    employee_class                 TEXT NOT NULL,
    supplier                       TEXT,
    company_name                   TEXT NOT NULL,
    country                        TEXT NOT NULL,
    business_unit                  TEXT NOT NULL,
    city                           TEXT NOT NULL,
    employee_updated_at            TIMESTAMPTZ,
    employee_last_synced_at        TIMESTAMPTZ NOT NULL,
    manager_employee_id            TEXT NOT NULL,
    manager_first_name             TEXT NOT NULL,
    manager_middle_name            TEXT,
    manager_last_name              TEXT NOT NULL,
    department                     TEXT,
    job_code                       TEXT,
    job_title                      TEXT,
    job_family_group               TEXT,
    job_family                     TEXT,
    CONSTRAINT uq_employee_okta UNIQUE (okta_account_id),
    CONSTRAINT uq_employee_lifecycle UNIQUE (account_lifecycle_id),
    CONSTRAINT ck_employee_identity CHECK (employee_id ~ '^\S(?:.*\S)?$' AND length(employee_id)<=128 AND okta_account_id ~ '^\S(?:.*\S)?$' AND length(okta_account_id)<=128),
    CONSTRAINT ck_employee_source CHECK (source_system IN ('WORKDAY','VNDLY')),
    CONSTRAINT ck_employee_status CHECK (account_status IN ('ENABLED','DISABLED')),
    CONSTRAINT ck_employee_active CHECK (employment_status='ACTIVE' AND termination_date IS NULL),
    CONSTRAINT ck_contractor_supplier CHECK (source_system<>'VNDLY' OR employee_class<>'Contractor' OR (supplier IS NOT NULL AND btrim(supplier)<>''))
);
CREATE TABLE IF NOT EXISTS pharos_uam.ipass_role (
    entitlement_value              TEXT PRIMARY KEY,
    entitlement_type               TEXT NOT NULL,
    display_name                   TEXT NOT NULL,
    role_description               TEXT NOT NULL,
    is_pharos_group                BOOLEAN NOT NULL,
    is_available_for_request       BOOLEAN NOT NULL,
    is_privileged                  BOOLEAN NOT NULL,
    env                            TEXT,
    CONSTRAINT ck_role_identity CHECK (entitlement_value ~ '^[A-Za-z0-9]+$' AND length(entitlement_value)<=128),
    CONSTRAINT ck_pharos_role CHECK (is_pharos_group)
);
CREATE TABLE IF NOT EXISTS pharos_uam.employee_role_assignment (
    employee_id TEXT NOT NULL,
    entitlement_value TEXT NOT NULL,
    assigned_at TIMESTAMPTZ,
    PRIMARY KEY (employee_id,entitlement_value),
    CONSTRAINT fk_assignment_employee FOREIGN KEY (employee_id) REFERENCES pharos_uam.employee(employee_id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignment_role FOREIGN KEY (entitlement_value) REFERENCES pharos_uam.ipass_role(entitlement_value) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS ix_assignment_role ON pharos_uam.employee_role_assignment(entitlement_value);
CREATE TABLE IF NOT EXISTS pharos_uam.audit_event (
    event_id                       UUID PRIMARY KEY,
    account_lifecycle_id           UUID NOT NULL,
    employee_id                    TEXT NOT NULL,
    action                         TEXT NOT NULL,
    effective_at                   TIMESTAMPTZ,
    processed_at                   TIMESTAMPTZ NOT NULL,
    performed_by                   TEXT NOT NULL,
    correlation_id                 UUID NOT NULL,
    before_snapshot                JSONB,
    after_snapshot                 JSONB,
    CONSTRAINT ck_audit_action CHECK (action IN ('ACCOUNT_CREATED','PROFILE_UPDATED','ROLE_ADDED','ROLE_UPDATED','ROLE_REMOVED','ACCOUNT_DISABLED','ACCOUNT_ENABLED','ACCOUNT_TERMINATED')),
    CONSTRAINT ck_audit_snapshots CHECK (
       (action='ACCOUNT_CREATED' AND before_snapshot IS NULL AND after_snapshot IS NOT NULL)
       OR (action='ACCOUNT_TERMINATED' AND before_snapshot IS NOT NULL AND after_snapshot IS NULL)
       OR (action NOT IN ('ACCOUNT_CREATED','ACCOUNT_TERMINATED') AND before_snapshot IS NOT NULL AND after_snapshot IS NOT NULL)
    ),
    CONSTRAINT ck_audit_before_object CHECK (before_snapshot IS NULL OR jsonb_typeof(before_snapshot)='object'),
    CONSTRAINT ck_audit_after_object CHECK (after_snapshot IS NULL OR jsonb_typeof(after_snapshot)='object')
);
CREATE INDEX IF NOT EXISTS ix_audit_employee_time ON pharos_uam.audit_event(employee_id,processed_at DESC,event_id DESC);
CREATE INDEX IF NOT EXISTS ix_audit_time ON pharos_uam.audit_event(processed_at DESC,event_id DESC);
CREATE INDEX IF NOT EXISTS ix_audit_lifecycle ON pharos_uam.audit_event(account_lifecycle_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_audit_termination ON pharos_uam.audit_event(account_lifecycle_id) WHERE action='ACCOUNT_TERMINATED';

CREATE OR REPLACE FUNCTION pharos_uam.reject_audit_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Audit records are append-only';
END;
$$;
DROP TRIGGER IF EXISTS audit_append_only ON pharos_uam.audit_event;
CREATE TRIGGER audit_append_only BEFORE UPDATE OR DELETE ON pharos_uam.audit_event FOR EACH ROW EXECUTE FUNCTION pharos_uam.reject_audit_mutation();
COMMIT;
