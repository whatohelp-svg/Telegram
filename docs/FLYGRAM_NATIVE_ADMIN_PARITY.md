# FlyGram native Android admin vs current website

The Android admin uses native Telegram-style groups and authenticated
FlyGram read routes. A server capability is required for every visible
section; a hidden web-only operation is not native parity. This staging
branch does not log in to or change the website or live service.

Inventory: `whatohelp-svg/risegram@a96f1c1d41ca908e02d428121c555719e3b0c5e2`,
`admin_site/panel.js` module keys, `web_admin.py` console, and
`admin.py:home_actions`. The website uses an independently authenticated
HTTP session, revision/flow state, and owner-checked handlers; the phone
does not reuse its cookie, generic input handler, or command dispatcher.

| Website action (module) | Native contract or behavior today | Missing for parity |
| --- | --- | --- |
| Overview (`overview`) | `overview`: registered users, active and published drop counts | Website activity/purchase/market summaries and shortcuts |
| Analytics (`stats`) | No native analytics route | Scoped non-personal time-series for registrations, activity, purchase and market counts |
| Users (`users`) | `users[/<cursor>]`: registered display names and optional public username; Android filters by either only among loaded results | Server-side owner search and explicitly scoped user details; phone/identity/role updates are not implemented |
| Verification (`vermenu`) | None | Native read by exact target; typed grant/revoke with audit |
| Collectible usernames (`nftmenu`) | None | Asset/owner lookup; typed authorized assignments |
| Number moves (`legacy`) | None | Strict scoped lookup/ownership verification and confirmed transfers |
| Gifts (`localgifts`) | `drops[/<cursor>]` lists published native items, optional exact artwork; title/native gift-ID and active/paused filters cover loaded rows; `drop-preview/…` validates preview-only draft input | Authoritative SQLite drafts, complete catalog, create/schedule/publish/upgrade/pause/resume, confirmation and publisher readback |
| Market (`mkt`) | `gift-market` is distinct: aggregate native *gift resale* totals only | Actual web market for collectible usernames/numbers; per-item market administration |
| Purchases (`buys`) | None | Scoped receipt/status view and typed, confirmed refunds |
| Currency (`grant`) | None | Actor-bound idempotent GRAM/RiseStars grants/debits with audit |
| Post Stars (`postmenu`) | None | Scoped post lookup and typed reviewed administrative changes |
| Compensation (`compensation`) | None | Recipient summary and exact authorized compensation prepare/confirm |
| Complaints (`scam`) | None | Redacted owner-only complaint list and exact review/decision |
| Set/remove SCAM or FAKE (`risks`, `riskclear`) | None | Role-scoped policy read and typed exact target changes |
| Blocks (`ban`) | None | Status lookup and confirmed ban/unban |
| Support (`sup`) | None | Redacted tickets/mailbox roles, owner-scoped thread and typed replies |
| Recovery (`recoverlist`, `restorephone`) | None | Redacted recovery state and separately audited lookup/recovery actions |
| Delayed/permanent deletion (`delphone`, `purgephone`) | None | Strict identity checks and separated, explicit confirmation; do not bridge destructive generic commands |
| Module flags (`feat`) | Only per-owner admin capability booleans for offered native sections | Product feature status and typed configuration updates, not settings scraped from web |
| Tasks (`tasks`) | None | Campaign/reward view and approved changes |
| Testers (`testers`) | None | Scoped list and exact role grant/revoke |
| Broadcast (`cast`) | None | Recipient estimate, exact preview and confirmation before sending |
| Audit (`logs`) | Native server emits sanitized access audit, no viewer route | Paged redacted owner audit feed |
| Autojoin (`autojoin`) | None | Scoped list and typed changes |
| Maintenance (`maint`) | No owner-administration status route | Read-only operator status and separate authenticated operations |
| Administrators (`admins`) | None | Privilege management remains on trusted operator surfaces pending defined owner workflows |
| Database (`dbmenu`) | None | Only explicitly safe health/backup-report projections; never expose SQL, tokens or raw exports in the phone |
| Commands (`command`) | None by design | Expose purpose-built actions only, not a generic command bridge |

**Paused drops:** QA server `44bdf91e56d2f52f9a3f634bb3503f05e694a204`
tests sealed native → SQLite list/details and pause/resume carriers. Its authoritative
`drop_id` is not PostgreSQL native `gift_id`. Pause/resume controls are
not present without a negotiated capability and stable native bot,
owner-binding, and prepare/confirm contract. Read-only gift metadata
or a public account feature flag does not authorize that operation.

**Moderation/support/features:** no vetted authenticated Android operator
endpoint for these sections was found on the current published candidate.
The existing web console, bot routers, platform compatibility methods and
public product flags are not safe substitutes.

Each added native section uses the current-account gate and discards stale
data on pause/logout/account changes. The list filters make no new network
requests and never claim to search records outside the loaded pages.
