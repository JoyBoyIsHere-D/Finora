# Finora

Finora is a personal, offline Android finance tracker. It uses Kotlin, Jetpack Compose and Room. All features are available immediately.

## Run on your phone

Open this repository in Android Studio with JDK 17 and Android SDK Platform 35 installed. Connect an Android 8.0 or newer device with USB debugging enabled, select the device and click **Run**.

To build a debug APK and run the checks from PowerShell, use the included Gradle wrapper.

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

The installable APK is at `app/build/outputs/apk/debug/app-debug.apk`. To update an existing installation, build with the same signing key and install over the previous version. Uninstalling clears the local database.

## Start tracking

1. Open **Accounts**. Set the opening balance for Cash, add your other accounts and customize categories.
2. Tap **+** to record an expense, income or transfer. Tap a transaction to edit or delete it.
3. Swipe left for the next month or right for the previous month on **Home**, **Activity** or **Budgets**. Tap the month name to return to this month. Home shows the combined balance across all dates. Its daily spending chart shows the last 30 days through today for the current month and the full calendar month for a past month. Future months omit the daily chart. Tap a bar for its daily total and tap it again for the full period.
4. Open **Budgets** to set a monthly total or category limit. Each limit applies across calendar months. The daily allowance divides the remaining budget by the days left, including today, and rounds down to whole paise. Future months use the full month. Tap a category in the spending breakdown to see its activity.
5. Use **Settings → Save backup** to export a plain-text JSON file. **Restore backup** checks the Finora file and asks before replacing the current database. Keep the file private.

## Customize Finora

Open the settings gear to follow your phone’s theme or select Light or Dark. You can mask amounts while browsing, choose which Home sections appear, change the recent transaction count and set defaults for new entries. The number and date preferences control how records are displayed. Settings are saved locally on the device and financial backups contain the ledger only.

## Import Cashew transactions

In Cashew, open **More → Settings & Customization → Import & Export Data → Export CSV File → All Time**. In Finora, open **Settings → Import from Cashew**, choose the CSV in Downloads and review the counts before tapping **Import**.

The importer accepts INR records with Cashew's English headers and default or subscription types. It matches accounts and categories by name, creates missing accounts with a zero opening balance and keeps existing Finora data. Balance corrections affect balances only. Pending payments appear in Activity and count toward totals once you clear **Pending payment** in the editor.

The CSV imports transaction history. Budgets need separate setup in Finora. Subscription entries retain their payment status, but Finora does not automatically generate future payments. Reimporting an identical file skips existing rows. Since the CSV lacks stable transaction IDs, edits in Cashew to identifying fields such as date, amount or title can appear as new transactions.

## Code layout

The app module lives in `app/src/main/java/dev/sprig`. Start with `MainActivity.kt` for navigation, `Screens.kt` and `Reports.kt` for the dashboard and lists, and `EntryEditor.kt` for quick entry.

`Ledger.kt` holds the financial rules. All amounts use integer paise (INR). A transfer is one entry with two accounts and contributes to neither income nor spending. Dates use local calendar days. `TrackerModel.kt` handles screen state and file operations. `Storage.kt` applies changes inside Room transactions. Keep exported schemas in `app/schemas` and provide a migration when the database version changes.
