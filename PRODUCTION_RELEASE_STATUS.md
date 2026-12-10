# Dumindu Bookshop — Release Candidate 1 (RC1)

**Status: NOT PRODUCTION-CERTIFIED.** This package is a release candidate for controlled staging/acceptance testing. It must not be represented to a client as certified or deployed to a live shop until every release gate below has evidence attached.

## Changes in this RC
- Customer checkout is Cash on Delivery only; PayHere gateway code/configuration is absent.
- Customer checkout creates a pending COD sale/payment and reserves stock in the checkout transaction.
- Staff COD operations are available in Sales / Refunds: enter the sale ID to record cash collection (payment becomes SUCCESS and sale PAID), or cancel a pending COD order with a required reason (reserved quantities are restored). Both actions are transactional and audited.
- COD actions are restricted by the service permission policy to Manager and Cashier roles. DAO checks enforce permissions independently of UI controls.

## Mandatory release gates
| Gate | Current evidence | Status |
|---|---|---|
| XML well-formedness for POM and all FXML | Parsed successfully in this environment | PASS |
| JDK 25 + Maven clean package | This environment has JDK 21 and no Maven | BLOCKED |
| JavaFX 25 controller/FXML runtime load | Not run | BLOCKED |
| MySQL integration against a cloned production schema | Not run; no access to client's localhost/database | BLOCKED |
| COD collect/cancel concurrency and stock ledger tests | Code path added; not exercised against MySQL | BLOCKED |
| Role-by-role permission tests | Static policy reviewed; automated runtime tests not run | BLOCKED |
| Refund, purchase receiving, finance reconciliation E2E | Not run | BLOCKED |
| PDF receipt layout and thermal printer hardware | Not run on target printer | BLOCKED |
| Backup restore disaster-recovery drill | Not run | BLOCKED |
| Security review (credentials, SQL privileges, dependency audit, penetration tests) | Not completed | BLOCKED |

## Safe staging procedure
1. Make a full MySQL Workbench backup and verify the backup file can be opened. Never test migrations on the live database first.
2. Restore the backup to a separate staging schema, e.g. `dumindu_bookshop_test_rc1`.
3. Review each migration and adapt its `USE dumindu_bookshop` statement to the staging schema before applying. Apply 001, 002, then 004 exactly once. Migration 004 creates an index and is not designed for repeated execution.
4. Do not execute `src/main/resources/db/schema.sql` against an existing database; it drops/recreates the database.
5. Create a private `db.properties` from `db.properties.example`; use a dedicated least-privilege MySQL application account, not the MySQL root account. Keep credentials out of source control and release archives.
6. Build and run with JDK 25 and Maven 3.9+: `mvn clean verify` then `mvn javafx:run`.
7. Execute the role-by-role and workflow tests below on staging. Preserve screenshots, logs, SQL assertions and printer samples as acceptance evidence.

## Required acceptance tests
- Manager, Cashier, Stock Keeper, Purchasing Staff: login, tab access, and direct DAO/service permission denial for every forbidden operation.
- COD: place order; verify one pending sale and one pending COD payment; verify stock decreases exactly once; verify order appears only for its owner; verify duplicate cash collection is rejected; verify cancel requires a reason and restores stock exactly once; verify cancelled/paid orders cannot be cancelled again.
- POS: cash/card/bank-transfer checkout, invoice uniqueness, stock contention, failed transaction rollback, receipt generation.
- Refunds: over-refund rejection, duplicate returned-quantity rejection, payment/sale status and stock ledger correctness.
- Purchasing: approval separation, partial receiving, duplicate receiving prevention, stock update correctness.
- Finance: compare daily revenue, COGS, gross/net profit and refunds with independently calculated SQL fixtures.
- Recovery: restore a backup to a disposable test schema, compare row counts and sample checksums, and verify application reconnects.
- Printer: print multiple receipt lengths on the exact client printer/driver and verify paper width, Sinhala/Unicode rendering, totals and cut/feed behavior.

## Known limitations requiring product/owner decisions
- Payment method COD is a cash-on-delivery workflow only; no online payment provider is configured.
- A delivery address / courier dispatch and delivery tracking workflow is not implemented in the current schema/UI; COD handling here records collection or cancellation at the shop/staff side.
- Purchase-order editor is still single-line in the UI although DAO supports line-based receiving.
- Existing historical cost snapshots are estimates based on current product costs, not authoritative historical cost records.
- Printer behavior depends on the actual printer, driver, paper width and encoding.

## Certification statement
No third-party or independent certification has been performed. Production approval requires successful execution of all blocked gates in the client's controlled environment and sign-off by the system owner and database administrator.

