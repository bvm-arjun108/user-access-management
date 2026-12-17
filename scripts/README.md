# Import the iPass JSON export

`import_ipass_data.py` populates the UAM tables through the existing Spring Boot API, so validation, assignments and audit are written together. Python 3.9+ standard library only; no database driver or additional packages are needed. Start the UAM application first when applying an import.

Replace `DEFAULT_INPUT` near the top of the script, or pass the JSON path:

```bash
python3 scripts/import_ipass_data.py "/PATH/TO/PharosIpassData.json"
```

This is an **offline dry run**. It reads the `PharosEmployees` and `PharosContractors` arrays, groups rows by employee ID, deduplicates roles by entitlementValue and writes `<input-stem>.import-report.json`. The report lists missing/conflicting data and eligible account/role counts; it does not dump employee profiles or credentials.

The screenshots do not contain all currently mandatory data. Copy `ipass-import-enrichment.example.json` to `ipass-import-enrichment.local.json` and replace its fictional IDs/values with real source metadata:

- `sourceSystems`: explicitly map the two export sections to WORKDAY/VNDLY. Application=Okta is not the HR source.
- `employeeLastSyncedAt`: actual iPass snapshot refresh time, not this script’s import time. Alternatively pass `--synced-at` with the original refresh timestamp. Unknown employeeUpdatedAt and assignedAt stay null.
- `employees`: missing profile values keyed by Owner ID. Contractors currently require companyName, country, businessUnit and city; VNDLY Contractors also require supplier.
- `managers`: structured first/middle/last names keyed by Manager ID. The script does not guess name parts from Manager Name.
- `roles`: missing roleDescription/catalog metadata keyed by entitlementValue. Display name is not substituted for the description.

Home_Email__c is not automatically used as work email. An explicit `employees` email value can be supplied after agreeing the intended email mapping. Contractor Start Date maps to hireDate; Planned End Date is not terminationDate. Job details use DEPARTMENT, JOBCODE, JOBTITLE and the two job-family columns.

Review the report, correct missing values, then apply:

```bash
python3 scripts/import_ipass_data.py "/PATH/TO/PharosIpassData.json" \
  --enrichment scripts/ipass-import-enrichment.local.json \
  --base-url http://127.0.0.1:8083 \
  --apply
```

Each eligible employee is created with the full initial role array in one API transaction. Existing matching accounts are skipped: profiles, roles and status are not overwritten. Terminated/inactive users and non-Pharos role rows are skipped; this bootstrap script does not issue termination, deletion or enable operations. Shared role definitions may be created/refreshed by the Create API. The full file is not one database transaction; inspect the report for any rejected or failed accounts. An invalid role row prevents importing that employee with an incomplete role list.

Use a single target-environment export. Multiple Okta account IDs for one employee, a reused Okta account across employees, conflicting profile values or conflicting shared role definitions are rejected. Environment is never inferred from display names.

For a shared HTTPS gateway, set `PHAROS_API_KEY` and `PHAROS_ACCESS_TOKEN` in your shell and pass that gateway’s base URL. The token value should exclude the Bearer prefix; the script adds it. Both headers are sent only as client credentials, never stored in Spring configuration. Credentials are not printed and HTTP redirects are not followed. No credentials are required for direct local testing.

The script returns 0 when preparation/application has no rejections or failures, 1 when the report contains rejected/failed entries, and 2 for input/configuration errors. Retry by rerunning after reviewing the report; existing accounts are retained. Gateway 401/403 stops further attempts. The raw JSON has not been imported by creating this script.

Mocked Python checks (no database/server):

```bash
python3 -m unittest discover -s scripts/tests -v
```

Other utilities: `excel_to_json.py` converts spreadsheets; `build-erd.py` regenerates the editable ER diagram. Neither is required to run Spring Boot.
