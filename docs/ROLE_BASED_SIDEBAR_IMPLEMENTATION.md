# Role-based sidebar implementation (RC1.4 update)

- Added the 13 requested left-sidebar navigation entries.
- Manager sees all 13 entries.
- Existing modules are connected to their current JavaFX tabs/sub-tabs: Products, Categories, Stock (product stock fields), Suppliers, Purchases, Sales, Payments/reconciliation, Customers, Requests, Employees and Users. Dashboard summary is displayed above the work area; Reports opens Expenses/Profit.
- Added a manager-only Customer Requests listing backed by `customer_requests` and a manager-only Employee Directory backed by `employees`.
- Added `REQUESTS_READ` and `EMPLOYEES_READ` permissions. Their default policy is manager-only. DAO methods enforce these permissions before querying.
- Existing DAO methods continue to enforce permissions through `PermissionService.require(...)`. UI hiding is not the security boundary.
- Fixed the Staff Accounts list mapper to match its six-column SELECT.

Limitations: this is a navigation and access-control integration over the screens already present in RC1.4, not a redesign of every module. Requests and Employees are read-only listings in this update. Stock uses the existing Products quantity/reorder fields. Payments uses the existing sales/COD/reconciliation workspace. No database schema change or migration is required.

Validation: FXML XML well-formedness and ZIP integrity checked. This environment has Java 21 and no Maven/JDK 25, so a JavaFX 25 compile/run and live MySQL role-by-role acceptance test were not performed.
