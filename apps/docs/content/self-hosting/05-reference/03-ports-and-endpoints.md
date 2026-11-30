---
title: Ports and endpoints
description: The ports a server the metis CLI runs uses, the outbound access it needs, the app's operator-facing addresses, and what live inbox updates need from a proxy.
---

## Ports on the server

On a server the `metis` CLI runs:

| Port              | Service                                                        | Reachable from                                                      |
| ----------------- | -------------------------------------------------------------- | ------------------------------------------------------------------- |
| `80` TCP          | Caddy, for HTTP and certificate checks                         | The internet, once a domain is set                                  |
| `443` TCP and UDP | Caddy, for HTTPS and HTTP/3                                    | The internet, once a domain is set                                  |
| `3000` TCP        | The app. Change it with `metis setup --app-port`.              | `127.0.0.1` only. Reach it through Caddy or an SSH tunnel           |
| Two random ports  | The database server (sqld): its admin access and its HTTP port | `127.0.0.1` only. The admin access is protected by `SQLD_ADMIN_KEY` |
| A random port     | Object storage, when it is on                                  | `127.0.0.1` only                                                    |
| A random port     | The Resend gateway's own database server, when it is on        | `127.0.0.1` only                                                    |

The updater publishes no port. The app reaches it through a local socket file. The Resend gateway on the server publishes no port either: Caddy serves it.

Caddy serves these public addresses:

- Your domain, such as `mail.example.com`.
- `resend.` followed by your domain, such as `resend.mail.example.com`, for the Resend gateway (or the address you chose with `--host`).
- `storage.` followed by your domain, such as `storage.mail.example.com`, for object storage with `--direct`.

A Resend gateway you run yourself listens on port `8787` by default (`PORT`). An Amazon SES gateway has no port: it runs on AWS Lambda and you reach it on its function URL.

## Outbound access

| Host                                                          | Why                                                                                            |
| ------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| `sh.trymetis.email`                                           | The `metis` CLI, the details and notes of each release, and the mail gateway packages          |
| `ghcr.io`                                                     | The Metis Suite images, the list of releases and the database server image                     |
| Docker Hub                                                    | The Redis (Valkey), object storage (RustFS) and Caddy images                                   |
| `gcr.io`                                                      | The base image of the updater, when it runs as a container                                     |
| `download.docker.com` and your distribution's package mirrors | Installing Docker, when the CLI does it                                                        |
| `https://1.1.1.1/cdn-cgi/trace`                               | Finding the server's public IPv4 address, for DNS records                                      |
| `raw.githubusercontent.com`                                   | Files the mail gateway commands need                                                           |
| The Cloudflare, Resend, AWS and Google APIs                   | The `metis` commands that set those up                                                         |
| Your providers and servers                                    | Google, Microsoft, Zoho, and every server in your lists                                        |
| Your AI, email and other services                             | Your LLM provider, Resend or SMTP, Redis, and your phishing detection backend, if you use them |

## Endpoints

