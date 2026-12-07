# Occupancy Collector

The collector sends an HTTP request to the occupancy endpoint. It uses `locationName` as the facility ID and converts source times to UTC.

The collector validates the readings and stores them in one database transaction. A count of zero is permitted. The facility ID and source time together identify a unique reading.

The scheduler waits 30 seconds by default before the first collection. After each collection ends, it waits for the configured interval. After a restart, it uses the last stored collection time to keep the same minimum interval.

If an HTTP request fails, the collector adds no readings. The next request occurs at the next scheduled time. At 03:00 UTC each day, the cleanup task deletes readings with collection times before the retention limit.

## Configuration

| Environment variable | Default | Function |
| --- | --- | --- |
| `OCCUPANCY_API_URL` | Required | Full source endpoint URL. |
| `OCCUPANCY_SOURCE_ZONE` | `America/New_York` | Time zone for source times without an offset and for dashboard dates. |
| `OCCUPANCY_CONNECT_TIMEOUT` | `5s` | Connection time limit. |
| `OCCUPANCY_READ_TIMEOUT` | `10s` | Response read time limit. |
| `OCCUPANCY_INITIAL_DELAY` | `30s` | Interval before the first collection. |
| `OCCUPANCY_POLL_DELAY` | `5m` | Interval after a collection ends. The minimum is five minutes. |
| `OCCUPANCY_RETENTION` | `730d` | Time to keep readings. |
| `OCCUPANCY_STALE_AFTER` | `30m` | Maximum age of a current reading. See [health checks](health.md) for the readiness rule. |
| `OCCUPANCY_BASELINE_LOOKBACK` | `56d` | Period for floor trends and historical comparisons. |
| `OCCUPANCY_BASELINE_MINIMUM_DAYS` | `3` | Minimum number of dates for an estimate. |
| `OCCUPANCY_GYM_FLOOR_IDS` | Empty | Comma-separated IDs for the whole-gym total. See the [floor selection rules](dashboard-api.md#floor-selection). |

Use Spring Boot time values such as `30s`, `5m`, and `2h`.

For Compose, use the variables in [`.env.example`](../.env.example). Add other overrides to the `app` service environment in [`compose.yaml`](../compose.yaml).

To start the app with Java, set `DB_PASSWORD`. Set `DATABASE_URL` and `DB_USERNAME` if the defaults are different from your database configuration.

| Variable | Default |
| --- | --- |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/gym_occupancy` |
| `DB_USERNAME` | `gym_occupancy` |

Keep database passwords and occupancy endpoint credentials out of version control.
