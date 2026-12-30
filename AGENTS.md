# Repository Guidelines

## Project Structure

Finora is an offline Android finance tracker with one Gradle module, `app`. The root `settings.gradle.kts` includes the module, and `app/build.gradle.kts` configures Android, Compose, Room schema export through KSP, and JUnit 4.

- Kotlin app code lives in `app/src/main/java/dev/sprig/`. Start with `MainActivity.kt` for navigation, `CalendarRange.kt` for month and date rules, and `TrackerModel.kt` for state, save results and file operations.
- `Ledger.kt` defines accounts, cards, transactions and shared totals. `Budget.kt` defines periods and spending filters. `LedgerChange.kt` describes edits applied by `Storage.kt` through Room transactions. `LedgerBackup.kt` decodes JSON backups and `CashewCsv.kt` previews CSV imports.
- `Screens.kt`, `Reports.kt`, `Design.kt` and `SpendingChart.kt` render the dashboard, activity, account summaries and charts. `ManageCards.kt` is a full-screen destination with its own back navigation. `Manage.kt` contains the account, card and category editors.
- `EntryEditor.kt` handles purchases, transfers and card settlements. `TransactionAmount.kt` owns the Compose keypad and `AmountCalculation.kt` contains pure Kotlin arithmetic. `BudgetEditor.kt`, `CategoryPicker.kt` and `Forms.kt` contain budget and shared input controls. `CategorySymbols.kt` owns icon allocation and category normalization.
- `ManageInvestments.kt` owns the Accounts summary, holding list and details editor. `Investments.kt` edits investment transfers. `Investment.kt` groups holdings and validates funding by date.
- `Recurring.kt` defines schedules, due dates and pending occurrences. `RecurringScreen.kt` contains repeat controls, schedule management and pending review. `MainActivity.kt` triggers due collection through `TrackerModel`.
- Local JUnit 4 tests live in `app/src/test/java/dev/sprig/`. See [Testing Guidelines](#testing-guidelines) for suite coverage.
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
- **Investments** — Keep named holdings separate by account ID. Show the total and subtotals for active mutual funds, stocks and ETFs on Accounts using `investmentTotals`. Keep per-holding actions in Manage investments. Opening cost leaves cash unchanged.
- **Investment transfers** — Allow transfers only between a standard account and a holding. A deposit moves `amount`. A withdrawal removes `withdrawalPrincipal` from the holding and credits `amount` to the receiving account. Show the difference as the realized return once posted. Exclude both transfers and returns from income, spending and budgets.
- **Funding** — Use `investmentFunded` for drafts and `allInvestmentsFunded` for ledger validation. Group posted movements by day. Opening cost and every end-of-day balance must remain nonnegative. Exclude the saved entry before testing an edit or deletion.
- **Removal** — Recheck `accountRemoval` inside the Room transaction. Block removal for nonzero balances, pending entries or linked schedules. Delete only unused cards or holdings. Archive standard accounts and settled cards or holdings with history, preserving IDs and totals. Exclude archived accounts from new selectors and schedules. Require restoration before editing or deleting linked activity or importing new rows.

## Recurring Transactions

- Collect missed and current dates through `LedgerStore.collectDue`. Every occurrence, including the first, starts pending. Confirming posts that occurrence once. Skipping removes only that occurrence. Editing or stopping a schedule preserves existing posted and pending entries.
- Persist generated entries and the next due date together in one Room transaction. Keep deterministic `repeat-<scheduleId>-<day>` IDs and ignore duplicate inserts. Preserve the schedule’s next date through backup and restore so skipped entries stay skipped.
- Advance from the scheduled date. Preserve the original day across short months and leap years, include the end date and stop at the calendar limit. Recheck investment funding and card overpayment rules when confirming a pending transfer.

## Navigation and Editors

- **Months** — Home, Activity and Budgets share a month. Use `YearMonth.defaultDate` for new entries, with today in the current month and the first day in other months. Entries from Accounts and Settle bill always default to today. When the month changes, including while the app is paused, use `pageAfterMonthChange` to preserve manual month selections.
- **Activity** — Keep the tab’s `HistoryFilter` separate from filters opened by links. Preserve search and filters across tab switches. **Reset filters** keeps the month. **See all** under Recent activity opens the unfiltered month. Match both ends of transfers and keep balance corrections searchable. Back from linked activity returns to the originating screen, including Manage cards and Manage investments.
- **Category links** — Open Activity with the selected category, Expense and a removable **Posted spending only** chip. Use `Entry.countsTowardSpending` so the result matches the category total. Removing the chip or selecting a type clears the extra restriction.
- **Saving** — Submit changes through `TrackerModel.edit`. Block duplicate submissions and dismissal while `EditStatus.SAVING`. Close the editor on `SAVED`. On `FAILED`, show the error over the intact draft and allow a retry after acknowledgement.
- **Deletion** — Identify the saved record in the confirmation, even if the draft has changed. Include the formatted amount and, for entries, the date and account or transfer route. Explain that deleting a recurring budget removes all cycles and keeps transactions.
- **Calculator** — Keep expression state in the editor and persist only the confirmed amount. Preserve operator precedence, decimal input, long-press clear and the Open keypad preference. Avoid floating-point arithmetic. Round once to paise with `HALF_UP` and reject incomplete, nonpositive, out-of-range and divide-by-zero results. Keep ordinary amount fields for budgets, limits and opening balances.

## Display and Accessibility

- Use `EntryRow` in `Reports.kt` for Activity, Home’s Recent activity and recurring pending reviews. Map `Kind.EXPENSE` to a minus sign and red `Negative`, `Kind.INCOME` to a plus sign and green `Positive`, and `Kind.TRANSFER` to unsigned `Muted` text with the transfer route. Use the colors in `Design.kt` and `displayMoney` for the amount. Keep signs and the Pending label visible in both themes so color alone never conveys direction or posting status.
- Respect amount masking and number preferences in reports, chart descriptions and confirmations. Reuse `LabelAndValue` and `PickerRow` so long values and controls can wrap or stack on narrow screens.
- Show the last 30 days through today for the current month, the full calendar month for past months and no daily chart for future months. Keep tap, previous/next day, **Show total** and screen reader actions in sync.
- Use `spendingPercentages` for whole percentages. Distribute remaining points by largest remainder, breaking ties in display order. Positive totals must yield 100% without changing the underlying paise amounts.
- Share the ₹ mark and background between Home and the launcher. Both manifest icon attributes use `@mipmap/ic_finora` in `res/mipmap-anydpi/`. Its foreground and monochrome layers use `finora_foreground.xml` to inset `finora_mark.xml`. Home uses the mark directly over `finora_background.xml`. Check adaptive icon masks and themed icons after artwork changes.

## Categories and Compatibility

- Each category needs a distinct symbol. Preserve first choices before assigning replacements, offer only available icons plus the current selection, and retain the numbered fallback for large imports. Validate uniqueness on save and normalize older data before validation.
- Reuse `CategoryChoiceIcon` from `Design.kt` in both category grids. Keep one tinted circle per icon with a thin selection outline. The editor uses 48 dp circles in a wrapping row. The picker uses 54 dp circles with labels beneath them. Keep the icon and label selectable together and preserve radio-button semantics. Check both themes with long names and numbered badges.
- The one-time cleanup maps Bills & Fees → Bills, Transit → Transport and Entertainment → Leisure when both names exist. Remap entry and schedule references and deduplicate budget category IDs in the same transaction. Preserve entry IDs, amounts and budget include/exclude modes. `TrackerModel` records completion in `mergedCategoryAliases` after loading succeeds.
- Filter transaction category choices with `Ledger.categoriesFor`. Explicit usage overrides inference from history and names. Keep historical entries readable after reclassification and leave Activity filters unrestricted.
- Room schema version 9 and JSON ledger version 9 are versioned independently. Room 3 → 4 introduces card metadata and budget inclusion. Room 4 → 5 adds archive status. Room 5 → 6 adds `includeStandardExpenses`, defaulting to true. Room 6 → 7 adds nullable category usage. Room 7 → 8 adds `withdrawalPrincipal` and 8 → 9 adds `RecurringSchedule`. Keep exported schemas and migration paths.
- Restore JSON versions 1–9 and apply category merges only to versions 1–4. Reject investments in versions 1–7 and schedules or recurring entries in versions 1–8. Preserve archive status, icons, category usage, payment filters, holding IDs, withdrawal principal, pending status and schedule dates in backup round trips.
- Use `CALENDAR_YEARS` (1900–2100 inclusive) for new and edited transactions, schedules, budgets, CSV imports and JSON restores of every supported version. Validate before replacing the ledger. Reserve `allowLegacyEntryDates` for existing Room data so untouched older entries never block unrelated edits.

## Cashew CSV Imports

- Validate the whole file before offering an import. Malformed or unsupported rows invalidate the preview. Prefer exact category matches before aliases. Create missing accounts as standard accounts. Reject new rows targeting investments or archived accounts and income directed to a credit card. Imported subscriptions retain their payment status without creating schedules.
- Compute identity from the original row before resolving aliases. Include the local timestamp and exclude payment status. Preserve the `cashew-<key>-<sequence>` IDs. Group identical rows, reserve same-status matches first and assign unused sequence numbers to new occurrences.
- Never reopen a paid entry from an older export. Prefer an unchanged pending match when posting a payment. Compare amount, account name, day, kind and entry type. Change only `pending` so local edits to titles and notes survive.
- If a payment conflicts with local edits, leave it pending, report the CSV record number in the preview and allow the other valid rows to import.

## Testing Guidelines

Place JUnit 4 tests in `app/src/test/java/dev/sprig/`. Name classes `<Subject>Test` and methods after expected behavior, such as `amountsUseExactPaise`. Run the combined Gradle checks for app changes.

| Suite | Regression cases |
| --- | --- |
| `LedgerTest` | Exact paise, transfers, Activity filters, month rollover, chart periods, percentage rounding, unique icons, category redirects, backup dates and compatibility |
| `CreditCardTest` | Multiple cards, payment edits, partial and full payments, overpayments, source funds, due dates, removal eligibility, archived history and budget inclusion |
| `InvestmentTest` | Named holdings, category totals, cash and principal movements, gains and losses, edits, deletion, funding by date, Activity and backup validation |
| `RecurringTest` | Month ends, leap days, missed dates, inclusive end dates, pending balances, schedule changes, archive checks and restored schedules |
| `BudgetTest` | Month boundaries, repeat cycles, category filters, daily allowances and legacy budgets |
| `CashewCsvTest` | Reordered duplicates, deleted occurrences, older exports, payment conflicts, date bounds, aliases, corrections and archived cards |
| `AmountCalculationTest` | Precedence, decimal input, operator replacement, final rounding, invalid expressions and limits |

Verify UI changes in light and dark modes with synthetic data. Use an emulator or a separate test application ID on a phone that holds a real ledger. Keep the normal application ID and signing key for in-place updates. Uninstalling the main app clears its ledger.

For the affected screens, check these flows manually.

- Retry a failed save, cancel the calculator and navigate back from sheets and linked Activity views.
- Compare Settle bill with a transfer that creates a surplus. Check balances after editing or deleting the payment.
- Compare red expenses, green income and neutral transfers in Activity and Recent activity in both themes. Check the signs and Pending label with amounts masked.
- Add two holdings of the same type. Check their separate activity and combined subtotal, then edit a withdrawal with proceeds different from its original cost.
- Confirm one due transaction and skip another. Reopen Finora and check that only the confirmed amount affects balances and neither occurrence reappears for review.
- Check masked amounts, long labels, large text, numbered badges and chart navigation on a narrow screen.

## Commits and Pull Requests

Use short, imperative subjects such as `Fix daily allowance rounding`. Describe the user-visible change, link related issues and list checks performed. Include screenshots with synthetic data for UI changes. Keep personal financial exports, signing keys and `local.properties` out of Git.
