# Installation Guide: Found It (GT Lost and Found)

Version 1.0, December 5, 2026
Repository: https://github.com/ambareesh1510/found-it
Prepared for: Ann McClellan

> **Apple App Store installation is not yet available.** The iOS app is on TestFlight for internal testers. This document will be updated when the app is approved for the App Store.

---

## 1. About This Guide

Found It is a lost-and-found web application for the Georgia Tech community. It has a React frontend, a Spring Boot backend, and a PostgreSQL database with the PostGIS extension for location search.

This guide explains how to download the source code, configure it, build it, and run it. The recommended setup uses Docker Compose. One command starts the database, the backend, the frontend, and an optional database tool (pgAdmin). Section 7.3 describes a manual setup without Docker.

Read Sections 2 to 6 before you start. Section 7 gives the run commands. Section 10 lists common problems and fixes.

---

## 2. Pre-requisites

### 2.1 Hardware

| Item | Minimum | Recommended |
| --- | --- | --- |
| Processor | Quad-core, 2.0 GHz | Quad-core or better |
| Memory (RAM) | 8 GB | 16 GB (Docker runs four containers) |
| Free disk space | 5 GB (Docker images and build output) | 10 GB |
| Network | Internet access to download images and packages | Same |

### 2.2 Software

| Software | Version | Needed for | Download |
| --- | --- | --- | --- |
| Git | Any recent version | Downloading the source code | [git-scm.com](https://git-scm.com/downloads) |
| Docker Desktop (includes Docker Compose) | Current release | Recommended run method | [docker.com](https://www.docker.com/products/docker-desktop/) |
| Node.js | 22 or later | Frontend development and the manual run | [nodejs.org](https://nodejs.org/) |
| Java Development Kit (JDK) | 21 | Manual builds and the manual run | [adoptium.net](https://adoptium.net/) (Temurin 21) |
| Terminal | Any | Running the commands in this guide | Included with the operating system |

Supported operating systems: macOS, Linux, or Windows 10 or 11 with WSL 2.

Docker Desktop and Git are enough to run the full application (Section 7.1). Node.js is also needed for frontend development (Section 7.2) and the manual run (Section 7.3). The JDK is needed only for manual builds and the manual run (Sections 5.3 and 7.3).

### 2.3 Accounts (needed for some features)

| Account | Needed for | Required? | Link |
| --- | --- | --- | --- |
| Brevo (email service) | Account verification and password-reset emails. Without it, new users cannot verify their account, so they cannot log in. | Yes, for full use | [brevo.com](https://www.brevo.com/) |
| Google Cloud project | Google sign-in and the Google Maps key | Optional | [console.cloud.google.com](https://console.cloud.google.com/) |

---

## 3. Dependent Libraries and Software

With Docker, these are downloaded automatically during the build. For the manual setup (Section 7.3), install the tools in Section 2.2. Maven and npm install the project libraries.

| Component | Version | Purpose | Link |
| --- | --- | --- | --- |
| PostgreSQL with PostGIS (Docker image `postgis/postgis:18-3.6`) | PostgreSQL 18, PostGIS 3.6 | Database with spatial search | [postgis.net](https://postgis.net/) |
| pgAdmin (Docker image `dpage/pgadmin4`) | Latest | Optional web tool for browsing the database | [pgadmin.org](https://www.pgadmin.org/) |
| Node.js (Docker image `node:22-alpine`) | 22 | Frontend build and development server | [nodejs.org](https://nodejs.org/) |
| Java (Docker image `eclipse-temurin:21-jre`) | 21 | Backend runtime | [adoptium.net](https://adoptium.net/) |
| Maven Wrapper (`./mvnw`, included in the repository) | Maven 3.9 | Backend build and tests. A separate Maven install is not needed. | [maven.apache.org](https://maven.apache.org/) |
| Spring Boot | 4 | Backend framework | [spring.io](https://spring.io/projects/spring-boot) |
| React and Vite | React 19, Vite 7 | Frontend framework and build tool | [react.dev](https://react.dev/), [vite.dev](https://vite.dev/) |
| npm packages | Pinned in `frontend/package-lock.json` | Frontend libraries | Installed with `npm ci` (Section 5.3) |

---

## 4. Download Instructions

Open a terminal and run:

```bash
git clone https://github.com/ambareesh1510/found-it.git
cd found-it
```

All commands in this guide assume you are in the `found-it` folder, the one that contains `docker-compose.yml`.

---

## 5. Build Instructions

The software is delivered as source code, so you build it on your computer. First create the configuration files in Sections 5.1 and 5.2. Then build (Section 5.3).

### 5.1 Backend configuration: `backend/app/.env`

From the `found-it` folder, create the file from the template:

```bash
cp backend/app/.env.template backend/app/.env
```

Open `backend/app/.env` in a text editor and fill in the values below. Keep every line, including the lines you leave blank. Do not commit this file to Git. It contains secrets.

| Variable | Value to use | Notes |
| --- | --- | --- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://postgres:5432/lost_and_found` | Required. Use `postgres` as the host in Docker. Use `localhost` for a manual backend run. |
| `SPRING_DATASOURCE_USERNAME` | `user` | Required. Must match `POSTGRES_USER` in `docker-compose.yml`. |
| `SPRING_DATASOURCE_PASSWORD` | A password you choose | Required. Must be exactly the same as `POSTGRES_PASSWORD`. |
| `SPRING_DATASOURCE_DRIVER_CLASS_NAME` | Keep the template value | Required. Do not change. |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | `update` | Required. Creates or updates database tables at startup. |
| `SPRING_PROFILES_ACTIVE` | `dev` | Required. Local profile. Signs login tokens with the HMAC key. |
| `JWT_HMAC_SECRET_KEY` | Output of `openssl rand -base64 32` | Required. Secret. Generate a new value for your installation. |
| `JWT_EXPIRATION_TIME` | `86400000` | Required. Login session length in milliseconds (one day). |
| `JWT_ES256_PRIVATE_KEY_PEM`, `JWT_ES256_PUBLIC_KEY_PEM` | Leave blank | Not needed locally. Used only by the production profile. |
| `POSTGRES_PASSWORD` | Same value as the datasource password above | Required. Used by the database container when it first starts. |
| `PGADMIN_DEFAULT_PASSWORD` | A password you choose | Required. Login password for pgAdmin (login email `admin@admin.com`). |
| `DEV_HOSTNAME` | `http://localhost:5173` | Required. Address of the frontend. Used for allowed web origins and email links. |
| `PROD_HOSTNAME` | `https://your-frontend.example.com` | Required to start. Not used on your computer. |
| `FRONTEND_URL` | Leave commented out | Optional. Defaults to `DEV_HOSTNAME`. |
| `BREVO_API_KEY` | Brevo API key starting with `xkeysib-` | Required for email. Create it in Brevo under SMTP & API, then API keys. An `xsmtpsib-` key is an SMTP key and is rejected. |
| `EMAIL_FROM` | `GT Lost and Found <your-verified-address>` | Required for email. The sender address must be verified in Brevo under Senders. |
| `GOOGLE_OAUTH2_CLIENT_ID`, `GOOGLE_OAUTH2_CLIENT_SECRET` | Google values, or any text if you skip Google sign-in | Required to start. Setup is in Section 8.1. |
| `GOOGLE_CLIENT_IDS` | Web and iOS client IDs, separated by commas | Optional. Needed only for native Google or Apple sign-in. |
| `NATIVE_ORIGINS` | `app://localhost` | Optional. Needed only for the iOS app. |
| `APPLE_BUNDLE_IDS`, `APPLE_TEAM_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY_PEM` | Leave blank | Optional. Sign in with Apple, not covered in this guide. |

To generate the HMAC secret key:

```bash
openssl rand -base64 32
```

Copy the output into `JWT_HMAC_SECRET_KEY`.

### 5.2 Frontend configuration: `frontend/.env`

```bash
cp frontend/.env.example frontend/.env
```

Fill in the values below. Leave a value blank if you do not use that feature. The file must exist, even if all values are blank, because Docker Compose reads it.

| Variable | Required | Notes |
| --- | --- | --- |
| `VITE_API_URL` | No (local) | Leave blank for local use. Docker sets it to `http://localhost:8080` for the frontend container. |
| `VITE_GOOGLE_MAPS_API_KEY` | Optional | Google Maps key. Without it, map picking and place search are limited (Section 8.2). |
| `VITE_GOOGLE_WEB_CLIENT_ID` | Optional | Web OAuth client ID for Google sign-in (Section 8.1). |
| `VITE_GOOGLE_IOS_CLIENT_ID`, `VITE_APPLE_CLIENT_ID` | No | iOS app only (Section 8.3). |

### 5.3 Build commands

**Option A: Docker (recommended).** Builds all containers. Run from the `found-it` folder:

```bash
docker compose --env-file backend/app/.env build
```

The `--env-file` option is required. The database password is read from that file.

**Option B: Manual build.** Requires JDK 21 and Node.js 22 or later (Section 2.2).

```bash
cd backend/app
./mvnw clean package
cd ../../frontend
npm ci
npm run build
```

The backend build creates `backend/app/target/`. The frontend build creates `frontend/dist/`.

---

## 6. Installation of the Application

The application runs from the folder you downloaded. Nothing is installed in system folders. After Section 5, the folder must have this structure:

| Path | Contents | Created by |
| --- | --- | --- |
| `docker-compose.yml` | Defines the four Docker services | Repository |
| `backend/` and `backend/app/` | Backend Dockerfile, Spring Boot source, Maven Wrapper | Repository |
| `backend/app/.env` | Backend secrets and settings | You (Section 5.1) |
| `backend/app/target/` | Built backend JAR | Manual build (Section 5.3) |
| `frontend/` | React and Vite source, package files | Repository |
| `frontend/.env` | Frontend settings | You (Section 5.2) |
| `frontend/dist/` | Built frontend files | Manual build (Section 5.3) |
| `postgres/` | Database setup scripts (`01-init.sql`, `02-timeline-search.sql`, `03-user-settings.sql`) and the pgAdmin server file | Repository |
| `docs/` | This guide, the design document, and the other project documents | Repository |

The database scripts in `postgres/` run automatically the first time the database container starts with an empty data volume. Do not edit them unless you know the effect on the database.

---

## 7. Run Instructions

### 7.1 Run everything with Docker (recommended)

Start Docker Desktop first, and wait until it reports that it is running. Then, from the `found-it` folder:

```bash
docker compose --env-file backend/app/.env up
```

Add `-d` after `up` to run in the background. The first start takes several minutes while images download.

| Service | Address | Notes |
| --- | --- | --- |
| Frontend (the app) | http://localhost:5173 | Open this in a browser. |
| Backend health check | http://localhost:8080/test | Shows the word `Hello` when the backend is running. |
| pgAdmin (database tool) | http://localhost:5050 | Log in with `admin@admin.com` and `PGADMIN_DEFAULT_PASSWORD`. The server "Lost and Found DB" is already set up. Enter `SPRING_DATASOURCE_PASSWORD` when asked. |
| PostgreSQL | localhost:5432 | Database `lost_and_found`, user `user`. |

**Stop the application** (keeps the data):

```bash
docker compose --env-file backend/app/.env stop
```

**Start it again:**

```bash
docker compose --env-file backend/app/.env start
```

**Reset the database.** This deletes all accounts, items, and chats. The setup scripts run again on the next start.

```bash
docker compose --env-file backend/app/.env down -v
```

### 7.2 Frontend development with the backend in Docker

Use this when you want to change frontend code and see the changes right away.

```bash
docker compose --env-file backend/app/.env up -d postgres laf-backend
cd frontend
npm ci
npm run dev
```

Open http://localhost:5173. Press Ctrl+C in the terminal to stop the frontend.

### 7.3 Manual run without Docker (advanced)

This needs PostgreSQL 18 with PostGIS 3.6 running on localhost:5432, with a database named `lost_and_found` and a user named `user`, and JDK 21. The easiest way to get the database is to start only the database container:

```bash
docker compose --env-file backend/app/.env up -d postgres
```

Spring Boot does not read the `.env` file by itself. Export each variable from `backend/app/.env` in your terminal before you start the backend. Set `SPRING_DATASOURCE_URL` to `jdbc:postgresql://localhost:5432/lost_and_found`. Values with spaces, such as `EMAIL_FROM`, must be quoted.

```bash
cd backend/app
./mvnw spring-boot:run
```

In a second terminal:

```bash
cd frontend
npm ci
npm run dev
```

Then open http://localhost:5173. The frontend calls the backend at http://localhost:8080 by default.

---

## 8. Optional Setup

### 8.1 Google sign-in (web)

1. In Google Cloud Console, create or select a project. Configure the OAuth consent screen. While the app is in Testing mode, only accounts listed as test users can sign in.
2. Go to APIs and Services, then Credentials. Create an OAuth client ID of type Web application.
3. Under Authorized redirect URIs, add exactly: `http://localhost:8080/login/oauth2/code/google`
4. Copy the client ID and client secret. Put them in `backend/app/.env` as `GOOGLE_OAUTH2_CLIENT_ID` and `GOOGLE_OAUTH2_CLIENT_SECRET`. Put the client ID in `frontend/.env` as `VITE_GOOGLE_WEB_CLIENT_ID`, and in `backend/app/.env` as `GOOGLE_CLIENT_IDS`.
5. Restart the services: `docker compose --env-file backend/app/.env up -d`

### 8.2 Google Maps

1. In the same Google Cloud project, link a billing account. Google Maps requires billing to be enabled.
2. Enable these APIs: Maps JavaScript API, Places API, and Geocoding API.
3. Create an API key. Under Application restrictions, choose HTTP referrers and add `http://localhost:5173/*`. Under API restrictions, select only the three APIs above.
4. Put the key in `frontend/.env` as `VITE_GOOGLE_MAPS_API_KEY`. Restart the frontend (Section 7.2, or `docker compose --env-file backend/app/.env up -d --build frontend`).

### 8.3 iOS app (developer build, not App Store)

The iOS app is the same web app inside a native shell (Capacitor). This section covers building it in Xcode for the Simulator or a development device. Distribution through TestFlight is for internal testers only. App Store distribution is not yet available.

Requirements: a Mac with Xcode installed from the Mac App Store, and a public HTTPS backend. A phone cannot reach `localhost` on your computer, so set `VITE_API_URL` in `frontend/.env` to the public backend address.

```bash
cd frontend
npm ci
npm run build
npx cap sync ios
npx cap open ios
```

In Xcode, select the App target, open Signing & Capabilities, choose your team, select a simulator at the top, and press Cmd+R. Sign in with Apple needs an Apple Developer App ID with the Sign in with Apple capability and a Sign in with Apple key. iOS Google sign-in needs its own OAuth client. These setup steps are not covered in this guide.

After any frontend change, run `npm run build` and `npx cap sync ios` again, then press Cmd+R in Xcode. The iOS app runs the copy of the web app that `cap sync` places inside the project. The hosted website is a separate copy and does not update it.

---

## 9. Verify the Installation

1. Run `curl http://localhost:8080/test`. The response should be `Hello`.
2. Open http://localhost:5173. The login page should appear.
3. Register a new account. A verification email is sent through Brevo. Click the link in the email, then log in. If the email does not arrive, see Section 10.
4. Optional tests.
   - Backend: `cd backend/app && ./mvnw test`. Without a local JDK 21, run:
     `docker run --rm -v "$(pwd)/backend/app":/app -w /app maven:3.9-eclipse-temurin-21 mvn test`
   - Frontend: `cd frontend && npm test && npm run lint && npm run build`

---

## 10. Troubleshooting

| Symptom | Likely cause | Corrective action |
| --- | --- | --- |
| Compose stops with an error about POSTGRES_PASSWORD or "set POSTGRES_PASSWORD in backend/app/.env" | The `--env-file` option was left out. | Run the command with `--env-file backend/app/.env`. |
| Compose reports that `frontend/.env` is missing | The file was not created. | Run `cp frontend/.env.example frontend/.env` (Section 5.2). |
| The backend stops at startup and reports an unresolved placeholder or missing property (for example JWT_EXPIRATION_TIME or PROD_HOSTNAME) | A required line is missing from `backend/app/.env`. | Add the line with the value from Section 5.1. Keep every template line. |
| `password authentication failed for user "user"` | POSTGRES_PASSWORD and SPRING_DATASOURCE_PASSWORD are different, or the database was created with an older password. | Make the two values match. Then run `docker compose --env-file backend/app/.env down -v` and start again. This deletes the database. |
| `port is already in use` (5432, 5050, 5173, or 8080) | Another program uses the port. | Stop that program, or change the left-hand port number in `docker-compose.yml`. |
| The page says "Could not reach the server" | The backend is not running, or the frontend points to the wrong address. | Run `docker compose --env-file backend/app/.env ps`. Check http://localhost:8080/test. Read the backend logs with `docker compose --env-file backend/app/.env logs laf-backend`. |
| Registration succeeds but no verification email arrives | BREVO_API_KEY is wrong, or the sender is not verified in Brevo. | Use a key that starts with `xkeysib-`. Verify the sender in Brevo under Senders. Check the backend logs for a Brevo error. |
| Login says the account is not verified | The verification link was not clicked. | Click the link in the email. On the login page, use "Resend verification email". |
| The verification link opens the wrong address | DEV_HOSTNAME or FRONTEND_URL is not the frontend address. | Set DEV_HOSTNAME to `http://localhost:5173`, then restart the backend. |
| Google sign-in shows `redirect_uri_mismatch` | The redirect URI in Google Cloud does not match the backend address. | Add `http://localhost:8080/login/oauth2/code/google` exactly as written (Section 8.1). |
| The map shows a "limited" message, or a Maps error about the referrer | The key is missing, an API is not enabled, billing is off, or the referrer is not allowed. | Follow Section 8.2. Add `http://localhost:5173/*` to the allowed referrers. |
| `vite: command not found` | Frontend packages are not installed. | Run `npm ci` in the `frontend` folder. |
| npm or Vite fails with an error about the Node.js version | Node.js is older than 22. | Install Node.js 22 or later from nodejs.org, then reopen the terminal. |
| `release version 21 not supported` during `./mvnw clean package` | The installed JDK is not version 21. | Install JDK 21 (Temurin), or use the Docker build in Section 5.3. |
| A blank page at http://localhost:5173 | A stale development cache, or a script error. | Stop the frontend. Run `npm run dev -- --force`. Hard-refresh the page, and check the browser console for errors. |
| The app shows old behavior after an update | The old build or container is still running. | Run `docker compose --env-file backend/app/.env up -d --build`, then hard-refresh the browser. |
| Login fails with a server error after a long time away | An old saved login token has expired. | Clear the site data for localhost:5173 in the browser, then log in again. Use the latest version of the code. |
| iOS app: "Could not reach the server" | The app was built before the backend address was set, or the old copy is still installed. | Set `VITE_API_URL`, run `npm run build` and `npx cap sync ios`, then Product, Clean Build Folder, and Cmd+R in Xcode. |

---

## 11. Known Limitations and Updates

Known limitations and open items for version 1.0 are listed in [release-notes.md](release-notes.md). This guide will be updated when the iOS app is approved for the App Store.
