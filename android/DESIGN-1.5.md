# SplitLedger 1.5 — look and feel

Install `dist/SplitLedger-1.5.0.apk` over the previous signed release. Android 7.0+ remains supported. This release uses the same Firebase configuration, collections and rules as 1.4.0; there is no data migration, new server, billing requirement or additional Android permission.

## Screens

- **Home:** white light-mode canvas, compact tappable group cards, separate owed/owing balances, anchored green New group action, and fixed navigation with native vector icons. The transaction list stays in History.
- **Group:** geometric maroon banner, heart avatar, back/search/options controls, balance summary, member avatars, anchored Add expense action, and compact Settle up / Balances / Totals / Charts buttons. Group search opens History scoped to that group. Options expose invitations, history and refresh.
- **Expense entry:** full-screen editor with back and save checkmark, horizontally scrolling participant chips, underlined description, prominent amount, payer and split selectors, group/date/calculator tools, and a native numeric keyboard. All four existing split methods remain available. Currency follows the group so balances never mix currencies.
- **Calculator:** large numeric/operator buttons, decimal calculations with multiplication/division precedence, clear/backspace, and Use amount. Results round to two decimal places and follow the app's amount limits.
- **Record payment:** payer and recipient avatars with a directional arrow, large centered amount, current outstanding balance, and save checkmark. This records an existing cash/online payment; it does not move money.
- **Expense details:** mint surface, prominent total, creator/date information, payer section, individual shares, spending-chart access and recoverable deletion for authorized users.
- **History:** month/year sections, day markers, pastel receipt icons, group/payer information, personal contributions, and the existing group/search filters and Recently deleted view.

## Totals and charts

Totals use active expenses in the selected group's currency. Expense spending, the current user's expense share, and recorded payments are reported separately. Payments never inflate spending or expense shares. Deleted entries are excluded because they leave the active expense collection; restoring one returns it to totals.

Charts show the most recent six months **with expenses**, using integer-cent totals. The accessible chart description includes each month and amount. Charts use the latest state loaded by the app; refresh to fetch changes made on another phone.

## Appearance and interaction

Light mode uses white, teal #18A88C actions, darker green text, orange settlement actions, orange-red debt text, purple analytics links, mint secondary surfaces and maroon banners. Small debt/accent text uses darker variants for contrast. Dark mode uses matching deep green surfaces and lighter text. System/Light/Dark choices remain in Account.

Minimum action targets are 48dp. Navigation transitions respect the system animator setting on supported versions. Passive updates preserve scroll positions and skip unchanged data. Native loading indicators and error reporting remain available.

This is an interface redesign, with functioning totals and charts. The reference's camera attachments, comments and editing are not implemented; their controls are not shown.

## Checks and device follow-up

Build, JVM and lint results are recorded in `checks/design-validation.md`. No physical phone was connected to ADB, and this host has no working emulator. Check the following on a phone before wider sharing:

1. Toggle light/dark/system mode and inspect all dialogs.
2. Open a group, each compact action and group-filtered History.
3. Save an expense in each split method, including a payer outside selected participants.
4. Enter an amount directly and through the calculator; check divide-by-zero and invalid amounts.
5. Record a partial payment and confirm the recipient and balances.
6. Scroll month sections and restore a recently deleted entry.
7. Check keyboard resizing and large system text on the smallest supported phone.

The 1.4.0 recovery rules must already be published in Firestore for deletion/restoration to work. The complete file remains in `dist/Firebase-rules-COMPLETE.txt`.
