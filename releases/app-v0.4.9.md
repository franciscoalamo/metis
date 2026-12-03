---
date: 2026-12-02
cli: 0.1.1
---

### Added

- A mailbox link ending in `?compose=new` opens a new message, which the mobile inbox widget's compose button uses.

### Fixed

- With an OpenAI-compatible model endpoint that sends empty arguments for tools that take none, the AI assistant can call those tools (such as listing drives) instead of failing.
