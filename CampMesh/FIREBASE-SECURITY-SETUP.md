# Firebase group-invite security setup (CampMesh 1.5.2)

CampMesh previously allowed any signed-in account to create its own membership document if it knew a group code. That was an access-control weakness: a guessed or shared group code could be enough to enter a group.

The updated Firestore rules now require a trusted invitation for each account before its membership can be created. The app cannot create or change invitation records.

## Issue an invitation

1. In Firebase Console, open Authentication and find the invited user's Firebase UID. The user must sign in at least once so the account exists.
2. Open Firestore Database and select the relevant `groups/{GROUP_CODE}` collection path.
3. Create a document at `groups/{GROUP_CODE}/invites/{FIREBASE_UID}`.
4. Set these fields:
   - `status` (string): `active`
   - `expiresAt` (timestamp): a future expiry time
5. Publish the rules from `firebase/firestore.rules`.
6. The invited user can then use that group code in CampMesh. Expired or missing invitations are denied.

Only a trusted organizer/admin should create invitation documents. Do not give ordinary members Firebase Console or service-account access. For production, replace manual invitation creation with a callable Cloud Function or authenticated admin API.

## Important

This change is intentionally fail-closed. Group joining will be denied until an invitation document exists for the signed-in user's UID. Existing members remain members unless their membership documents are removed. Test with two invited accounts and one uninvited account in the Firebase Emulator Suite before production use.
