# Rainy Android app

This is the native Android source project for Rainy.

## Build the APK using GitHub Actions (phone-friendly)

1. Create a **public or private** GitHub repository named `Rainy`.
2. Upload the contents of this project into the repository, keeping the folder structure. Do not upload only this ZIP file.
3. Commit the files to the repository's `main` branch.
4. Open the repository's **Actions** tab. If prompted, enable GitHub Actions.
5. Open **Build Rainy APK** and tap **Run workflow** (or wait for the automatic build after a push).
6. When the run finishes successfully, open it and download the `Rainy-debug-apk` artifact.
7. Extract the downloaded artifact ZIP on your phone. The APK inside is `app-debug.apk`.

The workflow uses Java 17 and Gradle 8.9 in GitHub's cloud runner. No Android Studio or Gradle installation is needed on your phone.

## Current app features

- Requests location permission.
- Fetches active National Weather Service alerts for the phone's coordinates when you tap Refresh.
- Shows alert headlines and descriptions.
- Posts notifications for newly detected alerts during a refresh, if notifications are permitted.

## Current limitations

- It does not continuously monitor alerts in the background.
- It does not yet include radar, hourly/daily forecasts, alert history, or settings.
- A debug APK is suitable for personal testing; it is not a Play Store release.
