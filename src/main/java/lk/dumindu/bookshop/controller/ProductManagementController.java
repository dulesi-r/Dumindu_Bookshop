package lk.dumindu.bookshop.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import lk.dumindu.bookshop.dao.ManagementDAO;
import lk.dumindu.bookshop.dao.ManagementDAO.Category;
import lk.dumindu.bookshop.dao.ManagementDAO.ProductRow;
import lk.dumindu.bookshop.service.PermissionService;

import java.math.BigDecimal;

/**
 * Standalone controller for product-management.fxml.
 * Uses the existing ManagementDAO and the existing product/category records.
 */
public class ProductManagementController {

    @FXML private TableView<ProductRow> productTable;
    @FXML private TableColumn<ProductRow, String> skuCol, nameCol, categoryCol, descriptionCol;
    @FXML private TableColumn<ProductRow, String> priceCol, costCol, qtyCol, reorderCol, statusCol;

    @FXML private TextField productSearch, skuField, productNameField;
    @FXML private TextField priceField, costField, qtyField, reorderField;
    @FXML private TextArea productDescription;
    @FXML private ComboBox<Category> productCategory;
    @FXML private ComboBox<String> productStatus;

    @FXML private Label totalProductsLabel, lowStockLabel, messageLabel;

    private final ManagementDAO dao = new ManagementDAO();
    private Integer editingProductId;

    @FXML
    public void initialize() {
        skuCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().sku()));
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().name()));
        categoryCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().category()));
        descriptionCol.setCellValueFactory(c ->
                new ReadOnlyStringWrapper(
                        c.getValue().description() == null ? "" : c.getValue().description()
                )
        );
        priceCol.setCellValueFactory(c -> new ReadOnlyStringWrapper("LKR " + c.getValue().price()));
        costCol.setCellValueFactory(c -> new ReadOnlyStringWrapper("LKR " + c.getValue().cost()));
        qtyCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(String.valueOf(c.getValue().qty())));
        reorderCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(String.valueOf(c.getValue().reorder())));
        statusCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().status()));

        productStatus.setItems(FXCollections.observableArrayList("ACTIVE", "INACTIVE"));
        productStatus.setValue("ACTIVE");

        productTable.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldValue, selected) -> {
                    if (selected != null) populateForm(selected);
                });

        boolean canRead = PermissionService.allowed(PermissionService.Permission.PRODUCTS_READ);
        boolean canWrite = PermissionService.allowed(PermissionService.Permission.PRODUCTS_WRITE);
        productTable.setDisable(!canRead);
        productSearch.setDisable(!canRead);
        if (!canWrite) {
            skuField.setDisable(true);
            productNameField.setDisable(true);
            productCategory.setDisable(true);
            productStatus.setDisable(true);
            priceField.setDisable(true);
            costField.setDisable(true);
            qtyField.setDisable(true);
            reorderField.setDisable(true);
            productDescription.setDisable(true);
        }
        refreshProducts();
    }

    @FXML
    private void refreshProducts() {
        try {
            if (!PermissionService.allowed(PermissionService.Permission.PRODUCTS_READ)) {
                messageLabel.setText("You do not have permission to view products.");
                return;
            }
            productCategory.setItems(FXCollections.observableArrayList(dao.categories()));
            var products = dao.products(productSearch.getText());
            productTable.setItems(FXCollections.observableArrayList(products));
            totalProductsLabel.setText(String.valueOf(products.size()));
            long low = products.stream().filter(p -> p.qty() <= p.reorder()).count();
            lowStockLabel.setText(String.valueOf(low));
            messageLabel.setText("Products loaded successfully.");
        } catch (Exception e) {
            showError(e);
        }
    }

    @FXML
    private void searchProducts() {
        refreshProducts();
    }

    @FXML
    private void clearSearch() {
        productSearch.clear();
        refreshProducts();
    }

    @FXML
    private void newProduct() {
        editingProductId = null;
        productTable.getSelectionModel().clearSelection();
        skuField.clear();
        productNameField.clear();
        productDescription.clear();
        priceField.clear();
        costField.clear();
        qtyField.setText("0");
        reorderField.setText("5");
        productStatus.setValue("ACTIVE");
        productCategory.getSelectionModel().clearSelection();
        messageLabel.setText("Enter the new product details.");
    }

    @FXML
    private void saveProduct() {
        try {
            if (!PermissionService.allowed(PermissionService.Permission.PRODUCTS_WRITE)) {
                throw new SecurityException("You do not have permission to add or update products.");
            }
            Category category = productCategory.getValue();
            if (category == null) throw new IllegalArgumentException("Select a category.");

            String sku = required(skuField.getText(), "SKU");
            String name = required(productNameField.getText(), "Product name");
            BigDecimal sellingPrice = new BigDecimal(required(priceField.getText(), "Selling price"));
            BigDecimal costPrice = new BigDecimal(required(costField.getText(), "Cost price"));
            int quantity = Integer.parseInt(required(qtyField.getText(), "Quantity"));
            int reorderLevel = Integer.parseInt(required(reorderField.getText(), "Reorder level"));

            if (sellingPrice.signum() < 0 || costPrice.signum() < 0)
                throw new IllegalArgumentException("Prices cannot be negative.");
            if (quantity < 0 || reorderLevel < 0)
                throw new IllegalArgumentException("Quantity and reorder level cannot be negative.");

            dao.saveProduct(editingProductId, category.id(), sku, name,
                    productDescription.getText(), sellingPrice, costPrice,
                    quantity, reorderLevel, productStatus.getValue());

            newProduct();
            refreshProducts();
            messageLabel.setText("Product saved successfully.");
        } catch (Exception e) {
            showError(e);
        }
    }

    @FXML
    private void deactivateProduct() {
        try {
            if (!PermissionService.allowed(PermissionService.Permission.PRODUCTS_WRITE)) {
                throw new SecurityException("You do not have permission to deactivate products.");
            }
            ProductRow selected = productTable.getSelectionModel().getSelectedItem();
            if (selected == null) throw new IllegalArgumentException("Select a product first.");
            dao.deleteProduct(selected.id());
            newProduct();
            refreshProducts();
            messageLabel.setText("Product marked inactive.");
        } catch (Exception e) {
            showError(e);
        }
    }

    private void populateForm(ProductRow product) {
        editingProductId = product.id();
        skuField.setText(product.sku());
        productNameField.setText(product.name());
        productDescription.setText(
                product.description() == null ? "" : product.description()
        );
        priceField.setText(product.price().toPlainString());
        costField.setText(product.cost().toPlainString());
        qtyField.setText(String.valueOf(product.qty()));
        reorderField.setText(String.valueOf(product.reorder()));
        productStatus.setValue(product.status());
        productCategory.getItems().stream()
                .filter(c -> c.name().equals(product.category()))
                .findFirst()
                .ifPresent(productCategory::setValue);
        messageLabel.setText("Editing: " + product.name());
    }

    private String required(String value, String field) {
        if (value == null || value.trim().isEmpty())
            throw new IllegalArgumentException(field + " is required.");
        return value.trim();
    }

    private void showError(Exception e) {
        messageLabel.setText(e.getMessage() == null
                ? "Operation failed: " + e.getClass().getSimpleName()
                : e.getMessage());
    }
}
