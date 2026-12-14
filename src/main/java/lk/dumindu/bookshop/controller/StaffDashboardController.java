package lk.dumindu.bookshop.controller;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.beans.property.ReadOnlyStringWrapper;
import lk.dumindu.bookshop.dao.ManagementDAO;
import lk.dumindu.bookshop.dao.ManagementDAO.*;
import lk.dumindu.bookshop.dao.OperationsDAO;
import lk.dumindu.bookshop.dao.SalesDAO;
import lk.dumindu.bookshop.dao.SalesDAO.CartLine;
import lk.dumindu.bookshop.service.ReceiptService;
import lk.dumindu.bookshop.service.ReportService;
import lk.dumindu.bookshop.model.Session;
import lk.dumindu.bookshop.service.PermissionService;

import java.math.BigDecimal;
import java.awt.Desktop;
import java.nio.file.Path;

public class StaffDashboardController {

    @FXML private Label welcomeLabel,roleLabel,accessLabel,productsMetric,salesMetric,lowMetric,requestsMetric;
    @FXML private Tab dashboardTab,productsTab,categoriesTab,suppliersTab,posTab;
    @FXML private TabPane mainTabs,operationsTabs;
    @FXML private Tab staffAccountsTab,employeesTab,customersOpsTab,salesRefundsTab,purchaseOrdersTab,expensesProfitTab,auditReconciliationTab,requestsTab;
    @FXML private Button navDashboard,navProducts,navCategories,navStock,navSuppliers,navPurchases,navSales,navPayments,navCustomers,navRequests,navEmployees,navReports,navUsers;

    @FXML private TableView<ProductRow> productTable;
    @FXML private TableView<OperationsDAO.RecentSale> recentSalesTable;
    @FXML private TableColumn<OperationsDAO.RecentSale,String> recentSaleIdCol,recentInvoiceCol,recentDateCol,recentTotalCol,recentStatusCol,recentCustomerCol;

    @FXML private BarChart<String,Number> monthlySalesChart;
    @FXML private PieChart stockCategoryChart;
    @FXML private Label salesChartEmptyLabel,stockChartEmptyLabel;
    @FXML private FlowPane stockLegendPane;

    @FXML private TableColumn<ProductRow,String> skuCol,nameCol,categoryCol,descriptionCol,priceCol,costCol,qtyCol,statusCol;
    @FXML private TextField productSearch,skuField,productNameField,priceField,costField,qtyField,reorderField;
    @FXML private TextArea productDescription,poLinesField;
    @FXML private ComboBox<Category> productCategory;
    @FXML private ComboBox<String> productStatus;

    @FXML private TableView<Category> categoryTable;
    @FXML private TableColumn<Category,String> categoryNameCol,categoryDescCol,categoryStatusCol;
    @FXML private TextField categoryNameField;
    @FXML private TextArea categoryDescriptionField;
    @FXML private ComboBox<String> categoryStatus;

    @FXML private TableView<Supplier> supplierTable;
    @FXML private TableColumn<Supplier,String> supplierNameCol,supplierContactCol,supplierPhoneCol,supplierEmailCol,supplierStatusCol;
    @FXML private TextField supplierNameField,supplierContactField,supplierPhoneField,supplierEmailField;
    @FXML private ComboBox<String> supplierStatus;

    @FXML private Label messageLabel;
    @FXML private ComboBox<ProductRow> posProductBox;
    @FXML private TextField posQuantityField;
    @FXML private ComboBox<String> posPaymentBox,posReceiptBox;
    @FXML private ListView<String> posCartList;

    private final java.util.Map<Integer,Integer> posCart = new java.util.LinkedHashMap<>();
    private final java.util.Map<Integer,ProductRow> posProductCache = new java.util.HashMap<>();

    private final SalesDAO salesDAO = new SalesDAO();
    private final ManagementDAO dao = new ManagementDAO();

    @FXML private Tab operationsTab;

    @FXML private TableView<OperationsDAO.Row> staffOpsTable,salesOpsTable,purchaseOpsTable,financeOpsTable,auditOpsTable,employeesOpsTable;
    @FXML private TableView<OperationsDAO.RequestRow> requestsOpsTable;
    @FXML private ComboBox<String> requestStatusField;
    @FXML private TableView<OperationsDAO.CustomerRow> customerOpsTable;

    @FXML private TableColumn<OperationsDAO.Row,String> staffOpsCol,salesOpsCol,purchaseOpsCol,financeOpsCol,auditOpsCol,employeesOpsCol;
    @FXML private TableColumn<OperationsDAO.RequestRow, String>
            requestIdCol, requestCustomerCol, requestTitleCol,
            requestAuthorCol, requestQtyCol, requestDateCol,
            requestStatusCol, requestStaffNoteCol;
    @FXML private TableColumn<OperationsDAO.CustomerRow,String> customerOpsCol;

    @FXML private TextField staffUsernameField,staffPasswordField,staffNameField,staffPhoneField,staffEmailField,staffIdField;

    @FXML private PasswordField staffResetPasswordField;

    @FXML private TextField customerIdField,customerNameField,customerPhoneField,customerEmailField,customerAddressField;
    @FXML private TextField poIdField,poLineIdField,receiveQtyField,poSupplierIdField,poProductIdField,poQtyField,poUnitCostField,poNotesField;
    @FXML private TextField refundSaleIdField,codSaleIdField,codCancelReasonField,deliverySaleIdField,deliveryNoteField,refundAmountField;
    @FXML private TextField expenseCategoryField,expenseDescriptionField,expenseAmountField;

    @FXML private ComboBox<String> staffRoleField,staffStatusField,deliveryStatusBox;

    @FXML private TextField refundReasonField,refundProductIdField,refundQtyField,backupRestorePathField,backupRestoreDatabaseField;

    @FXML private DatePicker expenseDateField,financeFromField,financeToField;

    @FXML private Label operationsMessageLabel;

    @FXML private Button processRefundButton;

    @FXML private Button backupButton;

    @FXML private Button restoreButton;

    private final OperationsDAO operationsDAO = new OperationsDAO();

    private Integer editingProductId,editingCategoryId,editingSupplierId,editingCustomerId;

    @FXML
    public void initialize() {
        System.out.println("STAFF DASHBOARD CONTROLLER INITIALIZED");
        Session s = Session.current();

        if (s == null || !s.isStaff()) {
            accessLabel.setText("Access denied. Staff login required.");
            disableWorkspace();
            return;
        }

        welcomeLabel.setText("Welcome, " + s.displayName());
        roleLabel.setText("Role: " + s.staffRole().name().replace('_',' '));
        accessLabel.setText("Connected workspace · MySQL JDBC · LKR");

        configureTables();
        configureDashboard();
        configureRoleAccess();
        configureOperations();

        if (deliveryStatusBox != null) {
            deliveryStatusBox.setItems(FXCollections.observableArrayList(
                    "CONFIRMED",
                    "PACKING",
                    "READY_FOR_DISPATCH",
                    "OUT_FOR_DELIVERY",
                    "DELIVERED"
            ));
        }

        posPaymentBox.setItems(FXCollections.observableArrayList(
                "CASH",
                "CARD",
                "BANK_TRANSFER"
        ));
        posPaymentBox.setValue("CASH");

        posReceiptBox.setItems(FXCollections.observableArrayList(
                "PDF",
                "THERMAL",
                "BOTH"
        ));
        posReceiptBox.setValue("PDF");

        refreshAll();
    }

