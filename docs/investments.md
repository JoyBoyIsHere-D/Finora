# Investments in Finora

Feasibility and implementation plan · 30 December 2026

> This research covers a broader broker integration. The [implemented offline tracker](../README.md#track-investments) uses three investment balances, opening amounts and transfers. Broker authentication, statement imports and market prices remain outside the current release.

Start with a read-only portfolio for one person tracking Indian delivery stocks, ETFs and mutual funds purchased through Groww. Keep the data on the phone. Support manual holdings and statement imports before investing in automated quotes. Exclude trading, intraday positions, margin, derivatives and tax filing from these estimates.

## What the user would do

1. Open Accounts → Investments → Add holdings. Choose a statement or enter one holding manually.
2. Review the statement date, account, instruments, units, cost if known, valuation and any discrepancies. Select relevant accounts or folios if a statement covers multiple providers.
3. Confirm once. See market value, cost of remaining units, unrealised gain in rupees and percent, allocation by asset type, and a date for each valuation. Tap a holding to inspect its source and history.
4. Import another statement after trading or an SIP allotment. Refreshing prices alone leaves units unchanged. A scheduled SIP is a reminder until an allotment is recorded.

For example, 100 units bought for ₹2,000 at a later NAV of ₹23.50 are worth ₹2,350. Show a ₹350 unrealised gain (17.5%). If the statement only supplies units and current value, display the value and mark cost and gain unavailable. Never assume zero cost. Label totals with incomplete coverage and show how many holdings are missing prices.

## Data sources and limitations

| Need | Evidence and engineering decision |
| --- | --- |
| Stock holdings | [Groww’s stock statement](https://groww.in/help/stocks/sx-reports/what-is-a-stocks-transactions-cum-holdings-statement--96) includes demat transactions and closing holding values for a selected period. It excludes intraday trades. Verify ETF rows, cost fields and file format on an export. |
| Trade details | [Groww Reports](https://groww.in/help/my-account/ma-others/where-can-i-get-the-transaction-history) offers date-range downloads. Inspect whether rows represent executed fills, orders or settlement movements. Use only confirmed fills for trade history. [Additional reports](https://groww.in/blog/post-trade-analysis-on-groww) include dividends and capital gains. |
| Mutual fund units | [Groww supports both AMC folios and demat](https://groww.in/blog/mutual-fund-investments-groww-demat-account). For folios, try a detailed [CAMS + KFintech consolidated account statement](https://www.camsonline.com/Investors/Statements/Consolidated-Account-Statement). CAMS warns demat coverage can be incomplete. For demat, check the [depository CAS](https://groww.in/blog/all-about-consolidated-account-statement-cas). A consolidated statement can include investments outside Groww. Require selection when attribution is uncertain. |
| Fund valuation | [AMFI](https://www.amfiindia.com/net-asset-value/nav-download) offers text reports and historical NAV windows of up to 90 days. Match the exact plan and option by identifier. Direct and regular, growth and distribution variants must stay separate. Confirm automated use terms before shipping a fetcher. |
| Stock valuation | Start with dated statement values or manual prices. For automatic quotes evaluate [Groww market data](https://groww.in/trade-api) or a licensed end-of-day provider. Confirm personal use and distribution rights separately. [NSE publishes commercial pricing by delivery channel](https://nsearchives.nseindia.com/web/mediaattachment/2026-03/NSE_Pricing_file_-_Domestic_clients_20260309171343.pdf). Value listed ETFs at exchange prices. |
| Direct connection | [Groww holdings](https://groww.in/trade-api/docs/curl/portfolio) returns current demat stocks with ISIN, quantity and average price. [Groww lists ₹499 plus taxes per month](https://groww.in/trade-api) as an offer. [Authentication](https://groww.in/trade-api/docs/curl) documents daily 6 AM token expiry and daily approval requirements for key flows. Verify renewal and read-only permissions before committing. No public mutual fund portfolio endpoint was verified. |

## First engineering milestone

Use redacted samples with original headers, section boundaries, date formats and synthetic rows. Obtain a Groww Stocks-Holding statement, an executed transaction report and the relevant fund statement. Check if a single depository CAS covers both asset classes well enough to save a parser. Compare one purchase, two identical SIP instalments on different dates and a partial sale with Groww. Record which fields support each metric. No live credentials or personal exports belong in Git.

Prefer structured exports when available. For encrypted PDFs, prototype on Android with a maintained library whose licence permits distribution. Check text extraction, page breaks and password handling before promising support. Ask for the password locally for that import only. Never persist or log a PAN, password, document contents or API token in backups. Reject unreadable layouts with a useful explanation and keep manual entry available.

## Fit with the Android project

- **Navigation** — Add a full-screen destination from Accounts in MainActivity.kt following Manage cards. Preserve back navigation and keep valuations independent of the shared spending month. Use displayMoney, masking, accessible chart summaries and wrapping rows.
- **Storage** — Add separate Room tables in sprig.db for portfolios, instruments, dated holding snapshots, prices and import batches. Use an internal portfolio ID per custody account or folio, an ISIN where available and a verified AMFI mapping. Keep source attribution separate from custody so two sources describing one holding cannot inflate totals. Store money as Long paise and fractional units, unit prices and NAVs as exact decimal strings parsed with BigDecimal. Round only at monetary boundaries and check overflow.
- **Imports** — Reuse the OpenDocument and TrackerModel preview pattern from Cashew. Validate the whole file, identifiers, dates within CALENDAR_YEARS, totals and duplicates. Show added, changed, missing and conflicting holdings. Recheck against current data in one Room transaction on confirmation. Match snapshots by portfolio, instrument and effective date. An older import cannot replace newer holdings. Only a confirmed complete statement for the same scope can close absent holdings. Never add snapshot quantities to trade-derived quantities.
- **Compatibility** — Add Room migration 7 → 8, export the schema and test existing upgrades. Version JSON separately when adding portfolio records. Restore versions 1–7 with empty investment data and warn before replacing an existing portfolio with an older backup. Validate all references before atomic restore. Preserve manual prices and import identities.
- **Offline use** — The current manifest has no internet permission. Manual entry and local files preserve this. Optional network refresh requires INTERNET permission, timeouts, caching, visible quote dates and retry handling. Fetching a full NAV file can keep individual fund selections private. Keep the last good price on failure. Never embed shared broker secrets or automate the Groww app UI. If broker credentials cannot be restricted appropriately, retain statement imports.

## Accounting and performance

Keep portfolio imports independent of Ledger.balances(), homeBalances(), income, expenses and budgets. An investment purchase must not appear as consumption. Do not create a standard account for the market value because that would increase cash and bank totals.

In the first release, bank balances still depend on separately recorded bank movements. Explain this in the import preview. Defer a combined net worth number until cash is reconciled. Later add explicit investment funding and withdrawal movements, linked to existing bank records where possible. A ₹5,000 bank debit to Groww followed by a ₹5,000 purchase reduces bank cash once. If cash is held at the broker, track it separately and reduce it on purchase. A sale into broker cash and a later withdrawal are also separate events. Reconcile existing expense entries with user confirmation before reclassifying.

For history, add dated investment events and stable source references. Handle buys, SIP allotments, sales, redemptions, switches, fees, distributions, splits and bonuses. Preserve identical fills with different trade IDs. Reconcile closing units against statements. Use remaining acquisition lots for cost and realised gains, flag missing opening lots and avoid claims of tax accuracy.

Show dated snapshots first. For a performance chart, distinguish contributions from market changes. Calculate portfolio XIRR only with reliable dated external cash flows and a terminal valuation. Exclude internal trades and switches, avoid double-counting reinvested dividends and suppress ambiguous or non-converging results. A current holdings snapshot cannot establish lifetime returns.

## Indicative effort

One developer familiar with Finora, in focused working days including tests. These are estimates pending sample review. Rows are incremental.

| Deliverable | Days |
| --- | ---: |
| Verify formats, coverage and sample reconciliation | 1–2 |
| Manual portfolio, overview, details, Room migration and backup | 4–7 |
| Two stable statement layouts, preview, deduplication and reconciliation | 4–8 |
| Optional AMFI refresh with mapping and cache | 2–4 |
| Optional Groww stock holdings and quotes with authentication | 3–6 |
| Transaction history, lot accounting, corporate actions and XIRR | 8–15 |
| Bank linking, broker cash and reconciled net worth | 4–8 |

The offline statement release totals 9–17 days. All listed work totals 26–50 days. Allow additional time for more layouts, scanned documents, provider onboarding, a hosted service or public distribution. No backend or broker API subscription is required for local imports.

## Release checks

- Test overlapping statements, repeated imports, cross-source duplicates, unknown schemes, stale quotes, corrupt or password-protected files, partial redemptions, fractional units and missing cost.
- Verify failed imports leave all data intact, backup restores preserve valuations, and importing holdings changes no cash, card, spending or budget totals.
- Run the combined Gradle build, unit tests and lint. Test migration on a synthetic version 7 database. Check both themes, masking, large fonts, narrow screens, offline mode, cancelled imports and failed-save retries on an emulator.
