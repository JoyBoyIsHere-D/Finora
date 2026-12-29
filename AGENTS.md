# Repository Guidelines

## Project Structure

Finora is an offline Android finance tracker with one Gradle module, `app`. The root `settings.gradle.kts` includes the module, and `app/build.gradle.kts` configures Android, Compose, Room schema export through KSP, and JUnit 4.

- Kotlin app code lives in `app/src/main/java/dev/sprig/`. Start with `MainActivity.kt` for navigation, `CalendarRange.kt` for month and date rules, and `TrackerModel.kt` for state, save results and file operations.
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

## Ledger Rules

- **Balances** — Use `Ledger.balances()` and `homeBalances()`. Standard accounts represent cash and bank accounts. **Total balance** combines their balances across all dates. Show the dashboard flag only when `HomeBalances.cashAndBank < 0`. Sum the debt on each active card with a negative balance so a surplus on one card cannot cancel another card’s debt. Hide the credit line at zero.
- **Spending** — Count posted purchases on their purchase dates. Pending entries do not affect balances or totals. Balance corrections affect balances only. Apply each budget’s payment method alongside its category rules. Default to all methods and support cash and bank only or credit cards only. At least one of `includeStandardExpenses` and `includeCreditCardExpenses` must be true. Keep general reports independent of budget filters.
- **Card payments** — Record one `TRANSFER` from a standard account to the card. Use `CardPayment` with `balances(excludingId = entry?.id)` so edits count the payment once. Warn about insufficient source funds without blocking a posted payment. Keep repayments out of income, spending and budgets. Finora does not initiate bank payments.
- **Overpayments** — **Settle bill** prefills the outstanding balance and accepts only positive partial or full payments. Regular transfers and payment edits can create a surplus only after explicit confirmation. Show the projected credit balance using `displayMoney`.
- **Cards** — Keep the active count and total owed on Accounts. Manage cards owns add, edit, activity, removal, restoration and settlement actions. Clamp monthly due days to the last valid day in short months. Show the next scheduled date alongside the full outstanding balance.
- **Removal** — Recheck eligibility inside the Room transaction. Block pending entries and nonzero balances. Delete only unused cards. Archive settled cards with history, retaining IDs and historical totals. Exclude archived cards from new entry selectors. Require restoration before editing or deleting linked activity or importing new rows for the card.

## Navigation and Editors

- **Months** — Home, Activity and Budgets share a month. Use `YearMonth.defaultDate` for new entries, with today in the current month and the first day in other months. Entries from Accounts and Settle bill always default to today. When the month changes, including while the app is paused, use `pageAfterMonthChange` to preserve manual month selections.
- **Activity** — Keep the tab’s `HistoryFilter` separate from filters opened by links. Preserve search and filters across tab switches. **Reset filters** keeps the month. **See all** under Recent activity opens the unfiltered month. Match both ends of transfers and keep balance corrections searchable. Back from linked activity returns to the originating screen, including Manage cards.
- **Category links** — Open Activity with the selected category, Expense and a removable **Posted spending only** chip. Use `Entry.countsTowardSpending` so the result matches the category total. Removing the chip or selecting a type clears the extra restriction.
- **Saving** — Submit changes through `TrackerModel.edit`. Block duplicate submissions and dismissal while `EditStatus.SAVING`. Close the editor on `SAVED`. On `FAILED`, show the error over the intact draft and allow a retry after acknowledgement.
- **Deletion** — Identify the saved record in the confirmation, even if the draft has changed. Include the formatted amount and, for entries, the date and account or transfer route. Explain that deleting a recurring budget removes all cycles and keeps transactions.
- **Calculator** — Keep expression state in the editor and persist only the confirmed amount. Preserve operator precedence, decimal input, long-press clear and the Open keypad preference. Avoid floating-point arithmetic. Round once to paise with `HALF_UP` and reject incomplete, nonpositive, out-of-range and divide-by-zero results. Keep ordinary amount fields for budgets, limits and opening balances.

## Display and Accessibility

- Respect amount masking and number preferences in reports, chart descriptions and confirmations. Reuse `LabelAndValue` and `PickerRow` so long values and controls can wrap or stack on narrow screens.
- Show the last 30 days through today for the current month, the full calendar month for past months and no daily chart for future months. Keep tap, previous/next day, **Show total** and screen reader actions in sync.
- Use `spendingPercentages` for whole percentages. Distribute remaining points by largest remainder, breaking ties in display order. Positive totals must yield 100% without changing the underlying paise amounts.
- Share the ₹ mark and background between Home and the launcher. Both manifest icon attributes use `@mipmap/ic_finora` in `res/mipmap-anydpi/`. Its foreground and monochrome layers use `finora_foreground.xml` to inset `finora_mark.xml`. Home uses the mark directly over `finora_background.xml`. Check adaptive icon masks and themed icons after artwork changes.

