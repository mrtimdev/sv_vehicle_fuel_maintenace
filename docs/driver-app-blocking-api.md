# DriverApp Blocking API Documentation

Base URL: `http://localhost:8084/api/v1/all/driver-app-blocking`

## Authentication

All endpoints require an API key header configured by `truck-status.api-key` in `application.properties` (default: `TIMDEV19962026`).

Accepted headers (either):
- `x-api-key: <api-key>`
- `truck-status.api-key: <api-key>`

### Unauthorized Response (`401 Unauthorized`)

```json
{
  "timestamp": "2026-11-18T13:00:00.000",
  "status": 401,
  "error": "Unauthorized",
  "message": "Invalid or missing x-api-key header."
}
```

---

## 1. List DriverApp Blocking Records

Returns a paginated, filtered, and sorted list of DriverApp blocking records.

- **Method:** `GET`
- **Path:** `/api/v1/all/driver-app-blocking`

### Query Parameters

| Parameter | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `page` | `int` | `0` | Zero-based page index (`>= 0`). |
| `size` | `int` | `20` | Page size (`1` to `200`). |
| `sortBy` | `string` | `id` | Sort field: `id`, `date`, `licensePlate`, `status` (or `driverAppStatus`), `createdAt`, `updatedAt`. |
| `direction` | `string` | `desc` | Sort direction: `asc` or `desc`. |
| `q` | `string` | — | Partial, case-insensitive license plate search. |
| `licensePlate` | `string` | — | Partial, case-insensitive license plate filter (takes precedence over `q` if both are provided). |
| `status` | `string` | — | Filter by status: `BLOCKED` (or `BLOCK`) / `OPENED` (or `OPEN`). |
| `date` | `string` | — | Exact record date filter (`YYYY-MM-DD`). |
| `startDate` / `from` | `string` | — | Inclusive start date filter (`YYYY-MM-DD`). |
| `endDate` / `to` | `string` | — | Inclusive end date filter (`YYYY-MM-DD`). |

### Example Request

```bash
curl -X GET "http://localhost:8084/api/v1/all/driver-app-blocking?status=BLOCKED&q=3E-4081&page=0&size=25&sortBy=date&direction=desc" \
  -H "x-api-key: TIMDEV19962026"
```

### Success Response (`200 OK`)

```json
{
  "success": true,
  "content": [
    {
      "id": 1,
      "version": 0,
      "truckId": 4,
      "licensePlate": "3E-4081",
      "date": "2026-11-18",
      "reason": "No GPS signal",
      "status": "BLOCKED",
      "createdAt": "2026-11-18T10:00:00",
      "updatedAt": "2026-11-18T10:00:00"
    }
  ],
  "page": 0,
  "size": 25,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true,
  "empty": false,
  "numberOfElements": 1,
  "sortBy": "date",
  "direction": "desc"
}
```

### Error Responses

- `400 Bad Request`: Invalid `status` value or `startDate` is after `endDate`.

---

## 2. Apply Block by License Plate

Blocks a truck in DriverApp by its license plate:
- If the truck has no DriverApp blocking record yet, creates a new `BLOCKED` record and appends an initial status history entry (`201 Created`).
- If the truck has an existing `OPENED` record, updates it to `BLOCKED` with the new date and reason, and appends a status history entry (`200 OK`).
- If the truck is already `BLOCKED`, returns `409 Conflict`.

- **Method:** `POST`
- **Path:** `/api/v1/all/driver-app-blocking/block`
- **Content-Type:** `application/json`

### Request Body

| Field | Type | Required | Description |
| :--- | :--- | :--- | :--- |
| `licensePlate` | `string` | Yes | Truck license plate (case-insensitive, trimmed). |
| `date` | `string` | No | Blocking date (`YYYY-MM-DD`). Defaults to today (`Asia/Phnom_Penh`). |
| `reason` | `string` | Yes | Blocking reason (1 to 1000 characters). |
| `actor` | `string` | No | Username or system identifier recorded in status history. Defaults to `"API"`. |

### Example Request

```bash
curl -X POST "http://localhost:8084/api/v1/all/driver-app-blocking/block" \
  -H "Content-Type: application/json" \
  -H "x-api-key: TIMDEV19962026" \
  -d '{
    "licensePlate": "3E-4081",
    "date": "2026-11-18",
    "reason": "DriverApp offline",
    "actor": "external-sync"
  }'
```

### Success Responses

- **`201 Created`** (new record created) or **`200 OK`** (existing `OPENED` record transitioned to `BLOCKED`):

```json
{
  "success": true,
  "message": "DriverApp record created as BLOCKED.",
  "data": {
    "id": 1,
    "version": 0,
    "truckId": 4,
    "licensePlate": "3E-4081",
    "date": "2026-11-18",
    "reason": "DriverApp offline",
    "status": "BLOCKED",
    "createdAt": "2026-11-18T10:00:00",
    "updatedAt": "2026-11-18T10:00:00"
  }
}
```

### Error Responses

- `400 Bad Request`: Missing request body, blank `licensePlate`, or invalid `reason` (must be 1–1000 characters).
- `401 Unauthorized`: Missing or invalid API key header.
- `404 Not Found`: No truck found matching `licensePlate`.
- `409 Conflict`: Truck is already `BLOCKED` in DriverApp.

## 3. Edit the block date and reason

Send `PUT /api/v1/all/driver-app-blocking/{id}` with the API key header and a JSON body. Use the record ID and version from the list or the latest successful write.

```json
{
  "version": 0,
  "date": "2026-12-02",
  "reason": "Corrected GPS inspection date",
  "actor": "dispatch"
}
```

The edit requires both the date and a reason of 1–1000 characters. It preserves the truck's current status and status history.

## 4. Change a truck's status

Send `PUT /api/v1/all/driver-app-blocking/{id}/status` with the API key header and a JSON body. Set `status` to `OPENED` or `BLOCKED` and supply the reason for the transition.

```json
{
  "version": 1,
  "status": "OPENED",
  "reason": "GPS inspection passed",
  "actor": "dispatch"
}
```

The reason for this change is recorded in status history and sent in the alert. The response's `data.reason` is the reason stored on the blocking record.

Both PUT endpoints return `200 OK` with `success`, `message`, and the updated `data`. Use `data.version` for the next write. The optional `actor` accepts up to 255 characters and defaults to `API`.

| HTTP status | Meaning |
| --- | --- |
| 400 | Required data is missing or invalid, or the requested status is already set. |
| 401 | The API key is missing or invalid. |
| 404 | The blocking record does not exist. |
| 409 | Another write changed the record. Fetch the latest version before retrying. |

## Telegram notifications

Each committed creation, edit, or status change from the form or API triggers a Markdown alert to the active `DRIVER_APP_BLOCKING` chat. Status alerts include the previous and new status, the change reason, and the actor. Failed or rolled-back writes produce no alert. A successful HTTP response confirms the database write. Telegram delivery failures are logged separately.
