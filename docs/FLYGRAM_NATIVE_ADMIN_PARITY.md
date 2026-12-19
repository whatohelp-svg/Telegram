# Native FlyGram administration: current parity

A native Android menu styled like **New Year** settings. Group names match
the current web panel (`whatohelp-svg/risegram:admin_site/panel.js`).
Unsupported sections are not shown. No WebView, web-admin login token,
external preview URL, role changes, or browser bridge.

| Group | What works in this source | Not equivalent to |
| --- | --- | --- |
| Management | Overview: counts of users and published/active drops | Web analytics charts, activity, purchases and history |
| Accounts | Users: registered display names, optional public username and paging | Phone lookup, user/role changes, verification, collectible usernames, number moves, account recovery and deletion |
| Economy | Gift drops: native published rows/artwork, price, stock, state, existing safe form preview. Gift resale market: active, paused and open-offer counts | Bot-only drafts; drop create, publication, scheduling, pause/resume, upgrade changes; listing/offer details and operations; web market for usernames and numbers; purchases, refunds, currency, compensation and post Stars |
| Moderation | No native sections exposed | Complaints, risk flags, blocks and support |
| Settings | No native sections exposed | Feature flags, tasks, testers, broadcasts, logs, autojoin, maintenance, administrators and database management |

Destructive and financial actions require purpose-built server routes with
scope, exact target, confirmation, replay protection and audit before adding
native controls. Web commands, DSNs, or full database tools must never be
bridged into the client.

The market endpoint is the proven read-only native contract in server commit
`50095c54d5df7c666d986a385f5531b41cff6d84` (isolated fixture run
`50474305145`), not a claim of production enablement. Each section requires
its exact server capability and reads on the current authorized account. On
pause, account switch, logout or section switch, in-memory content and
late-request state are invalidated.
