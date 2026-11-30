# NEURON Telegram teacher login

This adds Telegram Login Widget authentication for **new teacher accounts**. It does not change the existing bot webhook, parent portal, student panel, or existing Firestore records.

## Firebase project

The Android app is configured for `neuron-talim-nazorati`.

Cloud Functions deployment requires the Firebase project to be on the Blaze plan (a billing account is required; usage may still fit within available no-cost quotas). Firebase Hosting serves the login page.

## One-time setup

1. In BotFather, select the existing bot `@Neuronv2_bot`.
2. Run `/setdomain` and set the domain to `neuron-talim-nazorati.web.app`.
3. In the Firebase project, set the bot token as a server-side secret:

   ```sh
   firebase use neuron-talim-nazorati
   firebase functions:secrets:set TELEGRAM_BOT_TOKEN
   ```

4. Deploy the functions and login page:

   ```sh
   cd functions
   npm install
   npm run build
   cd ..
   firebase deploy --only functions,hosting
   ```

No Telegram webhook is changed or registered. The existing bot continues to work as before.

## Flow and security

- The APK requests a random, short-lived login challenge.
- The login page uses Telegram's official Login Widget.
- The server verifies Telegram's HMAC signature and recent `auth_date`.
- A stable Firebase UID (`tg_<telegram-user-id>`) prevents duplicate teacher identities for the same Telegram account.
- The server creates a one-time Firebase custom token; the bot token is never shipped in the APK.
- Challenges expire after five minutes and their poll secret is stored only as a SHA-256 hash.
