# Repository Guidelines

## Project Structure

Finora is an offline Android finance tracker with one Gradle module, `app`. The root `settings.gradle.kts` includes the module, and `app/build.gradle.kts` configures Android, Compose, Room schema export through KSP, and JUnit 4.

- Kotlin app code lives in `app/src/main/java/dev/sprig/`. Start with `MainActivity.kt` for navigation and `TrackerModel.kt` for state and file operations.
- `Ledger.kt` handles balances and spending totals. `Budget.kt` defines budget periods and category rules. `Storage.kt` handles Room persistence and migrations, `LedgerBackup.kt` reads current and legacy backups, and `CashewCsv.kt` handles Cashew CSV imports.
- `Screens.kt` and `Reports.kt` render the main screens, with daily chart rendering in `SpendingChart.kt`. Transaction and budget editing live in `EntryEditor.kt` and `BudgetEditor.kt`, with shared controls in `CategoryPicker.kt`, `Forms.kt`, and `Design.kt`.
- Local JUnit 4 tests live in `app/src/test/java/dev/sprig/`. The current suites cover the ledger, budgets, and Cashew imports.
- Android resources live in `app/src/main/res/`. Exported Room schemas live in `app/schemas/dev.sprig.SprigDatabase/`.

## Build, Test, and Run

Use JDK 17 and Android SDK Platform 35. Run the checked-in Gradle 8.10.2 wrapper from the repository root. The commands below use PowerShell. In a POSIX shell, use `./gradlew` with the same tasks.

| Command | Purpose |
| --- | --- |
| `.\gradlew.bat assembleDebug` | Build `app/build/outputs/apk/debug/app-debug.apk`. |
| `.\gradlew.bat testDebugUnitTest` | Run the local JUnit 4 suite without a device. Open `app/build/reports/tests/testDebugUnitTest/index.html` for results. |
| `.\gradlew.bat testDebugUnitTest --tests "dev.sprig.BudgetTest"` | Run one test class. Replace the filter with the class or method under test. |
| `.\gradlew.bat lintDebug` | Run Android Lint and review `app/build/reports/lint-results-debug.html`. |
| `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` | Build the APK and run the local checks in one invocation. |
| `.\gradlew.bat installDebug` | Build and install the debug app on a connected Android 8.0+ device or emulator. |

Launch Finora from the device launcher or use **Run** in Android Studio.

## Coding Style and Data Integrity

Follow official Kotlin style with four-space indentation. Use PascalCase for classes and UI composables, camelCase for functions and properties, and UPPER_SNAKE_CASE for constants. Use Android Studio’s **Reformat Code** on changed code.

Store INR amounts as integer paise in `Long` values. Reuse ledger calculations across screens. Preserve the application ID `dev.sprig.tracker` and database filename `sprig.db` for installed users. Include a migration and updated schema with database changes.

## Testing Guidelines

Place JUnit 4 tests in `app/src/test/java/dev/sprig/`. Name classes `<Subject>Test` and methods after expected behavior, such as `amountsUseExactPaise`. Cover affected edge cases, especially month boundaries, transfers, and duplicate imports. Verify UI changes in light and dark modes using synthetic data.

## Commits and Pull Requests

History contains only `first commit`. Use short, imperative subjects such as `Fix daily allowance rounding`. Describe the user-visible change, link related issues, and list checks performed. Include screenshots for UI changes. Keep personal financial exports, signing keys, and `local.properties` out of Git.
