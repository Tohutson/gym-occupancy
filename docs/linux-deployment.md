# Linux Operations

Complete the [Compose setup](../README.md#start-the-app) on a Linux server. The server needs outbound HTTPS for image downloads and access to the occupancy endpoint.

Compose publishes the app on `127.0.0.1` only. For remote access, use a local reverse proxy or [Cloudflare Tunnel](cloudflare-tunnel.md).

## Update the app

Use the existing repository directory and Compose project. Make sure that the branch is `main` and that `git status --short` gives no output.

1. Make a [database backup](#back-up-the-database).
2. Tag the image from the current app container for rollback.

   ```sh
   rollback_image="gym-occupancy-rollback:$(date -u +%Y%m%dT%H%M%SZ)"
   docker image tag "$(docker inspect --format '{{.Image}}' "$(docker compose ps -q app)")" "$rollback_image"
   printf '%s\n' "$rollback_image"
   ```

3. Record the tag.
4. Run the update commands.

   ```sh
   git pull --ff-only origin main &&
     docker compose config --quiet &&
     docker compose build --pull app &&
     docker compose up -d --no-deps --no-build --pull never --wait --wait-timeout 180 app
   ```

5. Open the dashboard.
6. Make sure that [readiness](health.md) returns `UP`.

The app continues to run during the build. Replacing its container can cause a short interruption. The database container continues to run.

## Roll back the app

For an app failure with an intact database, use the saved image. Set `rollback_image` to the tag from the update procedure. Run these commands from the repository directory.

```sh
rollback_file=$(mktemp)
printf 'services:\n  app:\n    image: %s\n' "$rollback_image" > "$rollback_file"
docker compose -f compose.yaml -f "$rollback_file" up -d --no-deps --no-build --pull never --force-recreate app
```

Make sure that [readiness](health.md) returns `UP`. Keep the database backup for data recovery.

## Back up the database

Run this command from the repository directory. Use a new file name for each backup. The example writes the dump to the parent directory.

```sh
docker compose exec -T database pg_dump -U gym_occupancy -d gym_occupancy -Fc > ../gym-occupancy.dump
```

Keep a copy on a different storage system. Do a test restore in a different database.

## Restore the database

The restore replaces the database objects and data that are in the dump.

1. Run `docker compose stop app`.
2. Make a backup of the current database in a different file.
3. Run the restore from the repository directory.

   ```sh
   docker compose exec -T database pg_restore --single-transaction --clean --if-exists -U gym_occupancy -d gym_occupancy < ../gym-occupancy.dump
   ```

4. After the restore succeeds, run `docker compose start app`.
5. Make sure that the [readiness endpoint](health.md) returns `UP`.

## Find the cause of a failure

Run these commands. Change `8080` if you set a different `APP_PORT`.

```sh
docker compose ps
curl -i http://127.0.0.1:8080/actuator/health/liveness
curl -i http://127.0.0.1:8080/actuator/health/readiness
docker compose logs --tail=200 app database
```

If collection fails, make sure that `OCCUPANCY_API_URL` in `.env` is correct. Make sure that the server can connect to the endpoint. If PostgreSQL fails, make sure that the server has available disk space.
