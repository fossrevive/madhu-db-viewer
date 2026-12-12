# Madhu DB Viewer

Universal read-only SQLite/Room SAF viewer and dev `ContentProvider` inspector (`io.github.fossrevive.dbviewer`, `AGPL-3.0-or-later` + `COMMERCIAL_LICENSE.md`).

## Capabilities
- **SAF `.db` Inspector**: Opens `.db`/`.sqlite` files read-only via `ACTION_OPEN_DOCUMENT` (zero `STORAGE` or `INTERNET` permissions).
- **Tables, Room Schema & Embedding Stats**: Inspects row counts, `room_master_table` identity hashes, DDL, and vector embedding storage footprints.
- **Dev `ContentProvider` Inspector**: Queries `<applicationId>.madhu.db.inspector` (`/tables`, `/room_schema`, `/embedding_stats`).
- **Mandatory Tink Redaction**: Enforces `DbInspectorContract.redactRow` across all SAF and IPC rows (`[REDACTED_SECRET]`).
- **In-App Suggestions Box**: Zero-permission `mailto:` trigger (single-variable `FEEDBACK_EMAIL`) plus Telegram/GitHub/Copy handoff.
