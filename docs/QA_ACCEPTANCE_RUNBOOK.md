# Dumindu Bookshop — QA / Acceptance Runbook (RC1.4)

This runbook is designed for a **disposable staging clone**, never the live `dumindu_bookshop` database. The application owner must retain the SQL output, screenshots, logs and printer samples for each test. A test is PASS only when its expected result is observed on the target machine.

## 0. Environment and safety

- JDK 25, Maven 3.9+, MySQL 8.0+, and the exact client OS are required.
- Make a Workbench full backup first; restore it as `dumindu_bookshop_test_rc1`.
- Configure the application against that test schema only. Do not point test builds at the live schema.
- Use a dedicated least-privilege MySQL account. Do not use `root` for the application.
- Apply additive migrations `001_refunds_reconciliation.sql`, `002_profit_expenses.sql`, `004_cash_on_delivery.sql`, and `005_delivery_tracking.sql` once each to the clone. Do not run `schema.sql` on an existing database.

## 1. Build gate

```bash
java -version        # must report 25
mvn -version         # must report 3.9+
mvn -U clean verify
mvn -Dtest=ReceiptServiceSinhalaTest test
# With db.url pointing only to a disposable dumindu_bookshop_test_* clone:
mvn -Dtest=MySqlWorkflowE2ETest test
mvn javafx:run
```

Expected: Maven build and unit tests pass; JavaFX starts; welcome/login/customer registration load without FXML errors. The MySQL workflow test is opt-in and skips unless `db.url` explicitly contains `dumindu_bookshop_test_`; it creates and removes its own temporary rows. Save the full build log. A JDK 21 compile is not a substitute for this gate.

## 2. COD + MySQL end-to-end gate

Use a newly created staging customer and a disposable active product with known stock (e.g. 10 units). Record the product ID and initial quantity.

1. Sign in as the customer, add quantity 2, enter a full delivery address, and place the COD order.
2. Verify the UI says `Order Placed Successfully!` and displays invoice and total.
3. In staging SQL, verify one `sales` row with `sale_channel='ONLINE'`, `status='PENDING'`, the exact delivery address/contact snapshot and `delivery_status='RECEIVED'`; one payment row with `method='COD'`, `status='PENDING'`; one initial delivery-history row; and stock decreased by exactly 2.
4. Sign in as a different customer and confirm the order and tracking history are not visible. Sign in as the owner, select the order, and confirm address/status/history are visible.
5. As Cashier, advance delivery status one step at a time (`CONFIRMED`, `PACKING`, `READY_FOR_DISPATCH`, `OUT_FOR_DELIVERY`). Collect COD cash once. Verify payment becomes `SUCCESS` and sale becomes `PAID`. Only then mark `DELIVERED`; verify each transition is appended to history and audit logs.
6. Try to collect the same order again. It must be rejected and no duplicate payment row may be created.
7. Place a second COD order. Cancel it with a reason. Verify sale `CANCELLED`, pending payment transitioned to `FAILED`, and stock restored exactly once.
8. Attempt to skip a delivery stage, move backwards, mark delivered before COD cash collection, cancel the same order again, cancel a paid order, and cancel without a reason. Each invalid action must be rejected with no stock/payment changes.
9. Simulate insufficient stock and a database failure during checkout. The transaction must leave no partial sale/payment/line and must not change stock.
10. Run two concurrent checkouts against the last available unit. At most one may succeed; stock must never become negative.

SQL spot checks (replace the IDs with values from the test run):

```sql
SELECT sale_id, invoice_number, sale_channel, status, total_amount
FROM sales WHERE sale_id = <sale_id>;
SELECT sale_id, amount, method, status
FROM payments WHERE sale_id = <sale_id>;
SELECT product_id, qty_on_hand FROM products WHERE product_id = <product_id>;
SELECT sale_id, product_id, qty, unit_price FROM sale_item_details WHERE sale_id = <sale_id>;
SELECT action, table_name, record_id, description, created_at
FROM audit_logs WHERE record_id = '<sale_id>' ORDER BY created_at DESC;
SELECT delivery_status, note, changed_at
FROM sale_delivery_status_history WHERE sale_id = <sale_id> ORDER BY changed_at;
```

