# Release Notes: Found It (GT Lost and Found)

**Project:** Found It (GT Lost and Found)
**Repository:** https://github.com/ambareesh1510/found-it
**Team:** DCD-6137
**Client:** Ann McClellan
**Release version:** 1.0
**Release date:** December 5, 2026 (handoff draft)

This is the first release. It lists the features, the bugs fixed during development, and the known defects and missing functionality at the time of handoff. The installation steps are in [install-guide.md](install-guide.md).

---

## 1. New Software Features (version 1.0)

### Accounts and sign-in
- **Registration with email verification.** New users receive a verification email through Brevo before they can log in.
- **Login and logout.** Logout ends the session on the server.
- **Forgot and reset password.** Reset links are emailed and expire.
- **Google sign-in.** Works in the browser and inside the iOS app.
- **Sign in with Apple.** Available inside the iOS app. It needs the Apple Developer setup described in Section 3.
- **Account deletion.** Deleting the account from Settings signs the user out and removes the name, email, and photo. Posts stay visible and show as from a deleted user. Saved searches are deleted.

### Reporting items
- **Report a lost item.** Choose a category, a title, a description, a place, a date and time, and an optional reward.
- **Report a found item.** Choose a category, a title, a description, a place, and a date and time.
- **Photos.** Add a photo from the camera or the photo library in the iOS app. In the browser, choose a file.
- **Edit and delete your own reports.**
- **Place picker.** Pick a place on the map, search for a place by name, or use your current location.
- **Resolution.** The owner marks an item as resolved, and the other party confirms it in chat.

### Searching for a lost item
- **Declare, then search.** The user chooses a category and a place and time, and the search is recorded on the server before any results are shown.
- **Search area.** Found-item reports within 1 mile and within 12 hours before or after the declared time.
- **Timeline search.** An option to search with the coarse location history kept on the phone (see Section 1, Timeline).

### Browsing for a found item
- **Open lost reports.** A finder can browse open lost reports and contact the owner.
- **Contact the owner.** Starts a chat thread about the item.

### Map
- **Campus map view.** Shows item markers. Clicking a marker shows the item.
- **Distance filter.** Filters items by distance from the user's location.

### Messages
- **Chat threads per item.** Messages update in real time over a WebSocket connection.
- **Claims.** A claimant can claim an item, and the owner can accept or reject the claim.

### Profile and settings
- **Edit profile.** Change the name and the profile image.
- **My Items.** Lists your reports with their status.
- **Settings.**
  - Location access.
  - Private profile.
  - Push notifications, lost-item alerts, found-item matches, notification sound, and email updates (see Section 3 for what is delivered).
- **Timeline.** Records the device's coarse location every five minutes while the app is open. History stays on the device for seven days. Turning Timeline off deletes the saved history.

### Email alerts
- **Found-item match emails.** Sent when a found item matches a lost report and both Email Updates and Found Item Matches are on.

### Privacy
- **Privacy policy page** at `/privacy`, linked from the sign-in page. Google's consent screen and the App Store listing both ask for this page.

### iOS app (Capacitor)
- The same app runs inside an iOS shell. It uses the camera, the photo library, location, and the iOS Keychain for the session token.
- The iOS app is built and run in Xcode. Distribution is not covered in this release (see Section 3).
- The app icon is set in the Xcode asset catalog (1024 by 1024 pixels, opaque).

---

## 2. Bug Fixes

### Fixed during development (earlier records)
- **Registration validation.** Corrected errors in the registration form validation and error handling.
- **Item input validation.** Fixed input validation for `POST /items`.
- **Image upload handling.** Fixed bugs in the backend image upload handling.
- **Map markers.** Fixed rendering of dynamic markers on the map view.

### Fixed during final integration
- **Wrong-password login returned a server error (HTTP 500).** It now returns HTTP 401 with "Incorrect email or password."
- **Sign-in failed when an old saved login had expired.** The server rejected the expired token before it checked the password, and the app kept sending it. The server now ignores expired tokens, and the app clears a saved session it cannot use.
- **Google sign-in on the web returned to the login page.** Browsers blocked the cross-site session cookie. The server now passes the token to the app in the URL fragment, and the app stores it.
- **iOS requests were blocked by the server's CORS rules.** The app sent requests from `capacitor://localhost`, which the server did not allow. The iOS origin is now `app://localhost`, and the Capacitor configuration uses `server.iosScheme`.
- **iOS network calls failed inside the web view.** Native HTTP is now enabled in the Capacitor configuration, so API calls use iOS networking.
- **Google iOS sign-in used a placeholder URL scheme.** The real reversed client ID is now in the app's `Info.plist`.
- **Profile and chat screens were cut off on a phone.** The pages now show one panel at a time on narrow screens, and the Profile menu fits the phone width.
- **Timeline data stayed on the device after the feature was turned off.** Turning Timeline off now deletes the saved history.

---

## 3. Known Bugs, Defects, and Missing Functionality

### Not delivered in this release
- **Notifications other than found-item match emails.** Push notifications, lost-item alerts, notification sound, and the weekly email summary can be turned on in Settings, but nothing is sent yet. The settings are saved for future use.
- **Apple App Store and TestFlight distribution.** Not completed. We will address this in the week of December 7, 2026. Apple setup is also needed for Sign in with Apple to work in a signed build: an App ID with the Sign in with Apple capability, a Sign in with Apple key, and the Xcode signing capability.

### Open defects
- **Map on iOS.** The Google Maps key must allow the `app://localhost` referrer for the map to load in the iOS app. This was not verified on a device.
- **Google Maps legacy APIs.** The place search uses Google's legacy Places Autocomplete and Geocoding APIs. Google still supports them for existing projects, and the browser shows a deprecation warning. Moving to the new Place Autocomplete element is a separate task.
- **iOS device testing is incomplete.** Camera, photo library, location, and the chat WebSocket have not all been tested end to end on a physical iPhone. The Simulator needs a simulated location (Features, then Location).
- **Free-tier backend sleep.** The hosted backend on Render's free plan sleeps when idle. The first request after a pause can be slow.
- **Item photos stored in the database.** Photos are stored as base64 text in the database, which makes the database larger. Object storage is not implemented.
- **No rate limiting.** Login, password reset, resend-verification, and search requests are not rate limited.
- **CSRF protection is disabled.** Web sessions rely on the SameSite cookie setting and the CORS allowlist. The iOS app sends a bearer token and is not affected.
- **Apple token revocation is best-effort.** If Apple cannot be reached when an account is deleted, the revocation is skipped and logged. Apple refresh tokens are stored unencrypted in the `users.apple_refresh_token` column.
- **Schema changes at startup.** The backend uses `ddl-auto: update`. There is no migration tool yet.
- **Frontend tests cover logic only.** Screen components have no automated tests.

### Open items before handoff
- **Google consent screen.** Confirm the OAuth consent screen is published. While it is in Testing mode, only the listed test users can sign in.
- **Local API port.** The frontend calls the backend at `http://localhost:8080`. The client has asked to confirm whether a different port is intended.

---

## 4. Compatibility

| Item | Version |
| --- | --- |
| Backend | Java 21, Spring Boot 4 |
| Frontend | React 19, Vite 7, Node.js 22 or later |
| Database | PostgreSQL 18 with PostGIS 3.6 |
| Containers | Docker Compose |
| iOS app | Capacitor 8, Xcode (current release) |
