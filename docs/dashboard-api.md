# Dashboard API

The dashboard API returns bounded data for the single-page dashboard. The API does not return persistence entities.

## List facilities

Send this request:

```text
GET /api/dashboard/facilities
```

Each facility appears once, with the name, capacity, and measurement time from its newest source reading. Use the `id` value in a dashboard request.

## Get dashboard data

Send this request:

```text
GET /api/dashboard?facilityId=RWC%20Floor%202&range=today
```

The `facilityId` parameter is required. The `range` parameter accepts these values:

| Value | Measurement period |
| --- | --- |
| `today` | From local midnight to the current time. |
| `24h` | The previous 24 hours. |
| `7d` | The previous seven days. |

The response contains these sections:

- `current` contains the latest count, capacity percentage, closed state, and source measurement time.
- `comparison` compares an open reading with its historical weekday and time bucket. Closed readings use the existing `INSUFFICIENT_DATA` response with null comparison values.
- `freshness` contains the database collection time and age.
- `today` contains the minimum, maximum, average, and peak time from open readings since local midnight. All four fields are null when there are no open readings.
- `measurements` contains raw open and closed readings from the selected bounded time range.
- `typicalDay` contains the baseline and quartile range for the local weekday of the request.
- `recommendedVisitWindows` contains up to three 30-minute windows with the lowest expected counts, shown in time order. Each window starts at or after the request time and falls within 6 a.m. to 11 p.m. in the source timezone.

The API returns HTTP `400` for an invalid parameter. The API returns HTTP `404` when the facility has no measurements.

Set `OCCUPANCY_STALE_AFTER` to control the `freshness.stale` threshold. The default value is `30m`.
