# Fuel Shift Control

## Admin setup

1. For an existing database, stop the application and run these complete scripts in order in one MySQL/MariaDB session:
   - `database/migrations/20261005_fuel_shift_control.sql`
   - `database/migrations/20261005_fuel_shift_cabinets_and_photos.sql`
   - `database/migrations/20261005_fuel_cabinet_catalog.sql`
   - `database/migrations/20261005_fuel_shift_setup_requirement_and_deletion.sql`
   - `database/migrations/20261006_explicit_fuel_shift_setup.sql`
2. Start the application. All five migrations are rerunnable and preserve existing settings, shifts, meter readings, and assignments.
3. Open `/settings` as Admin. **Required Setup Cabinet** blocks both company-truck user-record pages and direct deductions until the user has at least one assigned cabinet. **Require an open Fuel Shift** independently requires assigned users to open a shift. Both settings default to off and save separately. With cabinet setup enabled but open shifts disabled, assigned users can use fuel records directly.
4. Open **Fuel cabinets** at `/admin/fuel-shifts/cabinets`. Create each cabinet with a unique name (up to 120 characters) and an optional JPG/PNG reference image. Existing cabinets can be renamed and their images replaced or removed. The original cabinets retain their identifiers and assignments.
5. Open **Fuel Shift Setup** from System Settings, the admin menu, or a user's edit page. At `/admin/fuel-shifts/setup`, search for a user in the Select2 picker and click **Add user**. Their saved cabinet selections and photo permission load into a card. Repeat for other users, select cabinets on each card, then click **Save all users**. Removing a card only removes it from the pending form; it does not change that account.
6. Cabinet assignments apply to all accounts, including supervisors. Module access still requires the existing `COMPANY_TRUCK_VIEW` permission or an Admin/Manager role. Assignment alone does not grant a new menu permission.

With **Required Setup Cabinet** off, zero cabinets means the user can use company-truck fuel records without opening a shift. With it on, the user sees a Khmer/English notice asking them to contact an administrator for cabinet assignment. The notice does not offer a continuation link back into the blocked page. New users have zero cabinets and photo uploads disabled. Cabinet access must be explicitly saved by an administrator in Fuel Shift Setup. Earlier automatic Cabinet 1/2 assignments no longer grant access. The new confirmation flag defaults to false and is restored only for accounts with an existing `UserFuelShiftSetup` audit entry. Startup no longer assigns cabinets from roles or menu permissions. Legacy cabinet rows and historical shifts remain stored; they are not deleted. Existing open shifts retain their operators, readings, and cabinet reservations. Cabinet assignments cannot change while that user has an open shift; photo permission can change independently. A save validates every selected user before changing any account, so an invalid row cannot cause a partial update. Up to 100 users and 100 cabinets per user are supported in one setup form.

## Operator workflow and mobile UI

Only accounts with at least one saved cabinet assignment in **Fuel Shift Setup** may open a shift, regardless of role or the global settings. Opening reads the current saved assignments; stale sessions and posted cabinet IDs cannot grant access to an unassigned cabinet. An existing open shift or an occupied assigned cabinet also prevents opening another shift.

- Open `/company-trucks/user-record` or `/company-small-trucks/user-record`. When cabinet setup is required, unassigned users must first receive a cabinet assignment. When the open-shift requirement is enabled and the account has cabinets, opening a shift is required first.
- At `/fuel-shifts`, the form shows only assigned cabinets with their names and reference images, each with Mechanical Meter 1 and Mechanical Meter 2. All assigned readings are required.
- Each meter starts from its own latest closed/verified reading. This works even when cabinets were operated by different people in different shifts. Regular operators cannot change carried readings. Supervisor changes require a reason and retain both original and overridden readings in the audit trail.
- A user can have one open shift. Different users may operate separate cabinets at the same time. An occupied cabinet prevents another shift from reserving it.
- If photo permission is enabled, each meter accepts one optional opening image and one optional closing image. Images are never required to open or close a shift.
- Close the shift with current readings. Usage is current minus opening reading; the server calculates cabinet and grand totals. Readings below the opening value are rejected. Closed/verified shifts cannot be edited or closed again.
- Admins/Managers may inspect, close, and verify other operators' shifts. Deductions use the current user's own shift. A supervisor without an own shift may use the station's sole active shift, but multiple active shifts are never chosen arbitrarily.

The mobile layout uses stacked cabinet cards, decimal-keyboard inputs, live usage totals, photo previews, large file-selection controls, and sticky primary actions. History/report screens use mobile cards and a desktop table. Pagination includes numbered pages, ellipses, previous, and next controls. Khmer (`km`) is the default locale; the existing English/Khmer switch persists in the session.

## Photos, reports and export