| Address                               | Method  | What it is                                                                                                                                                                                                                                                                                                                                                   |
| ------------------------------------- | ------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `/setup`                              | Browser | Creates the owner account with the setup code, for the `METIS_OWNER_EMAIL` address only. Works only while no account has that address.                                                                                                                                                                                                                       |
| `/dashboard`                          | Browser | The owner dashboard. Only the owner, admins and observers can open it. For everyone else, it does not exist. See [Instance roles](/self-hosting/operate/owner-dashboard#instance-roles).                                                                                                                                                                     |
| `/invite/accept`                      | Browser | The page every invite email links to. It lets the invited person accept or decline, or create their account. See [How invites work](/guide/account/invite-people).                                                                                                                                                                                           |
| `/api/livez`                          | `GET`   | `200` while the app serves requests. No sign-in needed.                                                                                                                                                                                                                                                                                                      |
| `/api/readyz`                         | `GET`   | `200` when the settings loaded and both databases answer, `503` otherwise. No sign-in needed.                                                                                                                                                                                                                                                                |
| `/api/workflows/tick`                 | `POST`  | Runs one round of background work, under the `cron` runner. Needs the `X-Metis-Secret` header. Answers `404` under other runners, and `503` in maintenance mode.                                                                                                                                                                                             |
| Paths under `/api/inbound/`           | `POST`  | Receives workflow webhook requests and change notifications (push) from Google Calendar, Google Drive and Microsoft. Needs no sign-in. A webhook request proves itself with the workflow's secret or signature. Must be reachable from the internet for webhooks and push. See [Background work](/self-hosting/configure/background-work#webhooks-and-push). |
| `/api/connections/google/callback`    | Browser | The Google redirect URI.                                                                                                                                                                                                                                                                                                                                     |
| `/api/connections/microsoft/callback` | Browser | The Microsoft redirect URI.                                                                                                                                                                                                                                                                                                                                  |
| `/api/connections/zoho/callback`      | Browser | The Zoho redirect URI.                                                                                                                                                                                                                                                                                                                                       |

In maintenance mode, a browser that opens a page gets the maintenance page with the status `200`, and every other request gets `503` with a short JSON answer. `/api/livez`, `/api/readyz`, `/favicon.ico`, `/icon.svg`, `/apple-icon.png` and the app's built script, style and font files answer as usual. See [Maintenance mode](/self-hosting/reference/environment-variables#maintenance-mode).

On a server the `metis` CLI runs with a domain, the CLI's own maintenance (during an upgrade, an undo, `sudo metis db export` or `sudo metis db move`) works differently. The app and the workers are stopped, and Caddy answers every address on your domain with `503`, `/api/livez` and `/api/readyz` included, until the app answers again. A browser that opens or reloads a page gets a plain maintenance page. Every other request gets a short JSON answer, including a form submitted from a tab that is already open and the app's own requests from that tab. Nothing answers on `127.0.0.1:3000` while the app is stopped. Caddy still passes requests on to the Resend gateway and storage addresses, although an export stops the Resend gateway while it runs. See [Health checks](/self-hosting/operate/health-checks#during-an-upgrade-undo-export-or-move).

See [Health checks](/self-hosting/operate/health-checks) and [Background work](/self-hosting/configure/background-work).

## Live inbox updates

The inbox widget of the Android app keeps a connection to the app open, one for each mailbox its widgets show. Over it, the app tells the widget that an inbox changed, and the widget then loads the inbox again. The connection carries no mail. For what users see, see [Inbox widget](/guide/apps/mobile-app#inbox-widget).

How long the connections stay open depends on a setting in the Android app, **New mail notifications**:

| **New mail notifications** on the phone | The connections are open             |
| --------------------------------------- | ------------------------------------ |
| Off (the default)                       | Only while the phone's screen is on  |
| On                                      | Also while the phone's screen is off |

Each user chooses this on their own phone. You cannot set it from the server. The notifications come from the same widget updates, so everything in this section applies to them too. See [New mail notifications](/guide/apps/mobile-app#new-mail-notifications).

There is nothing to turn on: no environment variable, dashboard setting, port or `metis` command. The connection is an ordinary HTTPS request to the app's address, answered as a stream:

| Fact                                  | Value                                                                                         |
| ------------------------------------- | --------------------------------------------------------------------------------------------- |
| Response type                         | `text/event-stream`, with `Cache-Control: no-cache, no-transform` and `X-Accel-Buffering: no` |
| Keep-alive while nothing changes      | A comment line every 20 seconds                                                               |
| The phone gives up on a silent stream | After 50 seconds. It then tries again, waiting longer each time, up to 5 minutes.             |
| Longest connection                    | 30 minutes. The app then ends it, and the phone connects again.                               |
| Connections for each person           | 8 at a time. One more ends that person's oldest.                                              |

Plan for these:

- **A proxy in front of the app must not buffer these responses.** A reverse proxy, load balancer or CDN that you run in front of the app must pass each `text/event-stream` response on as it arrives. If it holds the response back, the phone gets nothing, gives up after 50 seconds and tries again later. Live updates then never arrive. The widget updates only on Android's own schedule, about every 30 minutes, and when the user opens the app. New mail notifications come only at those times too. nginx honors `X-Accel-Buffering: no`. The Caddy that `metis domain` adds needs no change.
- **Idle timeouts.** The keep-alive every 20 seconds keeps a quiet connection alive through a proxy whose idle timeout is longer than that. Set the proxy's idle timeout above 20 seconds. If a proxy still cuts connections, the phone connects again on its own, but it can wait longer before each new try, up to 5 minutes. Live updates then arrive late.
- **One more connection to each IMAP server.** For each IMAP mailbox that a widget follows, the app holds one more connection to that mailbox's IMAP server, beside the one it uses for normal mail. Count it on a mail server that limits connections for each user or address. A widget that shows every mailbox of a workspace follows up to 25 of them. The app closes the connection when no widget follows the mailbox. With **New mail notifications** off, that includes the time the phone's screen is off. With it on, the widget keeps following the mailbox while the screen is off, so plan for this connection to be open all the time.
- **An older server release has no live updates.** Against it, the widget updates only on Android's schedule and when the user opens the app, and new mail notifications come only at those times. A tap on a message in the widget, or on a new mail notification, opens the inbox instead of the message. Upgrade the server to get both. See [Upgrade and undo](/self-hosting/operate/upgrade-and-undo).

## Images

Every server release publishes these images to `ghcr.io/trymetis/metis`, beside rolling `latest` tags. For release `1.2.3`, the tags are:

| Tag               | What it is                                         |
| ----------------- | -------------------------------------------------- |
| `1.2.3`           | The app                                            |
| `1.2.3-preflight` | The check that runs before the app on every deploy |
| `1.2.3-worker`    | The background worker, for the `bullmq` runner     |

Each Resend gateway release publishes the Resend gateway image, `ghcr.io/trymetis/metis-gateway-resend`. The gateway has its own releases, separate from server releases. The image is tagged with the gateway release, such as `0.1.0`, and `latest` follows the newest release that is not a pre-release. See [Set up the Resend gateway](/self-hosting/mail-gateways/resend#the-gateway-image).
