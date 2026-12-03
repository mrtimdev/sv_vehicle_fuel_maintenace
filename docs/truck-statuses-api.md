# Truck Statuses API Documentation

Base URL: `http://154.26.134.117:8086/api/v1/all/truck-statuses` (local: `http://localhost:8084/api/v1/all/truck-statuses`)

## Authentication

All requests require an API key header configured by `truck-status.api-key` in `application.properties` (or `TRUCK_STATUS_API_KEY` environment variable).

Required header:
- `x-api-key: <api-key>`

### Unauthorized Response (`401 Unauthorized`)

```json
{
  "timestamp": "2026-11-19T09:00:00.000",
  "status": 401,
  "error": "Unauthorized",
  "message": "Invalid or missing x-api-key header."
}
```

---

## 1. List Truck Maintenance Statuses

Returns a paginated, filtered, and sorted list of truck maintenance status records (greasing and engine oil changes), including garage arrival timestamps from maintenance history.

- **Method:** `GET`
- **Path:** `/api/v1/all/truck-statuses`

### Query Parameters

#### Pagination & Sorting

| Parameter | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `page` | `int` | `0` | Zero-based page index (`< 0` is clamped to `0`). |
| `size` | `int` | `20` | Page size (`<= 0` defaults to `20`; max `500`). |
| `sortBy` | `string` | `licensePlate` | Sort field (case-insensitive). Always applies a secondary tie-breaker of `id DESC`. See supported values below. |
| `direction` | `string` | `asc` | Sort direction: `asc` or `desc` (case-insensitive; any value other than `desc` defaults to `asc`). |

**Supported `sortBy` values (and aliases):**
- `licensePlate` (`truck.licensePlate`, `plate`) — *default & fallback*
- `requestDate` (`requestedDate`, `date`)
- `department` (`dept`)
- `maintenanceType` (`type`)
- `status` (`staus`)
- `currentKm` (`current`)
- `intervalKm` (`interval`)
- `lastChangeKm`
- `lastChangeDate`
- `nextRange` (`next`)
- `model`
- `year` (`vehicleYear`)
- `openedDate`
- `createdAt`
- `id`

#### Filters

All filters are optional and combined with logical `AND`.

| Parameter | Aliases (priority order) | Type | Format / Values | Description |
| :--- | :--- | :--- | :--- | :--- |
| `requestedDate` | `requestDate`, `date` | `string` | `YYYY-MM-DD` | Exact match on `requestDate`. |
| `startDate` | `from` | `string` | `YYYY-MM-DD` | Inclusive start date filter on `requestDate` (`>=`). |
| `endDate` | `to` | `string` | `YYYY-MM-DD` | Inclusive end date filter on `requestDate` (`<=`). Must not be before `startDate`. |
| `department` | — | `string` | Any text | Partial, case-insensitive department match (`LIKE %value%`). |
| `maintenanceType` | `type` | `string` | `GREASING`, `ENGINE_OIL_CHANGE` | Exact enum filter (case-insensitive; spaces/hyphens normalized to `_`). Also accepts `ENGINE_OIL`, `OIL`, `OILS` for `ENGINE_OIL_CHANGE`. |
| `status` | — | `string` | `CLOSED`, `OPENED` | Exact enum filter (case-insensitive). Also accepts `OPEN` for `OPENED`. |
| `licensePlate` | `q` | `string` | Any text | Partial, case-insensitive license plate search (`licensePlate` takes precedence over `q` if both are provided). |

### Example Request

```bash
curl -X GET "http://154.26.134.117:8086/api/v1/all/truck-statuses?page=0&size=2&sortBy=licensePlate&direction=asc&status=CLOSED" \
  -H "x-api-key: <YOUR_API_KEY>"
```

### Success Response (`200 OK`)

