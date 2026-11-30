# Changelog

Notable changes to the Metis Suite server: the app, worker and preflight images, released together under `app-v<version>` tags. The server CLI, the mail gateways, the desktop app and the mobile app have their own changelogs in [`apps/cli/`](../cli/CHANGELOG.md), [`apps/gateway-resend/`](../gateway-resend/CHANGELOG.md), [`apps/gateway-ses/`](../gateway-ses/CHANGELOG.md), [`apps/gateway-cloudflare/`](../gateway-cloudflare/CHANGELOG.md), [`apps/desktop/`](../desktop/CHANGELOG.md) and [`apps/mobile/`](../mobile/CHANGELOG.md).

Each release's notes are in [`releases/`](../../releases/), listed under Releases below. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). While the major version is 0, any release may change behavior. Releases install forward only; **Upgrade notes** say what an operator does beyond clicking Upgrade.

## Unreleased

### Added

- Android new-mail notifications can request an AI importance decision and a short Spanish summary before showing an alert.
- Email links from the Android inbox widget open the selected message directly in its mailbox, without reloading the app when it is already open.
- Apps can follow an inbox as it changes: the server tells a connected Android inbox widget when mail arrives, is deleted or is read, at once for IMAP mailboxes and within seconds for Gmail, Outlook and the other providers.

### Fixed

- Gmail mailboxes no longer fail with "too many requests" when several lists of the same account load at once, such as a page and a widget; a mailbox that fails in All inboxes is named in the server log with its reason.
- New workspace and mailbox addresses keep accented letters as their plain form (`Álamo` becomes `alamo`) instead of dropping them; existing addresses are unchanged.

## Releases

- [0.4.2](../../releases/app-v0.4.2.md) - 2026-11-25
- [0.4.1](../../releases/app-v0.4.1.md) - 2026-11-17
- [0.4.0](../../releases/app-v0.4.0.md) - 2026-11-13
- [0.3.1](../../releases/app-v0.3.1.md) - 2026-11-08
- [0.3.0](../../releases/app-v0.3.0.md) - 2026-11-07
- [0.2.2](../../releases/app-v0.2.2.md) - 2026-11-05
- [0.2.1](../../releases/app-v0.2.1.md) - 2026-10-30
- [0.2.0](../../releases/app-v0.2.0.md) - 2026-10-28
- [0.1.2](../../releases/app-v0.1.2.md) - 2026-10-27
- [0.1.1](../../releases/app-v0.1.1.md) - 2026-10-26
- [0.1.0](../../releases/app-v0.1.0.md) - 2026-10-24
