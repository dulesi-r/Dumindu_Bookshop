# Dumindu Bookshop — Implementation completion tracker

This tracker separates code implementation from environment-dependent acceptance. RC1.3 contains the current source changes; it is not production-certified.

## Implemented in source (requires integration verification)
- JavaFX welcome, login, registration, staff dashboard and customer portal screens.
- MySQL JDBC configuration with fail-closed credential handling.
- Product/category/supplier management, staff/customer administration, POS, COD order handling, refunds, purchase orders/receiving, expenses/profit, audit/reconciliation and database backup/restore service paths.
- Role policy and DAO-level permission checks.
- Multi-line purchase order creation; independent approval; partial receiving and stock ledger updates.
- Configurable 58mm thermal receipt output and PDF receipt output for supported text.

## Known implementation gaps after RC1.4
- Historical cost snapshots for pre-migration sales are estimates, not authoritative historical COGS.
- Exact campus printer model is not yet known; ESC/POS raster support must be accepted on the actual device and driver.
- Live database migration, full JDK 25 build/runtime, role-by-role end-to-end execution, and full backup/restore recovery comparison remain environment-dependent release gates.

## Environment-dependent acceptance (cannot be truthfully marked complete from source inspection)
- JDK 25 + Maven clean build and JavaFX runtime load.
- Staging MySQL migrations and full role-by-role CRUD/POS/COD/refund/PO/finance E2E.
- Physical 58mm printer samples, paper feed/cut, totals and Sinhala glyph layout.
- Sinhala PDF visual comparison with approved font and sample names (renderer implemented; visual acceptance still pending).
- Backup/restore drill on disposable staging schema with row-count/checksum verification (SHA-256 manifest and test-only restore guard implemented).
- Dependency/SAST scan, least-privilege database review, secrets review and independent penetration test.

## Safety
Never run `src/main/resources/db/schema.sql` against an existing database; it drops/recreates the schema. Work only on a verified staging clone. Never put database credentials or production dumps in source control or release archives.


## RC1.4 implementation update (2026-11-11)

Implemented in source:
- Customer Portal now requires a complete delivery address at COD checkout and snapshots customer name/phone/address on the sale.
- Added additive migration `005_delivery_tracking.sql` for fulfilment status and immutable status history.
- Customer can query own delivery status history; staff with COD-order permission can advance fulfilment one stage at a time. A delivered status is blocked until COD cash is successfully collected. COD cancellation records a cancellation history event and restores reserved stock in the existing transaction.
- Staff sales list displays delivery status and destination.
- Replaced unsupported PDFBox basic Sinhala text output with Java2D TextLayout shaping using a packaged Noto Sans Sinhala font; PDF output embeds the rendered receipt image. Thermal output uses ESC/POS raster graphics rather than assuming a Sinhala code page. Added a Sinhala PDF unit test.

Not yet certified / requires target environment:
- Migration 005 has not been run against the live database. Apply it to a backup/test clone first, then once to production after validation.
- No MySQL server or Maven is available in this build environment; JDK 25 is also unavailable (only JDK 21). Therefore full compile, live MySQL CRUD/POS/COD E2E, and JUnit execution remain unverified.
- No physical 58mm printer is connected. ESC/POS raster output is implemented, but printer model, printable dot width, cutter behavior and driver RAW mode need on-device acceptance. Defaults are configurable (58mm paper, 384 dots, 203dpi).
- Database backup/restore drill still requires a real MySQL instance and an isolated `dumindu_bookshop_test_*` target. Never restore over the live database during acceptance.
