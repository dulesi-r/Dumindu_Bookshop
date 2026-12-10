# Dumindu Bookshop — JavaFX / MySQL application source

Editable JavaFX desktop project for Dumindu Bookshop. The application uses FXML screens (Scene Builder editable), JDBC and the existing `dumindu_bookshop` database. Currency is LKR.

## Technology
- JDK 25 (enforced by Maven Enforcer), JavaFX 25.0.1, Maven 3.9+
- MySQL Connector/J 9.5.0
- BCrypt password hashing
- PDFBox image-based PDF receipts with Java2D Sinhala shaping; Java Print Service ESC/POS raster thermal output

## Protect your existing MySQL database
1. Take a full MySQL Workbench backup of `dumindu_bookshop`.
2. **Do not run** `src/main/resources/db/schema.sql` on the existing database. It contains `DROP DATABASE IF EXISTS` and is only for a fresh installation.
3. Copy `src/main/resources/db/db.properties.example` to `src/main/resources/db/db.properties` and set the real MySQL username/password.
4. Apply the additive migrations in order after reviewing them and testing on a clone:
   - `src/main/resources/db/migrations/001_refunds_reconciliation.sql`
   - `src/main/resources/db/migrations/002_profit_expenses.sql`
5. Apply `004_cash_on_delivery.sql` and `005_delivery_tracking.sql` once each, after reviewing them on a TEST clone. Migration 005 adds customer delivery contact snapshots, monotonic fulfilment stages and delivery history; it does not drop existing data.
6. The migrations add refunds, returned-item tracking, payment reconciliation, cost snapshots, expenses, COD and delivery tracking. The historical cost snapshot backfill uses the current product cost as an estimate; it cannot reconstruct historical purchase cost.

Example configuration:

```properties
db.url=jdbc:mysql://localhost:3306/dumindu_bookshop?serverTimezone=Asia/Colombo&useUnicode=true&characterEncoding=UTF-8
db.username=dumindu_app
db.password=YOUR_APP_ACCOUNT_PASSWORD
db.host=localhost
db.port=3306
backup.db.username=dumindu_backup
backup.db.password=YOUR_BACKUP_ACCOUNT_PASSWORD
receipt.paper.width.mm=58
receipt.printer.name=
receipt.thermal.dpi=203
receipt.thermal.dots=384
```

Keep `db.properties` private and do not commit it.

## Run

```bash
mvn clean javafx:run
```

Requires exactly JDK 25 and Maven 3.9+. Maven Enforcer stops the build when another Java major version is used. MySQL must be running and the additive migrations must have been applied.

## Scene Builder

Open the FXML files under `src/main/resources/fxml/`:
- `welcome.fxml`
- `login.fxml`
- `register.fxml`
- `staff-dashboard.fxml`
- `customer-portal.fxml`

## Workflows present in this source

- Welcome, staff/customer login and customer registration.
- Separate customer portal and staff workspace.
- JDBC-backed products, categories and suppliers CRUD/deactivation.
- Staff account creation and activation/deactivation; customer records CRUD.
- POS counter checkout and Cash on Delivery customer checkout using transactions, row locks, stock checks, stock deduction, sale lines and payments.
- Sinhala-capable image-based PDF receipts and ESC/POS raster thermal output (target printer acceptance pending).
- Refund processing with optional returned-product quantity, stock restocking and stock-adjustment history.
- Multi-line purchase-order draft creation, manager approval, line inspection and receiving into stock.
- Expense recording, daily revenue/COGS/gross/net profit view, payment reconciliation.
- Audit log viewer, database backup and restore restricted to a `dumindu_bookshop_test_...` database.
- Role checks in DAO/service operations as well as disabled UI tabs.

## Current verification / known limits

- XML parsing: passed for `pom.xml` and all five FXML screens.
- Java source syntax scan: no Java syntax diagnostics were emitted; this is not a successful dependency-aware compile.
- Full Maven build: **not verified**. This environment has JDK 21 and no Maven; project targets JDK 25 / JavaFX 25.
- JavaFX controller compilation and Scene Builder runtime loading: not verified against JavaFX 25.
- Live JDBC integration: not run against your local MySQL Workbench database; this environment cannot access your computer's localhost or credentials.
- Thermal printer selection/driver compatibility and actual paper output: requires testing on the target computer. Generic ESC/POS is not guaranteed to work with every printer.
- PDF receipt layout, backup/restore drill, refund accounting and end-to-end workflows still require acceptance testing against a cloned copy of your actual database.
- Customer Portal now requires a delivery address, snapshots delivery contact details, and shows delivery history. Staff fulfilment transitions are sequential and audited; DELIVERED requires successful COD collection.
- Customer Portal checkout uses Cash on Delivery (COD). Orders are stored as PENDING and the COD payment is stored as PENDING until cash is collected. Stock is reserved/deducted atomically; cancellation restores stock transactionally and records delivery history.
- Backup now writes a SHA-256 manifest; restore rejects database-selection/drop commands, refuses existing targets and verifies that the fresh test schema contains base tables. A complete restore drill still requires a real MySQL server.

Do not call this a production-certified release until the JDK 25 Maven build, live MySQL integration, UI walkthrough, backup/restore drill, PDF/thermal tests and role-by-role acceptance tests pass on the client machine.

## Release gate
This source is an implementation release candidate, not production-certified. JDK 25 build, live MySQL integration, physical printer acceptance and recovery drill remain release gates.


## Cash on Delivery checkout update
- PayHere source code, callback server, gateway migration and merchant configuration have been removed. No merchant account, domain or hosting is needed for COD.
- Customer Portal exposes Cash on Delivery only. A successful checkout displays an Order Placed Successfully message and invoice/order number.
- COD orders are created as `sales.status = 'PENDING'`; the payment record uses `method = 'COD'` and `status = 'PENDING'`. Staff must collect cash and update payment/order state through the appropriate fulfillment workflow.
- Stock is deducted in the same transaction as order creation to reserve ordered items and prevent overselling. If an order is cancelled, stock restoration must be handled transactionally.
- Existing MySQL databases must apply `004_cash_on_delivery.sql` and `005_delivery_tracking.sql` once each. Do not rerun `schema.sql` on an existing database because it recreates the database.
- Customer Portal checkout requires a delivery address. Order tracking is visible to the owning customer; staff fulfilment stages are audited. Marking an order delivered requires successful COD collection.
- Receipts are rendered through Java2D `TextLayout` using the packaged Noto Sans Sinhala font, then embedded as a raster image in PDF / ESC-POS output. This avoids the previous PDFBox basic-text shaping limitation. Actual thermal printer raster-command compatibility must still be verified on the target device.

This is an incremental implementation update, not a production certification. Live MySQL end-to-end, physical printer, and backup/restore acceptance must be completed on the client environment.

## QA and security acceptance (RC1.4)
See `docs/QA_ACCEPTANCE_RUNBOOK.md` for the staging-only COD/MySQL E2E, printer/PDF, backup/restore and security test procedures. A JDK 25 CI workflow is included at `.github/workflows/ci.yml`; role-permission unit tests are under `src/test`. Database connection fails closed when private credentials are missing. Never use MySQL root credentials for the application. Sinhala PDF rendering uses Java2D text shaping and a packaged Noto font; the JUnit test is included but still must be run on JDK 25.
