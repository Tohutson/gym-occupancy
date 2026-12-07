# Dashboard API

The API returns JSON. Chart times are ISO 8601 instants. The `timezone` field gives the facility time zone.

## Whole-gym overview

```text
GET /api/dashboard/gym
```

| Field | Contents |
| --- | --- |
| `generatedAt` | Request time. |
| `chartStart`, `chartEnd` | 6 a.m. and 11 p.m. on the current local date. |
| `minimumSampleDays` | Minimum number of past dates that each floor needs for an estimate. |
| `measured` | `time`, `totalCount`, and `unavailableFloorIds` for each elapsed five-minute point. If a floor count is unavailable, the total is null. |
| `predicted` | `time`, `expectedCount`, `sampleDays`, and `insufficientFloorIds` for each 30-minute point. The sample count is the lowest number of dates among the floors. The estimate is null if any floor has too few dates. |
| `floors` | Latest status for each floor or aquatics area in display sequence. |

Each floor has `facilityId`, `name`, `status`, `count`, `capacity`, `percentOfCapacity`, `measuredAt`, and `weekdayAverage`. The `measuredAt` field gives the source time. The `weekdayAverage` field gives the mean of open readings across past matching weekdays. It is null if the latest reading is unavailable or closed, or if there are too few sample dates.

| Status | Meaning |
| --- | --- |
| `OPEN` | Open reading within the age limit, with a positive capacity. |
| `CLOSED` | Closed reading within the age limit. The count is zero. |
| `STALE` | The reading exceeds the age limit. |
| `MISSING` | No reading is available at the request time. |
| `UNKNOWN_CAPACITY` | Open reading within the age limit, without a positive capacity. |

Only `OPEN` has a capacity percentage. For `STALE` and `MISSING`, the count is null.

### Floor selection

Set `OCCUPANCY_GYM_FLOOR_IDS` to a comma-separated list of source IDs in display sequence. An empty list makes the app find numbered floors in the stored readings.

The overview always includes `RWC Lap Pool`, `RWC SPA`, and `RWC Open Swim Area`. Each area has its own trend. A configured list can also include the area IDs directly. After any of these areas has a reading, all three replace `RWC Floor 5` in the total if that floor is selected. If the floor list is empty, the first aquatics reading adds all three areas to the total.

`RWC Floor 5` remains available as a trend if that ID is in the measurements or in the configuration.

## Floor trend

```text
GET /api/dashboard/gym/floor-trend?facilityId=RWC%20Floor%202&weekday=tuesday
```

Use a floor or area ID and a full English weekday name. The response gives `facilityId`, `weekday`, `timezone`, `chartStart`, `chartEnd`, and `predicted`. The chart uses the most recent date for the selected weekday. See [occupancy calculations](occupancy-analysis.md) for the forecast rules.

The API returns HTTP 400 for a missing or invalid parameter. It returns HTTP 404 for an unknown floor or area ID.

## Individual facility API

```text
GET /api/dashboard/facilities
GET /api/dashboard?facilityId=RWC%20Floor%202&range=today
```

The first request gives the `id` for each facility with data. Use this ID in the second request. The second request requires `facilityId`. The `range` can be `today` (from local midnight), `24h`, or `7d`. The default is `today`.

| Field | Contents |
| --- | --- |
| `current` | Latest count, capacity percentage, closed status, and source time. |
| `comparison` | Comparison with the historical period. A closed reading gives `INSUFFICIENT_DATA`. |
| `freshness` | Collection time, age, and stale status. |
| `today` | Minimum, maximum, average, and peak time from open readings since local midnight. If there are none, these values are null. |
| `measurements` | Up to 2,500 of the latest raw open and closed readings in the requested period, from earliest to latest source time. |
| `typicalDay` | Historical mean and quartiles for the current local weekday. |
| `recommendedVisitWindows` | Up to three visit periods that start at or after the request time. See [occupancy calculations](occupancy-analysis.md#individual-facility-api). |

The API returns HTTP 400 for a missing or invalid parameter. It returns HTTP 404 for a facility with no readings.
