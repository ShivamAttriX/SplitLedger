# History, recovery and appearance — 1.4.0

Install `dist/SplitLedger-1.4.0.apk` over the previous signed release. Existing accounts and balances remain available. Android 7.0+ is supported.

## Recover a deleted entry

Open **History → Transactions**, tap an expense or payment, and choose **Delete entry**. Confirm moving it to Recently deleted. The entry immediately stops affecting balances. An **Undo** banner remains for eight seconds after the refresh completes.

Later, open **History → Recently deleted**, tap the entry, then **Restore entry**. Recovery is available for 30 days after deletion, to the original entry creator or group owner. It restores the exact original amount, allocation, creator and timestamp, and recalculates balances atomically. It never overwrites an existing entry.

Entries permanently deleted before this update cannot be recovered. Expired recovery copies remain stored but are hidden and cannot be restored; there is no paid TTL service or automatic purge.

## Publish the updated database rules

This feature requires the complete updated `firebase/firestore.rules`, also provided as `dist/Firebase-rules-COMPLETE.txt`. In the Firebase Console for **splitledger-35b74**, open **Firestore Database → Rules**, replace the entire editor with the complete file, then publish. Do not paste these rules into Realtime Database.

Update every member to 1.4.0. The new rules require deleting an entry and making its exact recovery copy in the same transaction. Older app versions can still read balances but their permanent-delete operation will be rejected. No billing upgrade or separate backend is needed.

The workspace has no signed-in Firebase CLI account, so publishing live rules must be done separately. Tests use an isolated local emulator.

## History and home

**Home** contains overall balances and group actions. Group details show balances, add-expense, settle-up and invitation actions, with **View group history** opening History filtered to that group. Transaction lists no longer appear on Home or in group details.

**History** has separate Transactions and Recently deleted views, a group filter, and search by description, group, currency or date. Rows are recycled for smoother scrolling. Passive refresh preserves scrolling and skips redraws when the data is unchanged.

## Appearance

Open **Account → Appearance** and choose **Follow system**, **Light**, or **Dark**. The choice is saved on that phone and applies to app screens, dialogs and reminder settings. The palette uses navy, teal and coral, with readable text contrast in both modes. Navigation has short transitions and buttons have touch feedback; the existing loading indicators remain in place.

Native UI behavior still needs checking on a phone; no Android device/emulator UI test ran on this host.