```json
{
  "success": true,
  "content": [
    {
      "id": 2655,
      "truckId": 14,
      "licensePlate": "3A-1132",
      "model": "ASIA GRANTO",
      "year": 1996,
      "department": "រថយន្តផ្នែកការរ៉ាស់ព្រៃស",
      "maintenanceType": "GREASING",
      "maintenanceTypeDisplay": "GREASING",
      "requestDate": "2026-11-19",
      "intervalKm": 4000.000,
      "currentKm": 78984.000,
      "lastChangeDate": "2026-10-22",
      "lastChangeKm": 73631.000,
      "nextRange": 77631.000,
      "kmBalance": -1353.000,
      "status": "CLOSED",
      "openingReason": null,
      "openedDate": null,
      "changedAt": null,
      "createdAt": "2026-11-19T08:45:09",
      "createdBy": "seou",
      "openedBy": null,
      "garageArrivedAt": null
    }
  ],
  "page": 0,
  "size": 2,
  "totalElements": 352,
  "totalPages": 176,
  "first": true,
  "last": false,
  "empty": false,
  "numberOfElements": 1,
  "sortBy": "licensePlate",
  "direction": "asc"
}
```

### Response Fields

#### Page Wrapper (`TruckMonitoringPageResponse`)

| Field | Type | Description |
| :--- | :--- | :--- |
| `success` | `boolean` | Always `true` on `200 OK`. |
| `content` | `array` | List of `TruckMonitoringStatusDTO` items on the current page. |
| `page` | `int` | Current zero-based page index. |
| `size` | `int` | Applied page size. |
| `totalElements` | `long` | Total matching records across all pages. |
| `totalPages` | `int` | Total number of pages. |
| `first` | `boolean` | Whether this is the first page. |
| `last` | `boolean` | Whether this is the last page. |
| `empty` | `boolean` | Whether `content` is empty. |
| `numberOfElements` | `int` | Number of records in `content`. |
| `sortBy` | `string` | Requested `sortBy` value. |
| `direction` | `string` | Requested `direction` value (lowercased). |

#### Record Item (`TruckMonitoringStatusDTO`)

| Field | Type | Nullable | Description |
| :--- | :--- | :---: | :--- |
| `id` | `long` | No | Maintenance record ID. |
| `truckId` | `long` | Yes | Truck entity ID. |
| `licensePlate` | `string` | Yes | Truck license plate. |
| `model` | `string` | Yes | Truck model name. |
| `year` | `int` | Yes | Vehicle manufacture year. |
| `department` | `string` | Yes | Department name. |
| `maintenanceType` | `string` | Yes | Enum value: `GREASING` or `ENGINE_OIL_CHANGE`. |
| `maintenanceTypeDisplay` | `string` | Yes | Display label: `GREASING` or `ENGINE OIL CHANGE`. |
| `requestDate` | `string` (`YYYY-MM-DD`) | No | Maintenance record request date. |
| `intervalKm` | `number` | No | Scheduled maintenance interval in km (3 decimal places). |
| `currentKm` | `number` | No | Current odometer reading in km. |
| `lastChangeDate` | `string` (`YYYY-MM-DD`) | Yes | Date of the last maintenance change. |
| `lastChangeKm` | `number` | No | Odometer reading at the last maintenance change. |
| `nextRange` | `number` | No | Target odometer reading for the next maintenance. |
| `kmBalance` | `number` | No | Remaining km (`nextRange - currentKm`). Negative values indicate overdue km. |
| `status` | `string` | No | `CLOSED` or `OPENED`. |
| `openingReason` | `string` | Yes | Reason entered when status is `OPENED`. |
| `openedDate` | `string` (`YYYY-MM-DD`) | Yes | Date the record was opened. |
| `changedAt` | `string` (`YYYY-MM-DDTHH:mm:ss`) | Yes | Timestamp of the last maintenance/status change. |
| `createdAt` | `string` (`YYYY-MM-DDTHH:mm:ss`) | Yes | Record creation timestamp (`Asia/Phnom_Penh`). |
| `createdBy` | `string` | Yes | Username who created the record. |
| `openedBy` | `string` | Yes | Username who opened the record. |
| `garageArrivedAt` | `string` (`YYYY-MM-DDTHH:mm:ss`) | Yes | Timestamp when the truck arrived at the garage (from maintenance history). |

### Error Responses

- `401 Unauthorized`: Missing or invalid `x-api-key` header.
- `400 Bad Request`:
  - `startDate` is after `endDate`: `"Start date must not be after end date."`
  - Invalid `maintenanceType` / `type`: `"Invalid maintenance type: <value>. Allowed values: GREASING, ENGINE_OIL_CHANGE."`
  - Invalid `status`: `"Invalid status: <value>. Allowed values: CLOSED, OPENED."`
  - Malformed date parameter or non-numeric `page` / `size`.
