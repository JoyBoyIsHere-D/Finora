# Finora

Finora is a personal, offline Android finance tracker for recording transactions, tracking account balances, and managing budgets in INR.

## Tech stack

| Layer | Technology |
| --- | --- |
| Android UI | Kotlin, Jetpack Compose, Material 3 |
| State | AndroidX ViewModel, Kotlin coroutines, StateFlow |
| Local storage | Room over SQLite, with KSP for code generation and schema export |
| Import and backup | Apache Commons CSV for Cashew imports, Kotlin serialization for JSON backups |
| Build and checks | JDK 17, Gradle 8.10.2, Android Gradle Plugin 8.6.1, JUnit 4, Android Lint |

### Why native Android?

Android is Finora’s only target. Keeping Kotlin and Compose lets the project build on its existing screens, local database, and tests. React Native would be worth revisiting if an iOS app becomes a goal and sharing UI code across both platforms would justify the migration.

## Run on your phone

Open this repository in Android Studio with JDK 17 and Android SDK Platform 35 installed. Connect an Android 8.0 or newer device with USB debugging enabled, select the device and click **Run**.

From the repository root, use the Gradle wrapper to build a debug APK and run the checks.

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

In a POSIX shell, use `./gradlew` with the same tasks. Unit tests run without a device. Open `app/build/reports/tests/testDebugUnitTest/index.html` for test results and `app/build/reports/lint-results-debug.html` for lint results.

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. On a connected device or emulator, run `.\gradlew.bat installDebug` to install it. To update an existing installation, build with the same signing key and install over the previous version. Uninstalling clears the local database.

## Start tracking

1. Open **Accounts**. Set the opening balance for Cash, add your other accounts and customize categories.
2. Tap **+** to record an expense, income or transfer. Tap a transaction to edit or delete it.
3. Swipe left for the next month or right for the previous month on **Home**, **Activity** or **Budgets**. Tap the month name to return to this month. Home shows the combined balance across all dates. Its daily spending chart shows the last 30 days through today for the current month and the full calendar month for a past month. Future months omit the daily chart. Tap a bar for its daily total and tap it again for the full period.
4. Open **Budgets → Add budget** to name a budget, set its spending limit and dates, and choose which categories count. One-time budgets have an inclusive end date. Weekly, monthly, and yearly budgets reset each cycle and can repeat indefinitely or stop on a chosen date. A budget period appears in every month it overlaps, with a single balance and spending total for the entire period. Overlapping budgets count matching expenses independently. Tap a budget to edit it, or use **Manage budgets** to find one outside the selected month. The daily allowance divides the remaining budget by the days left in the period, including today, and rounds down to whole paise. Tap a category in the spending breakdown to see its activity.
5. Use **Settings → Save backup** to export a plain-text JSON file. **Restore backup** checks the Finora file and asks before replacing the current database. Keep the file private.

## Customize Finora

Open the settings gear to follow your phone’s theme or select Light or Dark. You can mask amounts while browsing, choose which Home sections appear, change the recent transaction count and set defaults for new entries. The number and date preferences control how records are displayed. Settings are saved locally on the device and financial backups contain the ledger only.

## Import Cashew transactions

In Cashew, open **More → Settings & Customization → Import & Export Data → Export CSV File → All Time**. In Finora, open **Settings → Import from Cashew**, choose the CSV in Downloads and review the counts before tapping **Import**.

The importer accepts INR records with Cashew's English headers and default or subscription types. It matches accounts and categories by name, creates missing accounts with a zero opening balance and keeps existing Finora data. Balance corrections affect balances only. Pending payments appear in Activity and count toward totals once you clear **Pending payment** in the editor.

The CSV imports transaction history. Budgets need separate setup in Finora. Subscription entries retain their payment status, but Finora does not automatically generate future payments. Reimporting an identical file skips existing rows. Since the CSV lacks stable transaction IDs, edits in Cashew to identifying fields such as date, amount or title can appear as new transactions.

## Code layout

Finora has one Gradle module, `app`. Kotlin sources live in `app/src/main/java/dev/sprig/`.

- `MainActivity.kt` handles navigation. `Screens.kt`, `Reports.kt`, and `SpendingChart.kt` render the dashboard and reports. `EntryEditor.kt` and `BudgetEditor.kt` handle editing.
- `Ledger.kt` calculates balances and spending totals. `Budget.kt` defines budget periods and category rules. Amounts use integer paise, and dates use local calendar days.
- `TrackerModel.kt` handles screen state and file operations. `Storage.kt` handles Room transactions and migrations. `LedgerBackup.kt` reads backups, and `CashewCsv.kt` handles CSV imports.
- Local tests are in `app/src/test/java/dev/sprig/`. Room schemas are in `app/schemas/dev.sprig.SprigDatabase/`.

See [AGENTS.md](AGENTS.md) for contributor guidelines and individual Gradle commands.
