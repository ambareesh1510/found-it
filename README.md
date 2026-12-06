# Found It (GT Lost and Found)

Found It is a lost-and-found application for the Georgia Tech community. People report lost and found items on a map, search for items near a lost item, and message each other about a match. It has a React web app, a Spring Boot backend, and a PostgreSQL database with PostGIS for location search. The same web app runs as an iOS app through Capacitor.

## Documentation

| Document | Link |
| --- | --- |
| Release notes (version 1.0, features, bugs, known issues) | [docs/release-notes.md](docs/release-notes.md) |
| Installation guide (prerequisites, build, run, troubleshooting) | [docs/install-guide.md](docs/install-guide.md) |
| Detailed design document | [docs/Detailed_Design_Document_v2.pdf](docs/Detailed_Design_Document_v2.pdf) |
| Technical specifications (architecture, API, data model, security) | [docs/specifications.md](docs/specifications.md) |

## Features

**Accounts**
- Registration with email verification, login, logout, and forgot or reset password
- Google sign-in on the web and in the iOS app
- Sign in with Apple in the iOS app (needs the Apple setup in the install guide)
- Account deletion from Settings

**Items**
- Report a lost item (with an optional reward) or a found item
- Photos from the camera or photo library in the iOS app, or from a file in the browser
- Edit and delete your own reports
- Pick a place on the map, search by place name, or use your current location
- Owners mark items as resolved, and the other party confirms in chat

**Searching**
- Lost search: choose a category, then a place and time. The search is saved on the server, and results are shown only after that. Results are found-item reports within 1 mile and within 12 hours of the declared time.
- Timeline search: an option to use the device's recent location history
- Finders can browse open lost reports and contact the owner

**Map**
- Campus map with item markers and a distance filter

**Messages**
- Chat threads per item, updated in real time over a WebSocket
- Claims: a claimant can claim an item, and the owner can accept or reject it

**Profile and settings**
- Edit profile, including profile image
- My Items, grouped by lost and found, active and resolved
- Settings for location access, private profile, and notifications
- Timeline on or off. When it is on, the app records the device's coarse location every five minutes while open and keeps it on the device for seven days.

**Email**
- Account verification and password-reset emails through Brevo
- Found-item match emails, sent when Email Updates and Found Item Matches are both on

For the full list of features, known bugs, and open items, see [docs/release-notes.md](docs/release-notes.md).

## Stack

- Frontend: React 19, Vite 7, React Router 7, Capacitor 8 (iOS)
- Backend: Java 21, Spring Boot 4, Spring Security (JWT), Spring Data JPA, WebSocket
- Database: PostgreSQL 18 with PostGIS 3.6
- Local run: Docker Compose (database, backend, frontend, pgAdmin)
- Hosting used by the team: Render (backend and static frontend), Neon (PostgreSQL), Brevo (email)

## Repository layout

```text
.
├── backend/              Dockerfile and backend/app (Spring Boot source, Maven Wrapper, env template)
├── frontend/             React and Vite app, Capacitor iOS project in frontend/ios
├── postgres/             Database setup scripts and pgAdmin server file
├── docs/                 Install guide, release notes, design document, specifications, task plans
├── docker-compose.yml    Runs the four local services
└── README.md
```

## Quick start (Docker)

You need Git and Docker Desktop. The full instructions are in [docs/install-guide.md](docs/install-guide.md).

```bash
git clone https://github.com/ambareesh1510/found-it.git
cd found-it
cp backend/app/.env.template backend/app/.env
cp frontend/.env.example frontend/.env
# Edit backend/app/.env: set the database password, JWT_HMAC_SECRET_KEY, and the other required values.
docker compose --env-file backend/app/.env up --build
```

The `--env-file` option is required. The database password is read from `backend/app/.env`.

| Service | Address |
| --- | --- |
| Frontend | http://localhost:5173 |
| Backend | http://localhost:8080 (check with http://localhost:8080/test) |
| pgAdmin | http://localhost:5050 |
| PostgreSQL | localhost:5432 |

## Running without Docker

**Frontend with the backend in Docker** (for frontend development):

```bash
docker compose --env-file backend/app/.env up -d postgres laf-backend
cd frontend
npm ci
npm run dev
```

**Backend on your computer** needs JDK 21 and a PostGIS database. Spring Boot does not read `.env` files, so export the variables first. The install guide explains the details.

