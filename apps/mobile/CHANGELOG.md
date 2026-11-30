# Changelog

Notable changes to the Metis Suite mobile app, released under `mobile-v<version>` tags. The server has its own [changelog](../web/CHANGELOG.md).

Each release's notes are in [`releases/`](../../releases/), listed under Releases below. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## Unreleased

### Added

- Android home-screen inbox widgets with mailbox selection, scrolling email previews, unread indicators, background updates and tap-to-open messages, which open without reloading the app when it is already open.
- Android inbox widgets update as mail arrives, while the screen is on and when it turns on, on servers that offer the inbox change stream. A silent **Inbox widget updates** notification shows while the app listens; you can hide it in Android's notification settings.
- **New mail notifications** in Settings on Android: a notification for each new unread message in the mailboxes your inbox widgets show; tapping it opens the message.
- Builds made to update from a GitHub repository's releases ask "Do you want to update now?" when a new version is published there, then download and install it inside the app after checking its SHA-256.

### Changed

- Android new-mail notifications now show a short AI summary only for messages that need attention, suppressing routine automated mail and promotions.
- Android inbox widgets update without refresh controls or loading text and preserve the last successful update time.
- Android inbox widgets show each message's exact local date and time and its saved tag, including custom tags.
- **Clear cache** in Settings also resets light or dark mode, layouts, views, hidden calendars and recent searches. You stay signed in.
- The app's own screens use Inter and JetBrains Mono instead of DM Sans and DM Mono.

### Fixed

- Opening the app from a link while it is closed but still running in the background opens that link instead of the last page.
- Android inbox widgets avoid a refresh lockup when the app resumes.

## Releases

- [0.1.1](../../releases/mobile-v0.1.1.md) - 2026-10-28
- [0.1.0](../../releases/mobile-v0.1.0.md) - 2026-10-24
