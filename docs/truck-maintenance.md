# Truck Maintenance Status

Open `/truck-maintenance`. Administrators can create, edit, delete, import, close, and reopen records. Assign **Truck Maintenance Status** (`TRUCK_MAINTENANCE_ACCESS`) to let a user browse records. Assign **Truck Maintenance - Open Status** (`TRUCK_MAINTENANCE_CHANGE_STATUS`) independently to let a user open Closed records on `/truck-maintenance/open-requests`. Opening requires a reason and selected date. Users cannot edit data, import, delete, close, or reopen an already Opened record. Status transitions lock the record to prevent simultaneous openings.

## Excel import

Download the template from `/truck-maintenance/template` (admin only). It uses **Truck ID** in column 3 in place of the standalone License Plate field and includes a **Trucks** sheet listing existing truck IDs and plates. It retains the remaining original columns and adds column 13, **Maintenance Type**, with an Excel dropdown: `GREASING` or `ENGINE OIL CHANGE`. Both types are persisted as the `TruckMaintenanceType` enum, independently of the Closed/Opened workflow status. Type is required in the new template. Original 12-column greasing reports remain compatible: each plate resolves to an existing `Truck` and the type defaults to Greasing. Unknown plates or IDs reject the whole import; imports do not create trucks. The first worksheet is read. The Khmer department column is preserved. Numeric Excel dates and common English text dates are accepted. Decimal KM values are supported. The imported Next Range is preserved, including values that differ from last-change KM plus interval; KM Balance is calculated as Next Range minus Current KM. Manual records calculate Next Range when it is blank.

Imports create Closed records only when every data row is valid. A duplicate in the workbook or database rejects the entire file. Files are limited to 10 MB and 10,000 rows. Blank rows are skipped. Invalid rows cancel the entire import and show the failing row number. The upload does not import status, reason, or user identity.

## Telegram

In `/telegram-settings`, create or edit a bot and select **Truck Maintenance Status — auto reply when opened**, enter its chat ID, verify/test the bot, and activate it. One bot can be active for each notification type. Existing settings default to General and existing notifications continue to use General bots.

After an opening transaction commits, the module sends the vehicle, reason, selected date, and authenticated username to the active Truck Maintenance bot. The first opening creates a message; later openings after an administrator closes the record reply to that record's previous message when the bot setting and chat match. A missing original message falls back to a new message. Telegram failure is logged and does not roll back the saved status. Delivery is best effort and has no automatic retry queue.

## Database deployment

Apply `database/migrations/20261007_truck_maintenance.sql`, then `database/migrations/20261007_truck_maintenance_type.sql`, once to an existing MySQL/MariaDB database before deployment. The permission initializer registers `TRUCK_MAINTENANCE_ACCESS` at startup; administrators then assign it to users.

If an earlier build stored `FATS_CHANGE` in Telegram settings, the persistence converter reads it as `TRUCK_MAINTENANCE`. Apply `database/migrations/20261007_telegram_maintenance_type_compatibility.sql` to normalize existing values and ensure the column accepts the renamed type. Do not rerun the initial table-creation migration on an installation that already has those tables.

Authorized viewers can download records from `/truck-maintenance/export`. Exports include the maintenance type and workflow status with opening details. Reimporting exports is rejected if their records already exist; valid new records start Closed and do not restore workflow status. On installations with an existing maintenance table, apply only the new type migration to add `maintenance_type`; it defaults existing report records to `GREASING`.

## Truck relationship

Maintenance records store a required `truck_id` relationship to `Truck.java`; no separate license plate is stored. The manual form selects an existing truck, and display/search/Telegram use its current plate. Apply `database/migrations/20261007_truck_maintenance_truck_relation.sql` before deploying this change. It matches legacy records by plate, rejects unmatched or ambiguous matches, adds a restrictive foreign key, and drops the old plate column only after all records are linked. If it stops, resolve the missing `truck_id` values and rerun it. Existing trucks referenced by maintenance cannot be deleted.

## Departments and truck models

The maintenance form offers `រថយន្តផ្នែកការរ៉ាស់ព្រៃស` and `រថយន្តផ្នែកការរ៉ាស់បាគូ` in its department selector. Previously imported department values remain visible on edit. Maintenance Model and Year remain optional report fields.

