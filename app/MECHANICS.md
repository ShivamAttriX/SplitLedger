# SplitLedger Mechanics & Specification (Derived from Splitwise.apk)

This document records the extracted mechanics, constants, formulas, UI palette, and paywall/ad removals verified directly from `D:\Vibe Coding\New Folder\Splitwise.apk` (`resources.arsc`, `classes4.dex`, `classes5.dex`).

> Note: Craft Anything's `core_target_open` / `native_function_pseudocode` MCP tools were not attached in this session, so the DEX method addresses (`method_id` and `code_off` inside `classes4.dex` / `classes5.dex`) and resource values below were extracted directly from the APK's Dalvik bytecode and `resources.arsc`.

## 1. Visual Palette (`resources.arsc` -> `color/*`)
Exact ARGB values extracted from `resources.arsc`:
- **Primary Teal (`palette_teal_50`)**: `#1CC29F`
- **Primary Teal Dark / Positive Balance (`palette_teal_40`)**: `#18A582`
- **Teal Pressed / Accent (`palette_teal_30`)**: `#1D856C`
- **Teal Deep (`palette_teal_20`)**: `#16715E`
- **Teal Surface Tint (`palette_teal_95`)**: `#EBF7F4`
- **Owe / Negative Balance Orange (`palette_orange_50`)**: `#F96817`
- **Owe / Negative Accent (`palette_orange_40`)**: `#ED5601`
- **Owe Surface Tint (`palette_orange_99`)**: `#FFF3EF`
- **Destructive / Error Red (`palette_red_50`)**: `#C92149`
- **Light Background (`palette_gray_99`)**: `#F8F8FA`
- **Light Card / Divider Gray (`palette_gray_95` / `palette_gray_90`)**: `#F3F4F8` / `#E6E8EE`
- **Dark Text / Dark Mode Surface (`palette_gray_10` / `palette_gray_20`)**: `#202224` / `#2E3033`
- **Muted Text (`palette_gray_40` / `palette_gray_50`)**: `#52595F` / `#6D767E`

## 2. Core Math Constants & Precision (Disassembled from `classes5.dex`)
- **Zero / Equality Tolerance (`AMOUNT_EPSILON = 1e-5`)**:
  - `CurrencyModel$Companion.isEqualToZero` (`classes5.dex`, `method_id=16127`, `code_off=0x227d44`): compares `Math.abs(x) < 1e-05`.
  - `CurrencyModel$Companion.isGreaterThanZero` (`method_id=16128`, `code_off=0x227d78`): `x > 1e-05`.
  - `CurrencyModel$Companion.isLessThanZero` (`method_id=16129`, `code_off=0x227da4`): `x < -1e-05`.
  - `CurrencyModel$Companion.amountsAreEqual` (`method_id=16126`, `code_off=0x227d28`): calls `isEqualToZero(a - b)`.
- **Penny Rounding (`scale = 2`, `RoundingMode.HALF_UP = 4`)**:
  - `MathUtils.roundedToPennies` (`classes5.dex`, `method_id=18666`, `code_off=0x24fd6c`): `BigDecimal.setScale(2, RoundingMode.HALF_UP)`.
  - `ValueConversionsKt.toCurrencyBigDecimal` (`classes5.dex`, `method_id=10261`, `code_off=0x1ccf6c`): `BigDecimal.setScale(2, RoundingMode.HALF_UP)`.
- **Currency Input Validation**:
  - `CurrencyAmountInputFilter.<init>` (`classes5.dex`, `method_id=10252`, `code_off=0x1ccefc`): regex `(\d*+(\.|\,|\<sep>)?+\d{0,2})` allowing at most 2 fractional digits.
- **Hamilton Largest-Remainder Proportional Division**:
  - `MathUtils$HamiltonValue.<init>` (`classes5.dex`, `method_id=18655`, `code_off=0x24fc44`): `flooredAmount = amount.setScale(2, RoundingMode.FLOOR)`, `remainder = amount.subtract(flooredAmount)`, `extraAmount = 0.01` increments.
  - `MathUtils.divideByWeight` (`classes5.dex`, `method_id=18661`, `code_off=0x24fda4`):
    1. Rounds `total` with `roundedToPennies`.
    2. Sums all weights; returns empty if `sumWeights == 0`.
    3. For each participant, computes `(weight / sumWeights) * total` in `MathContext.DECIMAL128`, builds `HamiltonValue`.
    4. Shuffles to break exact-remainder ties fairly, sorts by `MathUtils$1.compare` (`method_id=18653`, `code_off=0x24fba8`, comparing `remainder`), and distributes `0.01` increments while `remaining > 0`.

