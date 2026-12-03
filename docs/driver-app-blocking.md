# DriverApp blocking status

Open `/driver-app-blocking` from the Maintenance menu. Access requires the
`DRIVER_APP_BLOCKING_MANAGE` permission, registered by the existing permission
initializer on startup. Assign it through the existing user permissions screen.

Each truck has one record: date, truck, initial reason, `DriverAppStatus`
(`BLOCKED` or `OPENED`), creation time, and last-update time. Truck selection uses
paginated Select2 autocomplete. **New record** loads the entry form remotely into
a modal on the list. Saving uses AJAX, displays validation errors in the modal,
and refreshes the list on success. Creation always starts `BLOCKED` and adds the
first history event. Use **Change Status** to change an existing record.
Every change requires a reason and stores the previous status, new status, reason,
authenticated username, and timestamp (Asia/Phnom_Penh). Original reasons and
history remain intact. Stale modal submissions are rejected; reload before retrying.

The configured Hibernate schema update creates the tables on application startup.
For deployments with schema updates disabled, apply
`database/migrations/20261118_driver_app_blocking.sql` followed by
`database/migrations/20261202_driver_app_block_source.sql`. For an existing
blocking table, apply only the outstanding migration.
This module records the status; no external DriverApp integration or access
restriction protocol is configured by this change.

**Edit** opens a remote modal to correct the date and reason while keeping the truck
and status history intact. **Delete** asks for confirmation and removes the record
and its entire history in one transaction; the truck itself remains.
