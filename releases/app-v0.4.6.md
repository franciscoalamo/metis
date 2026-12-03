---
date: 2026-11-30
cli: 0.1.1
---

### Changed

- The inbox opens faster: the first page loads 25 messages instead of 100, Gmail mailboxes fetch only messages the server has not read before, and the last inbox you saw shows immediately while it refreshes. The server log notes how long each mail list took and any Gmail rate-limit retries.
