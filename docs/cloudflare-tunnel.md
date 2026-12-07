# Cloudflare Tunnel

Use a tunnel to give remote access to the app on a Cloudflare hostname. Run the tunnel connector on the same Linux server as the app.

## Prerequisites

- A domain in Cloudflare.
- Permission to create a tunnel and publish a route.
- An active app. See [Linux operations](linux-deployment.md).

## Publish a route

Use the [Cloudflare tunnel procedure](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/get-started/create-remote-tunnel/) with these settings.

| Setting | Value |
| --- | --- |
| Connector installation | A service on the app server. |
| Route type | Published application. |
| Hostname | The public name for the dashboard. |
| Service URL | `http://127.0.0.1:8080`. If you set a different `APP_PORT`, use that port. |

Open the dashboard at the HTTPS hostname.

The route gives access to the dashboard and its API. To limit access to approved users, use Cloudflare Access. Keep the tunnel token out of version control.

If the dashboard is unavailable, make sure that the app accepts requests on the server. Then examine the connector status.

```sh
curl -i http://127.0.0.1:8080/actuator/health/liveness
sudo systemctl status cloudflared
```