## Configuration

Copy both templates, then fill in the values:

- `backend/app/.env` from `backend/app/.env.template`. Required values include the datasource settings, `JWT_HMAC_SECRET_KEY`, `JWT_EXPIRATION_TIME` (`86400000` for one day), `DEV_HOSTNAME`, `PROD_HOSTNAME`, and the Google client settings. Email needs `BREVO_API_KEY` and `EMAIL_FROM`.
- `frontend/.env` from `frontend/.env.example`. Maps, Google, and Apple values are optional for local use.

Every variable is listed in the install guide, Section 5. Never commit these files.

Google sign-in, Google Maps, and iOS builds each need a short setup in Google Cloud or Xcode. The install guide covers each one in Section 8.

## iOS app

The iOS app is the web app built with `npm run build`, copied into the Xcode project with `npx cap sync ios`, and run from Xcode. After any frontend change, run both commands again and press Cmd+R in Xcode.

Apple App Store and TestFlight distribution is not complete. We will address it in the week of December 7, 2026. See the release notes.

## Deployment (team's hosted version)

| Part | Service | Notes |
| --- | --- | --- |
| Backend | Render, Docker web service | Root directory `backend`, Dockerfile `./Dockerfile`. Set `SERVER_PORT=10000` and `SPRING_PROFILES_ACTIVE=prod`. The free plan sleeps when idle. |
| Frontend | Render, static site | Root directory `frontend`, build command `npm ci && npm run build`, publish directory `dist`. Add a rewrite from `/*` to `/index.html`. Set the `VITE_*` variables in the site's environment. |
| Database | Neon (PostgreSQL with PostGIS) | Run `postgres/01-init.sql`, then `postgres/02-timeline-search.sql`, then `postgres/03-user-settings.sql` on an empty database. |
| Email | Brevo (HTTPS API) | Render blocks SMTP ports, so email uses the HTTPS API. Use an `xkeysib-` key and a verified sender. |

Enter each backend value in the Render dashboard. Do not copy `.env` files to Render. Changing a Render environment variable triggers a new deploy. On the backend, set `FRONTEND_URL` to the frontend address so that verification and reset links point to it.

## Search defaults

- Lost search radius: 1 mile (1609 m)
- Lost search window: 12 hours before and after the declared time
- Timeline search radius: about half a mile (805 m)

These are the current defaults in `frontend/src/core/lostSearch.js`.

## API summary

The full request and response contracts are in [docs/api.md](docs/api.md).

**Auth**
- `GET /test`
- `POST /auth/register`, `POST /auth/verify`, `POST /auth/resend-verification`
- `POST /auth/login`, `POST /auth/logout`
- `POST /auth/forgot-password`, `POST /auth/reset-password`
- `POST /auth/google`, `POST /auth/apple` (native sign-in)

**Users**
- `GET /users/me`, `PUT /users/me`, `DELETE /users/me`
- `GET /users/me/settings`, `PUT /users/me/settings`
- `GET /users/{userId}`

**Items**
- `POST /items`, `GET /items`, `GET /items/{itemId}`, `PATCH /items/{itemId}`, `DELETE /items/{itemId}`
- `GET /items/nearby?lon=&lat=&radiusMeters=`
- `POST /items/{itemId}/confirm-resolution`

**Searches**
- `POST /searches/lost`

**Claims**
- `POST /claims`, `DELETE /claims/{claimId}`
- `PATCH /claims/{claimId}/accept`, `PATCH /claims/{claimId}/reject`
- `GET /items/{itemId}/claims`, `GET /claims/me`

**Chat**
- `POST /chat/ws-ticket`, a short-lived ticket for the WebSocket
- `WebSocket /ws/chat`
- `GET /chat/threads`, `POST /chat/threads`, `POST /chat/items/{itemId}/thread`
- `GET /chat/threads/{threadId}/messages`, `POST /chat/threads/{threadId}/messages`

`GET /items` accepts the optional query parameters `status`, `category`, `userId`, and `postType`.

## Testing

```bash
# Backend (needs JDK 21, or use the Docker command in the install guide)
cd backend/app && ./mvnw test

# Frontend
cd frontend && npm test && npm run lint && npm run build
```

## Security

Secrets come from `backend/app/.env` and `frontend/.env`, which are not committed. See [docs/security.md](docs/security.md) for the auth model, CORS settings, and known weaknesses.
