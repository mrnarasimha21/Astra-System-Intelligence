# Contributing

1. Branch from main. Keep a change small enough to review and undo.
2. Put platform-independent decisions and tests under core. Keep Android APIs, Binder and UI concerns in app.
3. Specify units, sample window, permission and unavailable behavior for each new reading. Do not infer sensor activity from a permission or report another app's FPS from an Astra test.
4. Add tests for denied access, revoked access, empty results and unsupported versions. A privilege change must have a recovery path and targeted tests.
5. Run the CI tasks below with JDK 17. Describe the device and which behaviors you tested. Redact screenshots and reports.

```sh
./gradlew test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

Open a pull request with the change, test evidence and limitations. Never include a signing identity or personal diagnostic captures.
