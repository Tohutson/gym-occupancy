# Health Checks

| Request | Check |
| --- | --- |
| `GET /actuator/health/liveness` | The web app can accept requests. |
| `GET /actuator/health/readiness` | App readiness, database connection, and age of the last stored reading. |

If the checks pass, the endpoint returns HTTP 200 with `UP`. Readiness returns HTTP 503 with `DOWN` if PostgreSQL is unavailable or the last stored reading exceeds the age limit. It also returns `DOWN` before the collector stores the first reading. The response gives one status for all checks.

Set `OCCUPANCY_STALE_AFTER` to change the age limit. The default is 30 minutes. Readiness uses the time the collector stored the reading. The live floor display uses the source time.

Docker uses readiness for the app container health check. If a check fails, see [Linux operations](linux-deployment.md#find-the-cause-of-a-failure).
