# SmartSplit

A native Android expense-splitting app built with **Kotlin**, **Jetpack Compose (Material 3)**, **Hilt**, **Room** (offline-first), and **Clean Architecture** (`data` / `domain` / `ui`).

## Download APK
- **Latest Debug APK (`v2.1`)**: [Download `SmartSplit-v2.1-debug.apk`](https://github.com/arpitthakor28/SmartSplit/raw/main/releases/SmartSplit-v2.1-debug.apk) (17.1 MB, Android 7.0+ / API 24+)
- **File on GitHub**: [`releases/SmartSplit-v2.1-debug.apk`](releases/SmartSplit-v2.1-debug.apk)

## Features
- **Groups & Trips**: Create trips with base currency, optional budget (progress bar + overspend warning), shareable invite code / deep link (`smartsplit://join/<code>`), admin/member roles, and member management.
- **Trip Pool (Pre-trip Contributions)**: Collect money into a shared trip kitty before the trip starts (per member or equally from all members), record expenses with the dedicated **Pay from Pool / Use Trip Pool** button (with live remaining & overdrawn warnings), track contribution history, and automatically see leftover refunds or shortfalls in Balances.
- **Friends**: Add friends manually (name, phone, email, UPI ID) or import directly from device contacts (`READ_CONTACTS` runtime permission). Live net balance computed across all shared groups.
- **Add Expense**: Single or **multiple payers**, category, currency, notes, and **5 practical, fully editable split strategies**:
  - **Equal** — split evenly with deterministic paise rounding.
  - **Exact** — enter each person's exact amount with live remaining indicator + auto-fill.
  - **Percentage** — enter each person's `%` with live remaining `%`, live amount preview, + auto-fill.
  - **Shares** — editable share counts with `-`/`+` steppers (e.g., `2×` adult, `1×` child).
  - **Itemized** — add/remove line items, assign each item to specific people, and split tax/tip/service proportionally.
- **Debt Simplification & Settle Up**: Greedy net-balance algorithm minimizes transfers (with a toggle for direct pairwise debts). Record Cash or UPI settlements, or launch any UPI app via `upi://pay`.
- **Activity & Undo**: Chronological audit trail with soft deletes and one-tap **Undo** on deleted expenses.
- **Account & Appearance**: Local profile editor, Light/Dark mode, Android 12+ dynamic color, and starter English/Hindi/Gujarati localization.
- **Firestore Ready**: Production-style least-privilege security rules included in [`firestore.rules`](firestore.rules).

## Architecture
```text
ui/        Jetpack Compose (Material 3) + Navigation Compose + StateFlow ViewModel
   │
domain/    Pure Kotlin models, SplitStrategy engine, 5 use cases, repository contract
   │
data/      Room offline-first DB (12 entities, soft deletes, updatedAt, syncStatus, @Transaction)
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