Truck catalog records at `/admin/trucks` now have an optional `TruckModel` relationship and optional year. The list shows both. The truck form uses Select2 for model selection, allows clearing the selection, and has an Add model dialog that saves a new entry without losing the truck form. Manage names at `/admin/truck-models` (admins only). Initial model entries follow the supplied report: MISUBISHI FUSO, HYUNDAI, HINO, HINO-PROFIA.

Apply `database/migrations/20261007_truck_models_and_year.sql` once before deploying these fields. It creates the model catalog and adds nullable model/year columns to `trucks` and its Envers audit table. Existing trucks keep blank optional metadata until an admin selects values.

## Duplicate records

Duplicate identity uses request date, linked Truck ID (resolving a legacy License Plate), department, maintenance interval KM, current KM, last maintenance date, last maintenance KM, next range, and maintenance type. Balance is computed from next range minus current KM. Model, year, workflow status, and opening details are excluded. Blank/null departments match; leading/trailing spaces are ignored. KM values match at the database precision of three decimal places.

Imports reject the entire workbook when any data row duplicates another row or an existing database record. No rows are skipped or partially imported. The error reports the failing Excel row, and file duplicates identify the first matching row. An all-duplicate file is rejected. Manual creation or edits matching another record are rejected; editing the same record is allowed. The database unique key prevents concurrent duplicate inserts. A concurrent collision cancels the import and asks the admin to retry.

Apply `database/migrations/20261007_truck_maintenance_duplicates.sql` with application writes stopped before deploying this change. It backfills duplicate keys, archives extra rows to `truck_maintenance_duplicate_archive`, and removes them from the active table. The survivor is an Opened record if present, preferring its latest opened date, then lowest ID; otherwise it keeps the lowest ID. Archived rows retain their original IDs, model/year, status, reasons, dates, and Telegram references. The migration requires MySQL 8+ or MariaDB with window-function support. This script has not been run against the live database.

## Responsive records view

Desktop widths of 1024px and above use a horizontally scrollable table with sticky column headings, truck names, and right-side colored actions with a 5px backdrop blur. Model and Year have separate columns. Smaller screens use maintenance cards with service-range highlights, two-column details, and touch-sized actions. Both views share permission-controlled opening, editing, closing and deletion forms.

## User opening page and permission

`/truck-maintenance` is the records page. View-only users cannot submit status changes. `/truck-maintenance/change-status` lists Closed records with the reason/date opening form, retaining desktop tables and mobile cards. The opening page, remote status form, and status submission endpoints require `TRUCK_MAINTENANCE_CHANGE_STATUS` or ADMIN. That permission independently grants the opening workflow; `TRUCK_MAINTENANCE_ACCESS` separately grants the general records page and export. Users can only transition Closed to Opened and cannot roll back; administrators retain full status access.

The new permission is registered automatically at startup. Existing users are not granted it automatically: assign it in user permissions to allow opening. This permission does not grant creation, editing, import, deletion or administrative closing. No database schema migration is required for the new permission.

## AJAX status modal

Click **Open Request to Change Status** to load `/truck-maintenance/{id}/status-modal` into the status dialog. The form submits to `/truck-maintenance/{id}/status/ajax` with CSRF protection. The action button is labeled Change Status. A loading spinner and disabled buttons prevent duplicate submission, errors remain in the dialog, and a successful change refreshes the records through AJAX without a full navigation. Users only get Opened as a target; admins can also close records. A stale/already-opened user request returns a conflict instead of reopening it.

User 38 was reviewed on the live edit form and had only the status-change permission selected. The former requirement for both permissions was removed from the opening workflow, sidebar link, and landing-page routing. Profile permissions were not changed. Sign out/in if a permission was added after the user's current session started.

## AJAX filtering, selection and paging

Both pages initially render the filters and a loading placeholder. Records are fetched exclusively from `/truck-maintenance/ajax`. Filters include plate/department search, status, maintenance type, department, model and request-date range. The opening workflow always forces Closed status on the server. Page sizes are 25, 50, 100, 200 or All. Numbered paging includes a five-page window, first/last pages, gaps and Prev/Next. Infinite scrolling appends pages in the desktop scroll container or as the mobile cards reach the viewport. A failed request pauses automatic loading until a manual retry. All loads use placeholders/spinners and stale requests are cancelled.

Checkboxes select unique record IDs across page navigation and appended pages; changing filters clears selection. Export selected sends those IDs to `/truck-maintenance/export/selected`. Status-only users can export only Closed records, even if they forge the opening-page flag. Missing or stale selections reject the entire export. Administrators can delete selected records through `/truck-maintenance/delete-selected`; all selected records must exist before any deletion occurs. Other roles cannot delete. Individual Delete uses the same AJAX endpoint. Imports on the list use `/truck-maintenance/import/ajax` and retain the strict all-or-nothing checks. Status changes refresh the AJAX records component without navigating or rebuilding the filters.

