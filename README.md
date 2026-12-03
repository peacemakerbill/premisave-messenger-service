<div align="center">

<img src="docs/assets/banner.svg" alt="Premisave Messenger: chat, presence and calls for the Premisave platform" width="100%"/>

<br/>

[![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot 4.1](https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![MongoDB Spring Data](https://img.shields.io/badge/MongoDB-Spring_Data-47A248?style=for-the-badge&logo=mongodb&logoColor=white)](https://www.mongodb.com)
[![Redis Pub%2FSub](https://img.shields.io/badge/Redis-Pub%2FSub-DC382D?style=for-the-badge&logo=redis&logoColor=white)](https://redis.io)
[![STOMP WebSocket](https://img.shields.io/badge/STOMP-WebSocket-0E9AA7?style=for-the-badge&logo=websocket&logoColor=white)](https://stomp.github.io)

![LiveKit Calls](https://img.shields.io/badge/LiveKit-Calls-0E3B2F?style=flat-square)
![Maven Wrapper](https://img.shields.io/badge/Maven-Wrapper-C71A36?style=flat-square&logo=apachemaven&logoColor=white)
![License Proprietary](https://img.shields.io/badge/License-Proprietary-C0392B?style=flat-square)

[![Last commit](https://img.shields.io/github/last-commit/peacemakerbill/premisave-messenger-service?style=flat-square&color=14493B)](https://github.com/peacemakerbill/premisave-messenger-service/commits/main)
[![Stars](https://img.shields.io/github/stars/peacemakerbill/premisave-messenger-service?style=flat-square&color=14493B)](https://github.com/peacemakerbill/premisave-messenger-service/stargazers)
[![Issues](https://img.shields.io/github/issues/peacemakerbill/premisave-messenger-service?style=flat-square&color=14493B)](https://github.com/peacemakerbill/premisave-messenger-service/issues)
[![Frontend](https://img.shields.io/badge/frontend-premisave__flutter__frontend-0E3B2F?style=flat-square&logo=flutter&logoColor=E3A72F)](https://github.com/peacemakerbill/premisave_flutter_frontend)

**[Quick start](#quick-start)** &nbsp;|&nbsp; **[Where it sits](#where-it-sits)** &nbsp;|&nbsp; **[Flutter app](#connected-to-the-flutter-app)** &nbsp;|&nbsp; **[Architecture](#architecture)** &nbsp;|&nbsp; **[Real-time delivery](#how-real-time-delivery-works)** &nbsp;|&nbsp; **[Calls](#calls-and-recordings)** &nbsp;|&nbsp; **[API reference](#api-reference)** &nbsp;|&nbsp; **[Troubleshooting](#troubleshooting)**

</div>

<img src="docs/assets/divider.svg" alt="" width="100%"/>

> **If this saves you time building real-time chat with Spring and STOMP, please star the repo.** It helps other developers find a working, horizontally-scalable reference implementation.

> **Disclaimer.** This is an independent, community-built project shared as a portfolio and reference implementation. It is not affiliated with or endorsed by any third party mentioned here. Always follow your own provider's current documentation for production credentials and go-live requirements.

## Contents

- [What is this?](#what-is-this)
- [Features](#features)
- [Architecture](#architecture)
- [How real-time delivery works](#how-real-time-delivery-works)
- [How presence tracking works](#how-presence-tracking-works)
- [Calls and recordings](#calls-and-recordings)
- [Quick start](#quick-start)
- [Run it with Docker and deploy it](#run-it-with-docker-and-deploy-it)
- [Where it sits](#where-it-sits)
- [Connected to the Flutter app](#connected-to-the-flutter-app)
- [Configuration reference](#configuration-reference)
- [API reference](#api-reference)
- [WebSocket destinations reference](#websocket-destinations-reference)
- [Testing with the browser chat client](#testing-with-the-browser-chat-client)
- [Data model](#data-model)
- [Scaling and production readiness](#scaling-and-production-readiness)
- [Security notes](#security-notes)
- [Project structure](#project-structure)
- [Troubleshooting](#troubleshooting)
- [Roadmap ideas](#roadmap-ideas)
- [Contributing](#contributing)
- [Author](#author)

<img src="docs/assets/divider.svg" alt="" width="100%"/>

## What is this?

**Premisave Messenger Service** is the real-time communication layer of the Premisave platform: a Java Spring Boot microservice that gives every user private 1:1 chats and groups, with the kind of live feedback people expect from modern messaging apps — delivered correctly, whether the app is running as one instance or many.

Real-time messaging looks simple until you actually run more than one instance behind a load balancer. A naive WebSocket setup silently drops messages the moment sender and recipient land on different server instances, because each instance's in-memory broker only knows about its own connections. This service is built around solving that specific problem from the start, rather than discovering it in production:

- every message, presence change, typing indicator, delivery confirmation, and read receipt is relayed through **Redis pub/sub**, so any instance can deliver to any connected user, regardless of which instance actually handled the request,
- presence (online/offline) is tracked with a **Redis-backed session counter per user**, so closing one of several open tabs or devices doesn't incorrectly show a user as offline,
- WebSocket identity is resolved to the user's **real account ID** (not the JWT's email subject) at connect time, and carried consistently through every downstream operation — message routing, presence keys, and enrichment calls all agree on the same identifier.

It was built as a sibling service to `auth-service` (which owns user identity and profiles) — this service owns chats, messages, groups, media, and presence, and calls out to `auth-service` for anything identity-related rather than duplicating user data.

## Features

| | |
|---|---|
| **Real-time 1:1 and group messaging** | STOMP over raw WebSocket (`/ws-messenger`), no SockJS — connects directly from any standard STOMP client. |
| **Horizontally scalable by design** | Redis pub/sub relay means running multiple instances behind a load balancer delivers correctly, not just "usually." |
| **Live presence with multi-device support** | Online/offline tracked via a Redis session counter — a user only shows offline once their *last* connected session disconnects. |
| **Last seen** | Persisted per user, surfaced automatically in chat list responses. |
| **Typing indicators** | Real-time, Redis-relayed, delivered to the specific recipient. |
| **Live delivery confirmation** | The sender gets a real-time push (`/queue/delivery-status`) confirming their own message was delivered — separate from the incoming-message queue. |
| **Live read receipts** | Pushed to the sender the moment a recipient marks a message read, including which chat it belongs to. |
| **Chat list enrichment** | `GET /api/chats` returns full profile objects (name, email, profile picture, online status, last seen) for both the other participant *and* the caller — no extra round trip needed. |
| **Self-chat prevention** | Explicit validation blocks creating a chat with yourself, with a clear structured error. |
| **New-vs-existing chat signaling** | `POST /api/chats/private` returns `201` with a "created" message for a new chat, `200` with an "already exists" message when reusing one — plus a `newlyCreated` boolean for programmatic checks. |
| **Self-healing chat data** | If a chat's participant data was ever stored inconsistently (e.g. from an earlier bug), it's detected and corrected automatically the next time that chat is accessed. |
| **Group chats** | Create, add/remove members (single or bulk), promote/demote admins, transfer ownership, group photo, leave group. |
| **Group invite links and QR codes** | Owners and admins make a link (and a QR code that holds it) that anyone signed in can use to join the group. A link can expire after a set time or after a set number of joins, and can be revoked at any time. One working link per group: making a new one revokes the old one. |
| **Notifications** | When something happens to you in a group (made an admin, made the owner, demoted, added, removed) you get a stored notification that waits in your list if you were offline, a live push on `/user/queue/notifications`, and an email. Emails go through auth-service, so set `INTERNAL_API_KEY` to the same value as its `API_KEY`. Nothing is sent to the person who did the action. |
| **Audio and video calls** | One to one and group calls (voice or video), screen sharing, a chat inside the call, adding people during a call, raise hand and reactions, host controls (mute, remove, lock, co-hosts), call links, and call history with missed calls. The media runs on a self-hosted [LiveKit](https://livekit.io) server; this service signs the join tokens, rings people and keeps the call records. See [docs/CALLS.md](docs/CALLS.md). |
| **Call recording** | A host or co-host records a call. The recorder (LiveKit Egress) writes an MP4 to a folder on the server or to a mounted network share, and everyone who was in the call can watch it afterwards. An administrator switches recording on or off for everyone (`/api/call-settings`) and sees whether the storage is ready, how much space is free and where the videos are. See [Calls and recordings](#calls-and-recordings). |
| **Docker and deploy files** | One image for development, staging and production, with ready files for Docker Compose, Coolify, Render, Heroku, Fly.io and Railway. See [Run it with Docker and deploy it](#run-it-with-docker-and-deploy-it). |
| **Tagging** | Type `@` to tag someone, or `@all` to tag everyone in a group (groups only). Private chats can tag the other person. The picker shows each person's name, username and email. A tagged person gets a stored notification (`MENTIONED`, or `MENTIONED_ALL` for `@all`), a live push, and an email with an `@` badge that opens the chat. Emails are limited to one per person and chat every few minutes, and `@all` in a very large group is in-app only. Editing a message only notifies people who were newly tagged. |
| **File attachments** | Send images, video, audio, documents and any other file type in a chat. Upload first (`POST /api/attachments`), then send a message carrying the `attachmentId`, over REST or WebSocket. Stored on local disk or a mounted network share, downloaded through expiring signed links with range support. |
| **Storage from the dashboard** | The `.env` file sets where files go when the service starts. An administrator can also choose the folder or network share for chat files, and the folder and free-space limit for call recordings, from the apps (Messenger settings, Storage). Once saved, the dashboard wins and the `.env` values are the starting point; "Reset to .env" goes back. Folders must be inside the roots in `STORAGE_ALLOWED_ROOTS`, files saved earlier keep opening, and each setting can be tried before it is saved. See [Storage from the dashboard](#storage-from-the-dashboard). |
| **Public media** | Group photos and `/api/media/upload` files use the same storage and are served without a token from `/api/media/files/...`. |
| **Statuses** | Post text, photo, video or audio statuses that your followers can watch until they disappear. You choose how long each stays, up to `STATUS_MAX_HOURS` (24 by default). Followers can view, like, react and comment; the owner sees views, likes, reactions and comments, and can delete. Disappeared statuses move to the owner's past statuses and stay, with everything people did on them, until the owner deletes them. |
| **Structured downstream error handling** | A dependency being unavailable (e.g. `auth-service` down) returns a clean `503` naming which service failed, in a structured `details` field — not a raw stack trace. |
| **Production observability** | Prometheus metrics, Kubernetes-style health/liveness/readiness/startup probes, structured logging. |
| **Redis-backed caching** | Chat access, user profiles, and group data cached with tuned per-purpose TTLs. |
| **JWT authentication** | Shared secret with `auth-service`; both REST and WebSocket (STOMP `CONNECT` header) are authenticated the same way. |

## Architecture

<p align="center">
  <img src="docs/assets/architecture.svg" alt="The messenger sits between the Flutter and browser clients and MongoDB, Redis, auth-service, file storage and LiveKit" width="100%" />
</p>

**Design choices**

- **Identity lives in `auth-service`; this service only stores a real user ID and, where useful, a cached email/name.** No password or credential data is ever duplicated here.
- **The Redis relay is the delivery backbone, not an optimization.** Every cross-user push — messages, presence, typing, delivery status, read receipts — goes through it, so the service behaves identically whether you run one instance or ten.
- **WebSocket authentication resolves the real account ID once, at connect time**, via `auth-service`'s `/profile/me`, and carries both the ID and the original JWT together on the STOMP session's `Principal` for the life of that connection — downstream enrichment calls reuse the real token instead of fabricating one.

## How real-time delivery works

<p align="center">
  <img src="docs/assets/realtime.svg" alt="A message goes from Ana to a messenger copy, through Redis to every copy, and the copy holding Ben delivers it" width="100%" />
</p>

<details>
<summary>The same flow as a Mermaid diagram</summary>

```mermaid
sequenceDiagram
    autonumber
    participant A as User A (any instance)
    participant MS as Messenger Service
    participant R as Redis (pub/sub relay)
    participant MSB as Messenger Service (any instance)
    participant B as User B (wherever connected)

    A->>MS: SEND /app/chat.sendMessage
    MS->>MS: Persist message, validate chat access
    MS->>R: Publish envelope {userId: B, destination, payload}
    R-->>MS: Also delivered back to publisher's own instance
    R-->>MSB: Delivered to every subscribed instance
    MSB->>MSB: Attempt local delivery via SimpMessagingTemplate
    Note over MSB,B: Only the instance actually holding<br/>B's session succeeds - others no-op
    MSB->>B: MESSAGE frame on /user/queue/messages
    MS-->>A: DELIVERY STATUS on /user/queue/delivery-status
```

</details>

This same relay pattern covers typing indicators (`/queue/typing`), read receipts (`/queue/read-receipts`), and presence changes (`/topic/presence` — a topic-wide broadcast rather than a single-user push, using the same envelope with no target user).

## How presence tracking works

<p align="center">
  <img src="docs/assets/presence.svg" alt="A person is online from the first connected session to the last, and only the first and last change are broadcast" width="100%" />
</p>

<details>
<summary>The same flow as a Mermaid diagram</summary>

```mermaid
flowchart TD
    A[Client opens WebSocket] --> B[Resolve real user ID via auth-service]
    B --> C[INCR presence:sessions:userId in Redis]
    C --> D{Count == 1?}
    D -- Yes, first session --> E[Mark online, broadcast to /topic/presence]
    D -- No, already connected elsewhere --> F[Stay online silently, no broadcast]

    G[Client disconnects] --> H[DECR presence:sessions:userId in Redis]
    H --> I{Count <= 0?}
    I -- Yes, last session gone --> J[Mark offline, broadcast to /topic/presence]
    I -- No, other sessions remain --> K[Stay online silently, no broadcast]
```

</details>

Because the session counter lives in Redis rather than in-instance memory, this is correct even when a user's two tabs, or two devices, happen to connect to different instances behind a load balancer.

## Calls and recordings

<p align="center">
  <img src="docs/assets/calls.svg" alt="The host starts a call, the messenger signs tokens, audio and video go to LiveKit, the recorder writes a file to storage and the messenger plays it back" width="100%" />
</p>

The messenger never carries audio or video. It signs the join tokens, rings people, keeps the call records and the chat inside the call, and starts and stops the recorder. The media runs on a [LiveKit](https://livekit.io) server (see `deploy/livekit/`), and recording uses LiveKit Egress next to it. [Set up and run LiveKit](#set-up-and-run-livekit) below has the steps, and [docs/CALLS.md](docs/CALLS.md) has the details.

**Recording**

- A host or co-host starts and stops it. Everyone in the call sees a red "Recording" sign while it runs.
- When it stops, the video appears under the call in the history. Anyone who was in the call can watch or download it through a signed link (`playUrl`) that supports seeking.
- An administrator can switch recording off for everyone. While it is off, the apps hide it completely and `GET /api/calls/{id}/recordings` returns an empty list.

**Where the videos are kept**

| `CALLS_RECORDINGS_MODE` | The videos go to | Use it when |
|---|---|---|
| `LOCAL` (default) | `CALLS_RECORDINGS_DIR` on the server | One server, or a disk you manage yourself |
| `NETWORK` | A share (NAS, NFS, SMB) that the operating system has already mounted at `CALLS_RECORDINGS_NETWORK_MOUNT_PATH` | Several copies of the service, or a server with little disk |

The LiveKit recorder must write to the same folder the messenger reads. In `deploy/livekit/docker-compose.yml` that folder is `CALLS_RECORDINGS_HOST_DIR` on the host, mounted at `/out` in the recorder container.

Before it starts a recording the service checks that the folder is there, that it is on a mounted network share when `NETWORK` is set (`CALLS_RECORDINGS_NETWORK_REQUIRE_MOUNT=true`), and that at least `CALLS_RECORDINGS_MIN_FREE_MB` (500) are free. If not, starting is refused with `503 Recording storage is not available right now` instead of losing the video. Mount the share before you start the recorder, because the recorder container is not covered by that check.

**Call settings**

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/call-settings` | `{ recordingEnabled, canManage, storageMode, storageReady }` for everyone. An administrator also gets `storageLocation`, `storageProblem` and `storageFreeMb` |
| `PUT` | `/api/call-settings/recording` | Administrators only: `{ "enabled": true \| false }` switches recording for everyone |

In the Flutter app the switch is under Messenger settings, then Calls, for administrators (and in the admin area, Call settings). In the browser client it is under Settings, Calls.

### Storage from the dashboard

Where files are kept can be set in two places that work together.

1. **The `.env` file** is the starting value. It is read when the service starts.
2. **The admin dashboard** (Flutter app: Settings, then Storage; browser client: Settings, Storage) saves values in this service's own MongoDB (collection `storage_settings`). Once something is saved there, it wins over the `.env` value. **Reset to .env** deletes the saved value and the `.env` value applies again.

What an administrator can set:

| Setting | Dashboard can change | Stays in `.env` |
|---|---|---|
| Chat files, group photos, statuses | Mode (`LOCAL` or `NETWORK`), the folder, the mount path, the folder in the share, "refuse if it is not a real network share" | `STORAGE_ALLOWED_ROOTS`, signing secret, size limits |
| Call recordings | A folder inside the recorder's folder, and the free-space limit in MB | The recorder's own folder (`CALLS_RECORDINGS_HOST_DIR`, fixed by Docker), mode and mount path |

Safety rules, always on:

- **The folder picker shows only the allowed roots.** The app's folder button starts at the list of allowed roots (and the recorder's folder for recordings) and cannot open anything else. If it offers too little, widen `STORAGE_ALLOWED_ROOTS` in `.env`, for example `STORAGE_ALLOWED_ROOTS=/home/you/file-storage,/mnt`, and restart the messenger. Everything inside a listed folder is open to administrators, so list the narrowest folders that do the job and never `/` or a whole home folder.
- **Only inside allowed roots.** Folders must be full paths inside one of `STORAGE_ALLOWED_ROOTS` (comma separated). When it is blank, the allowed roots are `STORAGE_ROOT` and `STORAGE_NETWORK_MOUNT_PATH` themselves. `..`, links that lead outside the roots and odd characters are refused, and nothing is created outside a root.
- **Try before saving.** "Try it" creates the folder, writes a small test file, deletes it, and says whether it worked and how much space is free. A save does the same and is refused if the folder does not work.
- **A network share must be mounted.** In `NETWORK` mode the mount path must really be on a network file system (cifs, nfs and so on) unless the administrator turns that check off. The service never mounts anything itself.
- **Old files keep working.** Each folder used before is remembered (the last 20) and searched when a file is not in the current one, and so is the `.env` folder. Nothing is copied or moved. Only new files go to the new folder.
- **A saved folder that is no longer inside the allowed roots is ignored** (with a warning in the log) and the `.env` value is used, so editing `STORAGE_ALLOWED_ROOTS` can never leave the service writing somewhere it should not.
- **Administrators only.** Everyone else gets `403`.

With Docker, the service only sees folders mounted into the container (`/data/messenger-storage` and `/data/recordings`). To offer another folder, add a volume for it in `docker-compose.yml` and put its container path in `STORAGE_ALLOWED_ROOTS`.

**Folder picker.** Next to every folder field the app has a folder button that opens a picker with the server's own folders (not the folders of the phone or computer running the app, because the files are kept on the server). It shows only folders inside the allowed roots, plus the recorder's folder for recordings, leaves out hidden folders and links that lead outside, and has a **New folder** button. The path can still be typed. It uses `GET /api/storage-settings/browse` and `POST /api/storage-settings/folders`.

Call recordings: the recorder writes into the folder fixed by its Docker mount, so the dashboard can only choose a subfolder inside it. To record onto another disk or share, point `CALLS_RECORDINGS_HOST_DIR` at it (or at a parent folder that holds the places you want) and restart the recorder. New videos are saved in `<subfolder>/<callId>/<recordingId>.mp4`, and videos already saved stay where they are.

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/storage-settings` | Allowed roots, and for chat files and recordings: where the value comes from (`ENV` or `DASHBOARD`), the values, the folder in use, whether it is ready, the problem if not, and free space |
| `POST` | `/api/storage-settings/attachments/check` | Try chat-file values without saving: `{ mode, root, networkMountPath, networkDirectory, networkRequireMount }`. Returns `{ ok, problem, location, freeMb }` |
| `PUT` | `/api/storage-settings/attachments` | Save them (same body). `400` with the reason when the folder is refused |
| `DELETE` | `/api/storage-settings/attachments` | Reset chat files to the `.env` values |
| `GET` | `/api/storage-settings/browse?path=` | The folder picker: the folders inside `path`, or the folders that may be chosen when `path` is left out. Returns `{ path, parent, top, exists, canCreate, writable, freeMb, truncated, folders: [{ name, path }] }` |
| `POST` | `/api/storage-settings/folders` | Make a folder from the picker: `{ parent, name }`. Returns the new folder in the same shape |
| `POST` / `PUT` / `DELETE` | `/api/storage-settings/recordings[/check]` | The same for recordings, with `{ subfolder, minFreeMb }` |

### Set up and run LiveKit

<p align="center">
  <img src="docs/assets/livekit.svg" alt="Make a secret, make a recordings folder, start LiveKit and the recorder with docker compose, then check port 7880" width="100%" />
</p>

Calls and recording need a LiveKit server. Without one the chat works as before, and every call endpoint answers `503 CALLS_NOT_CONFIGURED`. [`deploy/livekit/docker-compose.yml`](deploy/livekit/docker-compose.yml) starts two containers on the machine where you run it: `premisave-livekit` (the media server) and `premisave-egress` (the recorder). Both use the host network, so the UDP media ports work without mapping hundreds of them. That works on Linux; on Docker Desktop for Windows or macOS see [docs/CALLS.md](docs/CALLS.md#windows-and-macos-with-docker-desktop).

You need Docker with Compose, the messenger's `.env`, and a **Redis that `localhost:6379` reaches**. LiveKit and the recorder talk through it, and LiveKit does not start without it. It does not have to be the messenger's own Redis. If you run the messenger from source and have Redis on this computer, you are set. The Redis that `docker compose up` starts for the messenger is not published outside Docker, so with the Docker setup LiveKit needs one of its own. This starts a small one, but only when nothing is listening on port 6379 yet. A Redis you installed on this computer already uses that port, and LiveKit can share it:

```bash
if ss -ltn 2>/dev/null | grep -q ':6379 '; then
  echo "Something already listens on 6379, LiveKit will use it"
else
  docker run -d --name premisave-livekit-redis --restart unless-stopped -p 127.0.0.1:6379:6379 redis:7-alpine
fi
```

If the port is taken and the container shows as `Created` in `docker ps -a`, it never started: remove it with `docker rm -f premisave-livekit-redis`. To see which Redis answers, run `redis-cli -h 127.0.0.1 ping`, which prints `PONG`.

**1. Make a key and a secret.** Run this in the messenger folder. It writes both into `.env` and replaces any earlier values. The secret must be at least 32 characters.

```bash
SECRET=$(openssl rand -hex 32)
sed -i '/^LIVEKIT_API_KEY=/d;/^LIVEKIT_API_SECRET=/d' .env
printf 'LIVEKIT_API_KEY=premisave\nLIVEKIT_API_SECRET=%s\n' "$SECRET" >> .env
```

`LIVEKIT_URL` and `LIVEKIT_API_URL` already default to `ws://localhost:7880` and `http://localhost:7880`, which is right when LiveKit runs beside the messenger.

**2. Make the folder for the videos**, once. The recorder runs as an unprivileged user, so the folder must be writable by everyone:

```bash
mkdir -p deploy/livekit/recordings && chmod 777 deploy/livekit/recordings
```

To keep the videos somewhere else (a bigger disk, a mounted share), create that folder the same way and put its absolute path in `.env` as both `CALLS_RECORDINGS_DIR` and `CALLS_RECORDINGS_HOST_DIR`. The messenger and the recorder must see the same folder.

**3. Start LiveKit and the recorder.** The first run downloads the two images.

```bash
cd deploy/livekit
docker compose --env-file ../../.env up -d
```

**4. Check them.**

```bash
docker compose ps                                  # premisave-livekit and premisave-egress, both Up
curl http://localhost:7880                         # prints OK
docker compose logs --tail 40 livekit egress       # no Redis errors, "starting service" from both
docker inspect premisave-egress --format '{{range .Mounts}}{{.Source}} -> {{.Destination}}{{"\n"}}{{end}}'
```

The last command must print your recordings folder pointing at `/out`. If it prints a different folder, the settings file was not read: start again from `deploy/livekit` with `--env-file ../../.env`.

**5. Restart the messenger** so it picks up the key and secret (`docker compose up -d --force-recreate messenger`, or restart `./mvnw spring-boot:run`). `GET /api/call-settings` now answers instead of `CALLS_NOT_CONFIGURED`.

**6. Try a call.** Sign in as two people (two browsers, or the browser client and the app), start a call from one and join from the other. To record, an administrator switches recording on (Messenger settings, Calls, Call recording, or `PUT /api/call-settings/recording`). Then the host presses Record, stops it, and the finished video appears under the call a few seconds later:

```bash
find deploy/livekit/recordings -name '*.mp4'     # or the folder you chose; one file per recording, in a folder named after the call
```

Every day, from `deploy/livekit`:

| Command | What it does |
| --- | --- |
| `docker compose ps` | Shows whether both containers are running |
| `docker compose logs -f livekit egress` | Follows both logs (`egress` is the recorder) |
| `docker compose --env-file ../../.env up -d --force-recreate` | Applies a changed `.env` or folder. A plain `up -d` keeps the old settings |
| `docker compose pull && docker compose --env-file ../../.env up -d` | Updates to the newest images |
| `docker compose down` | Stops both. The videos stay in their folder |

**On a server**, the same compose file runs there, with these differences (all of it is in [docs/CALLS.md](docs/CALLS.md#production)):

- Give LiveKit a domain and put a TLS proxy (Caddy or nginx) in front of port 7880. Set `LIVEKIT_URL=wss://live.your-domain.com`, and keep `LIVEKIT_API_URL=http://localhost:7880`.
- Open `7881/tcp` and `50000-50200/udp` in the firewall, and set `LIVEKIT_USE_EXTERNAL_IP=true` on a cloud server.
- Pin the image versions in the file once calls are in production, instead of `latest`.
- Start it with the same settings file as the messenger: `docker compose --env-file ../env/production.env up -d`, run in `deploy/livekit`.
- Render and Heroku cannot run it (no host network, no shared folder). Use a server with Docker, or LiveKit Cloud for calls without recording.

## Quick start

### Prerequisites

- **Java 21**
- **Maven 3.9+**
- **MongoDB** running locally, in Docker, or on Atlas
- **Redis** running locally or hosted (used for caching, the WebSocket relay, and presence session counters)
- A running `auth-service` instance (this service depends on it for identity resolution — REST *and* WebSocket auth both call out to it)
- A writable folder for file storage (`STORAGE_ROOT`), or a mounted network share

```bash
# 1. Clone
git clone https://github.com/peacemakerbill/premisave-messenger-service.git
cd premisave-messenger-service

# 2. Start MongoDB and Redis (skip if you already have them)
docker run -d --name messenger-mongo -p 27017:27017 mongo:8
docker run -d --name messenger-redis -p 6379:6379 redis:7

# 3. Create your .env (see the next section), then run
mvn spring-boot:run
```

> **Prefer Docker for everything?** `docker compose up --build` starts the service with its own MongoDB and Redis, no Java needed. See [Run it with Docker and deploy it](#run-it-with-docker-and-deploy-it).

Create a `.env` file next to `pom.xml`:

```properties
# Core
MONGODB_URI=mongodb://localhost:27017/premisave-messenger
REDIS_URL=redis://localhost:6379
JWT_SECRET=<the same long, random secret used by auth-service>

# Auth Service Integration (required - identity, profiles, WebSocket auth)
AUTH_SERVICE_URL=http://localhost:8080

# Actuator Basic Auth
ACTUATOR_USER=actuator
ACTUATOR_PASSWORD=<a secure password>

# File storage (see the environment table below for every option)
STORAGE_MODE=LOCAL
STORAGE_ROOT=/path/to/messenger-storage
STORAGE_PUBLIC_BASE_URL=http://localhost:8081
```

> **Important:** `JWT_SECRET` must be byte-identical to the one `auth-service` uses — tokens are verified with the same HMAC key across both services. If you see `JWT secret was truncated to 32 bytes` in the logs, that's expected: the key is padded or truncated to exactly 32 bytes before signing, deliberately, so both services derive the same effective key regardless of the raw secret's length.

When the service is healthy you'll see lines like:

```
Tomcat started on port 8081 (http) with context path '/'
WebSocket authenticated for user: <userId> (<email>)
Message <id> delivery completed. Success: 1/1, Failures: 0
```

## Run it with Docker and deploy it

<p align="center">
  <img src="docs/assets/environments.svg" alt="Development, staging and production side by side: profile, branch and image tag, the command, MongoDB, Redis and the port" width="100%" />
</p>

Everything here uses **one Docker image**. What makes an environment development, staging or production is only the variables, above all `SPRING_PROFILES_ACTIVE` (`dev`, `staging` or `prod`). The image listens on `PORT` (or 8081), runs as an unprivileged user and reports its health at `GET /health`.

You do not need Java, Maven, MongoDB or Redis for this. You need **Docker with the Compose plugin**: `docker compose version` should print a version. The messenger also needs the **auth-service** of the same environment, because it has no sign-in of its own.

| I want to | Use | Go to |
| --- | --- | --- |
| Try it or work on it on my computer | `docker compose up --build` | [Development](#development-on-your-computer) |
| Run the auth-service, the messenger and the app together | three folders, in order | [The whole system](#the-whole-system-on-one-computer) |
| A test server for the team | `deploy/docker-compose.staging.yml` | [Staging](#staging-on-a-server) |
| The real thing | `deploy/docker-compose.production.yml` with a version tag | [Production](#production-on-a-server) |
| Render, Coolify, Fly.io, Railway or Heroku | the file in `deploy/` | [Hosting platforms](#hosting-platforms) |

### Development on your computer

<p align="center">
  <img src="docs/assets/docker-dev.svg" alt="docker compose up --build starts the service with its own MongoDB and Redis and answers on port 8081" width="100%" />
</p>

**1.** Start the auth-service first, on port 8080 (`docker compose up --build` in its folder). The messenger reaches it through `host.docker.internal`, and both use the same development secrets, so they work together with no settings.

**2.** Start the messenger:

```bash
cd premisave-messenger-service
docker compose up --build
```

**3.** Check it. `curl http://localhost:8081/health` answers with the status of MongoDB and Redis. Then open [`test-client/index.html`](test-client/index.html) in a browser (see [Testing with the browser chat client](#testing-with-the-browser-chat-client)), or sign in from the Flutter app.

A `.env` next to `docker-compose.yml` is used when it exists, for example `AUTH_SERVICE_URL` when the auth-service is somewhere else, or the `LIVEKIT_*` values to try calls. The development file already points the service at LiveKit on `host.docker.internal:7880`.

Useful commands, all run in the project folder:

| Command | What it does |
| --- | --- |
| `docker compose up --build` | Build the image and start everything. Add `-d` to run in the background |
| `docker compose logs -f` | Follow the log (add the service name `messenger` to see only that one) |
| `docker compose ps` | Show what is running and whether it is healthy |
| `docker compose down` | Stop and remove the containers. **Your data stays** in its volumes |
| `docker compose down -v` | Same, and also delete the data. Use it for a clean start |
| `docker compose up --build -d messenger` | Rebuild and restart only the service after a code change |

The first build takes a few minutes because Maven downloads the dependencies once. The next ones reuse them.

Prefer one plain-text page you can keep open in a terminal? [`instructions/RUN-IN-DEVELOPMENT.txt`](instructions/RUN-IN-DEVELOPMENT.txt) has every command in order: the settings file, auth-service, messenger, LiveKit, the app, how to stop everything, and what to do when something is wrong.

### The whole system on one computer

<p align="center">
  <img src="docs/assets/whole-stack.svg" alt="Start the auth-service, then the messenger, then LiveKit if you want calls, then the Flutter app" width="100%" />
</p>

Start them in this order, each in its own folder (the folders sit side by side):

```bash
(cd premisave_auth_service && docker compose up --build -d)                          # 1. sign in, on :8080
(cd premisave-messenger-service && docker compose up --build -d)                     # 2. messages, on :8081
(cd premisave-messenger-service/deploy/livekit && docker compose --env-file ../../.env up -d)   # 3. only for calls
(cd premisave_flutter_frontend && ./run.sh)                                          # 4. the app
```

The first time you want calls, do steps 1 and 2 of [Set up and run LiveKit](#set-up-and-run-livekit) first (key and secret, recordings folder, and a Redis on port 6379). Step 3 above is the same command as its step 3.

To stop: `docker compose down` in each backend folder, and the same in `deploy/livekit` if you started it.

### Staging on a server

Staging is a copy of production that you can break. It gets its **own database and its own secrets**, and it pairs with the staging auth-service, never the production one. The compose file starts MongoDB and Redis beside the service.

**1. Get the code and make the settings file.** The file is git-ignored, so secrets never reach GitHub.

```bash
git clone https://github.com/peacemakerbill/premisave-messenger-service.git && cd premisave-messenger-service

deploy/env/from-dotenv.sh staging        # builds deploy/env/staging.env from the example and your .env
```

The script copies every value your development `.env` already has and generates the secrets nobody could supply. It prints key names only, never values, and lists what you still have to check. Prefer to do it by hand? `cp deploy/env/staging.env.example deploy/env/staging.env` and open it in any editor.

These are the values that matter. Everything else has a default (see [`.env.example`](.env.example)).

| Value | What to put |
| --- | --- |
| `AUTH_SERVICE_URL` | The address of the staging auth-service, reachable **from inside the container**. Not `localhost` |
| `JWT_SECRET` | Identical to the auth-service's |
| `INTERNAL_API_KEY` | Equal to the auth-service's `API_KEY` |
| `ACTUATOR_PASSWORD` | A long random password for the metrics endpoints |
| `STORAGE_PUBLIC_BASE_URL` | This service's own public address. Download links inside messages start with it |
| `LIVEKIT_URL`, `LIVEKIT_API_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET` | Leave empty to keep calls off. See [Calls and recordings](#calls-and-recordings) |

**2. Start it.**

```bash
docker compose --env-file deploy/env/staging.env -f deploy/docker-compose.staging.yml up -d --build
```

**3. Check it.**

```bash
docker compose -f deploy/docker-compose.staging.yml ps
curl http://127.0.0.1:8081/health
docker compose -f deploy/docker-compose.staging.yml logs -f messenger
```

**4. Update it later.** Pull the code and run step 2 again. **Stop it** with the same command ending in `down` instead of `up -d --build`.

The service is published on `127.0.0.1:8081` only, so nothing outside the server can reach it until you put a reverse proxy (nginx, Caddy or Traefik) in front for https. Set `HTTP_PORT` or `HTTP_BIND` in the env file to publish it elsewhere. If the auth-service runs on the same server, use `http://host.docker.internal:8080` as `AUTH_SERVICE_URL`: the staging file maps that name to the server. The proxy must pass websocket upgrades on `/ws`, see [deploy/README.md](deploy/README.md#a-server-with-docker-staging-and-production). Attachments live in the `messenger-data` volume: back it up.

### Production on a server

Production differs from staging in four ways, all on purpose:

- **MongoDB is not started here.** Use a managed database (MongoDB Atlas, with backups) and put its address in `MONGODB_URI`. Allow the server's address in Atlas.
- **The image is pulled by an exact version**, so production runs the very build you tested on staging. `IMAGE_TAG` is required.
- **Secrets have no fallback.** The file refuses to start without them.
- **Redis keeps its data on disk** and is reachable only from the service.

```bash
git clone https://github.com/peacemakerbill/premisave-messenger-service.git && cd premisave-messenger-service
deploy/env/from-dotenv.sh production                  # or copy deploy/env/production.env.example by hand and fill it in

docker login ghcr.io                                  # once. User: your GitHub name, password: a token with read:packages
IMAGE_TAG=1.0.0 docker compose --env-file deploy/env/production.env -f deploy/docker-compose.production.yml pull
IMAGE_TAG=1.0.0 docker compose --env-file deploy/env/production.env -f deploy/docker-compose.production.yml up -d
```

| Task | Command |
| --- | --- |
| Release a new version | `IMAGE_TAG=1.1.0 docker compose --env-file deploy/env/production.env -f deploy/docker-compose.production.yml pull`, then the same with `up -d` |
| Roll back | Run the two commands again with the previous `IMAGE_TAG` |
| See the log | `IMAGE_TAG=1.0.0 docker compose --env-file deploy/env/production.env -f deploy/docker-compose.production.yml logs -f --tail 200 messenger` |
| Stop | `IMAGE_TAG=1.0.0 docker compose --env-file deploy/env/production.env -f deploy/docker-compose.production.yml down` (the data stays) |

### Publishing the image

<p align="center">
  <img src="docs/assets/pipeline.svg" alt="A push to develop, staging or main, or a version tag, makes GitHub Actions build the image and publish it to ghcr.io. A server pulls it, or a platform builds from the Dockerfile" width="100%" />
</p>

`.github/workflows/docker-image.yml` does it on GitHub, with nothing to set up:

| You push | Image tag published |
| --- | --- |
| branch `develop` | `development` |
| branch `staging` | `staging` |
| branch `main` | `production` and `latest` |
| tag `v1.2.3` | `1.2.3` |
| any of the above | also `sha-<commit>` |

A pull request only checks that the image builds. To cut a release: `git tag v1.0.0 && git push origin v1.0.0`, wait for the **Docker image** run to turn green in the Actions tab, then use `IMAGE_TAG=1.0.0` on the server. The first time, open the package on GitHub (your profile, Packages) and either make it public or let the repository read it.

### Hosting platforms

<p align="center">
  <img src="docs/assets/hosting.svg" alt="Docker Compose, Coolify, Render, Heroku, Fly.io and Railway each have a ready file in the repository" width="100%" />
</p>

Every platform runs the same Dockerfile. The files are in `deploy/`, except the two Heroku reads from the repository root.

| Platform | File | The one thing to set |
| --- | --- | --- |
| Docker Compose (a server) | `deploy/docker-compose.staging.yml`, `deploy/docker-compose.production.yml` | Run the commands above |
| Coolify | `deploy/docker-compose.coolify.yml` | Build pack **Docker Compose**, Base Directory `/deploy`, Compose Location `/docker-compose.coolify.yml` |
| Render | `deploy/render.yaml` | New, **Blueprint**, then set the file path to `deploy/render.yaml` in the Blueprint settings |
| Fly.io | `deploy/fly.staging.toml`, `deploy/fly.production.toml` | `fly deploy . --config deploy/fly.staging.toml --dockerfile Dockerfile` |
| Railway | `deploy/railway.json` | Service settings, **Config as code**, file path `/deploy/railway.json` |
| Heroku | `heroku.yml`, `app.json` (root) | `heroku create --stack container`, then push |

The steps for each one, the limits to know (Heroku has no file storage, Render cannot run LiveKit) and a troubleshooting table are in **[deploy/README.md](deploy/README.md)**.

### When Docker misbehaves

| You see | Why, and what to do |
| --- | --- |
| `open .../deploy/docker-compose.staging.yml: no such file` | You are not in the project folder, or you have not pulled the latest code. `cd` into it and `git pull` |
| `couldn't find env file .../deploy/env/staging.env` | The settings file does not exist yet. Run `deploy/env/from-dotenv.sh staging` |
| `required variable ... is missing a value` | Production insists on `IMAGE_TAG` and its secrets. Set them, or pass `IMAGE_TAG=1.0.0` in front of the command |
| `port is already allocated` or `address already in use` | Another stack uses 8081. `docker ps` shows which. Stop it, or set `HTTP_PORT` for staging and production |
| `pull access denied` or `unauthorized` from ghcr.io | Run `docker login ghcr.io`, make sure the package is readable, and check the tag exists (the Docker image run must have finished) |
| `Connection refused` to `localhost:27017` or `6379` | A value still points at `localhost`. Inside a container that is the container itself. Use the compose service names, or the real address |
| The container shows `unhealthy` for the first minute | Java is still starting. Allow about 90 seconds, then read `docker compose logs messenger` |
| The build stops while downloading dependencies | A network hiccup. Run the same command again, the finished layers are cached |
| It starts, but every request answers 401 | `JWT_SECRET` differs from the auth-service's. They must be identical |
| Sign in fails and the log says the auth-service cannot be reached | `AUTH_SERVICE_URL` is wrong or points at `localhost` |
| Messages only show up after a refresh | The reverse proxy does not pass websocket upgrades on `/ws` |
| Download links inside messages open the wrong address | `STORAGE_PUBLIC_BASE_URL` is not this service's public address |

<img src="docs/assets/divider.svg" alt="" width="100%"/>

## Where it sits

<img src="docs/assets/services.svg" alt="The Flutter app on the left and the seven Premisave services on the right with their ports and the setting that holds each address. This service is picked out." width="100%"/>

The messenger carries chats, presence and calls. The Flutter app talks to it over REST and a STOMP WebSocket, it checks the auth-service token, and it asks the auth-service for profiles and notification emails.

| Caller | What for | Proves who it is with |
| --- | --- | --- |
| Flutter app | Messages: chats, groups, statuses, calls | the person's bearer token |
| auth-service | called by this service for profiles and emails | `X-API-Key` internal key |
| LiveKit | the audio and video of a call | a token this service signs |

It listens on port **8081**. The Flutter app finds it with the setting `MESSENGER_URL`.

<img src="docs/assets/divider.svg" alt="" width="100%"/>

## Connected to the Flutter app

<img src="docs/assets/connect.svg" alt="A screen asks a provider, which asks the repository, which uses the API client to call this service." width="100%"/>

The Flutter app's **Messages** tab uses this service. The [app's messenger guide](https://github.com/peacemakerbill/premisave_flutter_frontend/blob/main/docs/MESSENGER.md) covers the screens, calls and recording from the app side.

The code is in [`premisave_flutter_frontend`](https://github.com/peacemakerbill/premisave_flutter_frontend): the repository class is `lib/src/data/repositories/messenger_repository.dart`, the providers are in `lib/src/state`, and every call below goes through one client built for this service.

### What the app does with it

| Screen | What it does | Calls |
| --- | --- | --- |
| Chats and groups | Private chats, groups, members, invite links and QR codes | `/api/chats`, `/api/chats/private`, `/api/groups` |
| Messages and files | Send, reply, react, attach, and the delivery settings | `/api/messages`, `/api/messages/settings`, `/api/attachments` |
| People | Who I can message, and my own details | `/api/users`, `/api/users/me`, `/api/users/search` |
| Statuses | Post, view and expire statuses | `/api/status`, `/api/status/feed`, `/api/status/mine`, `/api/status/mine/past`, `/api/status/settings` |
| Notifications | Counts and read marks | `/api/notifications`, `/api/notifications/read-all`, `/api/notifications/unread-count` |
| Calls | Start, join, link and record | `/api/calls`, `/api/calls/active`, `/api/calls/links`, `/api/call-settings`, `/api/call-settings/recording` |
| Storage | Where chat files and recordings are kept | `/api/storage-settings`, `/admin/storage-settings` |
| Live delivery | Typing, presence, new messages and call events | WebSocket `/ws-messenger` |

- The app sends the same bearer token as for the auth-service, and the WebSocket connects with it.
- The app's messenger client shares the saved sign in, and a refresh goes through the auth-service.
- Answers are plain bodies, not an envelope.

### Settings

In the Flutter app, in `config/env/*.json` or passed with `--dart-define`:

| Key | Default | Meaning |
| --- | --- | --- |
| `MESSENGER_URL` | `http://localhost:8081`, or `http://10.0.2.2:8081` on the Android emulator | Where this service lives, with no trailing slash |

On a real phone `localhost` is the phone itself, so use the computer's address on the network. Flutter reads these values only at launch: stop the app and run it again after a change.

In this service's `.env`:

| Variable | Why the app cares |
| --- | --- |
| `JWT_SECRET` | Must equal the auth-service value |
| `AUTH_SERVICE_URL` | Where profiles are fetched |
| `INTERNAL_API_KEY` | The same value as `API_KEY` in the auth-service. Without it no notification emails are sent |

### Signing and tokens

The app sends `Authorization: Bearer <access token>`. It leaves out the device headers (`X-Client-Platform`, `X-Device-Token`) that only the auth-service reads. The service checks the signature with the same `JWT_SECRET` as the auth-service and reads the user from the claims, so **the two values must be identical**. When the access token has expired the app asks the auth-service for a new one and sends the request again, so this service never sees a refresh.

### Browser rules (CORS)

A phone or desktop build is not stopped by CORS. A browser is, so for the web build this service must allow the address the app is served from, which is `http://localhost:3000` in development.

| Setting | Default | What to do |
| --- | --- | --- |
| none | any origin | REST and the WebSocket both allow every origin pattern, so nothing needs setting for the web build. Narrow it before production. |

### Run it together

Each command is run in its own terminal. Start the services this one needs first.

```bash
# 1. premisave_auth_service
cd ~/MyProjects/premisave/premisave_auth_service && ./mvnw spring-boot:run

# 2. this service
cd ~/MyProjects/premisave/premisave-messenger-service && ./mvnw spring-boot:run

# 3. the app, on the port the backends allow for browsers
cd ~/MyProjects/premisave/premisave_flutter_frontend
flutter run -d chrome --web-port=3000 --dart-define-from-file=config/env/dev.local.json
```

Leave `MESSENGER_URL` empty in the app's file and it finds this service on `localhost:8081`. The same walk through for every service is in [the app's docs](https://github.com/peacemakerbill/premisave_flutter_frontend/blob/main/docs/SERVICES.md).

### If it does not connect

| You see | Likely cause | Do this |
| --- | --- | --- |
| Messages says it cannot connect | The messenger is not running, or `MESSENGER_URL` points elsewhere | Start it, or set `MESSENGER_URL` and restart the app |
| Chats load but nothing arrives live | The WebSocket cannot connect | Check `/ws-messenger` is reachable, and that a proxy in front allows WebSocket upgrades |
| 401 straight after signing in | `JWT_SECRET` differs from the auth-service | Copy the auth-service value into this service's `.env` |
| Calls ring but have no audio | LiveKit is not running | Follow the LiveKit steps in [Calls and recordings](#calls-and-recordings) |

<img src="docs/assets/divider.svg" alt="" width="100%"/>

## Configuration reference

| Variable | Required | Default | Purpose |
|---|:---:|---|---|
| `MONGODB_URI` | No | `mongodb://localhost:27017/premisave-messenger` | MongoDB connection string. **Note:** Spring Boot 4 uses `spring.mongodb.uri`, not the pre-4.0 `spring.data.mongodb.uri` — see [Troubleshooting](#troubleshooting) if migrating an older config. |
| `REDIS_URL` | No | `redis://localhost:6379` | Used for caching, the WebSocket relay channel, and presence session counters. |
| `JWT_SECRET` | Yes | — | Must match `auth-service` exactly. Base64-encoded; padded/truncated to 32 bytes for HMAC-SHA256. |
| `AUTH_SERVICE_URL` | No | `http://localhost:8080` | Feign client target for all identity/profile/social calls. |
| `ACTUATOR_USER` / `ACTUATOR_PASSWORD` | No | `actuator` / `actuator123` | Basic Auth for `/actuator/**` (health details, metrics, Prometheus scrape). |
| `STORAGE_MODE` | No | `LOCAL` | `LOCAL` writes under `STORAGE_ROOT`. `NETWORK` writes to a share already mounted at `STORAGE_NETWORK_MOUNT_PATH`. |
| `STORAGE_ROOT` | LOCAL mode | `./data/messenger-storage` | Base folder for uploaded files. |
| `STORAGE_ALLOWED_ROOTS` | No | blank | Folders the admin dashboard and its folder picker may choose from, full paths separated by commas. Blank allows `STORAGE_ROOT` and `STORAGE_NETWORK_MOUNT_PATH` only, so set it to choose other folders, for example `/home/you/file-storage,/mnt`. See [Storage from the dashboard](#storage-from-the-dashboard). |
| `STORAGE_PUBLIC_BASE_URL` | No | `http://localhost:8081` | Public address of this service, used in download and photo links. |
| `STORAGE_MAX_FILE_SIZE` / `STORAGE_MAX_REQUEST_SIZE` | No | `50MB` / `60MB` | Largest single file, and the request limit (keep it a little higher). |
| `MESSAGE_EDIT_WINDOW_HOURS` | No | `1` | How long after sending a person can edit their own message (`message.edit-window-hours` in `application.yml`). `0` turns editing off. Past the window the edit is refused with `EDIT_WINDOW_EXPIRED`. |
| `LOCATION_LIVE_MIN_MINUTES` / `LOCATION_LIVE_MAX_MINUTES` | No | `1` / `1440` | The shortest and the longest time a live location can be shared for (`location.live-min-minutes`, `location.live-max-minutes`). Anything outside is refused with 400. |
| `LOCATION_LIVE_UPDATE_MIN_SECONDS` | No | `2` | A live location update that arrives sooner than this after the last one is ignored (`location.live-update-min-seconds`). |
| `STATUS_MAX_HOURS` | No | `24` | The longest a status can stay, in hours (`status.max-hours`). Nobody can choose more. A longer request is refused with 400. |
| `STATUS_DEFAULT_HOURS` | No | `24` | How long a status stays when the person does not choose (`status.default-hours`). Never above `STATUS_MAX_HOURS`. |
| `STATUS_TEXT_MAX_LENGTH` | No | `700` | Most characters in a text status or a caption. |
| `STATUS_COMMENT_MAX_LENGTH` | No | `300` | Most characters in a comment on a status. |
| `STATUS_PAST_VISIBLE_TO_FOLLOWERS` | No | `false` | When `true`, followers can also open a person's past statuses. The owner always can. |
| `GROUP_INVITE_BASE_URL` | No | `https://premisave.com/join` | Start of every shared invite link. The link people get is this address, a slash and the code (`https://premisave.com/join/Qx3k...`), and the same text is what the QR code holds. Point it at a page of your web or mobile app that opens the join screen, or leave the default and have the app handle the link. |
| `GROUP_INVITE_MAX_EXPIRY_HOURS` | No | `8760` | The longest an invite link can last, in hours (`group-invite.max-expiry-hours`). Asking for more is refused with 400. |
| `GROUP_INVITE_MAX_USES_LIMIT` | No | `100000` | The most joins one invite link can be limited to (`group-invite.max-uses-limit`). |
| `INTERNAL_API_KEY` | No | empty | The shared service key, the same value as `API_KEY` in auth-service (`auth.service.api-key`). The messenger sends it as `X-API-Key` to ask auth-service to send notification emails. Empty means notifications still appear in the app but no email is sent. |
| `NOTIFICATION_EMAILS_ENABLED` | No | `true` | Set to `false` to turn notification emails off even when the key is set. |
| `MENTION_EMAIL_COOLDOWN_MINUTES` | No | `5` | At most one mention email per person and chat in this many minutes (`notifications.mention-email-cooldown-minutes`). The in-app notification is never held back. |
| `MENTION_ALL_EMAIL_MAX_MEMBERS` | No | `100` | An `@all` in a group with more people than this sends no emails, only in-app notifications (`notifications.mention-all-email-max-members`). |
| `STORAGE_URL_TTL` / `STORAGE_UNCLAIMED_TTL` | No | `6h` / `24h` | Lifetime of a signed link, and how long an unsent upload is kept. |
| `LIVEKIT_API_KEY` / `LIVEKIT_API_SECRET` | For calls | empty | The key and secret of your LiveKit server (the secret must be at least 32 characters). Empty keeps calls switched off. See [docs/CALLS.md](docs/CALLS.md). |
| `LIVEKIT_URL` / `LIVEKIT_API_URL` | For calls | `ws://localhost:7880` / `http://localhost:7880` | What the apps connect to for audio and video, and what this service uses to reach LiveKit. |
| `CALLS_RING_TIMEOUT_SECONDS` | No | `45` | How long phones ring before the call counts as missed (`calls.ring-timeout-seconds`). |
| `CALLS_MAX_PARTICIPANTS` / `CALLS_RING_LIMIT` | No | `50` / `32` | The most people in one call, and the most people a group call rings at once. Other group members can still join from the chat. |
| `CALLS_LINK_BASE_URL` / `CALLS_LINK_TTL_HOURS` | No | `https://premisave.com/call` / `168` | Start of every call link, and the longest a call link stays valid. |
| `CALLS_RECORDINGS_MODE` | No | `LOCAL` | Where call recordings are kept: `LOCAL` (a folder on the server) or `NETWORK` (a share mounted by the operating system). |
| `CALLS_RECORDING_ENABLED` | No | `false` | The starting value of the recording switch. Administrators change it from the dashboard and their choice then wins. |
| `CALLS_RECORDINGS_DIR` | LOCAL mode | `deploy/livekit/recordings` | The folder for recordings in `LOCAL` mode. Use an absolute path to keep videos with your other files. The LiveKit recorder must write to the same folder. |
| `CALLS_RECORDINGS_HOST_DIR` | Recorder | `deploy/livekit/recordings` | The same folder as the LiveKit recorder container sees it, read by `deploy/livekit` and the compose files. Empty uses the default. |
| `CALLS_RECORDINGS_NETWORK_MOUNT_PATH` | NETWORK mode | blank | Where the share is mounted, for example `/mnt/premisave-nas`. |
| `CALLS_RECORDINGS_NETWORK_DIRECTORY` | No | `premisave-recordings` | A folder inside the share. Blank uses the mount path itself. |
| `CALLS_RECORDINGS_NETWORK_REQUIRE_MOUNT` | No | `true` | Refuse to record unless the mount path is really a network filesystem (cifs, nfs and so on). |
| `CALLS_RECORDINGS_MIN_FREE_MB` | No | `500` | Recording will not start when less than this is free. |
| `CALLS_RECORDINGS_EGRESS_DIR` | No | `/out` | The folder inside the recorder container. Leave it as it is. |
| `CALLS_RECORDING_LAYOUT` | No | `speaker` | How the recorded video is laid out (a LiveKit layout name, for example `speaker` or `grid`). |
| `CALLS_RECORDING_LINK_TTL_HOURS` | No | `6` | How long a recording's play link stays valid. |
| `SPRING_PROFILES_ACTIVE` | No | `prod` in the Docker image | `dev`, `staging` or `prod`. Sets log levels and is how one image becomes each environment. |
| `PORT` | No | `8081` | The port the container listens on. Hosting platforms set it for you. |
| `STORAGE_SIGNING_SECRET` | No | `JWT_SECRET` | Key used to sign download links. |
| `STORAGE_NETWORK_*` | NETWORK mode | blank | `PROTOCOL`, `HOST`, `SHARE`, `MOUNT_PATH`, `DIRECTORY`, `REQUIRE_MOUNT`. With `REQUIRE_MOUNT=true` the service refuses to start or write unless the path is on a mounted network share. |

## API reference

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/api/chats/private` | Create or fetch a private chat (`201` new / `200` existing) |
| `GET` | `/api/chats` | List the caller's chats, enriched with full profile + presence data |
| `DELETE` | `/api/chats/{chatId}` | Archive a private chat (participants only; groups are left through `/api/groups/{groupId}/leave`) |
| `POST` | `/api/chats/{chatId}/read` | Mark every unread message in the chat as read and send read receipts |
| `POST` | `/api/chats/{chatId}/unread` | Flag the chat as unread for the caller only (`markedUnread` on `GET /api/chats`) |
| `POST` | `/api/messages` | Send a message (JSON with `chatId`, `content`, optional `attachmentId`, `replyToMessageId`, `mentionedUserIds` and `mentionAll`, or multipart with `file`) |
| `POST` | `/api/messages/{messageId}/reply` | Reply to a message (JSON or multipart) |
| `GET` | `/api/messages/chat/{chatId}` | Paginated message history (`page`, `size`, newest first); hides messages you deleted for yourself |
| `POST` | `/api/messages/read/{messageId}` | Mark a message as read |
| `PUT` | `/api/messages/{messageId}/location` | Move a live location you are sharing (`latitude`, `longitude`, optional `accuracyMeters`). Only the sender can. Answers `{messageId, chatId, senderId, location}`, or 410 `LOCATION_SHARE_ENDED` once it has ended |
| `DELETE` | `/api/messages/{messageId}/location` | Stop sharing a live location now. The last point stays in the chat as a place |
| `GET` | `/api/messages/location/live/mine` | The live locations you are still sharing, so an app that was closed can carry on sending your position |
| `PUT` | `/api/messages/{messageId}` | Edit your own message (`content`, optional `mentionedUserIds` and `mentionAll`) within the edit window; everyone in the chat gets the update live and the message shows `editedAt` |
| `PUT` | `/api/messages/{messageId}/reaction` | React with an emoji (`emoji`). One reaction per person per message, so a new one replaces the old. Anyone in the chat can react, including to their own message. Returns `messageId`, `chatId`, `reactions` (emoji to user ids), `userId`, `emoji` |
| `DELETE` | `/api/messages/{messageId}/reaction` | Remove your reaction |
| `GET` | `/api/status/settings` | The longest a status can stay, the default, and the text and comment limits |
| `POST` | `/api/status` | Post a status. JSON `{text, backgroundColor, durationHours}` for text, or multipart `file`, `caption`, `durationHours` for a photo, video or audio. `durationHours` is 1 up to `STATUS_MAX_HOURS` |
| `GET` | `/api/status/feed` | New statuses: what the people you follow have posted and not yet expired, grouped by person, unseen first |
| `GET` | `/api/status/mine` | Your statuses that are still showing, with `stats` (views, likes, reactions, comments) |
| `GET` | `/api/status/mine/past` | Your past statuses (disappeared), newest first, paged with `page` and `size`, with their `stats` |
| `GET` | `/api/status/user/{userId}` | Someone's statuses that are still showing. You must follow them |
| `GET` | `/api/status/user/{userId}/past` | Someone's past statuses. Owner only, unless `STATUS_PAST_VISIBLE_TO_FOLLOWERS` is on |
| `GET` | `/api/status/{statusId}` | One status with its owner |
| `POST` | `/api/status/{statusId}/view` | Record that you opened a status. Counted once per person, never for the owner |
| `PUT` / `DELETE` | `/api/status/{statusId}/like` | Like or unlike a status you follow the owner of. Not your own |
| `PUT` / `DELETE` | `/api/status/{statusId}/reaction` | React with an emoji (`emoji`, one per person, a new one replaces the old) or remove it |
| `GET` / `POST` | `/api/status/{statusId}/comments` | Read or add comments. Followers read them while the status is showing; afterwards only the owner |
| `DELETE` | `/api/status/{statusId}/comments/{commentId}` | Delete a comment. The author or the status owner can |
| `GET` | `/api/status/{statusId}/insights` | Owner only: who viewed, liked and reacted, the reaction totals and the comments. Works for past statuses |
| `DELETE` | `/api/status/{statusId}` | Owner only: delete the status, its activity and its file, even after it has disappeared |
| `GET` | `/api/messages/settings` | Message settings for clients, currently `editWindowHours` |
| `DELETE` | `/api/messages/{messageId}` | Delete a message for everyone (sender only; also removes the stored file) |
| `DELETE` | `/api/messages/{messageId}/me` | Delete a message for yourself only |
| `GET` | `/api/users/me` | The caller's own profile, including the real user id |
| `GET` | `/api/users`, `/api/users/search?query=`, `/api/users/{userId}` | List, search and look up users. The caller is left out of lists and searches (pass `includeSelf=true` to keep them) |
| `POST` | `/api/groups` | Create a group (`name`, optional `description`, optional repeated `memberIds`); the caller is added automatically as the owner, so do not list your own id. Returns the group with its `chatId` and members |
| `GET` | `/api/groups/{groupId}` | One group with its chat id and members resolved to profiles (members only) |
| `PUT` | `/api/groups/{groupId}/name`, `/description` | Rename or re-describe a group (owner only) |
| `POST` | `/api/groups/{groupId}/photo` | Set the group photo (owner only, images only) |
| `POST` / `DELETE` | `/api/groups/{groupId}/members` | Add / remove a single member |
| `POST` / `DELETE` | `/api/groups/{groupId}/members/bulk` | Add / remove members in bulk (JSON array of user ids) |
| `POST` / `DELETE` | `/api/groups/{groupId}/admins` | Promote / demote a single admin |
| `POST` / `DELETE` | `/api/groups/{groupId}/admins/bulk` | Promote / demote admins in bulk |
| `POST` | `/api/groups/{groupId}/transfer-admin` | Transfer group ownership |
| `POST` | `/api/groups/{groupId}/leave` | Leave a group. An owner with other members still in the group must send `newOwnerId`: that member becomes the owner and the old owner is removed in the same call. Without it the answer is `400`. An owner who is alone can leave, which closes the group |
| `GET` | `/api/groups/my-groups` | List the caller's groups |
| `POST` | `/api/groups/{groupId}/invite` | Make an invite link (owner and admins). Optional `expiresInHours` and `maxUses`; leave them out for a link that never expires and has no limit. Revokes the previous link. Returns `link`, `code`, `expiresAt`, `maxUses`, `uses` |
| `GET` | `/api/groups/{groupId}/invite` | The working link and how many people used it (owner and admins). `404 INVITE_NOT_FOUND` when there is none |
| `GET` | `/api/groups/{groupId}/invite/qr` | The working link as a QR code PNG (`size` 128 to 1024, default 320; owner and admins) |
| `DELETE` | `/api/groups/{groupId}/invite` | Revoke the link and its QR code (owner and admins) |
| `GET` | `/api/group-invites/{code}` | Preview what a link leads to (`name`, `description`, `groupPhotoUrl`, `memberCount`, `alreadyMember`, `chatId`). Never lists members. Any signed-in user |
| `POST` | `/api/group-invites/{code}/join` | Join with a link. Counts one use; a person already in the group is not counted again. Returns `groupId`, `chatId`, `name`, `alreadyMember` |
| `GET` | `/api/notifications` | Your notifications, newest first (`limit` 1 to 100, default 50). Each has `id`, `type` (includes `MENTIONED`, `MENTIONED_ALL` and `MISSED_CALL`), `title`, `body`, `groupId`, `chatId`, `actorId`, `actorName`, `createdAt`, `read` |
| `GET` | `/api/notifications/unread-count` | `{ "count": 3 }` |
| `POST` | `/api/notifications/{id}/read` | Mark one as read |
| `POST` | `/api/notifications/read-all` | Mark all as read. Returns `{ "updated": n }` |
| `DELETE` | `/api/notifications/{id}` | Delete one |
| `DELETE` | `/api/notifications` | Delete all of yours |
| `POST` | `/api/calls` | Call the people in a chat: `{ "chatId", "type": "AUDIO" \| "VIDEO" }`. Returns the call plus `url` and `token` to connect with. If a call is already running in that chat, joins it. A private call to someone who is already in another call returns `reason: "BUSY"` and no token |
| `POST` | `/api/calls/{id}/join` | Answer a ringing call, or join a running one (a group call from the chat). Returns `url`, `token`, `role` |
| `POST` | `/api/calls/{id}/decline` | Say no to a ringing call |
| `POST` | `/api/calls/{id}/leave` | Hang up. A one to one call ends for both; a group call ends when the last person leaves |
| `POST` | `/api/calls/{id}/end` | A host ends the call for everyone |
| `POST` | `/api/calls/{id}/invite` | Add people to the call and ring them: `{ "userIds": [...] }`. Returns who was invited and who was skipped (`ALREADY_IN_CALL`, `NOT_REACHABLE`, `REMOVED`, `FULL`) |
| `POST` | `/api/calls/{id}/participants/{userId}/mute` | A host mutes one person's microphone |
| `POST` | `/api/calls/{id}/mute-all` | A host mutes everyone else |
| `POST` | `/api/calls/{id}/participants/{userId}/remove` | A host removes someone. They cannot rejoin unless a host adds them again |
| `POST` | `/api/calls/{id}/participants/{userId}/role` | The host sets `{ "role": "COHOST" \| "MEMBER" \| "HOST" }` (`HOST` hands the call over) |
| `POST` | `/api/calls/{id}/lock` | A host locks or unlocks the call: `{ "locked": true }`. A locked call lets in only people already invited or already in it |
| `GET` / `POST` | `/api/calls/{id}/messages` | The chat inside the call (`{ "text" }` to send). Kept 30 days |
| `GET` | `/api/calls/active?chatId=` | The call running in a chat right now, for the join banner. `204` when none |
| `GET` | `/api/calls` | Your call history, newest first (`limit` 1 to 100, `before` the createdAt of the last one you have) |
| `GET` | `/api/calls/{id}` | One call |
| `DELETE` | `/api/calls/{id}` / `/api/calls` | Remove one finished call, or all, from your own history |
| `POST` | `/api/calls/links` | Make a call link: `{ "type", "title", "expiresInHours" }`. Returns the call with `linkUrl`. Join it yourself, then share the link |
| `GET` | `/api/calls/links/{code}` | What someone sees before joining from a link |
| `POST` | `/api/calls/links/{code}/join` | Join from a link. Returns `url` and `token` |
| `POST` | `/api/calls/{id}/recording/start` | A host or co-host starts recording. `503` when recording is off or the storage is not ready |
| `POST` | `/api/calls/{id}/recording/stop` | A host or co-host stops it. The video is ready a few seconds later |
| `GET` | `/api/calls/{id}/recordings` | The recordings of a call, newest first, each with `status`, `durationSeconds`, `sizeBytes`, `canDelete` and, when ready, a signed `playUrl`. Anyone who was in the call can read them |
| `DELETE` | `/api/calls/{id}/recordings/{recordingId}` | Delete a recording and its file (the person who started it, a host or a co-host) |
| `GET` | `/api/calls/recordings/{recordingId}/file` | The video, from the signed `playUrl` (`exp`, `sig`). Supports HTTP Range |
| `GET` / `PUT` / `DELETE` | `/api/storage-settings...` | Administrators: see and change where chat files and recordings are saved, try a folder, or reset to `.env`. See [Storage from the dashboard](#storage-from-the-dashboard) |
| `GET` / `PUT` | `/api/call-settings`, `/api/call-settings/recording` | Read the call switches, or (administrators) turn recording on or off. See [Calls and recordings](#calls-and-recordings) |
| `POST` | `/api/calls/livekit-webhook` | LiveKit reports people connecting and dropping off. Signed by LiveKit; not for apps |
| `POST` | `/api/attachments` | Upload a file for a chat (multipart `file`, `chatId`); returns an `attachmentId` |
| `GET` | `/api/attachments/{attachmentId}/content` | Download or stream a file (Bearer token or the signed link from a message) |
| `POST` | `/api/media/upload` | Upload a public file and get its URL back |
| `GET` | `/api/media/files/{folder}/{month}/{name}` | Public read for group photos and other uploaded media |
| `GET` | `/health`, `/health/ready`, `/health/live`, `/health/startup` | Kubernetes-style health probes (unauthenticated) |
| `GET` | `/actuator/health`, `/actuator/metrics`, `/actuator/prometheus` | Actuator endpoints (Basic Auth) |

Invite errors use the same structured body as the rest of the API: `404 INVITE_NOT_FOUND` (no such code), `410 INVITE_REVOKED`, `410 INVITE_EXPIRED`, `410 INVITE_FULL` (the use limit was reached) and `410 GROUP_GONE` (the group has no members left), and `403` when someone who is not an owner or admin tries to make, read or revoke a link. A person who joins gets a live `ADDED` on `/user/queue/groups` and the existing members get `UPDATED`. Codes are 24 random URL-safe characters and are stored in the `group_invites` collection, so the link is the only secret: treat it like a password and revoke it if it leaks.

## WebSocket destinations reference

Connect with a STOMP client to `ws://<host>:8081/ws-messenger`, sending `Authorization: Bearer <jwt>` as a **native STOMP header on the CONNECT frame** (not a plain HTTP header — this is a raw WebSocket endpoint with no SockJS handshake).

| Direction | Destination | Purpose |
|---|---|---|
| Send | `/app/chat.sendMessage` | Send a message (`chatId`, `content`, `messageType`, optional `attachmentId`) |
| Send | `/app/chat.typing` | Notify the recipient you're typing |
| Send | `/app/chat.read` | Mark a message as read (`id`) |
| Send | `/app/call.ringing` | The app tells the server its phone is ringing for a call (`callId`), so the caller sees "Ringing" |
| Subscribe | `/user/queue/messages` | Incoming messages from others |
| Subscribe | `/user/queue/delivery-status` | Live delivery confirmation for messages *you* sent |
| Subscribe | `/user/queue/read-receipts` | Live "seen" notifications for messages *you* sent |
| Subscribe | `/user/queue/typing` | Typing indicators from the other participant |
| Subscribe | `/user/queue/errors` | Send failures for the message you just tried to send (`code`, `message`, `chatId`) |
| Subscribe | `/user/queue/groups` | Group changes that concern you: `ADDED`, `REMOVED` or `UPDATED`, with `groupId` and `chatId` |
| Subscribe | `/user/queue/notifications` | A new notification for you: `MADE_ADMIN`, `REMOVED_ADMIN`, `BECAME_OWNER`, `ADDED_TO_GROUP`, `REMOVED_FROM_GROUP` or `MISSED_CALL`, in the same shape as `GET /api/notifications` |
| Subscribe | `/user/queue/reactions` | Someone reacted to or removed a reaction from a message in one of your chats. Same payload as the reaction endpoints, with the full `reactions` map |
| Subscribe | `/user/queue/locations` | A live location moved or ended in one of your chats: `{messageId, chatId, senderId, location}` with `latitude`, `longitude`, `accuracyMeters`, `active`, `updatedAt`, `expiresAt` and `endedAt`. Move the bubble with that `messageId` |
| Subscribe | `/user/queue/status` | `NEW_STATUS` and `STATUS_DELETED` for the people who follow the owner, and `ACTIVITY` with the new totals for the owner when someone views, likes, reacts or comments |
| Subscribe | `/user/queue/calls` | Everything about calls, as `{ type, callId, actorId, userId, call, message, at }`. `type` is `INCOMING` (a call is ringing for you), `RINGING`, `PARTICIPANT_INVITED`, `PARTICIPANT_JOINED`, `PARTICIPANT_LEFT`, `PARTICIPANT_DECLINED`, `PARTICIPANT_MISSED`, `PARTICIPANT_REMOVED`, `MUTED_BY_HOST`, `ROLE_CHANGED`, `LOCK_CHANGED`, `ENDED` or `CHAT` (`message` holds the in-call chat message). `call` is the call as it is now |
| Subscribe | `/topic/presence` | Online/offline broadcasts for any user |

## Testing with the browser chat client

`test-client/index.html` is a single-file chat client styled like Telegram Web, with light and dark themes. The menu button (top left) opens the side menu with your profile, new chat, status, settings, night mode and sign out; Chats and Status are the two tabs under the search box. It talks to the real service over REST and raw STOMP, so it exercises everything described above, including calls.

1. Start auth-service (`8080`) and this service (`8081`).
2. Serve the client (recommended). Localhost is a secure origin, so microphone access for voice notes works and CORS behaves like a real front end:

   ```bash
   cd test-client
   python3 -m http.server 5500
   ```

   Then open `http://localhost:5500`. You can also open `test-client/index.html` straight from disk, but the browser may block auth-service sign-in on a `file://` page. If it does, serve it as above or paste a token on the login screen.
3. Sign in with an auth-service account. The service addresses can be changed under "Connection and token", and a token can be pasted instead of a password.
4. Open a second tab in a private window and sign in as another user to chat with yourself from both sides. A private window keeps its own session, so the two users do not log each other out.

What it covers: voice and video calls (see below), private chats, group chats, replies, emoji, photos, videos, audio, documents and voice notes (upload progress, captions, drag and drop, paste), live delivery and read ticks, typing and online status, unread counters, mark as read and unread, editing your own messages, in-chat search, delete for me and for everyone, automatic reconnect with a polling fallback, and a mobile layout.

Notes:
- Calls: the phone and video buttons in a chat header start a voice or video call, and a banner at the top of a chat offers Join when a call is already running there. The page loads the [LiveKit browser SDK](https://docs.livekit.io/reference/client-sdk-js/) from jsDelivr, and it needs a LiveKit server configured in the messenger (see [docs/CALLS.md](docs/CALLS.md)). The microphone and camera need `localhost` or `https`.
  - Ringing: an incoming call shows a card with Accept and Decline and plays a ring tone (browsers may keep it silent until you have clicked on the page). The client tells the server its phone is ringing, so the caller sees "Ringing".
  - In the call: tiles with a speaking highlight, mute, camera, share screen, a chat that only the people in the call can see, a People panel with host controls (add people, mute one or all, make or remove a co-host, remove, lock or unlock), Leave, and End for everyone for the host.
  - Recording: hosts and co-hosts see a Record button while recording is switched on. Everyone sees the red Recording sign. Starting is refused with the server's message when the storage is not ready.
  - Menu, Calls: your history with missed, declined and running calls, Join and Call again, details with the people, the chat and the recordings (Watch, Download, Delete), New call link, and Join with a link. A link such as `.../call/CODE`, or opening the client as `index.html#call=CODE`, shows who is hosting before you join.
  - Storage: administrators see Storage under Settings. Chat files and call recordings each show where they are saved now, whether it works and the free space, and can be changed, tried and reset to the `.env` values.
  - Call settings: under Settings, Calls, everyone sees whether recording is on and where the videos are stored. An administrator can switch recording on or off, and also sees the storage folder, free space and any problem (for example a share that is not mounted).
- Groups: create a group with members, edit its name, description and photo, add and remove members, promote admins, transfer ownership and leave, all from the client. When the owner chooses Leave group, the client asks them to pick the new owner first (admins are listed first) and the button reads "Make <name> owner and leave". Members are added to the group chat on the server, so they see the group and get its messages straight away. Typing indicators and per-member read receipts are not available in groups.
- Invite links and QR codes: in a group's info the owner and admins see Invite with link or QR code. It makes a link with an optional expiry and join limit, shows the QR code, and offers Copy, Send to chat, Share and Save QR. New link replaces the old one and Revoke stops it. To join, open the side menu and choose Scan QR code, or use Join a group in the New chat dialog. You can scan with the camera, choose a picture of a QR code, or paste a link or code, and you see the group before you join. A link in a message (`.../join/CODE`) opens the same preview when clicked, and opening the client as `index.html#join=CODE` goes straight to it after sign-in. The camera needs `https` or `localhost`; where it is blocked, choose a picture or paste the link instead.
- Read state: opening a chat marks its unread messages as read automatically (also when the tab becomes visible again and after a reconnect). Use the chat menu or a right click on a chat row for "Mark as unread" and "Mark as read". Your own messages never count as unread.
- Editing: open the message menu on one of your own messages and choose Edit, change the text in the message box and press Enter (Escape cancels). The menu only offers Edit while the edit window is open, and the edited message shows "edited" for everyone. The window comes from `MESSAGE_EDIT_WINDOW_HOURS` (default 1 hour).
- Location: send a `messageType` of `LOCATION` with `latitude` and `longitude` (and optionally `accuracyMeters`, `locationLabel` and `locationAddress`). Without `liveMinutes` it is a pin that stays where it was sent. With `liveMinutes` (within `LOCATION_LIVE_MIN_MINUTES` to `LOCATION_LIVE_MAX_MINUTES`) it is a live location: the sender's app calls `PUT /api/messages/{messageId}/location` every few seconds, everyone in the chat sees the point move on `/user/queue/locations`, and it ends when the sender calls `DELETE /api/messages/{messageId}/location` or `expiresAt` passes. A background sweep ends the ones that ran out and tells the chat once, even with several instances running. A message carries a `location` object (`live`, `active`, `expiresAt`, `endedAt`, ...), where `active` is worked out on every read. One live location per person per chat: starting a new one ends the one before it. A location cannot be edited, and deleting it for everyone removes the place and stops sharing. Positions are only accepted from the sender and only while the sender is still in the chat.
- Reactions: hover a message and click the smiley beside it, or open the message menu, then pick one of the six quick emojis or the plus for the full list. Picking the emoji you already used removes it. Reactions show as chips under the message, tapping a chip reacts with that emoji too, and the count button lists who reacted. Messages in the history carry a `reactions` map, and changes arrive live on `/user/queue/reactions`. An emoji must be a single emoji of up to 16 characters, and a message holds at most 50 different ones. Deleted messages cannot be reacted to.
- Status: the Status tab under the search box has three tabs of its own. New lists what the people you follow have posted, with a ring around people you have not watched yet. My status lists yours with their views, likes, reactions and comments, and the Add status button posts a text, photo, video or audio status and lets you choose how long it stays (up to the server maximum). Past keeps the ones that disappeared, still with their numbers, and you can open or delete them. Opening a status plays it full screen: it advances on its own after 6 seconds, or when a video or audio ends, and you tap the sides or use the arrow keys to move. Followers can like, react with an emoji and comment; on your own statuses the bar at the bottom opens the list of who viewed, liked, reacted and commented. A profile also has a Statuses tab (Status record on your own).
- Tagging: type `@` in the message box to pick someone from the chat (the other person in a private chat, the members in a group, plus an `@all` entry in groups). The picker shows name, username and email. The tag is stored as `mentionedUserIds` (and `mentionAll` for `@all`), shown highlighted in the message, and a chat row shows `@` when you were tagged in an unread message. The server keeps only people who are in the chat.
- Search: the box above the chat list matches chat names and emails, and lists matching people below your chats with their email and a profile button. You never appear in people lists.
- Profiles: click a contact's name or avatar (or a group member) to see their profile, followers, following, likes and reviews, then follow, like, or review them, or start a chat. Your own profile, with who follows you and who viewed it, is under My profile in the side menu. Reviews show the reviewer's picture, name and email, and clicking one opens their profile. The auth-service returns `reviewerName`, `reviewerEmail` and `reviewerProfilePicture` with every review (`GET /api/social/reviews/{id}`, `my-reviews`, `my-written-reviews`), and the messenger passes them through and adds a `reviewer` object built from them. It looks the profile up by `userId` only when a review arrives without those fields. When the reviewer's account was deleted all three are null, `reviewer` is null and the client shows "Unknown user". `updatedAt` differs from `createdAt` when a review was edited, and the client marks those reviews as edited. Names are shown as first and last name wherever the profile has them, falling back to the display name and then the username. Profile editing is not part of the client.
- The client needs `GET /api/users/me`. If it is missing it falls back to the chat list to find your id.
- Voice notes need microphone permission, which browsers only grant on `localhost` or HTTPS pages.

## Data model

| Entity | Collection | Key fields |
|---|---|---|
| `Chat` | `chats` | `chatType` (PRIVATE/GROUP), `participantIds`, `participantEmails`, `lastMessageId` |
| `Message` | `messages` | `chatId`, `senderId`, `content`, `deliveryState`, `receipts`, `readBy`, `@Version` for optimistic locking |
| `Group` | `groups` | `name`, `adminId`, `memberIds`, `groupPhotoUrl` |
| `GroupInvite` | `group_invites` | `code` (unique), `groupId`, `createdBy`, `expiresAt`, `maxUses`, `uses`, `revoked` |
| `UserPresence` | `user_presence` | `userId`, `isOnline`, `lastSeen` |
| `Status` | `statuses` | `ownerId`, `type`, `text`, `attachmentId`, `durationHours`, `expiresAt`, view, like, reaction and comment totals. Never removed when it expires, only when the owner deletes it |
| `StatusActivity` | `status_activity` | `statusId`, `userId`, `kind` (VIEW, LIKE, REACTION), `emoji`. Unique per person and kind |
| `StatusComment` | `status_comments` | `statusId`, `authorId`, `content` |

## Scaling and production readiness

**Solved in this codebase:**

| Status | Item |
|---|---|
| ![Done](https://img.shields.io/badge/status-done-4c9a2a?style=flat-square) | Cross-instance real-time delivery (Redis pub/sub relay) |
| ![Done](https://img.shields.io/badge/status-done-4c9a2a?style=flat-square) | Multi-device presence correctness (Redis session counter) |
| ![Done](https://img.shields.io/badge/status-done-4c9a2a?style=flat-square) | Structured error handling for downstream failures |
| ![Done](https://img.shields.io/badge/status-done-4c9a2a?style=flat-square) | Observability (Prometheus metrics, health probes) |
| ![Done](https://img.shields.io/badge/status-done-4c9a2a?style=flat-square) | One Docker image for development, staging and production, with files for six platforms |
| ![Done](https://img.shields.io/badge/status-done-4c9a2a?style=flat-square) | Call recordings on a local folder or a network share, with mount and free-space checks |

**Known limitations, tracked honestly rather than glossed over:**

| Status | Item |
|---|---|
| ![Known gap](https://img.shields.io/badge/status-known_gap-e8a33d?style=flat-square) | MongoDB currently runs as a single standalone node in this configuration — no replica set, no automatic failover. |
| ![Known gap](https://img.shields.io/badge/status-known_gap-e8a33d?style=flat-square) | Message idempotency keys are currently generated server-side per call rather than accepted from the client, which means a genuinely retried send isn't deduplicated the way the field name implies. See [Roadmap](#roadmap-ideas). |
| ![Known gap](https://img.shields.io/badge/status-known_gap-e8a33d?style=flat-square) | Rate limiting is a simple in-memory fixed-window counter, not distributed — each instance enforces its own limit independently rather than a shared one. |
| ![Known gap](https://img.shields.io/badge/status-known_gap-e8a33d?style=flat-square) | The Redis relay fix has been verified against the message flow logically and via code review, but not yet load-tested with two real running instances side by side. |

## Security notes

- **JWT authentication** on both REST (via filter) and WebSocket (via `STOMP CONNECT` interceptor, resolving the real user ID — never trusting the JWT's email subject as an identifier).
- **Chat access validation** before any message operation — a user can only read or send within chats they're actually a participant of.
- **Privacy of private chats**: every send, read, reply, delete-for-me and typing event is checked against the chat's participants on the server. Typing events are relayed only to the other participant of the chat, never to a receiver id supplied by the client, and a reply must target a message in the same chat.
- **Invite links**: made and revoked only by a group's owner and admins. The code is 18 random bytes from `SecureRandom`, joins are counted atomically so a limit cannot be overshot, and the preview shows only the group's name, picture and member count.
- **Self-messaging blocked**: you cannot create a private chat with yourself, and a send into a chat with no other participant is refused with `You cannot send messages to yourself`.
- **Input validation** on chat creation.
- **CORS** configured centrally; tighten `setAllowedOriginPatterns` before production deployment.
- **Stateless sessions** — no server-side session state beyond Redis-backed presence counters, fully horizontally scalable.

## Project structure

<p align="center">
  <img src="docs/assets/stats.svg" alt="Bar chart of Java lines per package" width="100%" />
</p>

```
premisave-messenger-service/
├── src/main/java/com/premisave/messenger/
│   ├── config/          # Security, Mongo, Redis, WebSocket, Cache, Async
│   ├── client/           # Feign client for auth-service integration
│   ├── controller/       # REST + WebSocket (@MessageMapping) controllers
│   ├── service/          # Chat, Message, Group, GroupInvite, Presence, Media, User, Attachment, Call and LiveKit services
│   ├── util/             # QrCodes (QR code PNGs, ZXing)
│   ├── storage/          # FileStorage and RecordingStorage (local folder or mounted network share), StoragePaths, MountCheck
│   ├── realtime/         # Redis pub/sub relay (publisher, subscriber, envelope)
│   ├── entity/            # MongoDB documents
│   ├── dto/               # Request/response DTOs
│   ├── security/          # JWT filter, WebSocket auth interceptor, WebSocketPrincipal
│   ├── event/              # WebSocket session lifecycle listeners
│   ├── exception/          # GlobalExceptionHandler, custom exceptions
│   └── PremisaveMessengerServiceApplication.java
├── src/main/resources/
│   └── application.yml
├── Dockerfile, docker/   # The image and its entrypoint
├── docker-compose.yml    # Development (staging, production and Coolify are in deploy/)
├── heroku.yml, app.json  # Heroku only reads these from the root
├── deploy/
│   ├── README.md         # Deploying, platform by platform
│   ├── docker-compose.staging.yml, docker-compose.production.yml, docker-compose.coolify.yml
│   ├── render.yaml, railway.json, fly.staging.toml, fly.production.toml
│   ├── env/              # The values each environment needs, and from-dotenv.sh to fill them in
│   └── livekit/          # LiveKit and the recorder, for calls
├── instructions/
│   └── RUN-IN-DEVELOPMENT.txt   # Every command to run the whole system and LiveKit on your computer, as plain text
├── docs/
│   ├── CALLS.md          # How calls work and how to set LiveKit up
│   └── assets/           # The pictures in this README
├── tool/                 # readme_assets.py and deploy_pictures.py redraw the pictures (python3 tool/readme_assets.py)
├── test-client/
│   └── index.html        # Browser chat client, with calls (light and dark themes)
└── pom.xml
```

## Troubleshooting

<details>
<summary><b>MongoDB connects but data lands in a database literally named "test"</b></summary>

You're using the pre-4.0 property path. Spring Boot 4 moved MongoDB driver configuration from `spring.data.mongodb.uri` to `spring.mongodb.uri` (dropping the `data` segment). The old key silently binds to nothing, and the driver falls back to its own built-in default (`mongodb://localhost/test`) rather than failing loudly.
</details>

<details>
<summary><b>WebSocket handshake fails with a plain <code>400 Bad Request</code>, no STOMP-level detail</b></summary>

Check whether the endpoint is registered `.withSockJS()`. A raw STOMP client connecting directly to a SockJS-only endpoint gets rejected at the HTTP upgrade step, before any STOMP frame is even processed — the two protocols aren't interchangeable.
</details>

<details>
<summary><b>Jackson (de)serialization or <code>ObjectMapper</code> injection fails after upgrading to Spring Boot 4</b></summary>

Spring Boot 4 ships Jackson 3 (`tools.jackson.databind.*`) as the auto-configured default, not the classic Jackson 2 (`com.fasterxml.jackson.databind.*`). Any custom `ObjectMapper` field or bean must import from the new package, or Spring can't find a matching bean to autowire.
</details>

<details>
<summary><b>App fails to start with a Spring Cloud/Boot compatibility error</b></summary>

Spring Cloud release trains are pinned to specific Spring Boot minor versions. If you bump Spring Boot's minor version, check whether your `spring-cloud-dependencies` BOM version actually supports it — the compatibility verifier will name the exact supported range in its error message.
</details>

<details>
<summary><b>A WebSocket-delivered message shows the sender as "Unknown User"</b></summary>

Check that the real JWT — not a fabricated token — is what's being passed to the sender-enrichment call. A common mistake is reconstructing a fake `"Bearer " + userId` string somewhere in the delivery path instead of threading the real token all the way through.
</details>

<details>
<summary><b>Starting a recording answers <code>503 Recording storage is not available right now</code></b></summary>

The service checked the recordings folder and it cannot take a video. As an administrator, open Call settings (the app) or call `GET /api/call-settings`: `storageProblem` says why, for example the share is not mounted, the folder is missing or less than `CALLS_RECORDINGS_MIN_FREE_MB` is free. Mount the share (or free space), then try again. With `NETWORK` mode, mount it before you start the LiveKit recorder.
</details>

<details>
<summary><b>A call connects but there is no Recording button</b></summary>

Recording is hidden when an administrator has switched it off (`recordingEnabled` is false in `GET /api/call-settings`) or when you are not a host or co-host of the call. Only hosts and co-hosts can record.
</details>

## Roadmap ideas

Real, currently-known gaps and follow-ups, not commitments:

- [ ] Accept a client-supplied idempotency key for message sends, so a genuinely retried request is deduplicated (current server-generated-per-call key can never match a prior attempt)
- [ ] Load-test the Redis relay fix with two or more real running instances behind a load balancer
- [ ] Move rate limiting to a distributed, Redis-backed implementation shared across instances
- [ ] MongoDB replica set for durability and read scaling
- [ ] Circuit breaker / bulkhead pattern around the `auth-service` Feign calls, so a slow dependency degrades gracefully instead of tying up threads
- [ ] Reconsider whether `participantEmails` on `Chat` is worth keeping now that `auth-service`'s public profile endpoint includes email directly

## Contributing

This is a proprietary service for the Premisave platform. If you have been granted access to contribute:

1. Fork the repository and create a branch: `git checkout -b feature/my-improvement`
2. Make your change and keep the code style consistent.
3. Commit with a clear message and open a pull request describing what and why.

Found a bug or have a real-time messaging question? [Open an issue](https://github.com/peacemakerbill/premisave-messenger-service/issues).

## Author

<table>
  <tr>
    <td align="center" width="180">
      <a href="https://github.com/peacemakerbill">
        <img src="https://avatars.githubusercontent.com/u/262163756?v=4&s=160" width="120" height="120" alt="Bill Graham Peacemaker, GitHub @peacemakerbill" /><br/>
        <sub><b>Bill Graham Peacemaker</b></sub>
      </a>
    </td>
    <td>
      <b>Backend Developer &amp; API Support Engineer at Safaricom PLC</b><br/>
      Nairobi, Kenya<br/><br/>
      Enterprise systems developer and API integration specialist, working across backend microservices (Java/Spring Boot), Flutter frontends, and DevOps.<br/><br/>
      <a href="https://github.com/peacemakerbill"><img src="https://img.shields.io/badge/GitHub-@peacemakerbill-181717?style=for-the-badge&logo=github" alt="GitHub @peacemakerbill" /></a>
      <a href="https://github.com/peacemakerbill?tab=followers"><img src="https://img.shields.io/github/followers/peacemakerbill?style=for-the-badge&logo=github&label=Followers" alt="GitHub followers" /></a>
      <br/><br/>
      More from me: <a href="https://github.com/peacemakerbill/premisave-wallet-service">premisave-wallet-service</a> ·
      <a href="https://github.com/peacemakerbill/premisave-c2b-hakikisha-service-m-pesa">premisave-c2b-hakikisha-service-m-pesa</a> ·
      <a href="https://github.com/peacemakerbill/premisave_auth_service">premisave_auth_service</a> ·
      <a href="https://github.com/peacemakerbill/premisave_flutter_frontend">premisave_flutter_frontend</a> ·
      <a href="https://github.com/peacemakerbill?tab=repositories">all repositories</a>
    </td>
  </tr>
</table>

### Star history

<a href="https://star-history.com/#peacemakerbill/premisave-messenger-service&Date">
  <img src="https://api.star-history.com/svg?repos=peacemakerbill/premisave-messenger-service&type=Date" alt="Star history chart for premisave-messenger-service" width="600" />
</a>

<img src="docs/assets/divider.svg" alt="" width="100%"/>

<details>
<summary>Search keywords</summary>

Spring Boot microservice · Java real-time chat backend · WebSocket STOMP Java · real-time messaging API · horizontally scalable WebSocket · Redis pub/sub WebSocket relay · multi-instance WebSocket delivery · presence tracking system · online offline status API · typing indicator implementation · read receipts API · delivery confirmation messaging · MongoDB Spring Boot microservice · Redis caching Spring Boot · JWT authentication Spring Security 7 · Spring Cloud OpenFeign · microservice architecture Java · group chat API Java · file upload Java · fintech chat backend Kenya · Premisave · Spring Boot 4 WebSocket · STOMP over WebSocket without SockJS

</details>

<p align="center">
  <sub>Made in Nairobi, Kenya · <a href="https://github.com/peacemakerbill">@peacemakerbill</a></sub>
</p>

## Admin settings

Administrators can change this service's addresses and limits, and switch its features on and off, from the app (Settings, then Services and environment) instead of editing `.env`. A value saved there is stored in the `runtime_settings` collection of this service's database and **wins over `.env`** until it is reset. Reset removes the saved value and `.env` applies again.

| What | How |
| --- | --- |
| List the settings | `GET /api/admin/settings` (admin only) |
| Change one | `PUT /api/admin/settings/{key}` with `{"value": "..."}` |
| Back to `.env` | `DELETE /api/admin/settings/{key}` |

How a change reaches the running service:

- **Feature switches** apply at once. The request filter reads them on every request and answers `503` with `code: FEATURE_DISABLED` and a message the app shows.
- **Settings marked live** apply at once. After every change the service binds its `@ConfigurationProperties` classes again and hands the value to every `@Value` field and setter of its own beans (`RuntimeSettingsService.reinjectValues`), and the CORS rule is built for each request. Only a value a bean uses to build something when the service starts (a client, a filter) or takes through its constructor needs a restart: the addresses of other services in Feign clients, the payments API addresses read into records, the login rate limit and a few switches. The app marks those rows "Restart needed" until the service has restarted. With several copies of a service running, each copy applies a change only when the call reaches it, so restart the others or send the change to each.
- Saved values are read from the database **before any bean is built** (`RuntimeSettingsBootListener`), so after a restart every `@Value` and configuration class sees them. If the database cannot be read at start up the service starts with its `.env` values.

Passwords, secrets, API keys and database addresses are deliberately **not** settings. They stay in `.env` or the deployment's secret store.

### Settings in this service

| Setting | Key | `.env` variable | Applies |
| --- | --- | --- | --- |
| Auth service address | `auth.service.url` | `AUTH_SERVICE_URL` | after restart |
| Public file address | `storage.public-base-url` | `STORAGE_PUBLIC_BASE_URL` | at once |
| Group invite link address | `group-invite.link-base-url` | `GROUP_INVITE_BASE_URL` | at once |
| Call link address | `calls.link-base-url` | `CALLS_LINK_BASE_URL` | at once |
| LiveKit socket address | `calls.livekit-url` | `LIVEKIT_URL` | at once |
| LiveKit API address | `calls.livekit-api-url` | `LIVEKIT_API_URL` | at once |
| Ring time (seconds) | `calls.ring-timeout-seconds` | `CALLS_RING_TIMEOUT_SECONDS` | at once |
| People in one call | `calls.max-participants` | `CALLS_MAX_PARTICIPANTS` | at once |
| Call link life (hours) | `calls.link-ttl-hours` | `CALLS_LINK_TTL_HOURS` | at once |
| Call chat message length | `calls.chat-max-length` | `CALLS_CHAT_MAX_LENGTH` | at once |
| Edit window (hours) | `message.edit-window-hours` | `MESSAGE_EDIT_WINDOW_HOURS` | at once |
| Live location, shortest (minutes) | `location.live-min-minutes` | `LOCATION_LIVE_MIN_MINUTES` | at once |
| Live location, longest (minutes) | `location.live-max-minutes` | `LOCATION_LIVE_MAX_MINUTES` | at once |
| Live location update gap (seconds) | `location.live-update-min-seconds` | `LOCATION_LIVE_UPDATE_MIN_SECONDS` | at once |
| Email notifications | `notifications.email-enabled` | `NOTIFICATION_EMAILS_ENABLED` | at once |
| Mention email gap (minutes) | `notifications.mention-email-cooldown-minutes` | `MENTION_EMAIL_COOLDOWN_MINUTES` | at once |
| Status life, longest (hours) | `status.max-hours` | `STATUS_MAX_HOURS` | at once |
| Status life, default (hours) | `status.default-hours` | `STATUS_DEFAULT_HOURS` | at once |
| Status text length | `status.text-max-length` | `STATUS_TEXT_MAX_LENGTH` | at once |
| Status comment length | `status.comment-max-length` | `STATUS_COMMENT_MAX_LENGTH` | at once |
| Followers see past statuses | `status.past-visible-to-followers` | `STATUS_PAST_VISIBLE_TO_FOLLOWERS` | at once |
| Group invite life, longest (hours) | `group-invite.max-expiry-hours` | `GROUP_INVITE_MAX_EXPIRY_HOURS` | at once |
| Sending messages (feature switch) | `feature.messaging` | none, on unless switched off | at once |
| Calls (feature switch) | `feature.calls` | none, on unless switched off | at once |
| New groups (feature switch) | `feature.group-creation` | none, on unless switched off | at once |
| Posting a status (feature switch) | `feature.status-posting` | none, on unless switched off | at once |
| File uploads (feature switch) | `feature.file-uploads` | none, on unless switched off | at once |
