# Bharat Radar Nav

Native Android navigation and road-alert application for India. Built with Kotlin, Jetpack Compose, Material 3, MapLibre Native, OSRM, Photon, Nominatim, Overpass, Room, DataStore and Android TextToSpeech.

## Project status

This repository is the first end-to-end implementation baseline. It contains a live map, GPS foreground service, route calculation, turn instructions, place search, reverse geocoding, Overpass camera/speed-limit/POI lookups, local road reports, proximity alerts, and Actions APK automation. Public OSM community services are rate-limited and do not provide a commercial navigation SLA. Field testing and a successful CI build are required before a production release.

## Free/no-key services

- Map: OpenFreeMap Liberty and Dark styles; OpenTopoMap raster for terrain.
- Routing: OSRM public demo endpoint.
- Place search: Photon.
- Reverse geocoding: Nominatim, with a descriptive User-Agent and throttled lookups.
- Road data: Overpass API.
- Voice: Android TextToSpeech; offline speech is available only when a compatible local language voice is installed.
- Reports: Room on-device storage. `CrowdReportSync` is the optional future cloud boundary; no Firebase project or credentials are bundled. Reports are not shared between devices in this version.

No Google Maps SDK, Mapbox SDK, paid map provider, or API key is used.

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
- Reports are saved on the device and expire from active display after four hours. They are not sent to other users.
- A nearby camera in OSM is only as accurate as the underlying community map data. Police checks are user reports, not official live feeds.
- Do not interact with the phone while driving. Make reports only when safely parked or with a passenger.
- OSRM/Photon/Nominatim/Overpass/OpenFreeMap/OpenTopoMap public infrastructure can throttle or become unavailable. Respect service policies and use caching; a commercial rollout should use self-hosted infrastructure or a contracted provider.
- OSRM turn instructions do not guarantee lane-level data. This build shows maneuver direction, not verified lane assignment.
- Speed-limit lookups use nearby OSM `maxspeed` tags. A missing or stale tag is not evidence that a road has no speed limit; always follow posted signs and local law.

## Attribution

Map and road data © OpenStreetMap contributors, ODbL. OpenTopoMap tiles © OpenTopoMap contributors. MapLibre Native is BSD-licensed. Review the upstream terms and attribution requirements before redistribution.
