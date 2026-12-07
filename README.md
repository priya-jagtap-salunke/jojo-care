# JOJO CARE

Android app for parents, caregivers, and administrators, with a Kotlin API and a relational database.

The project folder was empty, so this is a new app. The public Jojo Care site (https://jojocare.in/) supplied the service list and the hire flow: choose care, review profiles, confirm, then care starts at home. Prices from that page are seeded as editable plans, not fixed rates. The logged-in My Massi app (https://app.mymaasi.com/) was not available, so these screens follow that public flow rather than a pixel copy. Send screenshots if you want the navigation brought closer to the logged-in app.

## Stack

- Android: Kotlin, Jetpack Compose, CameraX, Play services location, OkHttp
- API: Ktor on the JVM. The phone never holds a database password or a service-role key.
- Database: PostgreSQL in production. A local H2 file is the default so the API runs before Postgres is installed.

Supabase is a reasonable Postgres host later. Point `JDBC_URL` at its pooler and keep the Android app talking only to this API.

## What the roles can do

- Admin signs in with email and password. Dashboard counts, clients, caregivers, bookings, attendance review, services and prices, configurable salary rules, payroll, leave, payments, support, reports, audit, and consent-based monitoring.
- Parents sign in with email and password, or reset a password with a mobile OTP. They browse services, request a booking, prefer a shared profile, see the assigned caregiver, attendance photos, invoices, and support.
- Caregivers sign in with mobile OTP only. They see today's families, navigate to the home, and check in and out with a live camera photo and GPS.

Attendance is saved only when the photo came from the in-app camera, the GPS fix is accurate enough, the location is not marked as mock, and the caregiver is inside the family's radius. The server writes the timestamp. A shift stays incomplete until both photos exist. Incomplete shifts stay visible to admin and are excluded from pay unless an admin records a correction. That correction requires a note and is written to the audit log.

Salary rules live in salary policies (monthly, daily, or hourly, grace, late and early deductions, overtime, half-day thresholds, paid leave). Change them in the admin payroll area. Do not treat the seeded policy as your real payroll rule.

Work-session monitoring is optional. The caregiver reads a policy and agrees or declines. A notification stays on screen while a session is recording. The API stores JOJO CARE foreground time and, only if usage access was granted, one total for screen-on minutes. It does not store personal app names, messages, passwords, or keystrokes. On a normal phone this cannot be a reliable background tracker. A company-owned device can post the same totals to `POST /api/v1/admin/monitoring/enterprise`; that row is marked `enterprise` and still requires the caregiver's consent.

## Configure

Copy nothing into the Android app except the API address.

| Variable | Purpose | Local default |
| --- | --- | --- |
| `APP_ENV` | `development` or `production` | development |
| `PORT` | API port | 8080 |
| `JDBC_URL` | Postgres URL. Unset uses H2 in `data/` | H2 file |
| `JDBC_USER` / `JDBC_PASSWORD` | Database login | `sa` / empty, or `jojo` / `jojo` for the Docker Postgres |
| `JWT_SECRET` | Access tokens | a dev value that production refuses |
| `OTP_PEPPER` | OTP hashing | a dev value that production refuses |
| `DEV_RETURN_OTP` | Include the OTP in the API response | on outside production |
| `ADMIN_EMAIL` | First admin | `admin@jojocare.in` |
| `ADMIN_INITIAL_PASSWORD` | First admin password, only if that user does not exist | `JojoAdmin@2026` |
| `ATTENDANCE_MAX_ACCURACY_METERS` | Reject poor GPS | 80 |

Production refuses to start on H2, with the dev JWT secret, or with the dev OTP pepper. Set `DEV_RETURN_OTP=false` as well. Change the admin password after the first sign-in.

OTP texts are not sent by an SMS provider yet. In development the code is printed in the API console and returned as `devOtp`. Before real caregivers use it, connect MSG91, Twilio, or another provider inside `requestOtp` and keep `DEV_RETURN_OTP` off.

Postgres:

```powershell
docker compose up -d
$env:JDBC_URL = "jdbc:postgresql://localhost:5432/jojocare"
$env:JDBC_USER = "jojo"
$env:JDBC_PASSWORD = "jojo"
```

## Run the API

Install JDK 17, then from this folder:

```powershell
.\gradlew.bat :backend:run
```

The API listens on `http://0.0.0.0:8080`.

## Run the Android app

1. Install Android Studio. It will download SDK 35.
2. Open this folder (the one that contains `settings.gradle.kts`).
3. Let Gradle sync.
4. Start the API on your computer.
5. For the emulator, the app already uses `http://10.0.2.2:8080`.
6. For a phone, open **Server address** on the first screen and set `http://YOUR-PC-LAN-IP:8080`. The phone and the computer must be on the same network.
7. Run the `app` configuration.

Cleartext HTTP is allowed so a local API works. Before a public release, serve the API with HTTPS and set `android:usesCleartextTraffic` to `false` in `app/src/main/AndroidManifest.xml`.

### APK

In Android Studio: **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

Or:

```powershell
.\gradlew.bat :app:assembleDebug
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`.

A release APK:

```powershell
.\gradlew.bat :app:assembleRelease
```

Release is not signed with a private upload key yet. Android Studio's **Generate Signed Bundle / APK** is the step that creates the keystore. Do not commit that keystore.

## First use

1. Sign in as admin: `admin@jojocare.in` / `JojoAdmin@2026`.
2. Add a caregiver with a real mobile number and verify them.
3. Add a client with a home latitude, longitude, and radius, or let the parent save a location when booking.
4. Confirm a booking and assign the caregiver. That creates the invoice.
5. Sign in on the caregiver phone with the OTP shown in the API window.
6. Check in and check out at the client home. Approve the completed shift, then calculate and approve payroll.

Parents can also register themselves from the first screen.
