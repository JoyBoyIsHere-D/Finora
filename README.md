# Finora

Finora is an offline Android finance tracker for cash, bank accounts, credit cards, investments and budgets in Indian rupees (₹). Record transactions, track individual holdings and review recurring payments on your device.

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

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. On a connected device or emulator, run `.\gradlew.bat installDebug` to install it. Look for the ₹ icon in your launcher and on **Home**.

**Updating an existing installation?** [Save a backup](#back-up-and-restore) first. Keep the same application ID and signing key and install over the previous version. Uninstalling clears the local ledger.

## Start tracking

1. Open **Accounts**. Set the opening balance for Cash, add your bank accounts and customize your categories.
2. For credit purchases, go to **Accounts → Manage cards → Add card**. Enter a name, credit limit, monthly due day and any opening debt.
3. Tap **+** and choose **Expense**, **Income** or **Transfer**. Tap **Amount** to enter a number or calculate it. For an expense, choose a category and pay from **Account** or **Credit card**.
4. Tap **Set amount** to return to the form, then **Save** to record the transaction. Tap an entry in **Activity** to edit or delete it.

Check the date before saving. On **Home**, **Activity** and **Budgets**, new transactions default to today in the current month or the first day of any other month you’re viewing. Adding from **Accounts** or using **Settle bill** always starts with today’s date.

If you see **Couldn’t save changes**, tap **OK** to return to your draft and retry. The saved record stays unchanged.

### Calculate an amount

Use the keypad to add, subtract, multiply or divide. The result updates as you type. Multiplication and division come first, so `150 + 250 + 80 ÷ 2` gives ₹440. Enter up to two decimal places per number. Finora rounds the final result to the nearest paise.

- Tap backspace to delete one character or hold it to clear everything.
- When editing a saved amount, tap a digit to replace it or an operator to calculate from it.
- **Set amount** requires a complete calculation with a positive result. Dismiss the keypad to keep the previous amount. Only the final amount is saved with the transaction.
- Enable **Settings → New transactions → Open keypad** to start with the calculator open.

### Read the dashboard

| Home figure | What it includes |
| --- | --- |
| **Total balance** | Cash and bank balances across all dates. A small red flag appears only when their combined balance is below zero. Credit card debt does not trigger it. |
| **−₹2,455 Credit** (example) | Total outstanding debt across active cards. The line disappears when nothing is owed. |
| **Income** | Posted income for the selected month. Transfers and balance corrections are excluded. |
| **Spent** | Cash, bank and card purchases for the selected month. Bill payments are transfers and do not add to spending. |

**Home**, **Activity** and **Budgets** share the selected month. Swipe left for the next month or right for the previous month. Tap the month name to return to this month. When a new month begins, Finora follows it if you were viewing the current month. If you were browsing another month, it stays selected.

The daily chart shows the last 30 days through today for the current month and the full calendar month for a past month. Future months omit the chart.

Tap a bar or use the arrows below the chart to browse daily totals. Tap the selected bar again or choose **Show total** to return to the full period. Screen reader users can also navigate days through the chart’s accessibility actions. Category percentages are rounded to whole numbers that add up to 100%.

### Find transactions in Activity

In **Activity**, **Home → Recent activity** and **Recurring → Pending review**, expense amounts appear in red with a minus sign (−₹225.50). Income appears in green with a plus sign (+₹5,000). Transfers use a neutral color and show the direction with an arrow between accounts. The signs stay visible in both light and dark modes.

The **In** and **Out** figures sum posted income and spending for the filtered list. A ₹1,000 transfer from Cash to Bank appears under both accounts and changes their balances, but adds nothing to either figure.

Search by title, note, type, category or account. Searching for an account finds transfers in both directions. **Activity** keeps your search and filters when you switch tabs. **Reset filters** clears them without changing the month.

Links into **Activity** open a separate view for the selected month. Use **Back** to return to the screen you came from.

| Where you start | What you’ll see |
| --- | --- |
| **Home → Recent activity → See all** | Every transaction in the month, regardless of your usual filters. |
| A category under **Spending by category** on **Home** or **Budgets** | The purchases behind that category’s total. Remove **Posted spending only** to include pending expenses and expense corrections. |
| **View account activity** for an account or **View transactions** for a card | All activity involving that account or card, including transfers in and out. |
| **Manage investments → ⋮ → View activity** | Deposits and withdrawals for the selected holding, including gains or losses on posted withdrawals. |

An entry marked **Pending** keeps its sign and color. It leaves balances and totals unchanged until posted. Search for **Balance correction** to find imported adjustments. Choosing a category named Balance Correction on a new expense or income entry still records ordinary spending or income.

## Manage credit cards

**Accounts** shows the active card count and combined debt. Open **Manage cards** for each card’s outstanding balance, limit, available credit and next due date. A due day of 31 falls on the last day of shorter months. The date follows your monthly schedule. Finora tracks total debt and does not calculate a separate statement balance.

### Record a bill payment

Finora records payments offline. **Make the actual payment through your bank or card provider.**

1. On the card, tap **Settle bill** and choose **Pay from**. You can select any cash or bank account.
2. Keep the full outstanding amount or use the calculator to enter a smaller payment. Check the date and tap **Record payment**.
3. The chosen account balance and card debt both decrease by the payment amount. Finora warns if the account would go below zero. You can still record the payment. The settlement form prevents overpayment.

For example, a ₹1,250 card purchase followed by a ₹250 bank payment leaves ₹1,000 owed. Your bank balance falls by ₹250 and **Spent** still includes the original ₹1,250 exactly once.

If you intentionally paid more than you owed, record a **Transfer** to the card or edit the existing payment in **Activity**. Review the resulting credit under **Pay more than you owe?** and tap **Save payment** to confirm. A credit balance on one card never reduces the debt shown for another.

### Edit or remove a card

Open the card’s **⋮** menu to edit it, view its transactions or remove it. Stop linked schedules, resolve pending entries and bring the balance to zero before removal. After confirmation, Finora deletes unused cards and archives cards with history. Archived transactions remain in reports and budgets. Use **Archived cards → Show → Restore** before editing those transactions or adding new ones.

## Track investments

Open **Accounts → Manage investments → Add**. Give each holding a unique name and choose Mutual funds, Stocks or ETFs. Accounts shows your total invested and a subtotal for each category you use. Tap a holding to record a transfer. Use its menu to edit the name, category or opening balance, or to view activity.

Existing investments from ledger version 8 keep their names and balances. You can track multiple holdings in the same category. Finora records the original cost of what you still hold. Enter transfers manually and check your broker for current market values.

- **Opening balance** records investments you already held when you started tracking. It leaves cash and bank balances unchanged.
- **Invest** records a transfer from a cash or bank account into the selected holding.
- **Withdraw** records the original cost of the portion sold and the amount you received. For example, selling ₹5,000 of invested capital for ₹6,000 reduces investments by ₹5,000, credits ₹6,000 to your account and shows a ₹1,000 gain in Activity.
- **All** fills in the remaining cost across all posted dates. For a backdated sale, check the cost available on the sale date. Finora blocks a withdrawal that would leave the holding below zero on any day.

These transfers stay out of income, spending and budgets. **View activity** opens the selected month for that investment. Tap a transfer to edit or delete it. If changing an earlier deposit would leave a negative investment balance, adjust the affected withdrawals first.

## Recurring transactions

Choose **Repeat** on a new expense, income or transfer, or open **Activity → Recurring → Add**. For a recurring investment, open the holding in **Manage investments** and choose **Repeat** on its transfer form.

Select daily, weekly, every two weeks, monthly, quarterly or yearly. An optional end date includes any occurrence due that day. A monthly schedule starting on 31 January falls on the last day of February and returns to 31 March.

- **Review** from the repeat icon on Home or **Activity → Recurring**. Finora creates pending entries when a date arrives or the next time you open it. Backdated starts also create pending entries for missed dates.
- **Confirm** an occurrence to update balances and applicable reports, or **Skip** just that occurrence. Even the first entry stays pending until you confirm. Finora never sends money.
- **Edit schedule** changes future occurrences. **Stop repeating** keeps posted and pending activity. Resolve pending entries and stop attached schedules before removing an account, card or investment.

## Budgets and categories

Open **Budgets → Add budget** or tap an existing budget. Set the limit, dates and category rules, then choose a **Payment method**.

| Payment method | Purchases counted |
| --- | --- |
| All payment methods (default) | Cash, bank and credit card purchases |
| Cash and bank only | Purchases from standard accounts |
| Credit cards only | Purchases made with any credit card, counted on the purchase date |

The choice applies to that budget’s progress and daily allowance. A ₹1,000 card purchase followed by a ₹400 repayment counts as ₹1,000 toward a credit-only budget. Repayments are transfers. Other budgets and Home spending keep their own totals.

One-time budgets include the end date. Weekly, monthly and yearly budgets reset each cycle and can repeat indefinitely or stop on a chosen date. A period appears in every month it overlaps with one spending total for the entire period. Overlapping budgets count matching expenses independently. The daily allowance divides the remaining amount by days left, including today, rounded down to whole paise.

Use **Manage budgets** to find a budget outside the selected month. Deleting a repeating budget removes all its cycles. Your transactions stay in **Activity**.

### Choose and customize categories

When logging a transaction, tap **Category** to browse or search by name. Tap either the circular icon or its label to select a category. An outline marks the current choice when you reopen the picker.

In **Accounts → Categories**, tap **Add category** or an existing category. Set **Show for** to **Expense**, **Income** or **Both**. Finora uses past transactions and category names to suggest a type for existing and imported categories. Other is shared by default. Saving a choice overrides the suggestion without changing historical entries.

Under **Available icons**, tap an emoji and check the selection outline before tapping **Save**. Each category has a unique icon. The editor offers unused icons plus the category’s current one. Finora repairs duplicate icons automatically and provides numbered badges if all 38 emoji are in use.

On upgrade, Finora combines these pairs when both categories exist. Transactions, schedules and budget filters move to the retained category, so a filter that previously matched only one side now covers both.

| Previous category | Retained category |
| --- | --- |
| Bills & Fees | Bills |
| Transit | Transport |
| Entertainment | Leisure |

## Back up and restore

Use **Settings → Save backup** to export a plain-text JSON file. Keep it private. **Restore backup** checks the file and asks before replacing the current ledger. Backups include recurring schedules, investments, cards, archive status, categories, transactions and budgets. Finora reads backup versions 1–9 and applies the category cleanup to versions 1–4.

Transaction and budget dates must fall between 1900 and 2100, inclusive. If a backup contains a date outside that range, Finora rejects the restore and leaves your current ledger intact.

## Customize Finora

Open the settings gear to follow your phone’s theme or select Light or Dark. You can mask amounts while browsing, choose which Home sections appear, change the recent transaction count and set defaults for new entries. The number and date preferences control how records are displayed. Settings are saved locally on the device and financial backups contain the ledger only.

## Import Cashew transactions

In Cashew, open **More → Settings & Customization → Import & Export Data → Export CSV File → All Time**. In Finora, open **Settings → Import from Cashew**, choose the CSV in Downloads and review the counts before tapping **Import**.

The importer accepts INR records with Cashew's English headers and default or subscription types. It matches accounts and categories by name, maps the former category names above to their replacements when there is no exact match, and creates missing accounts as standard accounts with a zero opening balance. To import purchases onto a card, first add an active card with the matching name. Income cannot be imported into a card. Restore archived cards before importing new activity for them.

The CSV imports transaction history. Imported subscriptions keep their payment status. Set up future occurrences under **Activity → Recurring** and budgets under **Budgets**. An invalid row, unsupported currency or transaction date outside 1900–2100 stops the entire import. Correct the file and try again.

### Reimporting a CSV

- **Duplicates** — Finora keeps repeated purchases from the original file and skips them on reimport, even if the rows change order. Cashew CSVs lack stable transaction IDs. Keep the original timestamp format and review the preview before importing. Even a formatting change to the same timestamp can make a transaction appear new.
- **Newly paid** — A later export can mark a matching pending payment as paid while keeping your local title and note. An older export won’t reopen a paid transaction.
- **Conflicts** — If a newly paid row disagrees with the amount, account, date or transaction type you saved in Finora, the payment stays pending. The preview lists up to six conflicting CSV record numbers. You can still import the other valid rows. Review the payment in **Activity** and clear **Pending payment** only after verifying it was paid.

## Code layout

Finora has one Gradle module, `app`. Kotlin sources live in `app/src/main/java/dev/sprig/`.

- `MainActivity.kt` handles navigation. `Screens.kt`, `Reports.kt` and `SpendingChart.kt` render the dashboard and reports. `EntryRow` in `Reports.kt` uses the transaction colors from `Design.kt`. `ManageCards.kt` and `Manage.kt` handle card and account management.
- `ManageInvestments.kt` contains the investment summary and holding manager. `Investments.kt` edits transfers and `Investment.kt` calculates category totals and checks funding by date.
- `RecurringScreen.kt` contains repeat controls, pending reviews and schedule management. `Recurring.kt` calculates due dates and creates pending occurrences.
- `EntryEditor.kt` and `BudgetEditor.kt` handle editing. `TransactionAmount.kt` renders the keypad and `AmountCalculation.kt` evaluates expressions.
- `Ledger.kt` calculates balances and spending. `Budget.kt` defines budget periods and filters. `CalendarRange.kt` sets calendar limits and default dates. `CategorySymbols.kt` handles icons and category merges. Amounts use integer paise and dates use local calendar days.
- `TrackerModel.kt` handles screen state and file operations. `Storage.kt` applies ledger changes and Room migrations. `LedgerBackup.kt` reads backups and `CashewCsv.kt` handles CSV imports.
- Local tests are in `app/src/test/java/dev/sprig/`. Room schemas are in `app/schemas/dev.sprig.SprigDatabase/`.

See [AGENTS.md](AGENTS.md) for contributor guidelines and individual Gradle commands.
