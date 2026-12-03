---
date: 2026-11-30
cli: 0.1.1
---

### Added

- Android new-mail notifications can request an AI importance decision and a short Spanish summary before showing an alert.
- Email links from the Android inbox widget open the selected message directly in its mailbox, without reloading the app when it is already open.
- Apps can follow an inbox as it changes: the server tells a connected Android inbox widget when mail arrives, is deleted or is read, at once for IMAP mailboxes and within seconds for Gmail, Outlook and the other providers.

### Fixed

- Gmail mailboxes no longer fail with "too many requests" when several lists of the same account load at once, such as a page and a widget; a mailbox that fails in All inboxes is named in the server log with its reason.
- New workspace and mailbox addresses keep accented letters as their plain form (`Álamo` becomes `alamo`) instead of dropping them; existing addresses are unchanged.
