# Bharat Radar Nav

Native Android navigation and road-alert application for India. Built with Kotlin, Jetpack Compose, Material 3, MapLibre Native, OSRM, Photon, Nominatim, Overpass, Room, DataStore and Android TextToSpeech.

## Project status

This repository is the first end-to-end implementation baseline. It contains a live map, GPS foreground service, route calculation, turn instructions, place search, reverse geocoding, Overpass camera/speed-limit/POI lookups, local road reports, proximity alerts, and Actions APK automation. Public OSM community services are rate-limited and do not provide a commercial navigation SLA. Field testing and a successful CI build are required before a production release.

## Free/no-key services

- Map: OpenFreeMap Liberty and Dark styles; OpenTopoMap raster for terrain.
- Routing: OSRM public demo endpoint.
- Place search: Photon.
- Reverse geocoding: Nominatim, with a descriptive User-Agent and throttled lookups.
- Road data: OpenStreetMap via Overpass API, with automatic fallback across three public Overpass instances. Route lookups include mapped speed/red-light cameras, speed breakers, potholes, roadworks, railway crossings and road closures where those objects are mapped.
- Voice: Android TextToSpeech; offline speech is available only when a compatible local language voice is installed. Radar and mapped-hazard alerts use direction/proximity checks with configurable voice/vibration controls.
- Reports: Room offline cache plus optional Firebase Realtime Database cloud sync. With Firebase configured, reports sync across devices in real time using anonymous Firebase Authentication. Without configuration the app remains local-only.
- Trip tools: estimated fuel cost from user-entered mileage and fuel price, plus shareable destination/route/ETA links. Fuel cost is an estimate, not a live fuel-price feed.

No Google Maps SDK, Mapbox SDK, paid map provider, or API key is used.

## Free Firebase community backend setup

The app includes an optional Firebase Realtime Database backend using Firebase's no-cost Spark plan. It does not require a payment method for Spark services. This is a free quota, not unlimited hosting or a guaranteed uptime service. Current Realtime Database Spark quotas include 1 GB stored data, 10 GB/month downloaded data and 100 simultaneous connections. If a quota is reached, cloud requests may be throttled or denied until reset. Do not switch the project to Blaze if you want to keep the backend strictly free.

1. Open https://console.firebase.google.com/ and create a project.
2. In Build > Realtime Database, create a database near your users. Select **Locked mode** and finish database creation first.
3. Add an Android app with package name `com.bharatradarnav`.
4. Download `google-services.json` after the database exists, then place it at `app/google-services.json`. This file is ignored by Git; do not commit it.
5. In Firebase Authentication > Sign-in method, enable **Anonymous** sign-in.
6. In Realtime Database > Rules, import `firebase/database.rules.json` and publish.
7. Build the app again. The Google Services plugin is applied only when `app/google-services.json` exists. Without it, the app continues using Room local reports.

The Android Firebase config contains public project identifiers, not server credentials. Never put Firebase Admin SDK credentials or service-account JSON in the Android app.

The app uses anonymous Firebase Authentication only to gate database access. The cloud payload contains only hazard type, hazard coordinates and report timestamp. It does not upload names, phone numbers, email addresses, contacts, device IDs, advertising IDs, precise user live-location trails, or contributor/authentication UIDs. Firebase app configuration in `google-services.json` contains public project identifiers, not private keys; never package service-account JSON, Admin SDK credentials, database secrets or private API keys. Cloud reports are create-only and are hidden from the app after four hours; local confirmations/clear actions remain local. Room remains the offline cache. Anonymous authentication is not strong identity verification, and a public launch still needs abuse monitoring and moderation.

## Requirements

- JDK 17+
- Android SDK platform 37
- Android Studio with AGP 9.6 and Gradle 9.9.4 support
- Android 8.0 / API 26 or newer device

The repository includes a small Gradle bootstrap launcher. On the first run it downloads the pinned Gradle binary distribution and verifies its SHA-256. The GitHub bootstrap script then generates and commits the standard Gradle wrapper JAR and scripts before the first push.

## Build verification status

The source package has passed TOML, XML, shell-script, package-path and navigation-math smoke checks in its authoring environment. A full Android Gradle build was not executable there because the environment has no Android SDK/Gradle installation and outbound DNS could not resolve the Gradle distribution host. The first GitHub Actions run is configured to execute unit tests, Android lint and `assembleDebug`; review that run before treating the APK as verified.

## Build and test

```bash
./gradlew --version
./gradlew clean testDebugUnitTest lintDebug assembleDebug
```

APK output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Create `0556sagar/bharat-radar-nav` and push

Install GitHub CLI, authenticate as `0556sagar`, then run this single command from the extracted project directory:

```bash
bash scripts/bootstrap-github.sh
```

The script initializes `main`, generates the official Gradle wrapper, commits the complete project, creates the public repository if it does not exist, and pushes directly to `main`. If the repository already exists, it pushes to the existing `main` branch rather than creating a pull request.

## GitHub Actions

Every push to `main` or `master` and every pull request runs unit tests, Android lint and a debug APK build. The APK is uploaded to the run's **Artifacts** section. Push a version tag to publish a GitHub Release:

```bash
git tag v1.0.0
git push origin v1.0.0
```

The workflow attaches `app-debug.apk` to the release. It is debug-signed and is for testing. Production distribution requires a separately managed signing key stored in GitHub Actions secrets; never commit a keystore or passwords.

## Navigation and safety notes

- Start GPS from the visible app screen and grant location permission. The foreground service displays a persistent notification while tracking.
- Reports are saved locally and expire from active display after four hours. When Firebase is configured, active reports are also shared with other app users; otherwise they remain on-device.
- A nearby camera in OSM is only as accurate as the underlying community map data. Police checks are user reports, not official live feeds.
- Do not interact with the phone while driving. Make reports only when safely parked or with a passenger.
- OSRM/Photon/Nominatim/Overpass/OpenFreeMap/OpenTopoMap public infrastructure can throttle or become unavailable. Overpass has three configured endpoint fallbacks, but these are community servers with no uptime SLA. Respect service policies and use caching; a commercial rollout should use self-hosted infrastructure or a contracted provider.
- This app does not currently have a reliable India-wide live traffic-flow feed. OSRM demo routing is not traffic-aware; route alternatives are based on road-network routing, not live congestion.
- OSM camera and hazard coverage depends on community mapping completeness and verification. Treat these markers as informational only, not as an authoritative enforcement-camera database.
- Firebase cloud reports are optional and require the one-time console setup above. No Cloud Functions are used, to keep the implementation compatible with the Spark no-cost plan. Anonymous authentication reduces casual unauthenticated writes but is not strong identity verification.
- Mappls traffic/signal feeds and Waze/Google community traffic feeds are proprietary services; do not scrape their apps or reuse private feeds. A provider contract/API key would be required for those data products.
- OSRM turn instructions do not guarantee lane-level data. This build shows maneuver direction, not verified lane assignment.
- Speed-limit lookups use nearby OSM `maxspeed` tags. A missing or stale tag is not evidence that a road has no speed limit; always follow posted signs and local law.

## Attribution

Map and road data © OpenStreetMap contributors, ODbL. OpenTopoMap tiles © OpenTopoMap contributors. MapLibre Native is BSD-licensed. Review the upstream terms and attribution requirements before redistribution.
