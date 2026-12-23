# Fuel distance sync

Fuel can send distance on a fuel trip change, on **Mark as Deducted**, or on both. Both company truck types use the fuel record date and license plate. A positive Total KM takes priority. For small trucks with zero or blank KM, the amount shown as Total Fuel For Truck after loan deductions is divided by 0.3 and rounded to two decimal places. A trip without positive distance is skipped.

## Configuration

Set `DISTANCE_SYNC_ENABLED=true` and the same random `DISTANCE_SYNC_KEY` in each project's local, ignored `.env` file. Generate a new shared value with `openssl rand -hex 32` when setting up another installation. Run `./docker-up.sh` in each project. The containers communicate over the shared Docker network. Fuel can override `DISTANCE_SYNC_URL` if the Engine Oil base URL changes. Use HTTPS outside the local Docker network.

- Fuel **Settings → Sync truck distance on “Mark as Deducted”** controls immediate sending for both fleets and manual sync. When disabled, deductions save without a distance request. Re-enabling the setting only affects future actions.
- Engine Oil **Truck Distances → Pause sync** rejects incoming distances until resumed. Changing this setting requires the truck distances and settings management permissions.

## Fuel Trips

Enable **Settings → Sync truck distance from Fuel Trips** in Fuel after deploying both services. It defaults to off. One switch covers both fleets. Enabling it does not scan or backfill old records. The next committed add, Excel import, trip edit or revision sends the current trip. A status change alone follows the separate deduction switch.

Both triggers use the same key, such as `BIG-42` or `SMALL-42`. Identical confirmed trips are skipped. Fuel sends corrections to `POST /api/v1/truck-distances/fuel/trip` using the same credentials and trip body as deductions. A changed plate moves the entry and recalculates both trucks. Clearing or deleting a synced record uses `?remove=true` to remove only its linked distance. A trip that loses its positive distance also withdraws the previous contribution. Changes made while Fuel Trips is off are not replayed automatically.

Retry failed updates from Sync Status on the truck index. Failed deletions are available under **Settings → Sync past deductions by date → Failed distance removals** while Fuel Trips is on. The first confirmed insertion can trigger a Telegram notification. Corrections and withdrawals do not send new trip notifications. Manual entries in Engine Oil without a fuel key cannot be matched automatically.

## Delivery and reconciliation

Fuel commits the deduction first. When enabled, it sends the distance during the same request and saves the confirmed Engine Oil distance ID in `fuel_distance_delivery`. There is no background worker or automatic retry. If a distance cannot be confirmed, the deduction remains saved and the user can try manual sync after resolving the issue. Verify the license plate in both systems if the truck cannot be found.

The receiver accepts `POST /api/v1/truck-distances/fuel` authenticated by the `X-Distance-Key` header. An example JSON body is

```json
{"recordKey":"SMALL-42","plate":"TEST-1","date":"2026-12-15","km":53.33}
```

Each BIG or SMALL record ID identifies one trip. The receiver returns the original distance ID for a replay and rejects conflicting values. It recalculates current KM from saved distance rows using the existing mileage calculation. Returning a trip to Pending does not reverse a posted distance. Re-deducting the same record does not send a second trip. With Fuel Trips enabled, correct the source trip in Fuel. Existing deductions are only backfilled on request. Avoid importing those same trips separately.

## Manual sync

In Fuel, open **Application settings → Sync past deductions by date** with the settings update permission. Select an inclusive fuel record date range and choose both fleets or one truck type. Preview is read-only. Check for previous Excel imports or manual entries before syncing because those entries have no fuel record ID.

Select **Sync** to send eligible DEDUCTED records directly. Repeat or overlapping ranges skip confirmed IDs. Invalid trips have no usable distance or plate. The result reports completed and failed requests. A manual sync of a large date range can take time because it waits for the receiver. The fuel records stay unchanged.

## Per-record status and retry

The Big Trucks and Small Trucks lists show one sync indicator per record. The admin Sync Status filter follows the same rules.

- **Not synced** means the fuel deduction is pending.
- **None** applies to existing deductions and deductions with no tracked attempt, including when sync is off. Historical receipts still prevent duplicate mileage. They have no `last_attempt_at` timestamp.
- **Synced** means a tracked attempt received an Engine Oil distance ID.
- **Failed** shows a single **Retry** button for admins and users with company truck update permission when sync is enabled. Other viewers see **Failed**.

Retry requires a deducted record with a tracked failure. It sends the saved distance immediately, using the current loan balance when needed, without repeating the deduction or notifications. A later failure cannot overwrite a confirmed ID. The separate date-range sync remains available for deliberate historical imports.

## Telegram distance notifications

Open **Telegram settings → Add New Bot → Truck Distance Sync**. Set a bot token and destination chat ID, select KM (Khmer) or EN (English), review the sample and activate the setting. Both language templates are stored per setting. Only one setting of this type can be active. The general bot is never used as a fallback.

Use plain text with any of `{plate}`, `{previousKm}`, `{distanceKm}`, `{currentKm}`, `{oilKm}`, `{greaseKm}` and `{url}`. The default English and Khmer messages include icons and signed balances. Existing unchanged defaults upgrade automatically. The sender adds an italic timestamp in Phnom Penh time. The URL opens the matching read-only quick view after login. The list Details modal also includes **Open quick view**.

Run `./docker-up.sh` to generate a persistent `FUEL_QUICK_VIEW_KEY` in the ignored `.env` on first use. For other deployments supply a private 64-digit hex key (generate with `openssl rand -hex 32`) to all Fuel instances. Changing the key invalidates previous encrypted links. Without a key, the normal list modal remains available and notifications requiring links log a configuration error.

Telegram renders `{url}` as a clickable **Open quick view ↗** link in the selected language. Telegram rejects single-label hostnames, so Fuel converts `localhost` to `127.0.0.1` for local testing. This default works only on the Fuel host. For phones and other computers, set `FUEL_PUBLIC_URL` to a reachable HTTPS origin with a fully qualified hostname and recreate the Fuel container. Normal access controls still apply.

Newly posted trips from trip changes, deduction, retry or date-range sync send a message after Fuel saves the receipt. A large historical import can send one message per new trip. Existing receipts and Engine Oil replays are skipped. Engine Oil recalculates total KM and returns both balances using the maintenance pages’ own service points. Positive means remaining, negative means overdue.

**Telegram settings → Distance sync log** shows recorded sync and delivery errors with the source record, plate and time. Fix missing plates in Engine Oil before retrying. A Telegram delivery error leaves the trip synced. No automatic retries are scheduled.
