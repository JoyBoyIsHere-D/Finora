# Repository Guidelines

## Project Structure

Finora is an offline Android finance tracker with one Gradle module, `app`. The root `settings.gradle.kts` includes the module, and `app/build.gradle.kts` configures Android, Compose, Room schema export through KSP, and JUnit 4.

- Kotlin app code lives in `app/src/main/java/dev/sprig/`. Start with `MainActivity.kt` for navigation and `TrackerModel.kt` for state and file operations.
- `Ledger.kt` defines accounts, cards, transactions and shared totals. `Budget.kt` defines periods and spending filters. `LedgerChange.kt` describes edits applied by `Storage.kt` through Room transactions. `LedgerBackup.kt` decodes JSON backups and `CashewCsv.kt` previews CSV imports.
- `Screens.kt`, `Reports.kt`, `Design.kt` and `SpendingChart.kt` render the dashboard, activity, account summaries and charts. `ManageCards.kt` is a full-screen destination with its own back navigation. `Manage.kt` contains the account, card and category editors.
- `EntryEditor.kt` handles purchases, transfers and card settlements. `TransactionAmount.kt` owns the Compose keypad and `AmountCalculation.kt` contains pure Kotlin arithmetic. `BudgetEditor.kt`, `CategoryPicker.kt` and `Forms.kt` contain budget and shared input controls. `CategorySymbols.kt` owns icon allocation and category normalization.
- Local JUnit 4 tests live in `app/src/test/java/dev/sprig/`. The suites cover the ledger, cards, budgets, calculator and Cashew imports.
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

## Ledger and UI Rules

- **Balances** — Use `Ledger.balances()` and `homeBalances()`. Standard accounts represent cash and bank accounts. Card debt is a negative balance. Sum the debt on each active card separately so a surplus on one card cannot cancel another card’s debt. Show only standard balances in **Total balance** and hide the credit line at zero. Respect amount masking and number preferences.
- **Spending** — Count posted purchases on their purchase dates. Pending entries do not affect balances or totals. Balance corrections affect balances only. Apply each budget’s payment method alongside its category rules. Default to all methods and support cash and bank only or credit cards only. At least one of `includeStandardExpenses` and `includeCreditCardExpenses` must be true. Keep general reports independent of budget filters.
- **Settlement** — Record one `TRANSFER` from a chosen standard account to the selected card. Prefill the outstanding amount and accept partial payments. Block nonpositive amounts and overpayment in the settlement sheet. Warn on insufficient source funds without blocking the save. Keep repayments out of income, spending and budgets. Finora does not initiate bank payments.
- **Cards** — Keep the active count and total owed on Accounts. Manage cards owns add, edit, activity, removal, restoration and settlement actions. Clamp monthly due days to the last valid day in short months. Show the next scheduled date alongside the full outstanding balance.
- **Removal** — Recheck eligibility inside the Room transaction. Block pending entries and nonzero balances. Delete only unused cards. Archive settled cards with history, retaining IDs and historical totals. Exclude archived cards from new entry selectors. Require restoration before editing or deleting linked activity or importing new rows for the card.
- **Calculator** — Keep expression state in the editor and persist only the confirmed amount. Preserve operator precedence, decimal input, long-press clear and the Open keypad preference. Avoid floating-point arithmetic. Round once to paise with `HALF_UP` and reject incomplete, nonpositive, out-of-range and divide-by-zero results. Keep ordinary amount fields for budgets, limits and opening balances.

## Categories and Compatibility

- Each category needs a distinct symbol. Preserve first choices before assigning replacements, offer only available icons plus the current selection, and retain the numbered fallback for large imports. Validate uniqueness on save and normalize older data before validation.
- The one-time cleanup maps Bills & Fees → Bills, Transit → Transport and Entertainment → Leisure when both names exist. Remap entry references and deduplicate budget category IDs in the same transaction. Preserve entry IDs, amounts and budget include/exclude modes. `TrackerModel` records completion in `mergedCategoryAliases` after loading succeeds.
- For Cashew imports, compute duplicate identity from the original row before resolving aliases. Prefer exact category matches. Preserve pending-to-paid reconciliation. Create missing accounts as standard accounts and reject income directed to a credit card.
- Filter transaction category choices with `Ledger.categoriesFor`. Explicit usage overrides inference from history and names. Keep historical entries readable after reclassification and leave Activity filters unrestricted. The dashboard flag depends only on `HomeBalances.cashAndBank < 0`.
- Room schema version 7 and JSON ledger version 7 are versioned independently. Room 3 → 4 introduces card metadata and budget inclusion. Room 4 → 5 adds archive status. Room 5 → 6 adds `includeStandardExpenses`, defaulting to true. Room 6 → 7 adds nullable category usage for inferred defaults. Keep exported schemas and migration paths. Restore JSON versions 1–6 and apply category merges only to versions 1–4. Preserve archive status, icons, category usage and payment filters in backup round trips.

## Testing Guidelines

Place JUnit 4 tests in `app/src/test/java/dev/sprig/`. Name classes `<Subject>Test` and methods after expected behavior, such as `amountsUseExactPaise`. Run the combined Gradle checks for app changes.

| Suite | Regression cases |
| --- | --- |
| `LedgerTest` | Exact paise, transfers, unique icons, category redirects and backup compatibility |
| `CreditCardTest` | Multiple cards, edits, partial and full payments, due dates, removal eligibility, archived history and budget inclusion |
| `BudgetTest` | Month boundaries, repeat cycles, category filters, daily allowances and legacy budgets |
| `CashewCsvTest` | Duplicate rows, aliases, pending settlements, corrections and archived cards |
| `AmountCalculationTest` | Precedence, decimal input, operator replacement, final rounding, invalid expressions and limits |

Verify UI changes in light and dark modes with synthetic data. Use an emulator or a separate test application ID on a phone that holds a real ledger. Check amount masking, navigation back from sheets, calculator cancellation and updated balances after editing or deleting a payment. Keep the normal application ID and signing key for in-place updates. Uninstalling the main app clears its ledger.

## Commits and Pull Requests

Use short, imperative subjects such as `Fix daily allowance rounding`. Describe the user-visible change, link related issues and list checks performed. Include screenshots with synthetic data for UI changes. Keep personal financial exports, signing keys and `local.properties` out of Git.
