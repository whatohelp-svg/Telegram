# FlyGram Secret Santa: Android QA-only entry

The 14.5 New Year screen does not show a placeholder on the release route.
The actionable row is shown only to an authenticated synthetic account in a
separately routed QA APK and only after **fresh** native API checks. This
branch does not enable anything on the working server or send commands by itself.

## Staging contract

1. Use a separate test MTProto server, corresponding HTTP origin, synthetic
   data and dedicated Santa bot. Build a QA APK with distinct application ID
   suffix `.santaqa` and explicitly route both native and HTTP clients to QA.
   Its HTTP hostname must begin with `flygram-santa-qa.` or
   `flygram-santa-qa-`. The working DC and HTTP hostname are not QA endpoints.
   A renamed package without two reconfigured routes does not count as QA.
2. Only the isolated backend may return the capability below, in
   `help.getAppConfig(hash=0)`. It is account-bound; omit it for unapproved
   accounts, an idle worker, inaccessible native bot or unverified routing.
   The IDs below are synthetic fixture values, **not an existing bot**.

   ```json
   {
     "flygram_secret_santa_v1": {
       "ready": true,
       "protocol": "flygram-santa-v1",
       "scope": "qa",
       "user_id": "901001",
       "bot_id": "901005",
       "bot_username": "santa_fixture_bot"
     }
   }
   ```

   IDs are decimal strings; no URLs or tokens are accepted. The flag alone
   is insufficient: the client resolves the username through native
   `contacts.resolveUsername` and checks the returned full active bot
   against the exact ID. Absent, unrecognized, cached-only or mismatched
   responses hide the row. Opening the private chat revalidates both calls.
   No `/start`, opt-in, group messages, or notifications are auto-sent.
3. In the QA build, open **Settings → New Year → Secret Santa**. The
   instructions describe how to opt in via `/santa_ready` in the bot's
   private chat and then use `/santa_join` in an allowlisted test group.
   With two synthetic accounts, complete draw, real private delivery and
   opening the recipient profile. Check that toggling the isolated backend
   capability off hides the entry again and that the working app is untouched.

The JVM fixture covers the capability contract and the source parser checks
the Android wiring. This branch has no provisioned QA bot, QA server
capability provider, or QA APK; a passing JVM test does not certify an
Android login, native delivery, or the on-device flow.