## 3. Expense Splitting & Payer Rules (`classes4.dex`)
- **`SplitChoicesValueExtensionsKt.calculateOwedShares`** (`classes4.dex`, `method_id=23294`, `code_off=0x29bdd4`):
  - Dispatches on `AddExpenseSplitFragment$SplitType` (`EQUAL`, `UNEQUAL`, `PERCENT`, `SHARES`, `ADJUSTMENT`, `ITEMIZED`):
    1. **`EQUAL` / `PERCENT` / `SHARES`**: delegates to `MathUtils.divideByWeight(total, weights)`.
       - `PERCENT`: total must equal `100.0%` within `AMOUNT_EPSILON = 1e-5` (`resources.arsc`: `split_by_percent_under_one_hundred` / `split_by_percent_over_one_hundred`).
       - `SHARES`: total shares must be `>= 1` (`resources.arsc`: `split_by_shares_at_least_one_share_error_message`).
    2. **`UNEQUAL`**: explicit exact amounts whose sum must equal total cost.
    3. **`ADJUSTMENT`**: sums per-person adjustments (`adj[i]`), validates `sum(adj) <= total` (`resources.arsc`: `"The adjustments cannot exceed the total expense cost"`), computes `remainder = total - sum(adj)`, distributes `remainder` equally via `MathUtils.divideByWeight` with `BigDecimal.ONE` weights, and adds `adj[i]` back to each participant's equal share.
    4. **`ITEMIZED` (Pro feature unlocked)**: line items assigned to >= 1 person (`"All receipt items must be assigned to at least one person"`), each item split equally across its assignees; `tax` + `tip` distributed proportionally to each person's subtotal (`"Distributed according to each person’s share of the subtotal."`).
- **`SplitChoicesValueExtensionsKt.calculatePaidShares`** (`classes4.dex`, `method_id=23295`, `code_off=0x29bfd0`):
  - Single payer: `selectedLocalPersonId` pays 100% of `sum(owedShares)`.
  - Multiple payers: supports explicit per-payer amounts AND `eachPersonPaidForThemselves` (sets each participant's paid amount equal to their owed amount).

## 4. Entities & Debt Simplification (`classes4.dex`, `classes3.dex`)
- **Expense DAO fields** (`ExpenseDao$Properties`, `classes4.dex`): `CategoryId`, `Cost`, `CurrencyCode`, `Date`, `Description`, `GroupId`, `Notes`, `Payment`, `RepeatInterval`, `ReceiptPath`, `CommentsCount`.
- **Group Types** (`LayoutGroupTypeButtonBinding`, `classes4.dex`): `Home`, `Trip`, `Couple`, `Other`.
- **Repeat Intervals** (`resources.arsc`): `Never`, `Weekly`, `Fortnightly`, `Monthly`, `Yearly`.
- **Simplify Debts**:
  - **Off**: aggregates directed pairwise balances per group.
  - **On**: computes net balance per member (`paid - owed`) and greedily matches largest creditor with largest debtor, reporting `repayments_saved = pairwise.len() - simplified.len()`.

## 5. Paywall & Ad Removal (`classes5.dex` `FeatureAvailability` & `ProFeatureUtils`)
- `FeatureAvailability.loadFeatureData` (`classes5.dex`, `method_id=11336`, `code_off=0x1ddb84`), `getDummyUsersFeature` (`method_id=11310`, `code_off=0x1dcadc`), `getItemizationFeature` (`method_id=11314`, `code_off=0x1dcb04`), `getReceiptScanningFeature` (`method_id=11323`, `code_off=0x1dcc7c`), and `ProFeatureUtils.loadCharts` / `showProFeatureAd` (`method_id=18883` / `18884`, `code_off=0x253c28` / `0x253c9c`) gate Pro features and serve upsell/ad views in the original app.
- **In SplitLedger**: all Pro-gated features (Charts & Group Totals, Search, Currency Conversion, Itemized Receipts, Receipt Attachments, Custom Group Default Splits, Placeholder Members, Unlimited Daily Expenses) are **enabled unconditionally** and all ad/promo/billing modules (`features/nativeads`, `features/promotionmodule`, `features/billing`) are **removed**.
- **Estimated offline FX rates**: live server currency rates are unavailable offline, so default USD-based FX rates in `models.rs` are marked `"estimated": true` and remain user-editable in the Account tab.
