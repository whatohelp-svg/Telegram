# QA-only native admin queue sections

This branch compiles the two real native aggregate detail cards and the Android callback/permission protocol; it does not ship an entry point, endpoint configuration or APK. Support and moderation are separate capabilities. This is a read-only proof, not action parity. Counts are not replaced by fake zeros.

The sealed server fixture checks the exact Go/SQLite dispatch; there is not yet a routable dedicated QA peer or Android account. A dedicated QA-only bootstrap must independently pin the QA-only network route, package, and immutable bot ID, resolve that bot through the current QA session using a deliberately configured trusted lookup, and tie the resolved native bot reference to that session for the entire request. The app must not extract a bot handle from the server or dispatch with a self/empty peer. Only after actual isolation is verified can that bootstrap hold a QaRoute and open either native card on an exact fresh status and capability. No live token, account, operations, or test APK delivery is part of this branch.

The fixture exercises the registered method strings with '{}', denial, reply shape, double callbacks, wrong pinned peer and changed native account. The Android UI compiles from these same sources; no user phone, emulator UI, network-capable QA package, or cross-process bridge is exercised.