No database schema migration is required for these list controls. Existing maintenance duplicate and relationship migrations remain prerequisites for the module.

Maintenance dates use Flatpickr with ISO `YYYY-MM-DD` values, including AJAX-loaded status forms. Filters start collapsed. The table has synchronized select-all checkboxes in its toolbar and before the Truck header. Desktop actions have a reserved column width so Change Status, Edit and Delete remain fully visible while pinned to the right. Mobile cards use a two-row, two-column summary of maintenance type, department, KM balance and request date.

Extra mobile record details start collapsed and toggle through delegated jQuery slideDown/slideUp animations using More details/Less details controls. The mobile header uses shorter copy and reduced spacing; zero selected counts and redundant scroll instructions are hidden to keep the page concise.

The shared AJAX records fragment includes separate `truck-maintenance/desktop-view.html` and `truck-maintenance/mobile-component.html` components, following the small-truck user-record template structure. Both maintenance routes use these components. Desktop tables have full header and cell borders; responsive switching and AJAX append selectors remain intact.

## Opened records and change details

`/truck-maintenance/open-requests` now lists only Opened records. Its separate sidebar menu and permission, `TRUCK_MAINTENANCE_OPENED_ACCESS`, allow users to review opening dates, reasons and changed-at timestamps through the list and read-only AJAX Details modal. This permission does not allow changing status. The existing `TRUCK_MAINTENANCE_CHANGE_STATUS` permission opens the Closed workflow at `/truck-maintenance/change-status`. Admin status modals also show the recorded details. AJAX filtering and selected exports enforce these status scopes on the server.

Apply `database/migrations/20261008_truck_maintenance_changed_at.sql` before deployment. Status transitions record the actual timestamp in Asia/Phnom_Penh; historical timestamps remain null and display “Not recorded.” Exports include Changed At. Restart to register the new permission, then assign it through user permissions and sign in again.

## Admin and user routes

`/truck-maintenance` and its sidebar menu are admin-only, with all administrative actions. Users with `TRUCK_MAINTENANCE_CHANGE_STATUS` use `/truck-maintenance/change-status`, which forces Closed records and opens status changes through AJAX. Users with `TRUCK_MAINTENANCE_OPENED_ACCESS` use `/truck-maintenance/open-requests`, which forces Opened records and exposes read-only opening details. Each permission has its own user menu and does not grant the admin page. Main-page AJAX and exports also require ADMIN; user AJAX and selected exports enforce their route permissions and status scopes. The old `TRUCK_MAINTENANCE_ACCESS` permission no longer grants the admin route.

All three pages retain the clean header and default infinite scrolling without a checkbox or label. Users cannot roll back status, edit, delete, or import. Admins retain full access.

## Opening user relationship

Opening records store `opened_by_id` as a relationship to `users`, resolved from the authenticated username at submission. Details and exports show the user's full name. Apply `20261008_truck_maintenance_opened_by_user.sql` with writes stopped before deploying: it archives legacy usernames, backfills matching user IDs, adds the foreign key, and removes the old username column. Unmatched users remain null and display “Not recorded”; their original usernames remain in the archive. This migration has not been applied to the live database.

User-page filters omit Model and fixed Status labels. The admin status modal shows all maintenance fields and recorded opening date, reason, user, and changed-at timestamp.

User desktop lists and mobile cards show only Truck, Maintenance type, Department, KM balance and Request date, plus their permitted action. Opened history stays in the View Changed modal. Admin lists retain full maintenance information. KM display values and Excel number formats use two decimal places; stored precision remains unchanged.

Truck Maintenance records now include immutable `createdBy` (User relationship) and `createdAt`. Manual creation and authenticated imports record the creator and Asia/Phnom_Penh timestamp. Edits preserve both fields. Admin modals show these audit details. Apply `20261008_truck_maintenance_created_audit.sql` before deployment; historical values remain null. This migration has not been run on the live database.

## Maintenance history and current records

`TruckMaintenanceHistory` stores id, a Truck Maintenance relationship, a Truck relationship, maintenance type, and active. Each maintenance entry creates exactly one linked history row. Active means current; a truck can have one active Greasing history and one active Engine Oil Change history. Manual creation and imports reject any further active entry for the same truck/type, even when its date or KM values differ. Importing multiple entries for the same truck/type rejects the entire file before saving.