Photos accept validated JPG/JPEG or PNG files up to 5 MB each. The multipart request limit is 24 MB for all files and form data combined. When many cabinets are assigned, keep the combined photo size below this limit; each photo remains optional. Browser validation and server validation both apply. Files use the existing private UUID attachment storage under the configured upload directory (`delivery-orders` subdirectory). Include that storage directory in backups together with the database. Newly stored files are deleted if their transaction rolls back. Cabinet reference images use the same validated storage; replacing or removing a reference deletes the old file only after the database transaction commits.

Photos are served through owner/supervisor-authorized shift URLs with `no-store` and `nosniff` headers. Users can see their own shift reports at `/fuel-shifts/history`; supervisors can see all history. Photos remain available in historical details after upload permission is disabled. Cabinet reference images are visible only to supervisors or users assigned that cabinet.

Admins can open `/admin/fuel-shifts/reports` to filter by operator, status, and inclusive opening-date range. **Export Excel with photos** exports all matching rows, independent of the displayed page. A workbook contains:

- A shift summary with operator, status, opening/closing times, one total column per represented cabinet, and grand total.
- Meter rows with opening/current readings, usage, and embedded opening/closing image thumbnails.

Cabinet names are captured when a shift opens, so later renaming does not rewrite historical meter labels. Meter photos are embedded in the export; cabinet reference images remain in the cabinet catalog and opening form.

Exports support up to 200 shifts per workbook; narrower filters are required above that limit. Images are downsampled while preserving aspect ratio. Missing stored files are marked unavailable without discarding the rest of the export. Readings requiring more than Excel's 15-digit numeric precision are exported as exact text.

Admins can use **Delete** on either mobile or desktop reports. After confirmation, the shift is removed from reports, exports, user history, and active-shift lists; any cabinet reservations belonging to that shift are released. Deletion is recorded with the admin and timestamp. Stored readings, photos, audit history, and truck-record links remain intact. Direct details remain read-only for authorized viewers, and closed readings remain eligible for meter carry-forward so deleting a report cannot reset a mechanical meter. Deleted shifts cannot be closed, verified, or deleted again. No live shifts were deleted during validation.

## Access and data integrity

The company-truck page gate applies only to the two `/user-record` pages. Their report pages remain accessible without an open shift. Direct deduction requests independently enforce the shift requirement and retain their shift association after closing. Invalid zero-fuel small-truck deductions remain blocked.

Station row 1 serializes opening, closing, verification, deletion, setup changes, and deduction association. A cabinet-lease row per cabinet prevents overlapping assignments during opening. The old nullable `active_slot` column is retained for existing records; new shifts use cabinet leases. Shift numbers use opening date and a station-wide increasing sequence (`FS-yyyyMMdd-001`), which does not reset daily.

Readings use `DECIMAL(19,3)` / `BigDecimal`, with non-negative values, at most three decimal places and sixteen integer digits. Browser calculations use integer thousandths; server calculations are authoritative. The meter usage column is named `usage_quantity` because `USAGE` is reserved in MySQL. Envers and application audit events record lifecycle and setup changes.

Form binding accepts only the indexed readings, cabinet identifiers, optional photos, and override reason. Posted ownership, status, totals, and timestamps are ignored. Existing CSRF protection remains enabled. Return destinations are limited to the two company-truck user-record routes. Setup, cabinet creation/editing, and image exports require Admin authorization. Form binding supports up to 200 meter readings/photos for the 100 assigned cabinets. User selection data sent to the browser contains only the user ID, username, cabinet IDs, and photo permission.

## Routes

| Method | Route | Purpose |
| --- | --- | --- |
| GET | `/fuel-shifts` | Open form or own active shift |
| POST | `/fuel-shifts/open` | Open assigned cabinets, optional photos |
| GET | `/fuel-shifts/history` | Own history or supervisory history |
| GET | `/fuel-shifts/{id}` | Details and close form |
| POST | `/fuel-shifts/{id}/close` | Close with current readings and optional photos |
| POST | `/fuel-shifts/{id}/verify` | Supervisor verification |
| GET | `/fuel-shifts/{id}/meters/{meterId}/photo/{phase}` | Protected opening/closing photo |
| GET/POST | `/admin/fuel-shifts/cabinets` | Create or edit named cabinets and reference images |
| GET | `/fuel-shifts/cabinets/{id}/image` | Protected cabinet reference image; admin alias available |
| GET/POST | `/admin/fuel-shifts/setup` | Select users and save cabinet/photo assignments together |
| GET | `/admin/fuel-shifts/reports` | Filtered admin report; `export=true` for XLSX |
| POST | `/settings/fuel-shift` | Admin open-shift requirement toggle |
| POST | `/settings/fuel-cabinet-setup` | Admin cabinet assignment requirement toggle |
| POST | `/admin/fuel-shifts/{id}/delete` | Admin audited removal from reports |

## Sayren account and local review