## Categories and Compatibility

- Each category needs a distinct symbol. Preserve first choices before assigning replacements, offer only available icons plus the current selection, and retain the numbered fallback for large imports. Validate uniqueness on save and normalize older data before validation.
- Reuse `CategoryChoiceIcon` from `Design.kt` in both category grids. Keep one tinted circle per icon with a thin selection outline. The editor uses 48 dp circles in a wrapping row. The picker uses 54 dp circles with labels beneath them. Keep the icon and label selectable together and preserve radio-button semantics. Check both themes with long names and numbered badges.
- The one-time cleanup maps Bills & Fees → Bills, Transit → Transport and Entertainment → Leisure when both names exist. Remap entry references and deduplicate budget category IDs in the same transaction. Preserve entry IDs, amounts and budget include/exclude modes. `TrackerModel` records completion in `mergedCategoryAliases` after loading succeeds.
- Filter transaction category choices with `Ledger.categoriesFor`. Explicit usage overrides inference from history and names. Keep historical entries readable after reclassification and leave Activity filters unrestricted.
- Room schema version 7 and JSON ledger version 7 are versioned independently. Room 3 → 4 introduces card metadata and budget inclusion. Room 4 → 5 adds archive status. Room 5 → 6 adds `includeStandardExpenses`, defaulting to true. Room 6 → 7 adds nullable category usage for inferred defaults. Keep exported schemas and migration paths. Restore JSON versions 1–7 and apply category merges only to versions 1–4. Preserve archive status, icons, category usage and payment filters in backup round trips.
- Use `CALENDAR_YEARS` (1900–2100 inclusive) for new and edited transactions, budgets, CSV imports and JSON restores of every supported version. Validate before replacing the ledger. Reserve `allowLegacyEntryDates` for existing Room data so untouched older entries never block unrelated edits.

## Cashew CSV Imports

- Validate the whole file before offering an import. Malformed or unsupported rows invalidate the preview. Prefer exact category matches before aliases. Create missing accounts as standard accounts and reject income directed to a credit card.
- Compute identity from the original row before resolving aliases. Include the local timestamp and exclude payment status. Preserve the `cashew-<key>-<sequence>` IDs. Group identical rows, reserve same-status matches first and assign unused sequence numbers to new occurrences.
- Never reopen a paid entry from an older export. Prefer an unchanged pending match when posting a payment. Compare amount, account name, day, kind and entry type. Change only `pending` so local edits to titles and notes survive.
- If a payment conflicts with local edits, leave it pending, report the CSV record number in the preview and allow the other valid rows to import.

## Testing Guidelines

Place JUnit 4 tests in `app/src/test/java/dev/sprig/`. Name classes `<Subject>Test` and methods after expected behavior, such as `amountsUseExactPaise`. Run the combined Gradle checks for app changes.

| Suite | Regression cases |
| --- | --- |
| `LedgerTest` | Exact paise, transfers, Activity filters, month rollover, chart periods, percentage rounding, unique icons, category redirects, backup dates and compatibility |
| `CreditCardTest` | Multiple cards, payment edits, partial and full payments, overpayments, source funds, due dates, removal eligibility, archived history and budget inclusion |
| `BudgetTest` | Month boundaries, repeat cycles, category filters, daily allowances and legacy budgets |
| `CashewCsvTest` | Reordered duplicates, deleted occurrences, older exports, payment conflicts, date bounds, aliases, corrections and archived cards |
| `AmountCalculationTest` | Precedence, decimal input, operator replacement, final rounding, invalid expressions and limits |

Verify UI changes in light and dark modes with synthetic data. Use an emulator or a separate test application ID on a phone that holds a real ledger. Keep the normal application ID and signing key for in-place updates. Uninstalling the main app clears its ledger.

For the affected screens, check these flows manually.

- Retry a failed save, cancel the calculator and navigate back from sheets and linked Activity views.
- Compare Settle bill with a transfer that creates a surplus. Check balances after editing or deleting the payment.
- Check masked amounts, long labels, large text, numbered badges and chart navigation on a narrow screen.

## Commits and Pull Requests

Use short, imperative subjects such as `Fix daily allowance rounding`. Describe the user-visible change, link related issues and list checks performed. Include screenshots with synthetic data for UI changes. Keep personal financial exports, signing keys and `local.properties` out of Git.
