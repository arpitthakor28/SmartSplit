<p align="center">
  <img src="docs/app_banner.jpg" alt="SmartSplit Banner" width="100%" />
</p>

# SmartSplit

A native Android expense-splitting app built with **Kotlin**, **Jetpack Compose (Material 3)**, **Hilt**, **Room** (offline-first), and **Clean Architecture** (`data` / `domain` / `ui`).

## Download APK
- **Latest Debug APK (`v2.5`)**: [Download `SmartSplit-v2.5-debug.apk`](https://github.com/arpitthakor28/SmartSplit/raw/main/releases/SmartSplit-v2.5-debug.apk) (Android 7.0+ / API 24+, Firebase live sync enabled)
- **File on GitHub**: [`releases/SmartSplit-v2.5-debug.apk`](releases/SmartSplit-v2.5-debug.apk)

## Features
- **Real-Time Cloud Sync**: Automatic Firebase Auth + Cloud Firestore real-time listeners (`FirebaseSyncManager`) + `WorkManager` offline retry (`SyncWorker`) + instant push on every save. Join any group from another phone using the 6-letter invite code (`invites/{code}` lookup) or paste `SS1-`/`SS2-` offline snapshots.
- **Groups & Trips**: Create trips with base currency, budget progress bar & overspend warning, **Share Invite / Share All Expenses**, **Join Group** dialog with Paste support, admin/member roles, and member management.
- **Trip Pool**: Collect pre-trip contributions (per member or all members), pay expenses directly with the **Use Trip Pool** button, track live remaining/overdrawn balances, and view contribution history.
- **Other Payments**: Direct member-to-member payments (e.g., 1 person pays for 5 friends) are tracked completely separately from the Trip Pool — showing exactly who owes whom directly.
- **Full Expense Details**: Tap any expense to inspect who paid, how it was split, itemized lines, tax/tip/service, notes, comments, and delete/undo.
- **Friends**: Add friends manually or import from device contacts (`READ_CONTACTS` runtime permission). Live net balance across shared groups.
- **5 Practical Split Strategies** (all fully editable per person):
  - **Equal** — split evenly with deterministic paise rounding.
  - **Exact** — enter each person's exact amount with live remaining indicator + auto-fill.
  - **Percentage** — enter each person's `%` with live remaining `%`, live amount preview, + auto-fill.
  - **Shares** — editable share counts with `-`/`+` steppers.
  - **Itemized** — add/remove line items, assign each item to specific people, and split tax/tip/service proportionally.
- **Debt Simplification & Settle Up**: Greedy net-balance algorithm minimizes transfers (with a toggle for direct pairwise debts). Record Cash or UPI settlements, or launch any UPI app via `upi://pay`.
- **Activity & Undo**: Chronological audit trail with soft deletes and one-tap **Undo** on deleted expenses.
- **Bright Light-Mode Design**: Clean emerald-teal Material 3 theme with custom adaptive launcher icon, tabular numerals, and English/Hindi/Gujarati localization.
- **Firestore Ready**: Least-privilege security rules included in [`firestore.rules`](firestore.rules).

## Architecture
```text
ui/        Jetpack Compose (Material 3) + Navigation Compose + StateFlow ViewModel
   │
domain/    Pure Kotlin models, SplitStrategy engine, 5 use cases, repository contract
   │
data/      Room offline-first DB v2 (13 entities, explicit MIGRATION_1_2, soft deletes, @Transaction)
```

## Exact Money Math
All monetary values are stored as minor units (`Long` paise/cents) — never `Double` or `Float`. Proportional allocations use `BigDecimal` with largest-remainder rounding and deterministic `userId` tie-breaking so splits always add up exactly to the expense total.

## Setup & Build
```bash
# Run unit tests (JUnit, MockK, Turbine)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```
- Requires **JDK 17** and **Android SDK 34** (`minSdk = 24`, `targetSdk = 34`).
- To enable Firebase Auth + real-time Cloud Firestore sync:
  1. Create a Firebase project and add Android package `com.example.smartsplit`.
  2. Download `google-services.json` and place it in `app/` (git-ignored).
  3. Deploy [`firestore.rules`](firestore.rules) with `firebase deploy --only firestore:rules`.

## Adding a New Split Type
1. Add a value to `SplitType` in `domain/model/SplitType.kt`.
2. Implement `SplitStrategy` (`validate(input)` and `calculate(input)`) in `domain/split/`.
3. Register the new strategy in `SplitEngine.defaultStrategies()`.
4. Add its editable inputs to `AddExpenseScreen.kt` and unit tests to `SplitStrategiesTest.kt`.
