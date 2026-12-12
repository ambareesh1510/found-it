# Task 006 — Push notifications (APNs)

**Status:** Approved 2026-11-28. Backend + frontend implemented on branch `feature/push-notifications`
(committed, `80786c7`). Native iOS wiring done 2026-12-12: APNs callbacks added to `AppDelegate.swift`,
`App/App.entitlements` created with `aps-environment` and wired into both build configs, `cap sync ios`
run. Apple Developer portal has APNs enabled on the App ID and key `38D58YKNP5`; `APPLE_*` creds set in
local `.env`. **Remaining (owner-only):** build/run on a physical device via Xcode (signing), push the
branch + merge to `main`, set `APPLE_*` on the deployed backend (with `APNS_HOST=https://api.push.apple.com`
for TestFlight/App Store), redeploy, and run the end-to-end test.

**Implemented so far (all `./mvnw test` green, 220 tests; `npm run lint`/`build` green):**
`device_tokens` table + entity/repo, `PushService` + `ApnsPushSender` (APNs over HTTP/2 + ES256
provider token, no new dependency), `POST`/`DELETE /notifications/device-token`, push added to
`FoundMatchNotifier`, new `ChatMessageNotifier` wired into `ChatServiceJPAImpl`, APNs config +
`.env.template`, `postgres/04-device-tokens.sql`, frontend `platform/pushNotifications.js` wired
into `App.jsx`, and the `@capacitor/push-notifications` dependency. Docs updated.

**Still blocked (need Xcode + an Apple Developer account):** add the Push Notifications capability
in Xcode; enable APNs on the App ID and set the `APPLE_*` key values in `.env` (push reuses the Sign
in with Apple key — one key with both services enabled); `npx cap sync ios`; end-to-end delivery test
on a simulator/device.

Deliver native iOS push notifications over **APNs** for two events:

1. **Found Item Matches** — a second delivery channel for the existing alert (today email-only via
   `FoundMatchNotifier`): when a FOUND item is posted, push the owners of matching open LOST reports.
2. **New chat messages** — push the recipient of a chat message when they are not actively connected.

Mirrors the existing notification pattern (`FoundMatchNotifier` → `EmailService`): async,
best-effort, one send per recipient, failures logged and swallowed.

## Client decisions (chosen in review 2026-11-28)

1. **Events:** Found Item Matches **and** new chat messages.
2. **Delivery:** **direct to APNs** with a `.p8` auth key (iOS-only; the Capacitor plugin yields an
   APNs device token directly — no FCM).

## Decided by the agent (open to change in review)

- **Settings gating.**
  - Found-match push: `push_notifications` (master) **and** `found_item_matches` both true.
  - Chat push: `push_notifications` (master) true. No dedicated chat toggle exists; `lost_item_alerts`
    is left unmapped for now (flag for review — it may be the intended chat/own-item toggle).
- **Anti-leak rule (carried from task-005 / docs/security.md).** The **found-match** push carries
  **zero found-item detail** — a bare nudge ("A found item may match your lost report"), optionally the
  recipient's *own* lost-report title. This is the one rule that must hold.
- **Chat push content.** Chat is between two users who already share a thread, so a preview is normal
  messaging UX: title = sender display name, body = short message preview (≤ ~120 chars). Reviewable.
- **Chat suppression.** Push the recipient only when `ChatRealtimeSessionRegistry` reports **no active
  WebSocket session** for them — don't notify someone already in the conversation.
- **Delivery mechanics.** `@Async` (already enabled on `AppApplication`), best-effort, de-duped by
  recipient. APNs via Java's `HttpClient` (HTTP/2) + an ES256 provider token (`jjwt`) — no new
  dependency, mirroring `AppleTokenClient`. Found-match push fires on FOUND
  **creation** only (MVP), reusing the existing `FoundMatchNotifier` trigger.
- **Token lifecycle.** Register/refresh on native app foreground/login; delete on logout and on an
  APNs `BadDeviceToken`/410 response (prune dead tokens).

## Plan

### Native prerequisites — BLOCKED until Xcode reinstall + Apple Developer account
- Add the **Push Notifications** capability in Xcode (writes the entitlement; cannot be done in code)
  and enable **Push Notifications** on the App ID in the portal.
- Use an Apple key (`.p8`) with **APNs enabled**. The project reuses the **Sign in with Apple key**
  (one key with both services enabled), so push reads `APPLE_KEY_ID`, `APPLE_TEAM_ID` and
  `APPLE_PRIVATE_KEY_PEM` — no push-specific key vars. The only push settings are the non-secret
  `APNS_TOPIC` (= bundle id `com.gtcapstone.foundit`) and `APNS_HOST` (sandbox for dev/simulator,
  `api.push.apple.com` for release), both with defaults in `application.yaml`/`.env.template`;
  documented in `docs/security.md`. **Never commit the key.**

