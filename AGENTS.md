# Repository Guidelines

## Project Structure

Finora is an offline Android finance tracker with one Gradle module, `app`. Kotlin sources live in `app/src/main/java/dev/sprig/`.

- Start with `MainActivity.kt` for navigation and `TrackerModel.kt` for state and file operations.
- Keep finance calculations in `Ledger.kt`, Room persistence in `Storage.kt`, and Cashew imports in `CashewCsv.kt`.
- Use `Screens.kt` and `Reports.kt` for Compose screens and `Design.kt` for shared components and colors.
- Place icons, strings, and theme resources in `app/src/main/res/`. Keep exported Room schemas in `app/schemas/`.

## Build, Test, and Run

Use JDK 17 and Android SDK Platform 35. Run the Gradle wrapper from the repository root in PowerShell.

| Command | Purpose |
| --- | --- |
| `.\gradlew.bat assembleDebug` | Build `app/build/outputs/apk/debug/app-debug.apk`. |
| `.\gradlew.bat testDebugUnitTest` | Run local JUnit tests. |
| `.\gradlew.bat lintDebug` | Run Android Lint and review `app/build/reports/lint-results-debug.html`. |
| `.\gradlew.bat installDebug` | Install on a connected Android 8.0+ device or emulator. |

Launch Finora from the device launcher or use **Run** in Android Studio.

## Coding Style and Data Integrity

Follow official Kotlin style with four-space indentation. Use PascalCase for classes and UI composables, camelCase for functions and properties, and UPPER_SNAKE_CASE for constants. Use Android Studio’s **Reformat Code** on changed code.

Store INR amounts as integer paise in `Long` values. Reuse ledger calculations across screens. Preserve the application ID `dev.sprig.tracker` and database filename `sprig.db` for installed users. Include a migration and updated schema with database changes.

## Testing Guidelines

Place JUnit 4 tests in `app/src/test/java/dev/sprig/`. Name classes `<Subject>Test` and methods after expected behavior, such as `amountsUseExactPaise`. Cover affected edge cases, especially month boundaries, transfers, and duplicate imports. Verify UI changes in light and dark modes using synthetic data.

## Commits and Pull Requests

History contains only `first commit`. Use short, imperative subjects such as `Fix daily allowance rounding`. Describe the user-visible change, link related issues, and list checks performed. Include screenshots for UI changes. Keep personal financial exports, signing keys, and `local.properties` out of Git.
