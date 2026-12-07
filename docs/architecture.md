# Application Structure

Spring Boot starts the collector, handles HTTP requests, and serves the React dashboard. PostgreSQL stores the occupancy readings.

```text
Occupancy endpoint -> Collector -> PostgreSQL
                                       |
Browser <--------- Spring Boot dashboard API
```

| Path | Contents |
| --- | --- |
| `frontend/src/dashboard/` | Dashboard views, charts, and navigation. |
| `frontend/src/api/` | Dashboard API requests. |
| `src/main/java/com/treyhutson/gym_occupancy/` | Collector, dashboard API, analysis, health, and database access. |
| `src/main/resources/db/migration/` | Flyway database migrations. |
| `src/test/` | Backend tests. |

Flyway applies the database migrations at startup. Hibernate validates the schema. Add a numbered Flyway migration to change the schema.

The Docker build puts the React files in the Spring Boot JAR. In this build, the web page and the API use the same protocol, hostname, and port.

For local frontend work, see [the development commands](../README.md#development-and-tests). Set `VITE_API_BASE_URL` in the frontend environment to use a different API origin. The frontend also accepts `REACT_APP_API_BASE_URL`.