Sayren retains role `USER` and the existing `COMPANY_TRUCK_VIEW`, `FUEL_REQUEST_VIEW`, and `SUB_TRUCK_Fill` permissions. Role, password, and menu grants were not changed. Earlier upgrades populated both cabinet rows automatically. Those rows now grant access only after an administrator explicitly saves that account in Fuel Shift Setup; previous explicit setup is preserved from the audit trail.

The shared landing-page service sends unassigned company-fuel users to the setup-required notice when that setting is enabled. It sends company-fuel users with assigned cabinets to the shift gate when required, and to company-truck records when their shift is open, the requirement is off, or they have zero cabinets. Admins land at `/admin/dashboard`; Managers at `/fuel-loans`; other users at an available permitted module.

Live review verified Sayren's Khmer landing page at 390 px with no horizontal overflow. Both cabinets were occupied by the existing Sambath shift, so the open action was disabled. No real shift was opened or closed for testing. The native MySQL schema and all five rerunnable migrations were verified locally. The cabinet catalog migration was applied without changing existing assignments or readings. Optional-photo and admin screens were also inspected using synthetic rendered fixtures. At 390 px, the bulk setup was checked for adding multiple users, loading their separate saved settings, removing a row, and correctly reindexing the remaining form fields. Cabinet creation and the catalog were also checked at mobile width.

## Validation

The focused tests cover named cabinets beyond the original two, historical name snapshots, atomic multi-user setup, duplicate/unknown IDs, cabinet image authorization and replacement cleanup, cabinet setup, zero-cabinet exemption, distinct concurrent cabinet use, conflicting opens, concurrent close protection, per-meter carry-forward, lifecycle/audit rules, linked truck records, private photo routing, sparse multipart binding, upload validation and rollback cleanup, embedded Excel pictures, exact numeric exports, report filters, export pagination, Admin-only setup/export, and English/Khmer templates.

```sh
./mvnw -q -Dskip.npm -Dtest='FuelShift*Test,FuelCabinet*Test,AdminFuelShiftControllerTest,UserLandingPageServiceTest,LoginLandingControllerTest,MenuAuthenticationSuccessHandlerTest,CompanySmallTruckDeductionFuelTest,CompanyTruckUserRecordLoanTest,CompanySmallTruckFuelLoanViewTest,CompanyTruckFuelLoanReportViewTest,MenuPermissionViewTest,ReportPaginationViewTest' test
```

For isolated visual QA, `-Dfuel.shift.preview=/private/tmp/fuel-shift-preview` writes synthetic template fixtures from `FuelShiftViewTest`. They must not be used as operational pages.

The earlier full-suite run had five existing import assertions failing plus one application-context error while MySQL was unreachable. These are recorded separately from the focused Fuel Shift checks; the full suite is not claimed to pass.

Earlier cabinet-catalog focused regression result: 91 tests passed, with zero failures or errors. JavaScript syntax checks and whitespace checks also passed. The browser usage preview was verified with sample readings producing cabinet totals of 35 L and 70 L, and 105 L overall.

The follow-up access/deletion/Select2 regression passed 80 focused tests. The access matrix covers both user-record routes with both settings, assigned/unassigned users, and open/no shift. Deletion checks cover Admin-only access, retained links/readings, released reservations, filtered reports/history, and blocked edits. A separate controller check verifies enabling/disabling cabinet setup does not change the open-shift setting.

On 2026-10-06, **Required Setup Cabinet** was enabled in the local database at the user’s request, with an audit entry. The independent open-shift requirement was unchanged (off). A final 46-test access/assignment regression passed, including unassigned and forged-cabinet opening requests, both record-page gates, login routing, and localized templates.

## Explicit setup correction (2026-10-06)

Saytin had legacy Cabinet 1/2 rows but no `UserFuelShiftSetup` audit entry. The old access check incorrectly treated those inherited rows as admin setup. Cabinet access now requires `users.fuel_shift_setup_confirmed` and at least one selected cabinet, read from the database on every request. Saving admin setup records that confirmation; an ordinary profile edit cannot restore stale cabinet settings from the login session.

Unconfigured users see the setup-required notice on `/fuel-shifts`, without meter readings, open/close actions, or a history link. `/fuel-shifts/history` redirects them to that notice. The sidebar hides shift control/history entries until setup is saved; direct requests still enforce the same rule. Supervisors retain access to existing shift reports for review. Both company-truck user-record pages and direct deductions continue to enforce Required Setup Cabinet.

Validation of the explicit-setup correction: 88 focused tests passed with zero failures or errors. Live login as saytin confirmed that both user-record routes redirect to the setup-required notice, `/fuel-shifts/history` redirects to the same notice, and `/fuel-shifts` contains no meter form or history link. The mobile screen fits 390 px without horizontal overflow. No live shift was created, closed, or deleted during these checks.