## RC1.1 receipt configuration update (not certification)
- Default receipt width is now configurable and set to 58mm (`receipt.paper.width.mm=58`). PDF page width follows this setting.
- Thermal printer selection no longer silently picks the first printer when multiple printers exist. Set `receipt.printer.name` to the exact operating-system printer name after checking the campus device.
- PDF receipt generation now supports loading a configured Unicode TTF/OTF font using `receipt.pdf.font.path`; without one, it refuses non-ASCII receipt text rather than silently replacing Sinhala characters with question marks.
- Thermal output charset is configurable with `receipt.thermal.charset`. UTF-8 is only a default; many ESC/POS printers require a device-specific code page and Sinhala-capable firmware/driver. Physical test prints are mandatory.
- PDFBox does not provide full Sinhala complex-script shaping by itself. Sinhala PDF acceptance still requires validating the selected font/rendering pipeline; do not assume a font path alone guarantees correct Sinhala ligatures/positioning.

These changes improve configuration and fail safely for unsupported PDF characters, but they do not complete printer/PDF acceptance. Full build, live MySQL COD E2E, backup/restore drill and independent security audit remain blocked until executed in the target environment.

## RC1.2 QA hardening update
- Added JUnit 5 role-permission policy tests and Maven Surefire configuration.
- Database connection now fails closed if private credentials are missing; removed the implicit MySQL `root`/blank-password default.
- COD cancellation now requires a matching pending COD payment and rolls back if exactly one pending payment cannot be transitioned, before accepting stock restoration.
- Sinhala PDF receipt text now fails clearly rather than claiming Unicode font embedding alone guarantees Sinhala complex-script shaping.
- Added a JDK 25 Maven CI workflow and `docs/QA_ACCEPTANCE_RUNBOOK.md` covering staging COD/MySQL, 58mm physical printer, PDF, backup/restore and security acceptance.

### RC1.2 verification status
The above are code hardening and test infrastructure additions, **not completed acceptance tests**. This environment has JDK 21 and no Maven, no access to the user's local MySQL, and no campus printer. Therefore COD/MySQL E2E, physical thermal output, Sinhala PDF shaping, restore drill and full security audit remain BLOCKED. The Sinhala PDF renderer specifically remains an implementation gap and needs a real complex-script shaping solution before acceptance.

## Release gate status after RC1.2 hardening
| Gate | Current result |
|---|---|
| XML validation | PASS |
| JDK 21 compilation of changed DAO/config/permission/backup subset | PASS (not the target JDK) |
| Permission-policy smoke test | PASS (manual Java harness); JUnit suite added but Maven execution blocked |
| JDK 25 + Maven build | BLOCKED: unavailable in build environment |
| Live COD + MySQL end-to-end | BLOCKED: no access to user's MySQL |
| 58mm physical printer | BLOCKED: exact campus printer not yet known/connected |
| Sinhala PDF acceptance | BLOCKED: complex-script shaping renderer not implemented |
| Backup/restore drill | BLOCKED: requires staging MySQL and OS MySQL client tools |
| Full security audit / penetration test | BLOCKED: static review only; see `docs/SECURITY_REVIEW_FINDINGS.md` |

See `docs/QA_ACCEPTANCE_RUNBOOK.md` for evidence required to move each blocked gate to PASS. Do not deploy this RC as a certified production build.

## RC1.3 implementation update (2026-11-11)
- Purchase Order editor now accepts multiple order lines in one draft. Enter one line per row as `ProductID, Quantity, UnitCost`; comma, semicolon or tab separators are accepted. The previous one-line fields remain supported as a compatibility fallback when the multi-line editor is empty.
- Purchase-order approval now locks the draft row, rejects self-approval by the creator, and commits the status change and audit record in the same transaction.
- Purchase receiving now fails and rolls back if the referenced product row is not updated.
- FXML/POM XML well-formedness rechecked after these changes.

**This is not a declaration that all project implementation is complete.** The existing release still documents missing customer delivery-address/courier tracking workflow and Sinhala PDF complex-script rendering. The full target-JDK build, MySQL integration, physical printer acceptance, restore drill and independent security audit remain outstanding. No tests have been run against the user's local MySQL or physical printer in this environment.


## RC1.4 implementation update (2026-11-11)
- Added customer delivery-address capture, contact snapshots, delivery stages, customer tracking history and audited staff fulfilment transitions.
- Added migration 005 for delivery tracking; it is additive and must be applied once on a staging clone before production.
- Replaced the basic PDFBox text renderer with Java2D TextLayout + packaged Noto Sans Sinhala raster rendering for PDF and ESC/POS output.
- Backup now creates SHA-256 manifests; restore is limited to fresh test schemas and verifies base tables.
- Added opt-in MySQL workflow E2E test for product CRUD, counter POS, COD, delivery progression and cancellation stock restoration, plus Sinhala PDF unit test.
- Still not production-certified: JDK 25/Maven build, live MySQL test run, printer hardware acceptance and real backup/restore drill have not been executed in this environment.