Opening a record makes its history inactive, freeing its current slot. Admin closing reactivates it only if that truck/type has no other current entry. Edits preserve the existing history ID and active state, updating its truck/type relations; moving an active entry checks the destination slot. Deleting a maintenance entry removes its linked history through the same transaction. Truck locks serialize concurrent operations; the generated active truck key and unique index provide database enforcement.

Apply `20261008_truck_maintenance_history.sql` with writes stopped before deployment. It creates the table and backfills all existing maintenance entries. The latest Closed request for each truck/type (request date, then ID) becomes active; earlier Closed entries and all Opened entries remain historical/inactive. No existing maintenance entries are removed. Requires MySQL 8+ or MariaDB with window functions. This migration has not been run on the live database.

## Re-entering data after opening

The active-history rule always enforces one current entry per truck/type. With exact duplicate checking disabled in Settings, an inactive/Opened historical entry does not block a new entry with identical request date and KM values. Each cycle retains a distinct maintenance ID and history. One active entry per truck/type remains enforced, and duplicate rows or repeated truck/type pairs within a file still reject the whole import. Apply `20261008_truck_maintenance_historical_duplicates.sql` to remove the old unique index on `duplicate_key`; it handles both migration-named and Hibernate-generated indexes. This migration preserves all records and has not been run on the live database.

## Company user-record maintenance checks and garage notification

`/settings` includes **Allow Truck Maintenance Status**, off by default. When enabled, both `/company-trucks/user-record` and `/company-small-trucks/user-record` show localized maintenance status on desktop and mobile. Both maintenance types are checked. Any current/active Closed history blocks entry controls; inactive legacy Closed history does not block a truck. Big-truck invoice verification and its dependent action content are hidden, and both truck modules hide deduction controls. A truck without current Closed maintenance follows the existing invoice/fuel/shift rules normally. Turning the setting off restores the original controls.

Fuel deduction endpoints and both invoice verification operations recheck maintenance on the server under a truck lock, preventing stale-page/direct-request bypasses.

A blocked truck shows **Notify garage arrival** with a bell icon. The CSRF-protected POST `/truck-maintenance/garage-arrival/{truckId}` permits company truck operators (`COMPANY_TRUCK_VIEW`) and ADMIN/MANAGER. The server rechecks the setting and Closed maintenance, builds `This Truck is on [type] maintenance, arrived at Garage [yyyy-MM-dd hh:mm AM/PM]` plus the license plate, and sends it to active `TRUCK_MAINTENANCE` Telegram destinations. The timestamp uses Asia/Phnom_Penh. Both Closed types are included if present. Notification does not change maintenance status; normal operation resumes after there are no current Closed types and the page is refreshed. Missing Telegram configuration, failed sends and partial delivery are reported.

Apply `20261008_truck_maintenance_operation_setting.sql` before deployment, restart, then enable the setting in `/settings` as needed. This migration has not been applied to the live database. All notification tests use a mocked Telegram client; no Telegram messages were sent during verification.

## Persisted garage arrival and compact maintenance panels

Both company user-record layouts show the truck maintenance status badge on the right of the panel header. Trucks without maintenance history have no panel or “No Closed maintenance” label.

Successful garage arrival notification stores `garage_arrived_at` on each pending current Closed history. The panel displays `arrived at Garage yyyy-MM-dd hh:mm AM/PM` using Cambodia time and changes its button to a disabled **Notified** state. Refreshing retains that state. The notification service locks maintenance records and then histories, rechecks status and persisted arrival, and returns the saved arrival for repeat requests without sending again. A new maintenance history/cycle can be notified independently. Fully failed sends remain retryable; any acknowledged delivery, including partial delivery across destinations, consumes the notification to avoid resending to successful destinations. The timestamp remains in history when maintenance opens.

Apply `20261008_truck_maintenance_garage_arrival.sql` before deployment; historical arrivals remain unknown/null. The migration has not been applied to the live database.

The fats/oil visibility toggle now writes existing settings through a targeted database update, including editor and update time, so settings preloaded as Hibernate read-only still persist changes. The visibility memory cache was removed. The Truck Maintenance Status toggle uses the same explicit update approach.

## Arrival timestamp on company records

`CompanyTruck` and `CompanySmallTruck` now each store `garageArrivedAt` in their own `garage_arrived_at` column. The company user-record panel reads the timestamp and Notified button state from the displayed company row. A notification for one company row does not stamp other rows sharing its Truck. Both entities' Envers audit tables include the new field.