### Schema (needs a `docker compose down -v` reset — task-001 applies)
- New table `device_tokens`: `id`, `user_id` (FK → users, indexed), `token` (unique), `platform`
  ('ios'), `created_at`, `last_seen_at`. Add `postgres/0x-device-tokens.sql`.
- `docs/data-model.md`: new table + relationship.

### Backend (buildable + unit-testable NOW, without Xcode/Apple)
1. `shared/domain/DeviceToken` + `shared/infra/DeviceTokenRepository` (+ fake under
   `test/.../test_implementations/`).
2. `shared/service/PushService`:
   - `registerToken(userId, token, platform)` / `removeToken(userId, token)`.
   - `sendToUser(userId, title, body, data)` — loads the user's tokens, sends via pushy, prunes tokens
     APNs rejects. One failure never throws to the caller.
   - A `PushSender` seam (interface) so tests use a recording fake, not a live APNs connection.
3. `shared/infra/NotificationController`: `POST /notifications/device-token` (register) and
   `DELETE /notifications/device-token` (remove). Auth required; thin controller → service; authz
   (the token belongs to the authenticated user) in the service, per AGENTS.md.
4. Extend `items/service/FoundMatchNotifier`: after the email branch, for each eligible owner
   (`push_notifications && found_item_matches`), `pushService.sendToUser(...)` with the minimal
   nudge — no found-item fields.
5. New `chat/service/ChatMessageNotifier` (feature package `chat`): `@Async notify(threadId,
   senderId, recipientId, preview)`; skip if recipient has a live WS session or `push_notifications`
   is off; else `pushService.sendToUser(...)`. Called from `ChatServiceJPAImpl.sendMessage` after
   `broadcastNewMessage` (recipient = the thread's other user).

### Frontend (writable NOW; executes only in the native build)
6. Add `@capacitor/push-notifications`. In the native app only (`isNativeApp()`), on login: request
   permission, `register()`, and `POST /notifications/device-token` with the APNs token; `DELETE` on
   logout. Errors render inline (no `window.alert`, per ui-spec). Permission denial is non-fatal.

### Docs
- `docs/api.md` — the new register/remove endpoints.
- `docs/data-model.md` — `device_tokens`.
- `docs/security.md` — push obeys the minimal-content rule; APNs secrets.
- `docs/design/ui-spec.md` — Found Item Matches also delivered via push; chat messages push when
  offline. Update the "notifications not wired up" note.

## Tests (fakes, per AGENTS.md — no real DB, no live APNs)
- `PushServiceTest`: sends to all of a user's tokens; prunes a token APNs rejects; one send failure
  does not stop the rest; no-token user is a no-op.
- `FoundMatchNotifierTest` (extend): pushes an eligible owner; **payload contains no found-item
  fields** (anti-leak guard); skips when `push_notifications` or `found_item_matches` is off; de-dupes.
- `ChatMessageNotifierTest`: pushes the offline recipient; skips when recipient has a live session;
  skips when `push_notifications` off; never pushes the sender.
- `NotificationControllerTest` (`@WebMvcTest`): register/remove happy path; **401** unauthenticated;
  **403**/ownership enforced in service.
- Keep `ChatServiceJPAImpl` and `createItem` tests green; assert the notifier is invoked.

## Verification
- `cd backend/app && ./mvnw test`; `cd frontend && npm run lint && npm run build`.
- **End-to-end (BLOCKED until Xcode + Apple):** on a simulator (iOS 16+ on Apple Silicon) or device,
  sign in, confirm a token is registered; post a matching FOUND item → owner gets a push with no
  item detail; send a chat message to an offline user → they get a push; confirm no push when the
  recipient is actively connected or has push off.

## Risks / notes
- **Anti-leak is the whole point for found-match push** — the `FoundMatchNotifierTest` content
  assertion is the guard; review it closely. Chat previews are the users' own data and are allowed.
- **Cannot be tested end-to-end without the Xcode reinstall and an Apple Developer account** (.p8
  key + entitlement). All backend logic is fully unit-testable now; real delivery is deferred.
- **Schema reset** required locally (`down -v`) until migration tooling (task-001) lands.
- **Token hygiene:** prune on APNs 410/BadDeviceToken to avoid sending to dead tokens; a token can
  belong to a new user after a device changes hands — register upserts by token.
- **Spam:** a loser matching many found items gets many pushes (same bound as the email path). MVP
  accepts this; a digest/ledger is future work.
