# Sunny Silly World — account deletion

The Android profile screen offers account deletion after password or Google reauthentication. The callable function removes the account's Firebase Authentication user and its users, scores, premium and checkin records, plus feedback records indexed by uid. A temporary deletion marker blocks client writes and is removed by a daily scheduled job after at least 24 hours. External support email and third-party diagnostic/advertising records require separate handling according to your retention obligations.

## Before release

1. Review the Firebase project and database URL in functions/index.js and app/src/main/java/.../model/Models.kt. They currently target sunny-silly-world.
2. Cloud Functions and Cloud Scheduler deployment requires a billing-enabled Firebase project and can incur charges. Configure the project and IAM in Firebase first. No cloud resources have been deployed by this change.
3. Back up and compare the **deployed** Realtime Database rules with database.rules.json before deploying. This file includes the new write restrictions and feedback uid index. Deploying replaces live rules.
4. With Firebase CLI installed and authenticated, run these commands from the project root after review:

   ```sh
   cd functions && npm ci && cd ..
   firebase deploy --project sunny-silly-world --only database,functions
   ```

5. Test with a disposable account on a staging project first. Verify reauthentication, deletion of Auth and all associated records, removal from the leaderboard, and rejection of writes using an old token. Test failure and retry. Do not test against a real user's account.
6. Check the published Google Sites deletion contact and ensure requests received by email are handled manually, including support records and any applicable service-provider data. The site uses quylh.me@gmail.com; the app's general support configuration currently uses lehongquy.me@gmail.com. Confirm both addresses are monitored or align them.
7. In Play Console, enter https://sites.google.com/view/sunny-silly-world-policy/account-deletion in Delete account URL. Submit a new Android build only after the backend is deployed and verified.