The endpoints are now POST `/company-trucks/user-record/{id}/garage-arrival` and `/company-small-trucks/user-record/{id}/garage-arrival`, where id is the company record ID. The server resolves its Truck, locks maintenance records before the company row, validates the current relationship and Pending state, and saves the returned arrival on that company record in the same transaction. Repeated requests for that row return its saved arrival. Maintenance history retains its internal notification deduplication so an already-notified maintenance cycle is not sent to Telegram again.

Apply `20261008_company_truck_garage_arrival.sql` before deployment. It adds fields to both operational tables and their audit tables. Previous maintenance-history arrivals are retained; they are not automatically copied to company rows because no reliable company-record relationship was recorded. The migration has not been applied to the live database.

Settings now use one POST `/settings` form and one localized Save Settings button for all four toggles. Existing section endpoints remain compatible. All setting writes use explicit updates when the row already exists, and success requires exactly one updated row. Cabinet setup and fuel shift have the same read-only-safe persistence as maintenance visibility and status. Verified the live save with existing values and refreshed Navicat values; no toggle preferences were changed during verification.

The admin maintenance page now has an Import button beside New record. It remotely loads GET `/truck-maintenance/import-modal` into an accessible dialog. Choose or drop one .xlsx/.xls file; the modal checks the server-aligned 5 MB limit before submission. Imports submit through the existing CSRF-protected AJAX endpoint with loading state, disabled controls during submission, localized success/error UI, and all-or-nothing row validation. Success clears selected records and refreshes the current filters on page 1 through AJAX; a refresh failure is reported as saved data needing a refresh, without inviting a duplicate re-import. The dialog remains admin-only. No database migration is required.


### Configurable duplicate-check fields

Admin `/settings` provides nine separate checkboxes: Request date, Truck, Department, Interval KM, Current KM, Last change date, Last change KM, Next range KM, and Maintenance type. All are selected by default. A duplicate requires all selected fields to match; unchecked fields are ignored. Clearing every checkbox disables this comparison. Model, Year, calculated KM balance, status and audit/workflow fields are excluded. Department is trimmed, null dates compare with null, and KM values are normalized to three decimal places.

The selected fields apply to database and in-file comparisons for imports, and database comparisons for manual creation/editing. Opened history is included; edits exclude their own ID. Invalid imports still reject the whole file. One active entry per Truck + Maintenance type and repeated truck/type pairs in an import remain prohibited independently of these checkboxes.

Apply `20261008_truck_maintenance_duplicate_setting.sql`, then `20261008_truck_maintenance_duplicate_fields.sql` before deployment on a migration-managed database. All nine fields are selected initially, including for settings where the old check was disabled. Apply `20261009_truck_maintenance_duplicate_fields_defaults.sql` on installations that already applied the fields migration to initialize existing settings with all nine selected. Admins can change and save the selection afterward. Neither migration has been run on the live database. The historical-duplicates migration remains required to remove the old global unique index. Maintenance writes lock the settings row before checking selected fields, serializing comparisons even when Truck is unchecked.

### General maintenance viewer access (2026-10-09)

`TRUCK_MAINTENANCE_ACCESS` now grants the `/truck-maintenance` menu and read-only list, AJAX filtering/pagination, selected export and opened-record details. It also provides a login destination when no higher-priority assigned page applies. Import, creation, editing, deletion and template download remain admin-only. Changing status still requires `TRUCK_MAINTENANCE_CHANGE_STATUS`; the dedicated opened page still requires `TRUCK_MAINTENANCE_OPENED_ACCESS`. Existing accounts do not need permission changes. Verified live using the requested `long` account: menu present, main list accessible, AJAX records loaded, and admin controls absent. This replaces the earlier admin-only restriction for the general list.


### Full maintenance entry permission

`TRUCK_MAINTENANCE_MANAGE` (Truck Maintenance - Full Data Entry) grants full module management: the main menu/list, import, template/export downloads, manual creation/editing, deletion, full status changes including rollback, and complete audit-detail modals. It does not change the account role or grant access to other administration modules. Read-only ACCESS and the two limited status permissions retain their existing restrictions. Assigned this new grant to user 30 (`long`) while preserving existing permissions; verified live after a fresh login that the main list, manual entry form, and remote import endpoint are accessible and management actions are visible. No maintenance records were changed in verification.