Record PASS/FAIL and attach the SQL result grids. Repeat permission checks as Manager, Cashier, Stock Keeper, Purchasing Staff and Customer. A hidden/disabled UI tab alone is not proof; service/DAO calls must deny forbidden operations.

## 3. Receipt / 58mm printer acceptance

### PDF
- Generate receipts with 1, 5, 20 and 50 line items; verify no clipping, overlap, missing totals or blank trailing pages.
- Confirm page width is 58 mm (approximately 164.41 PDF points).
- Verify LKR amounts, invoice, date/time, item quantities, subtotal, discount and grand total against the sale rows.
- Verify Sinhala item names with the Java2D `TextLayout` shaping renderer and packaged Noto Sans Sinhala font. The PDF contains a lossless raster rendering of the shaped text; inspect conjuncts, vowel signs and mixed LKR/Latin text at 100% zoom.

### Physical thermal device
- After campus confirms exact printer model, OS, driver and connection (USB/network), set `receipt.printer.name` to the exact OS printer name. Defaults are 58mm paper, 384 raster dots and 203dpi; adjust `receipt.thermal.dots` to the printer's printable width (commonly 384/432/576 dots).
- Thermal output is ESC/POS `GS v 0` raster graphics, not UTF-8 Sinhala text. Confirm the printer/driver accepts RAW ESC/POS raster jobs, then print 1, 5 and 20 line receipts. Check margins, wrapping, Sinhala/English glyphs, LKR values, feed and auto-cut (if supported).
- Record exact model, firmware, driver version, OS, connection, printable dot width, sample photo and operator sign-off. Do not infer compatibility from a successful spooler submission.

Do not mark physical printer acceptance PASS until the real device has printed successfully.

## 4. Backup / restore drill

1. On staging, run a full backup using the app's Manager-only backup action. Confirm a non-empty `.sql` file and matching `.sql.sha256` manifest exist; record file size/hash. The backup command includes transaction consistency, routines, triggers, events, UTF-8 and binary data.
2. Restore it to a fresh, previously unused disposable schema named `dumindu_bookshop_test_restore_<date>` using the restricted restore function. Restore refuses existing schemas and verifies the restored schema has base tables.
3. Compare table names, row counts, critical sample records and product/customer/sales totals between source clone and restored clone.
4. Connect a separate app test configuration to the restored schema; log in and open products, customers, sales, reports and audit logs.
5. Verify backup and restore events in audit logs. Confirm the restore target remains a test schema and the live schema was untouched.
6. Repeat with an intentionally truncated SQL file; restore must fail and the test schema must not be treated as recovered.

A successful `mysqldump` exit code alone is not a completed recovery drill. Capture checksum, SQL comparisons and successful application reconnect evidence.

## 5. Security audit gate

- Confirm no production password, API key or private `db.properties` file is committed or packaged.
- Use a dedicated MySQL account limited to the required schema and operations; deny global privileges, FILE, SUPER and CREATE USER.
- Test anonymous, customer and each staff role against every privileged screen and service/DAO method.
- Test SQL injection strings in login, search, product, customer, supplier and order fields; verify prepared statements and no query manipulation.
- Test invalid/oversized inputs, negative quantities/prices/discounts, duplicate registration, repeated checkout, session logout and inactive accounts.
- Verify password hashes are BCrypt and never logged; ensure exceptions do not disclose SQL, credentials or stack traces to end users.
- Review dependency vulnerabilities (`mvn org.owasp:dependency-check-maven:check` or an approved SCA scanner); remediate critical/high findings.
- Verify OS account permissions on backups/config files, backup encryption at rest, restore access controls, MySQL network binding and firewall.
- Run a qualified external penetration test before exposing any service to a public network.

The Sinhala PDF unit test is `ReceiptServiceSinhalaTest`; run it with `mvn -Dtest=ReceiptServiceSinhalaTest test`. This runbook is a test procedure, not evidence that these tests have passed. The current environment has no access to the user's MySQL instance or campus printer, so those acceptance results must be collected on the target machine.
