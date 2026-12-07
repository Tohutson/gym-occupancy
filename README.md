# Gym Occupancy Tracker

Gym Occupancy Tracker collects occupancy counts for the University of Pittsburgh Recreation and Wellness Center. The dashboard shows whole-gym occupancy, the status of each floor, and trends by floor and weekday.

## Start the app

Install Docker Engine and Docker Compose v2. Open a terminal in the repository directory.

1. Run `cp .env.example .env`.
2. Set `POSTGRES_PASSWORD` in `.env` to a long, random password.
3. Set `OCCUPANCY_API_URL` in `.env` to the full occupancy endpoint URL.
4. Run `docker compose up --build -d`.
5. Open `http://localhost:8080`.

Use `APP_PORT` in `.env` to change the host port. See [health checks](docs/health.md) for the readiness status.

To stop the app, run `docker compose down`. This command keeps the database volume.

## Development and tests

Use Java 25 LTS and the Maven wrapper for the backend. Use one of these Node.js versions.

- Version 22.22.2 through the end of the 22 series.
- Version 24.15.0 through the end of the 24 series.
- Version 26 or higher.

Run the backend tests.

```sh
./mvnw test
```

Install the frontend dependencies. Run the frontend tests. Build the frontend.

```sh
npm --prefix frontend ci
npm --prefix frontend test
npm --prefix frontend run build
```

For frontend development, run `npm --prefix frontend run dev`. Open `http://localhost:3000`. Vite sends API requests to `http://localhost:8080` by default.

## Documentation

- [Use the dashboard](docs/dashboard.md)
- [Configure the collector](docs/collector.md)
- [Use the dashboard API](docs/dashboard-api.md)
- [Occupancy calculations](docs/occupancy-analysis.md)
- [Application structure](docs/architecture.md)
- [Health checks](docs/health.md)
- [Operate the app on Linux](docs/linux-deployment.md)
- [Publish the app with Cloudflare Tunnel](docs/cloudflare-tunnel.md)