    private void configureDashboard() {
        if (recentSaleIdCol != null)
            recentSaleIdCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().saleId()));

        if (recentInvoiceCol != null)
            recentInvoiceCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().invoice()));

        if (recentDateCol != null)
            recentDateCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().dateTime()));

        if (recentTotalCol != null)
            recentTotalCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().total()));

        if (recentStatusCol != null)
            recentStatusCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().status()));

        if (recentCustomerCol != null)
            recentCustomerCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().customer()));

        if (recentSalesTable != null)
            recentSalesTable.setPlaceholder(new Label("No recent sales available."));

        if (PermissionService.allowed(PermissionService.Permission.SALES_READ))
            refreshDashboardSales();

        refreshDashboardCharts();
    }

    private void refreshDashboardCharts() {
        if (!PermissionService.allowed(PermissionService.Permission.DASHBOARD))
            return;

        try {
            var monthly = operationsDAO.monthlySales();

            if (monthlySalesChart != null) {
                monthlySalesChart.getData().clear();

                XYChart.Series<String,Number> series = new XYChart.Series<>();

                monthly.forEach((month,total) ->
                        series.getData().add(new XYChart.Data<>(month,total.doubleValue()))
                );

                monthlySalesChart.getData().add(series);

                boolean hasSales = monthly.values().stream().anyMatch(v -> v.signum() > 0);

                if (salesChartEmptyLabel != null) {
                    salesChartEmptyLabel.setVisible(!hasSales);
                    salesChartEmptyLabel.setManaged(!hasSales);
                }
            }

            var stock = operationsDAO.stockByCategory();

            if (stockCategoryChart != null) {
                stockCategoryChart.getData().clear();

                stock.forEach((category,units) -> {
                    if (units > 0)
                        stockCategoryChart.getData().add(new PieChart.Data(category,units));
                });

                boolean hasStock = !stockCategoryChart.getData().isEmpty();

                updateStockLegend();

                if (stockChartEmptyLabel != null) {
                    stockChartEmptyLabel.setVisible(!hasStock);
                    stockChartEmptyLabel.setManaged(!hasStock);
                }

                if (stockLegendPane != null) {
                    stockLegendPane.setVisible(hasStock);
                    stockLegendPane.setManaged(hasStock);
                }
            }

        } catch (Exception e) {
            if (salesChartEmptyLabel != null) {
                salesChartEmptyLabel.setText("Sales analytics are currently unavailable.");
                salesChartEmptyLabel.setVisible(true);
                salesChartEmptyLabel.setManaged(true);
            }

            if (stockChartEmptyLabel != null) {
                stockChartEmptyLabel.setText("Inventory analytics are currently unavailable.");
                stockChartEmptyLabel.setVisible(true);
                stockChartEmptyLabel.setManaged(true);
            }
        }
    }

    private void updateStockLegend() {
        if (stockLegendPane == null || stockCategoryChart == null)
            return;

        stockLegendPane.getChildren().clear();

        String[] colors = {"#5A1018","#D8B777","#9B5960","#EBD8B8"};
        int index = 0;

        for (PieChart.Data item : stockCategoryChart.getData()) {
            Region swatch = new Region();
            swatch.getStyleClass().add("chart-legend-swatch");
            swatch.setStyle("-fx-background-color: " + colors[index % colors.length] + ";");

            Label label = new Label(item.getName() + " · " + (long)item.getPieValue() + " units");
            label.getStyleClass().add("chart-legend-label");

            javafx.scene.layout.HBox entry = new javafx.scene.layout.HBox(6,swatch,label);
            entry.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            entry.getStyleClass().add("chart-legend-entry");

            stockLegendPane.getChildren().add(entry);
            index++;
        }
    }

    @FXML
    private void refreshDashboardSales() {
        if (recentSalesTable == null ||
                !PermissionService.allowed(PermissionService.Permission.SALES_READ))
            return;

        try {
            recentSalesTable.setItems(
                    FXCollections.observableArrayList(operationsDAO.recentSales())
            );
        } catch (Exception e) {
            recentSalesTable.setPlaceholder(new Label("Recent sales could not be loaded."));
        }
    }

    private void configureTables() {
        skuCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().sku()));
        nameCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().name()));
        categoryCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().category()));
        priceCol.setCellValueFactory(x -> new ReadOnlyStringWrapper("LKR " + x.getValue().price()));
        costCol.setCellValueFactory(x -> new ReadOnlyStringWrapper("LKR " + x.getValue().cost()));
        qtyCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(String.valueOf(x.getValue().qty())));
        statusCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().status()));
        descriptionCol.setCellValueFactory(x ->
                new ReadOnlyStringWrapper(
                        x.getValue().description() == null ? "" : x.getValue().description()
                )
        );

        categoryNameCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().name()));
        categoryDescCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(
                x.getValue().description() == null ? "" : x.getValue().description()
        ));
        categoryStatusCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().status()));

        supplierNameCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().name()));
        supplierContactCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(
                x.getValue().contact() == null ? "" : x.getValue().contact()
        ));
        supplierPhoneCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(
                x.getValue().phone() == null ? "" : x.getValue().phone()
        ));
        supplierEmailCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(
                x.getValue().email() == null ? "" : x.getValue().email()
        ));
        supplierStatusCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().status()));

        posProductBox.setConverter(new javafx.util.StringConverter<>() {
            public String toString(ProductRow p) {
                return p == null ? "" :
                        p.sku() + " · " + p.name() + " · LKR " + p.price() + " · Stock " + p.qty();
            }

            public ProductRow fromString(String s) {
                return null;
            }
        });

        productStatus.setItems(FXCollections.observableArrayList("ACTIVE","INACTIVE"));
        productStatus.getSelectionModel().select("ACTIVE");

        categoryStatus.setItems(FXCollections.observableArrayList("ACTIVE","INACTIVE"));
        categoryStatus.getSelectionModel().select("ACTIVE");

        supplierStatus.setItems(FXCollections.observableArrayList("ACTIVE","INACTIVE"));
        supplierStatus.getSelectionModel().select("ACTIVE");

        productTable.getSelectionModel().selectedItemProperty()
                .addListener((o,a,v) -> {
                    if (v != null) selectProduct(v);
                });

        categoryTable.getSelectionModel().selectedItemProperty()
                .addListener((o,a,v) -> {
                    if (v != null) selectCategory(v);
                });

        supplierTable.getSelectionModel().selectedItemProperty()
                .addListener((o,a,v) -> {
                    if (v != null) selectSupplier(v);
                });
    }


    private void configureRoleAccess() {

        boolean products = PermissionService.allowed(
                PermissionService.Permission.PRODUCTS_READ);

        boolean categories =
                Session.current().staffRole() == lk.dumindu.bookshop.model.StaffRole.MANAGER ||
                        Session.current().staffRole() == lk.dumindu.bookshop.model.StaffRole.STOCK_KEEPER;

        boolean stock =
                PermissionService.allowed(PermissionService.Permission.STOCK_WRITE) ||
                        PermissionService.allowed(PermissionService.Permission.PRODUCTS_WRITE);

        boolean suppliers = PermissionService.allowed(
                PermissionService.Permission.SUPPLIERS_READ);

        boolean purchases = PermissionService.allowed(
                PermissionService.Permission.PURCHASES_WRITE);

        boolean sales =
                PermissionService.allowed(PermissionService.Permission.SALES_READ) ||
                        PermissionService.allowed(PermissionService.Permission.POS_SELL);

        boolean payments =
                PermissionService.allowed(PermissionService.Permission.COD_ORDERS) ||
                        PermissionService.allowed(PermissionService.Permission.REPORTS_READ);

        boolean customers = PermissionService.allowed(
                PermissionService.Permission.CUSTOMERS_READ);

        boolean admin = PermissionService.allowed(
                PermissionService.Permission.USERS_WRITE);

        boolean reports = PermissionService.allowed(
                PermissionService.Permission.REPORTS_READ);

        // Additional permissions
        boolean canRefund = PermissionService.allowed(
                PermissionService.Permission.REFUNDS);

        boolean canManageDatabase = PermissionService.allowed(
                PermissionService.Permission.SETTINGS);

        setNav(navDashboard,
                PermissionService.allowed(PermissionService.Permission.DASHBOARD));

        setNav(navProducts, products);
        setNav(navCategories, categories);
        setNav(navStock, stock);
        setNav(navSuppliers, suppliers);
        setNav(navPurchases, purchases);
        setNav(navSales, sales);
        setNav(navPayments, payments);
        setNav(navCustomers, customers);
        setNav(navRequests, admin);
        setNav(navEmployees, admin);
        setNav(navReports, reports);
        setNav(navUsers, admin);

        productsTab.setDisable(!products);

        posTab.setDisable(
                !PermissionService.allowed(PermissionService.Permission.POS_SELL));

        categoriesTab.setDisable(!categories);
        suppliersTab.setDisable(!suppliers);

        if (operationsTab != null) {
            operationsTab.setDisable(
                    !(admin || customers || sales || purchases || reports));
        }

        if (staffAccountsTab != null) staffAccountsTab.setDisable(!admin);

        if (employeesTab != null) {
            employeesTab.setDisable(
                    !PermissionService.allowed(PermissionService.Permission.EMPLOYEES_READ));
        }

        if (requestsTab != null) {
            requestsTab.setDisable(
                    !PermissionService.allowed(PermissionService.Permission.REQUESTS_READ));
        }

        if (customersOpsTab != null) customersOpsTab.setDisable(!customers);
        if (salesRefundsTab != null) salesRefundsTab.setDisable(!sales);
        if (purchaseOrdersTab != null) purchaseOrdersTab.setDisable(!purchases);
        if (expensesProfitTab != null) expensesProfitTab.setDisable(!reports);

        // Allow opening Audit / Reconciliation tab.
        // DAO permissions still protect restricted data and actions.

// Restrict Audit / Reconciliation / Backup tab by role permissions
        boolean canAccessAudit =
                PermissionService.allowed(PermissionService.Permission.AUDIT_READ)
                        || PermissionService.allowed(PermissionService.Permission.REPORTS_READ)
                        || PermissionService.allowed(PermissionService.Permission.SETTINGS);

        if (auditReconciliationTab != null) {
            auditReconciliationTab.setDisable(!canAccessAudit);
        }


        // Refund button permission
        if (processRefundButton != null) {
            processRefundButton.setDisable(!canRefund);
        }

        // Database backup and restore permissions
        if (backupButton != null) {
            backupButton.setDisable(!canManageDatabase);
        }

        if (restoreButton != null) {
            restoreButton.setDisable(!canManageDatabase);
        }

        if (backupRestorePathField != null) {
            backupRestorePathField.setDisable(!canManageDatabase);
        }

        if (backupRestoreDatabaseField != null) {
            backupRestoreDatabaseField.setDisable(!canManageDatabase);
        }
    }

    private void setNav(Button button,boolean allowed) {
        if (button != null) {
            button.setVisible(allowed);
            button.setManaged(allowed);
            button.setDisable(!allowed);
        }
    }

    private void selectMain(Tab tab) {
        if (tab != null && mainTabs != null && !tab.isDisable())
            mainTabs.getSelectionModel().select(tab);
    }

    private void selectOperations(Tab tab) {
        selectMain(operationsTab);

        if (tab != null && operationsTabs != null && !tab.isDisable())
            operationsTabs.getSelectionModel().select(tab);
    }

    @FXML private void openDashboard() {
        selectMain(dashboardTab);
        messageLabel.setText("Dashboard overview · live summary metrics and recent sales.");
        refreshDashboardSales();
    }

    @FXML private void openProducts() { selectMain(productsTab); }
    @FXML private void openCategories() { selectMain(categoriesTab); }
    @FXML private void openStock() {
        selectMain(productsTab);
        messageLabel.setText("Stock quantities and reorder levels are managed in Products.");
    }
    @FXML private void openSuppliers() { selectMain(suppliersTab); }

    @FXML private void openPurchases() {
        selectOperations(purchaseOrdersTab);
        refreshPurchaseOps();
    }

    @FXML private void openSales() {
        if (PermissionService.allowed(PermissionService.Permission.POS_SELL))
            selectMain(posTab);
        else
            selectOperations(salesRefundsTab);

        if (PermissionService.allowed(PermissionService.Permission.SALES_READ))
            refreshSalesOps();
    }

    @FXML private void openPayments() {
        if (PermissionService.allowed(PermissionService.Permission.REPORTS_READ))
            selectOperations(auditReconciliationTab);
        else
            selectOperations(salesRefundsTab);

        if (PermissionService.allowed(PermissionService.Permission.REPORTS_READ))
            refreshReconciliationOps();
    }

    @FXML private void openCustomers() {
        selectOperations(customersOpsTab);
        refreshCustomerOps();
    }

    @FXML private void openRequests() {
        selectOperations(requestsTab);
        refreshRequestsOps();
    }

    @FXML private void openEmployees() {
        selectOperations(employeesTab);
        refreshEmployeesOps();
    }

    @FXML private void openReports() {
        selectOperations(expensesProfitTab);
        refreshFinanceOps();
    }

    @FXML private void openUsers() {
        selectOperations(staffAccountsTab);
        refreshStaffOps();
    }

    private void disableWorkspace() {
        productsTab.setDisable(true);
        categoriesTab.setDisable(true);
        suppliersTab.setDisable(true);
    }

    @FXML
    private void refreshAll() {
        // Refresh each permitted module independently. A failure in one table
        // must not prevent the remaining modules from being refreshed.
        if (PermissionService.allowed(PermissionService.Permission.PRODUCTS_READ)) {
            try {
                productCategory.setItems(FXCollections.observableArrayList(dao.categories()));
                categoryTable.setItems(FXCollections.observableArrayList(dao.categories()));
                loadProducts();
            } catch (Exception e) {
                showError(e);
            }
        }

        if (PermissionService.allowed(PermissionService.Permission.SUPPLIERS_READ)) {
            try {
                supplierTable.setItems(FXCollections.observableArrayList(dao.suppliers()));
            } catch (Exception e) {
                showError(e);
            }
        }

        if (PermissionService.allowed(PermissionService.Permission.DASHBOARD)) {
            try {
                var m = dao.dashboard();
                productsMetric.setText(m.get("products"));
                lowMetric.setText(m.get("low"));

                if (Session.current().staffRole() == lk.dumindu.bookshop.model.StaffRole.MANAGER) {
                    salesMetric.setText("LKR " + m.get("sales"));
                    requestsMetric.setText(m.get("requests"));
                } else {
                    salesMetric.setText("Restricted");
                    requestsMetric.setText("Restricted");
                }
            } catch (Exception e) {
                showError(e);
            }
        }

        if (PermissionService.allowed(PermissionService.Permission.USERS_WRITE))
            refreshStaffOps();
        if (PermissionService.allowed(PermissionService.Permission.EMPLOYEES_READ))
            refreshEmployeesOps();
        if (PermissionService.allowed(PermissionService.Permission.REQUESTS_READ))
            refreshRequestsOps();
        if (PermissionService.allowed(PermissionService.Permission.CUSTOMERS_READ))
            refreshCustomerOps();
        if (PermissionService.allowed(PermissionService.Permission.SALES_READ))
            refreshSalesOps();
        if (PermissionService.allowed(PermissionService.Permission.PURCHASES_WRITE))
            refreshPurchaseOps();
        if (PermissionService.allowed(PermissionService.Permission.REPORTS_READ)) {
            refreshFinanceOps();
            refreshAuditOps();
        } else if (PermissionService.allowed(PermissionService.Permission.AUDIT_READ)) {
            refreshAuditOps();
        }

        refreshDashboardCharts();
        if (PermissionService.allowed(PermissionService.Permission.SALES_READ))
            refreshDashboardSales();
    }

    @FXML private void searchProducts() { loadProducts(); }

    /** Reloads the active Products tab and the product list used by POS. */
    @FXML
    private void refreshProducts() {
        try {
            if (!PermissionService.allowed(PermissionService.Permission.PRODUCTS_READ)) {
                throw new SecurityException("You do not have permission to view products.");
            }

            productCategory.setItems(FXCollections.observableArrayList(dao.categories()));
            var visibleRows = dao.products(productSearch.getText());
            var posRows = dao.products(null);

            productTable.setItems(FXCollections.observableArrayList(visibleRows));
            posProductCache.clear();
            for (var row : posRows) {
                posProductCache.put(row.id(), row);
            }
            posProductBox.setItems(FXCollections.observableArrayList(
                    posRows.stream()
                            .filter(x -> "ACTIVE".equals(x.status()) && x.qty() > 0)
                            .toList()
            ));
            messageLabel.setText("Products refreshed successfully.");
        } catch (Exception e) {
            showError(e);
        }
    }

    private void loadProducts() {
        try {
            productTable.setItems(FXCollections.observableArrayList(dao.products(productSearch.getText())));

            var posRows = dao.products(null);
            posProductCache.clear();

            for (var row : posRows)
                posProductCache.put(row.id(),row);

            posProductBox.setItems(FXCollections.observableArrayList(
                    posRows.stream()
                            .filter(x -> "ACTIVE".equals(x.status()) && x.qty() > 0)
                            .toList()
            ));

        } catch (Exception e) {
            showError(e);
        }
    }

    @FXML
    private void saveProduct() {
        try {
            Category c = productCategory.getValue();

            if (c == null)
                throw new IllegalArgumentException("Select a category.");

            dao.saveProduct(
                    editingProductId,
                    c.id(),
                    skuField.getText(),
                    productNameField.getText(),
                    productDescription.getText(),
                    new BigDecimal(priceField.getText().trim()),
                    new BigDecimal(costField.getText().trim()),
                    Integer.parseInt(qtyField.getText().trim()),
                    Integer.parseInt(reorderField.getText().trim()),
                    productStatus.getValue()
            );

            clearProduct();
            refreshAll();
            messageLabel.setText("Product saved successfully.");

        } catch (Exception e) {
            showError(e);
        }
    }

    @FXML
    private void newProduct() {
        editingProductId = null;
        skuField.clear();
        productNameField.clear();
        productDescription.clear();
        priceField.clear();
        costField.clear();
        qtyField.setText("0");
        reorderField.setText("5");
        productStatus.setValue("ACTIVE");
        productTable.getSelectionModel().clearSelection();
    }

    @FXML
    private void deactivateProduct() {
        try {
            ProductRow p = productTable.getSelectionModel().getSelectedItem();

            if (p == null)
                throw new IllegalArgumentException("Select a product.");

            dao.deleteProduct(p.id());
            refreshAll();
            messageLabel.setText("Product marked inactive.");

        } catch (Exception e) {
            showError(e);
        }
    }

    private void selectProduct(ProductRow p) {
        editingProductId = p.id();

        skuField.setText(p.sku());
        productNameField.setText(p.name());
        productDescription.setText(
                p.description() == null ? "" : p.description()
        );
        priceField.setText(p.price().toPlainString());
        costField.setText(p.cost().toPlainString());
        qtyField.setText(String.valueOf(p.qty()));
        reorderField.setText(String.valueOf(p.reorder()));
        productStatus.setValue(p.status());

        productCategory.getItems().stream()
                .filter(c -> c.name().equals(p.category()))
                .findFirst()
                .ifPresent(productCategory::setValue);
    }

    private void clearProduct() {
        newProduct();
    }

    @FXML
    private void saveCategory() {
        try {
            dao.saveCategory(
                    editingCategoryId,
                    categoryNameField.getText(),
                    categoryDescriptionField.getText(),
                    categoryStatus.getValue()
            );

            editingCategoryId = null;
            categoryNameField.clear();
            categoryDescriptionField.clear();

            refreshAll();
            messageLabel.setText("Category saved.");

        } catch (Exception e) {
            showError(e);
        }
    }

    @FXML
    private void newCategory() {
        editingCategoryId = null;
        categoryNameField.clear();
        categoryDescriptionField.clear();
        categoryStatus.setValue("ACTIVE");
        categoryTable.getSelectionModel().clearSelection();
    }

    @FXML
    private void deleteCategory() {
        try {
            Category c = categoryTable.getSelectionModel().getSelectedItem();

            if (c == null)
                throw new IllegalArgumentException("Select a category.");

            dao.deleteCategory(c.id());
            refreshAll();
            messageLabel.setText("Category deleted.");

        } catch (Exception e) {
            showError(e);
        }
    }

    private void selectCategory(Category c) {
        editingCategoryId = c.id();
        categoryNameField.setText(c.name());
        categoryDescriptionField.setText(c.description());
        categoryStatus.setValue(c.status());
    }

    @FXML
    private void saveSupplier() {
        try {
            dao.saveSupplier(
                    editingSupplierId,
                    supplierNameField.getText(),
                    supplierContactField.getText(),
                    supplierPhoneField.getText(),
                    supplierEmailField.getText(),
                    supplierStatus.getValue()
            );

            editingSupplierId = null;
            newSupplier();
            refreshAll();
            messageLabel.setText("Supplier saved.");

        } catch (Exception e) {
            showError(e);
        }
    }

    @FXML
    private void newSupplier() {
        editingSupplierId = null;
        supplierNameField.clear();
        supplierContactField.clear();
        supplierPhoneField.clear();
        supplierEmailField.clear();
        supplierStatus.setValue("ACTIVE");
        supplierTable.getSelectionModel().clearSelection();
    }

    @FXML
    private void deactivateSupplier() {
        try {
            Supplier s = supplierTable.getSelectionModel().getSelectedItem();

            if (s == null)
                throw new IllegalArgumentException("Select a supplier.");

            dao.deactivateSupplier(s.id());
            refreshAll();
            messageLabel.setText("Supplier marked inactive.");

        } catch (Exception e) {
            showError(e);
        }
    }

    private void selectSupplier(Supplier s) {
        editingSupplierId = s.id();
        supplierNameField.setText(s.name());
        supplierContactField.setText(s.contact());
        supplierPhoneField.setText(s.phone());
        supplierEmailField.setText(s.email());
        supplierStatus.setValue(s.status());
    }

    @FXML
    private void addPosItem() {
        try {
            ProductRow p = posProductBox.getValue();

            if (p == null)
                throw new IllegalArgumentException("Select a product.");

            int q = Integer.parseInt(posQuantityField.getText().trim());

            if (q <= 0)
                throw new IllegalArgumentException("Quantity must be positive.");

            int next = posCart.getOrDefault(p.id(),0) + q;

            if (next > p.qty())
                throw new IllegalArgumentException("Quantity exceeds available stock.");

            posCart.put(p.id(),next);
            renderPosCart();

        } catch (Exception e) {
            showError(e);
        }
    }

    private void renderPosCart() {
        posCartList.getItems().clear();

        for (var e : posCart.entrySet()) {
            ProductRow p = posProductCache.get(e.getKey());

            posCartList.getItems().add(
                    p.name() + " × " + e.getValue() +
                            "  |  LKR " + p.price().multiply(BigDecimal.valueOf(e.getValue()))
            );
        }
    }

    @FXML
    private void clearPosCart() {
        posCart.clear();
        renderPosCart();
    }

    @FXML
    private void completePosSale() {
        if (posCart.isEmpty()) {
            showError(new IllegalArgumentException("Cart is empty."));
            return;
        }

        try {
            var lines = posCart.entrySet().stream()
                    .map(e -> new CartLine(e.getKey(),e.getValue()))
                    .toList();

            java.util.List<ReceiptService.ReceiptLine> receiptLines =
                    new java.util.ArrayList<>();

            for (var e : posCart.entrySet()) {
                ProductRow product = posProductCache.get(e.getKey());

                if (product == null) {
                    throw new IllegalStateException(
                            "Product details not found for product ID " + e.getKey()
                    );
                }

                receiptLines.add(new ReceiptService.ReceiptLine(
                        product.name(),
                        e.getValue(),
                        product.price()
                ));
            }

            var result = salesDAO.checkout(
                    lines,
                    BigDecimal.ZERO,
                    posPaymentBox.getValue(),
                    "COUNTER"
            );

            posCart.clear();
            renderPosCart();
            refreshAll();

            String mode = posReceiptBox.getValue();
            ReceiptService receipt = new ReceiptService();

            StringBuilder status = new StringBuilder(
                    "Sale completed: " + result.invoice()
            );

            if ("PDF".equals(mode) || "BOTH".equals(mode)) {
                try {
                    Path file = receipt.createPdf(
                            result.invoice(),
                            receiptLines,
                            result.total(),
                            BigDecimal.ZERO,
                            result.total()
                    );

                    status.append(" | PDF saved: ").append(file.toAbsolutePath());

                    try {
                        if (Desktop.isDesktopSupported()
                                && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                            Desktop.getDesktop().open(file.toFile());
                            status.append(" (opened)");
                        } else {
                            status.append(" (open it manually)");
                        }

                    } catch (Exception openError) {
                        status.append(" (could not auto-open: ")
                                .append(openError.getMessage() == null
                                        ? openError.getClass().getSimpleName()
                                        : openError.getMessage())
                                .append(")");
                    }

                } catch (Exception pdfError) {
                    status.append(" | PDF receipt creation failed: ")
                            .append(pdfError.getMessage() == null
                                    ? pdfError.getClass().getSimpleName()
                                    : pdfError.getMessage());
                }
            }

            if ("THERMAL".equals(mode) || "BOTH".equals(mode)) {
                try {
                    receipt.printThermal(
                            result.invoice(),
                            receiptLines,
                            result.total(),
                            BigDecimal.ZERO,
                            result.total()
                    );

                    status.append(" | Thermal receipt sent to printer");

                } catch (Exception printError) {
                    status.append(" | Thermal print failed: ")
                            .append(printError.getMessage() == null
                                    ? printError.getClass().getSimpleName()
                                    : printError.getMessage());
                }
            }

            if (!"PDF".equals(mode)
                    && !"BOTH".equals(mode)
                    && !"THERMAL".equals(mode)) {
                status.append(" | No receipt format selected");
            }

            messageLabel.setText(status.toString());

        } catch (Exception e) {
            showError(e);
        }
    }

    private void configureOperations() {

        // Customer Requests table uses structured RequestRow records.
        // Customer Requests table columns
        if (requestIdCol != null)
            requestIdCol.setCellValueFactory(
                    x -> new ReadOnlyStringWrapper(String.valueOf(x.getValue().id()))
            );

        if (requestCustomerCol != null)
            requestCustomerCol.setCellValueFactory(
                    x -> new ReadOnlyStringWrapper(safe(x.getValue().customer()))
            );

        if (requestTitleCol != null)
            requestTitleCol.setCellValueFactory(
                    x -> new ReadOnlyStringWrapper(safe(x.getValue().title()))
            );

        if (requestAuthorCol != null)
            requestAuthorCol.setCellValueFactory(
                    x -> new ReadOnlyStringWrapper(safe(x.getValue().author()))
            );

        if (requestQtyCol != null)
            requestQtyCol.setCellValueFactory(
                    x -> new ReadOnlyStringWrapper(String.valueOf(x.getValue().qty()))
            );

        if (requestDateCol != null)
            requestDateCol.setCellValueFactory(
                    x -> new ReadOnlyStringWrapper(safe(x.getValue().requestDate()))
            );

        if (requestStatusCol != null)
            requestStatusCol.setCellValueFactory(
                    x -> new ReadOnlyStringWrapper(safe(x.getValue().status()))
            );

        if (requestStaffNoteCol != null)
            requestStaffNoteCol.setCellValueFactory(
                    x -> new ReadOnlyStringWrapper(safe(x.getValue().staffNote()))
            );
        if (employeesOpsCol != null)
            employeesOpsCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().value()));

        if (staffOpsCol != null)
            staffOpsCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().value()));

        if (customerOpsCol != null)
            customerOpsCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().toString()));

        if (salesOpsCol != null)
            salesOpsCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().value()));

        // Automatically fill Sale ID fields when a sales row is selected
        if (salesOpsTable != null) {

            salesOpsTable.getSelectionModel()
                    .selectedItemProperty()
                    .addListener((observable, oldRow, newRow) -> {

                        if (newRow == null) {
                            return;
                        }

                        try {
                            String rowValue = newRow.value();

                            if (rowValue == null || !rowValue.startsWith("#")) {
                                return;
                            }

                            int separatorIndex = rowValue.indexOf(" | ");

                            if (separatorIndex <= 1) {
                                return;
                            }

                            String idText = rowValue.substring(1, separatorIndex).trim();

                            int saleId = Integer.parseInt(idText);

                            if (saleId <= 0) {
                                return;
                            }

                            String selectedSaleId = String.valueOf(saleId);

                            if (codSaleIdField != null) {
                                codSaleIdField.setText(selectedSaleId);
                            }

                            if (deliverySaleIdField != null) {
                                deliverySaleIdField.setText(selectedSaleId);
                            }

                            if (refundSaleIdField != null) {
                                refundSaleIdField.setText(selectedSaleId);
                            }

                        } catch (NumberFormatException ex) {
                            opsError(new IllegalArgumentException(
                                    "Could not read the selected Sale ID."
                            ));
                        }
                    });
        }

        if (purchaseOpsCol != null)
            purchaseOpsCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().value()));

        if (financeOpsCol != null)
            financeOpsCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().value()));

        if (auditOpsCol != null)
            auditOpsCol.setCellValueFactory(x -> new ReadOnlyStringWrapper(x.getValue().value()));

        if (customerOpsTable != null) {
            customerOpsTable.getSelectionModel().selectedItemProperty()
                    .addListener((obs,oldRow,newRow) -> {
                        if (newRow == null)
                            return;

                        try {
                            populateCustomerForm(newRow);
                        } catch (Exception e) {
                            opsError(e);
                        }
                    });
        }

        if (staffOpsTable != null) {
            staffOpsTable.getSelectionModel().selectedItemProperty()
                    .addListener((obs,oldRow,newRow) -> {
                        if (newRow == null)
                            return;

                        try {
                            String value = newRow.value();

                            if (value == null || value.isBlank())
                                throw new IllegalArgumentException("Invalid staff table row.");

                            int separator = value.indexOf('|');

                            if (separator < 0)
                                throw new IllegalArgumentException("Cannot read staff account ID from the selected row.");

                            String idPart = value.substring(0,separator).trim();
                            String numericId = idPart.replaceFirst("^\\D*(\\d+).*$","$1");

                            if (!numericId.matches("\\d+"))
                                throw new IllegalArgumentException("Invalid staff account ID: " + idPart);

                            int id = Integer.parseInt(numericId);

                            OperationsDAO.StaffDetails staff =
                                    operationsDAO.getStaffDetails(id);

                            staffIdField.setText(String.valueOf(staff.id()));
                            staffUsernameField.setText(safe(staff.username()));
                            staffRoleField.setValue(staff.role());
                            staffStatusField.setValue(staff.status());
                            staffNameField.setText(safe(staff.name()));
                            staffPhoneField.setText(safe(staff.phone()));
                            staffEmailField.setText(safe(staff.email()));

                            staffPasswordField.clear();

                            if (staffResetPasswordField != null)
                                staffResetPasswordField.clear();

                            opsMessage("Staff account #" + staff.id() + " selected.");

                        } catch (Exception e) {
                            opsError(e);
                        }
                    });
        }

        if (staffRoleField != null) {
            staffRoleField.setItems(FXCollections.observableArrayList(
                    "MANAGER",
                    "CASHIER",
                    "STOCK_KEEPER",
                    "PURCHASING_STAFF"
            ));
        }

        if (staffStatusField != null) {
            staffStatusField.setItems(FXCollections.observableArrayList(
                    "ACTIVE",
                    "INACTIVE"
            ));
        }

        // Customer Request Status Dropdown
        if (requestStatusField != null) {
            requestStatusField.setItems(FXCollections.observableArrayList(
                    "PENDING",
                    "ORDERED",
                    "ARRIVED",
                    "INFORMED",
                    "CANCELLED"
            ));

            requestStatusField.setPromptText("Select Status");
        }

        if (expenseDateField != null)
            expenseDateField.setValue(java.time.LocalDate.now());

        if (financeFromField != null)
            financeFromField.setValue(java.time.LocalDate.now().withDayOfMonth(1));

        if (financeToField != null)
            financeToField.setValue(java.time.LocalDate.now());

        if (operationsTab != null) {
            if (requestsOpsTable != null)
                requestsOpsTable.setPlaceholder(new Label("No customer requests available."));

            if (employeesOpsTable != null)
                employeesOpsTable.setPlaceholder(new Label("No employees"));

            staffOpsTable.setPlaceholder(new Label("No staff records"));
            customerOpsTable.setPlaceholder(new Label("No customer records"));
            salesOpsTable.setPlaceholder(new Label("No sales records"));
            purchaseOpsTable.setPlaceholder(new Label("No purchase orders"));
            financeOpsTable.setPlaceholder(new Label("No finance records"));
            auditOpsTable.setPlaceholder(new Label("No audit events"));
        }
    }

    private void fillRows(
            TableView<OperationsDAO.Row> table,
            java.util.List<OperationsDAO.Row> rows
    ) {
        table.setItems(FXCollections.observableArrayList(rows));
    }

    @FXML
    private void refreshStaffOps() {
        try {
            fillRows(staffOpsTable,operationsDAO.staff());
            opsMessage("Staff list loaded.");
        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void createStaffOps() {
        try {
            operationsDAO.createStaff(
                    staffUsernameField.getText(),
                    staffPasswordField.getText(),
                    staffRoleField.getValue(),
                    staffNameField.getText(),
                    staffPhoneField.getText(),
                    staffEmailField.getText()
            );

            staffPasswordField.clear();
            refreshStaffOps();
            opsMessage("Staff account created.");

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void updateStaffStatus() {
        try {
            int id = Integer.parseInt(staffIdField.getText().trim());

            operationsDAO.updateStaffAccount(
                    id,
                    staffUsernameField.getText(),
                    staffRoleField.getValue(),
                    staffNameField.getText(),
                    staffPhoneField.getText(),
                    staffEmailField.getText()
            );

            String status = staffStatusField.getValue();

            if (status == null || status.isBlank()) {
                throw new IllegalArgumentException("Please select a staff status.");
            }

            operationsDAO.setStaffStatus(id, status);

            refreshStaffOps();

            opsMessage("Staff account details and status updated successfully.");

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void resetStaffPasswordOps() {
        try {
            System.out.println("RESET PASSWORD BUTTON CLICKED");
            System.out.println("STAFF ID FIELD: " +
                    (staffIdField == null ? "NULL" : staffIdField.getText()));

            System.out.println("RESET PASSWORD FIELD: " +
                    (staffResetPasswordField == null ? "NULL" : "AVAILABLE"));

            System.out.println("NEW PASSWORD LENGTH: " +
                    (staffResetPasswordField == null ||
                            staffResetPasswordField.getText() == null
                            ? -1 : staffResetPasswordField.getText().length()));

            if (staffIdField == null || staffIdField.getText().isBlank()) {
                throw new IllegalArgumentException(
                        "First select a staff account from the table."
                );
            }

            if (staffResetPasswordField == null) {
                throw new IllegalStateException(
                        "Password reset field is missing from the FXML."
                );
            }

            int id = Integer.parseInt(staffIdField.getText().trim());
            String password = staffResetPasswordField.getText();

            if (password == null || password.isBlank()) {
                throw new IllegalArgumentException("Enter a new password.");
            }

            System.out.println("CALLING RESET PASSWORD DAO...");

            operationsDAO.resetStaffPassword(id, password);

            System.out.println("RESET PASSWORD DAO COMPLETED SUCCESSFULLY");

            staffResetPasswordField.clear();

            opsMessage(
                    "Password reset successfully for staff account #" + id +
                            ". You can now test the staff login."
            );

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void refreshEmployeesOps() {
        System.out.println("EMPLOYEES REFRESH BUTTON CLICKED");

        try {
            var employees = operationsDAO.employees();

            System.out.println("EMPLOYEE COUNT: " + employees.size());

            fillRows(employeesOpsTable, employees);

            opsMessage("EMPLOYEES REFRESH SUCCESSFUL - " + employees.size());

        } catch (Exception e) {
            e.printStackTrace();
            opsError(e);
        }
    }

    // ================= CUSTOMER REQUEST MANAGEMENT =================

    @FXML
    private void refreshRequestsOps() {
        try {
            if (requestsOpsTable == null) {
                throw new IllegalStateException(
                        "Customer Requests table is missing from the FXML."
                );
            }

            OperationsDAO.RequestRow selected =
                    requestsOpsTable.getSelectionModel().getSelectedItem();

            Integer selectedId = selected == null ? null : selected.id();

            java.util.List<OperationsDAO.RequestRow> rows =
                    operationsDAO.customerRequestRows();

            requestsOpsTable.setItems(
                    FXCollections.observableArrayList(rows)
            );

            requestsOpsTable.getSelectionModel().clearSelection();

            if (selectedId != null) {
                for (OperationsDAO.RequestRow row : rows) {
                    if (row.id() == selectedId) {
                        requestsOpsTable.getSelectionModel().select(row);
                        break;
                    }
                }
            }

            opsMessage(
                    "Customer requests loaded successfully. Total: " + rows.size()
            );

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void updateCustomerRequestStatus() {
        try {
            if (requestsOpsTable == null) {
                throw new IllegalStateException(
                        "Customer Requests table is missing from the FXML."
                );
            }

            OperationsDAO.RequestRow selected =
                    requestsOpsTable.getSelectionModel().getSelectedItem();

            if (selected == null) {
                opsMessage("Please select a customer request first.");
                return;
            }

            java.util.List<String> statuses = java.util.List.of(
                    "PENDING",
                    "ORDERED",
                    "ARRIVED",
                    "INFORMED",
                    "CANCELLED"
            );

            String currentStatus = selected.status();

            if (currentStatus == null || !statuses.contains(currentStatus)) {
                currentStatus = "PENDING";
            }

            ChoiceDialog<String> dialog =
                    new ChoiceDialog<>(currentStatus, statuses);

            dialog.setTitle("Update Customer Request");
            dialog.setHeaderText("Request #" + selected.id());
            dialog.setContentText("Select new request status:");

            java.util.Optional<String> result = dialog.showAndWait();

            if (result.isEmpty()) {
                return;
            }

            operationsDAO.updateCustomerRequestStatus(
                    selected.id(),
                    result.get()
            );

            refreshRequestsOps();

            opsMessage(
                    "Request #" + selected.id()
                            + " status updated to " + result.get()
            );

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void saveCustomerRequestNote() {
        try {
            if (requestsOpsTable == null) {
                throw new IllegalStateException(
                        "Customer Requests table is missing from the FXML."
                );
            }

            OperationsDAO.RequestRow selected =
                    requestsOpsTable.getSelectionModel().getSelectedItem();

            if (selected == null) {
                opsMessage("Please select a customer request first.");
                return;
            }

            TextInputDialog dialog =
                    new TextInputDialog(safe(selected.staffNote()));

            dialog.setTitle("Customer Request Staff Note");
            dialog.setHeaderText("Request #" + selected.id());
            dialog.setContentText("Enter staff note (maximum 500 characters):");

            java.util.Optional<String> result = dialog.showAndWait();

            if (result.isEmpty()) {
                return;
            }

            String note = result.get();

            if (note.length() > 500) {
                opsMessage("Staff note cannot exceed 500 characters.");
                return;
            }

            operationsDAO.saveCustomerRequestNote(
                    selected.id(),
                    note
            );

            refreshRequestsOps();

            opsMessage(
                    "Staff note saved successfully for request #" + selected.id()
            );

        } catch (Exception e) {
            opsError(e);
        }
    }

    // ================= END CUSTOMER REQUEST MANAGEMENT =================

    @FXML
    private void refreshCustomerOps() {
        try {
            customerOpsTable.setItems(
                    FXCollections.observableArrayList(operationsDAO.customers())
            );
            opsMessage("Customers loaded.");
        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void newCustomerOps() {
        editingCustomerId = null;

        if (customerOpsTable != null)
            customerOpsTable.getSelectionModel().clearSelection();

        customerIdField.clear();
        customerNameField.clear();
        customerPhoneField.clear();
        customerEmailField.clear();
        customerAddressField.clear();

        opsMessage("Ready to add a new customer.");
        customerNameField.requestFocus();
    }

    @FXML
    private void saveCustomerOps() {
        try {
            String rawId = customerIdField == null
                    ? ""
                    : customerIdField.getText().trim();

            Integer customerId = rawId.isBlank()
                    ? null
                    : Integer.valueOf(rawId);

            operationsDAO.saveCustomer(
                    customerId,
                    customerNameField.getText(),
                    customerPhoneField.getText(),
                    customerEmailField.getText(),
                    customerAddressField.getText()
            );

            refreshCustomerOps();
            newCustomerOps();

            opsMessage(
                    customerId == null
                            ? "Customer created successfully."
                            : "Customer updated successfully."
            );

        } catch (NumberFormatException e) {
            opsMessage("Customer ID must be a whole number. Leave it blank to create a new customer.");
        } catch (Exception e) {
            opsError(e);
        }
    }

    private void populateCustomerForm(OperationsDAO.CustomerRow customer) {
        editingCustomerId = customer.id();

        customerIdField.setText(String.valueOf(customer.id()));
        customerNameField.setText(safe(customer.name()));
        customerPhoneField.setText(safe(customer.phone()));
        customerEmailField.setText(safe(customer.email()));
        customerAddressField.setText(safe(customer.address()));

        opsMessage("Customer #" + customer.id() + " loaded for editing.");
    }

    private void loadCustomerDetails(int id) throws java.sql.SQLException {
        OperationsDAO.CustomerRow row = customerOpsTable.getItems().stream()
                .filter(customer -> customer.id() == id)
                .findFirst()
                .orElse(null);

        if (row != null) {
            populateCustomerForm(row);
            return;
        }

        OperationsDAO.CustomerDetails customer = operationsDAO.getCustomer(id);

        editingCustomerId = customer.id();

        customerIdField.setText(String.valueOf(customer.id()));
        customerNameField.setText(safe(customer.name()));
        customerPhoneField.setText(safe(customer.phone()));
        customerEmailField.setText(safe(customer.email()));
        customerAddressField.setText(safe(customer.address()));

        opsMessage("Customer #" + customer.id() + " loaded for editing.");
    }

    @FXML
    private void loadCustomerId() {
        try {
            int id = Integer.parseInt(customerIdField.getText().trim());
            loadCustomerDetails(id);
        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void deleteCustomerOps() {
        try {
            int id = Integer.parseInt(customerIdField.getText().trim());

            operationsDAO.deleteCustomer(id);

            editingCustomerId = null;
            customerOpsTable.getSelectionModel().clearSelection();

            customerIdField.clear();
            customerNameField.clear();
            customerPhoneField.clear();
            customerEmailField.clear();
            customerAddressField.clear();

            refreshCustomerOps();
            opsMessage("Customer deleted.");

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void refreshSalesOps() {
        try {
            fillRows(salesOpsTable,operationsDAO.sales());
            opsMessage("Sales loaded.");
        } catch (Exception e) {
            opsError(e);
        }
    }


    @FXML
    private void collectCodCash() {
        try {
            String saleIdText = codSaleIdField.getText();

            if (saleIdText == null || saleIdText.trim().isEmpty()) {
                opsError(new IllegalArgumentException(
                        "Please select an order or enter a valid COD Sale ID."
                ));
                return;
            }

            int id;

            try {
                id = Integer.parseInt(saleIdText.trim());
            } catch (NumberFormatException e) {
                opsError(new IllegalArgumentException(
                        "Invalid Sale ID. Please enter a valid numeric ID."
                ));
                return;
            }

            if (id <= 0) {
                opsError(new IllegalArgumentException(
                        "Sale ID must be greater than zero."
                ));
                return;
            }

            salesDAO.collectCashOnDelivery(id);

            refreshSalesOps();

            opsMessage("COD cash collection recorded. Order marked PAID.");

        } catch (Exception e) {
            opsError(e);
        }
    }


    @FXML
    private void cancelCodOrder() {
        try {
            int id = Integer.parseInt(codSaleIdField.getText().trim());

            salesDAO.cancelCashOnDelivery(id,codCancelReasonField.getText());

            refreshSalesOps();
            opsMessage("COD order cancelled and reserved stock restored.");

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void updateDeliveryStatusOps() {
        try {
            int id = Integer.parseInt(deliverySaleIdField.getText().trim());

            salesDAO.updateDeliveryStatus(
                    id,
                    deliveryStatusBox.getValue(),
                    deliveryNoteField.getText()
            );

            refreshSalesOps();
            opsMessage("Delivery status updated and history recorded.");

        } catch (Exception e) {
            opsError(e);
        }
    }


    @FXML
    private void refundSaleOps() {
        try {
            PermissionService.require(PermissionService.Permission.REFUNDS);
            // Validate Sale ID
            String saleIdText = refundSaleIdField.getText();

            if (saleIdText == null || saleIdText.isBlank()) {
                opsMessage("Please enter the Sale ID.");
                refundSaleIdField.requestFocus();
                return;
            }

            int saleId = Integer.parseInt(saleIdText.trim());

            if (saleId <= 0) {
                opsMessage("Sale ID must be greater than zero.");
                refundSaleIdField.requestFocus();
                return;
            }

            // Validate refund amount
            String amountText = refundAmountField.getText();

            if (amountText == null || amountText.isBlank()) {
                opsMessage("Please enter the refund amount.");
                refundAmountField.requestFocus();
                return;
            }

            BigDecimal refundAmount = new BigDecimal(amountText.trim());

            if (refundAmount.compareTo(BigDecimal.ZERO) <= 0) {
                opsMessage("Refund amount must be greater than zero.");
                refundAmountField.requestFocus();
                return;
            }

            // Validate reason
            String reason = refundReasonField.getText();

            if (reason == null || reason.isBlank()) {
                opsMessage("Please enter the refund reason.");
                refundReasonField.requestFocus();
                return;
            }

            // Optional returned product ID
            String productText = refundProductIdField.getText();

            Integer productId = null;

            if (productText != null && !productText.isBlank()) {
                productId = Integer.parseInt(productText.trim());

                if (productId <= 0) {
                    opsMessage("Product ID must be greater than zero.");
                    refundProductIdField.requestFocus();
                    return;
                }
            }

            // Optional returned quantity
            String qtyText = refundQtyField.getText();

            int returnedQty = 0;

            if (qtyText != null && !qtyText.isBlank()) {
                returnedQty = Integer.parseInt(qtyText.trim());

                if (returnedQty <= 0) {
                    opsMessage("Returned quantity must be greater than zero.");
                    refundQtyField.requestFocus();
                    return;
                }
            }

            // Process refund
            new lk.dumindu.bookshop.dao.RefundDAO().refund(
                    saleId,
                    refundAmount,
                    reason.trim(),
                    productId,
                    returnedQty
            );

            refreshSalesOps();
            opsMessage("Refund recorded and audited.");

        } catch (NumberFormatException e) {
            opsMessage("Please enter valid numbers for Sale ID, amount, product ID and quantity.");
        } catch (Exception e) {
            opsError(e);
        }
    }


    @FXML
    private void refreshPurchaseOps() {
        try {
            fillRows(purchaseOpsTable,operationsDAO.purchaseOrders());
            opsMessage("Purchase orders loaded.");
        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void createPurchaseOps() {
        try {
            java.util.List<lk.dumindu.bookshop.dao.PurchaseDAO.PurchaseLine> lines =
                    new java.util.ArrayList<>();

            String raw = poLinesField == null ? "" : poLinesField.getText();

            if (raw.isBlank() &&
                    poProductIdField != null &&
                    !poProductIdField.getText().isBlank()) {

                lines.add(new lk.dumindu.bookshop.dao.PurchaseDAO.PurchaseLine(
                        Integer.parseInt(poProductIdField.getText().trim()),
                        Integer.parseInt(poQtyField.getText().trim()),
                        new BigDecimal(poUnitCostField.getText().trim())
                ));

            } else {
                for (String row : raw.split("\\R")) {
                    if (row.isBlank())
                        continue;

                    String[] cells = row.trim().split("[,;\\t]");

                    if (cells.length != 3) {
                        throw new IllegalArgumentException(
                                "Each PO line must be: ProductID, Quantity, UnitCost"
                        );
                    }

                    lines.add(new lk.dumindu.bookshop.dao.PurchaseDAO.PurchaseLine(
                            Integer.parseInt(cells[0].trim()),
                            Integer.parseInt(cells[1].trim()),
                            new BigDecimal(cells[2].trim())
                    ));
                }
            }

            int id = new lk.dumindu.bookshop.dao.PurchaseDAO().createDraft(
                    Integer.parseInt(poSupplierIdField.getText().trim()),
                    lines,
                    java.time.LocalDate.now(),
                    null,
                    poNotesField.getText()
            );

            poIdField.setText(String.valueOf(id));

            refreshPurchaseOps();

            opsMessage(
                    "Draft purchase order #" + id +
                            " created with " + lines.size() +
                            " line(s). Manager approval is required before receiving stock."
            );

        } catch (Exception e) {
            opsError(e);
        }
    }


    @FXML
    private void approvePurchaseOps() {
        try {

            System.out.println("APPROVE PURCHASE BUTTON CLICKED");

            if (poIdField == null || poIdField.getText().isBlank()) {
                throw new IllegalArgumentException(
                        "Please select a purchase order first."
                );
            }

            String poNumber = poIdField.getText().trim();

            System.out.println("APPROVING PO NUMBER: " + poNumber);

            new lk.dumindu.bookshop.dao.PurchaseDAO().approve(poNumber);

            System.out.println("PURCHASE APPROVAL SUCCESS");

            refreshPurchaseOps();
            opsMessage("Purchase order approved.");

        } catch (Exception e) {
            e.printStackTrace();
            opsError(e);
        }
    }



    @FXML
    private void loadPurchaseLinesOps() {
        try {

            if (poIdField == null || poIdField.getText().isBlank()) {
                throw new IllegalArgumentException(
                        "Please select a purchase order first."
                );
            }

            String poNumber = poIdField.getText().trim();

            fillRows(
                    purchaseOpsTable,
                    operationsDAO.purchaseLines(poNumber)
            );

            opsMessage("Purchase order lines loaded.");

        } catch (Exception e) {
            e.printStackTrace();
            opsError(e);
        }
    }

    @FXML
    private void receivePurchaseOps() {
        try {
            new lk.dumindu.bookshop.dao.PurchaseDAO().receive(
                    Integer.parseInt(poLineIdField.getText().trim()),
                    Integer.parseInt(receiveQtyField.getText().trim()),
                    "Received through staff workspace"
            );

            refreshPurchaseOps();
            opsMessage("Stock receipt posted.");

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void recordExpenseOps() {
        try {
            operationsDAO.recordExpense(
                    expenseDateField.getValue(),
                    expenseCategoryField.getText(),
                    expenseDescriptionField.getText(),
                    new BigDecimal(expenseAmountField.getText().trim())
            );

            refreshFinanceOps();
            opsMessage("Expense recorded.");

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void refreshFinanceOps() {
        try {
            fillRows(
                    financeOpsTable,
                    operationsDAO.expenses(
                            financeFromField.getValue(),
                            financeToField.getValue()
                    )
            );

            var d = new lk.dumindu.bookshop.dao.FinanceDAO().daily(
                    financeToField.getValue()
            );

            opsMessage(
                    "Revenue LKR " + d.revenue() +
                            " | COGS LKR " + d.cost() +
                            " | Gross LKR " + d.grossProfit() +
                            " | Expenses LKR " + d.expenses() +
                            " | Net LKR " + d.netProfit()
            );

        } catch (Exception e) {
            opsError(e);
        }
    }

    // JasperReports: generate the Sales Report PDF.
    @FXML
    private void generateSalesReport() {
        try {
            if (!PermissionService.allowed(
                    PermissionService.Permission.REPORTS_READ)) {
                throw new SecurityException(
                        "You do not have permission to generate reports."
                );
            }

            if (financeFromField == null
                    || financeToField == null
                    || financeFromField.getValue() == null
                    || financeToField.getValue() == null) {
                throw new IllegalArgumentException(
                        "Please select both From Date and To Date."
                );
            }

            java.time.LocalDate fromDate = financeFromField.getValue();
            java.time.LocalDate toDate = financeToField.getValue();

            if (toDate.isBefore(fromDate)) {
                throw new IllegalArgumentException(
                        "To Date cannot be before From Date."
                );
            }

            javafx.stage.FileChooser chooser =
                    new javafx.stage.FileChooser();

            chooser.setTitle("Save Dumindu Bookshop Sales Report");

            chooser.getExtensionFilters().add(
                    new javafx.stage.FileChooser.ExtensionFilter(
                            "PDF files (*.pdf)", "*.pdf"
                    )
            );

            chooser.setInitialFileName(
                    "Dumindu-Sales-Report-" + fromDate
                            + "-to-" + toDate + ".pdf"
            );

            javafx.stage.Window owner =
                    operationsMessageLabel != null
                            && operationsMessageLabel.getScene() != null
                            ? operationsMessageLabel.getScene().getWindow()
                            : welcomeLabel.getScene().getWindow();

            java.io.File selected = chooser.showSaveDialog(owner);

            if (selected == null) {
                opsMessage("Report generation cancelled.");
                return;
            }

            java.nio.file.Path output =
                    new ReportService().exportSalesReport(
                            fromDate,
                            toDate,
                            selected.toPath()
                    );

            opsMessage("Sales report created: " + output);

            try {
                if (Desktop.isDesktopSupported()
                        && Desktop.getDesktop().isSupported(
                        Desktop.Action.OPEN)) {
                    Desktop.getDesktop().open(output.toFile());
                }
            } catch (Exception openError) {
                opsMessage(
                        "Report saved successfully. Open it manually: " + output
                );
            }

        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void restoreDatabaseOps() {
        try {
            PermissionService.require(PermissionService.Permission.SETTINGS);
            if (backupRestorePathField == null
                    || backupRestorePathField.getText() == null
                    || backupRestorePathField.getText().isBlank()) {
                throw new IllegalArgumentException(
                        "Please select the SQL backup file path."
                );
            }

            if (backupRestoreDatabaseField == null
                    || backupRestoreDatabaseField.getText() == null
                    || backupRestoreDatabaseField.getText().isBlank()) {
                throw new IllegalArgumentException(
                        "Please enter a test database name."
                );
            }

            String databaseName =
                    backupRestoreDatabaseField.getText().trim();

            if (!databaseName.matches(
                    "dumindu_bookshop_test_[A-Za-z0-9_]+")) {
                throw new IllegalArgumentException(
                        "Database name must start with dumindu_bookshop_test_"
                );
            }

            java.nio.file.Path backupFile =
                    java.nio.file.Path.of(
                            backupRestorePathField.getText().trim()
                    );

            if (!java.nio.file.Files.isRegularFile(backupFile)) {
                throw new IllegalArgumentException(
                        "Backup SQL file was not found: " + backupFile
                );
            }

            System.out.println("========== DATABASE RESTORE STARTED ==========");
            System.out.println("Backup file: " + backupFile);
            System.out.println("Target database: " + databaseName);

            lk.dumindu.bookshop.service.DatabaseBackupService service =
                    new lk.dumindu.bookshop.service.DatabaseBackupService();

            service.restore(backupFile, databaseName);

            opsMessage(
                    "Database restored successfully to "
                            + databaseName
                            + ". Production database was not overwritten."
            );

            System.out.println("DATABASE RESTORE COMPLETED SUCCESSFULLY");

        } catch (Exception e) {
            e.printStackTrace();
            opsError(e);
        }
    }

    @FXML
    private void refreshAuditOps() {
        try {
            fillRows(auditOpsTable,operationsDAO.audit());
            opsMessage("Latest audit events loaded.");
        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void refreshReconciliationOps() {
        try {
            fillRows(auditOpsTable,operationsDAO.reconciliation());
            opsMessage("Payment reconciliation loaded.");
        } catch (Exception e) {
            opsError(e);
        }
    }

    @FXML
    private void backupDatabaseOps() {
        try {
            PermissionService.require(PermissionService.Permission.SETTINGS);
            System.out.println("BACKUP BUTTON CLICKED");

            lk.dumindu.bookshop.service.DatabaseBackupService service =
                    new lk.dumindu.bookshop.service.DatabaseBackupService();

            String requestedPath =
                    backupRestorePathField == null
                            ? ""
                            : backupRestorePathField.getText().trim();

            java.nio.file.Path backupPath;

            if (requestedPath.isBlank()) {
                backupPath = service.backup();
            } else {
                backupPath = service.backup(
                        java.nio.file.Path.of(requestedPath)
                );
            }

            if (backupRestorePathField != null) {
                backupRestorePathField.setText(
                        backupPath.toAbsolutePath().toString()
                );
            }

            opsMessage(
                    "Database backup created successfully: "
                            + backupPath.toAbsolutePath()
            );

        } catch (Exception e) {
            opsError(e);
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private void opsMessage(String m) {
        if (operationsMessageLabel != null) {
            operationsMessageLabel.setText(m);
        } else if (messageLabel != null) {
            messageLabel.setText(m);
        }
    }

    private void opsError(Exception e) {
        e.printStackTrace();
        Throwable root = e;
        while (root.getCause() != null) root = root.getCause();
        opsMessage("Operation failed: " +
                (root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage()) +
                " (full details in IntelliJ console)");
    }

    private void showError(Exception e) {
        messageLabel.setText(e.getMessage() == null ? "Operation failed." : e.getMessage());
    }

    @FXML
    private void logout() {
        Session.clear();

        try {
            javafx.fxml.FXMLLoader l = new javafx.fxml.FXMLLoader(
                    getClass().getResource("/fxml/login.fxml")
            );

            javafx.scene.Scene s = new javafx.scene.Scene(l.load(),1440,900);

            s.getStylesheets().add(
                    getClass().getResource("/css/theme.css").toExternalForm()
            );

            javafx.stage.Stage st =
                    (javafx.stage.Stage) welcomeLabel.getScene().getWindow();

            st.setScene(s);
            st.setTitle("Dumindu Bookshop");

        } catch (Exception e) {
            showError(e);
        }
    }
}
