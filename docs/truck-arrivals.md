# Truck arrivals without pending fuel records

On either fuel deduction page, search by plate. When no pending trip matches, eligible trucks appear with a maintenance badge and a collapsed latest deduction. Select **ឡានគ្មានប្រេងត្រូវកាត់** to browse the fleet, including trucks without any fuel history. The check ignores the date range so filtering out a pending trip cannot enable a reminder.

Fuel records the server’s Phnom Penh time on first submission and keeps it for all subsequent reminders. Keep the plate in the editable heading. **ជូនដំណឹង** records the arrival, then attempts immediate delivery. Maintenance badges are informational here. Existing rules still apply to fuel deductions.

## Configure Telegram

In **Telegram settings → Add New Bot**, select **Truck arrival · No pending fuel record** (`TRUCK_NO_PENDING`). Use a dedicated chat ID and bot name. Select Khmer or English and activate the setting. The sender uses only the active arrival type. An unconfigured bot or failed send leaves one saved arrival. Use **ផ្ញើម្ដងទៀត** on that card after checking the chat for delivery. There is no automatic resend.

In **Settings**, set the manual arrival reminder interval in minutes (default 5, minimum 1). Each confirmed delivery starts a countdown for this visit. After it expires, press the button again to send another reminder. Telegram shows ជូនដំណឹងលើកទី ១, ជូនដំណឹងលើកទី ២, and so on. Failed attempts do not advance the number. Expand the count on the card or the plate in Truck Arrivals to see the delivery times. The next visit starts at ១. Each reminder replies to the previous confirmed message for the same visit in the original chat. Legacy visits resume from the first message if later IDs were never stored. Each notification includes the username of the operator who clicked Notify (អ្នកជូនដំណឹង). Automatic replies stay linked to the original message.

The template must include `{arrivalTime}` and either `{heading}` or `{plate}`. Use `{heading}` to include the operator's custom wording. The default Khmer input “លេខរថយន្ត៖ 3F-1488” renders as “រថយន្ត៖ 3F-1488”. The first line is bold. The sender adds the italic sent time automatically.

## Follow a truck

Open **Data entry → Truck arrival workflow**. Search by plate or fleet. The page refreshes through AJAX. Each row starts at the reported time and also shows the logging time, user and delivery status. The first fuel record for the same truck after logging, from either company index and before the next arrival, supplies the trip ID, source and deduction time. Only DEDUCTED records supply a deduction time. A linked destination takes precedence. When the trip has no destination link, the workflow looks for the first destination for that truck between arrival and trip creation. Missing events stay visible. A new arrival can be recorded once the prior visit has a fuel entry and no pending trip remains.

The `TruckNoFuleRecored` entity uses the `truck_no_fule_recored` table, with foreign keys to trucks and the creating and updating users. Access uses the existing `COMPANY_TRUCK_VIEW` permission. Bot configuration requires `TELEGRAM_MANAGE`.

## Hours and entry activity

Each stage displays hours, minutes and seconds since the previous step. With no usable destination, the fuel interval starts at arrival. The open interval and total refresh every 30 seconds. Final hours span reported arrival to deduction. Backdated deductions before fuel creation are flagged and excluded. The summary adds completed visits across all pages matching the current filters.

Expand **Entry activity** to review the truck’s changes between logging and the next arrival, including records subsequently deleted or reassigned. Choose **All entry activity** to search by plate, record type and action even without an arrival. The activity table starts at deployment. Earlier records still supply workflow milestones when available.

The Fuel application writes one truck_activity snapshot per persisted Big Truck, Small Truck or Destination change in the same transaction. Each inserted spreadsheet row is labeled Import. A change to an existing record, including a status update caused by an import or a deduction, is labeled Edit. Failed transactions leave no snapshots. Direct database writes outside Hibernate bypass this log.

## Fuel details and automatic replies

Click **Fuel record** on a visit, or a Big or Small Truck entry under **All entry activity**, to open its read-only details without leaving the workflow. Waiting stages and deletion events have no live record to open.

To enable Telegram replies, first configure the **Truck arrival** bot, then turn on **Telegram auto-replies for truck arrivals** in **Application settings** and save. The default is off. **ជូនដំណឹង** still starts the conversation. Fuel stores the chat and message ID after successful delivery. The active arrival bot must match the original chat. Earlier arrivals without a stored chat ID cannot receive automatic replies.

After a destination, fuel entry or deduction commits, the application checks the switch and the visit, then replies to the original message in the bot’s selected language. Completion includes total hours when the timestamps are valid. A missing destination does not block later steps. Confirmed stages are recorded once. Turning the switch off stops later replies. There is no background retry or historical replay.

## Customize each message

In **Telegram Bot Settings**, edit the active **Truck arrival** bot. Choose **Message language** and a **Workflow step**. Edit each language independently, then select the language to send before saving. Blank templates use the default. Step icons and the Phnom Penh sent time are automatic.

| Step | Available fields |
| --- | --- |
| 🚚 Truck arrival | {heading}, {plate}, {arrivalTime}, {reminderNumber}, {sender} |
| 📍 Destination recorded | {plate}, {fleet}, {arrivalTime}, {destinationId}, {destination}, {destinationTime} |
| ⛽ Fuel record created | {plate}, {fleet}, {arrivalTime}, {recordId}, {fuelTime}, {url} |
| ✅ Deduction completed | {plate}, {fleet}, {arrivalTime}, {recordId}, {fuelTime}, {deductedTime}, {totalHours}, {url} |

The two fuel replies add an encrypted quick-view link if {url} is omitted. Completion also includes elapsed hours if {totalHours} is omitted. The link requires Fuel sign-in and permission to view the selected truck type. Preserve FUEL_QUICK_VIEW_KEY when redeploying. Without the key, replies omit the link. Set FUEL_PUBLIC_URL to an address reachable by recipients when using other devices. The local 127.0.0.1 address works on this Mac.
