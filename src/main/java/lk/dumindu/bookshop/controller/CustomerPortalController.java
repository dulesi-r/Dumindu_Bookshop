
package lk.dumindu.bookshop.controller;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;

import lk.dumindu.bookshop.dao.ProductDAO;
import lk.dumindu.bookshop.dao.SalesDAO;
import lk.dumindu.bookshop.dao.OperationsDAO;
import lk.dumindu.bookshop.dao.SalesDAO.CartLine;
import lk.dumindu.bookshop.model.Product;
import lk.dumindu.bookshop.model.Session;

import java.util.*;

public class CustomerPortalController {

    @FXML private Label welcomeLabel, cartCountLabel, statusLabel;

    @FXML private TextField searchField, trackingSaleIdField;

    @FXML private TextArea deliveryAddressField;

    @FXML private ListView<String> trackingList;

    @FXML private ComboBox<String> categoryBox, paymentMethodBox;

    @FXML private ListView<Product> productList;

    @FXML private ListView<String> cartList, ordersList;

    // Book Request fields
    @FXML private TextField requestTitleField;
    @FXML private TextField requestAuthorField;
    @FXML private TextField requestQtyField;

    private final ProductDAO products = new ProductDAO();
    private final SalesDAO sales = new SalesDAO();
    private final OperationsDAO operations = new OperationsDAO();

    private final Map<Integer, Integer> cart = new LinkedHashMap<>();

    @FXML
    public void initialize() {

        if (Session.current() == null || !Session.current().isCustomer()) {
            statusLabel.setText("Customer access required.");
            return;
        }

        welcomeLabel.setText("Welcome, " + Session.current().displayName());

        categoryBox.setItems(FXCollections.observableArrayList(
                "All", "Books", "Textbooks", "Novels",
                "Reference Books", "Stationery",
                "Office Supplies", "Art & Crafts"
        ));

        categoryBox.getSelectionModel().selectFirst();

        paymentMethodBox.setItems(
                FXCollections.observableArrayList("CASH ON DELIVERY")
        );

        paymentMethodBox.setValue("CASH ON DELIVERY");
        paymentMethodBox.setDisable(false);

        if (requestQtyField != null) {
            requestQtyField.setText("1");
        }

        ordersList.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldValue, newValue) -> {
                    if (newValue != null) {
                        java.util.regex.Matcher m =
                                java.util.regex.Pattern.compile("^#(\\d+)")
                                        .matcher(newValue);

                        if (m.find()) {
                            trackingSaleIdField.setText(m.group(1));
                        }
                    }
                }
        );

        loadProducts();
        loadOrders();
    }

    @FXML
    private void search() {
        loadProducts();
    }

    @FXML
    private void loadProducts() {
        try {
            productList.setItems(
                    FXCollections.observableArrayList(
                            products.findAvailable(
                                    searchField.getText(),
                                    categoryBox.getValue()
                            )
                    )
            );

            statusLabel.setText(
                    productList.getItems().size() + " products found."
            );

        } catch (Exception e) {
            statusLabel.setText(
                    "Could not load products: " + e.getMessage()
            );
        }
    }

    @FXML
    private void addToCart() {

        Product p = productList.getSelectionModel().getSelectedItem();

        if (p == null) {
            statusLabel.setText("Select a product first.");
            return;
        }

        cart.merge(p.getId(), 1, Integer::sum);

        refreshCart();
    }

    @FXML
    private void increaseCartQuantity() {

        int selectedIndex =
                cartList.getSelectionModel().getSelectedIndex();

        if (selectedIndex < 0) {
            statusLabel.setText("Select a cart item first.");
            return;
        }

        List<Integer> productIds =
                new ArrayList<>(cart.keySet());

        if (selectedIndex >= productIds.size()) {
            return;
        }

        int productId = productIds.get(selectedIndex);

        cart.merge(productId, 1, Integer::sum);

        refreshCart();

        cartList.getSelectionModel().select(selectedIndex);

        statusLabel.setText("Quantity increased.");
    }

    @FXML
    private void decreaseCartQuantity() {

        int selectedIndex =
                cartList.getSelectionModel().getSelectedIndex();

        if (selectedIndex < 0) {
            statusLabel.setText("Select a cart item first.");
            return;
        }

        List<Integer> productIds =
                new ArrayList<>(cart.keySet());

        if (selectedIndex >= productIds.size()) {
            return;
        }

        int productId = productIds.get(selectedIndex);

        int currentQty = cart.getOrDefault(productId, 0);

        if (currentQty <= 1) {
            cart.remove(productId);
            refreshCart();

            statusLabel.setText("Product removed from cart.");
            return;
        }

        cart.put(productId, currentQty - 1);

        refreshCart();

        cartList.getSelectionModel().select(selectedIndex);

        statusLabel.setText("Quantity decreased.");
    }

    private void refreshCart() {

        cartList.getItems().clear();

        int count = 0;

        for (var e : cart.entrySet()) {

            count += e.getValue();

            Product p = productList.getItems()
                    .stream()
                    .filter(x -> x.getId() == e.getKey())
                    .findFirst()
                    .orElse(null);

            cartList.getItems().add(
                    (p == null ? "Product #" + e.getKey() : p.getName())
                            + " × " + e.getValue()
            );
        }

        cartCountLabel.setText(String.valueOf(count));

        statusLabel.setText("Cart updated.");
    }

    @FXML
    private void checkout() {

        try {

            if (cart.isEmpty()) {
                throw new IllegalArgumentException("Your cart is empty.");
            }

            List<CartLine> lines = cart.entrySet()
                    .stream()
                    .map(e -> new CartLine(e.getKey(), e.getValue()))
                    .toList();

            var result = sales.checkoutCashOnDelivery(
                    lines,
                    deliveryAddressField.getText()
            );

            cart.clear();

            refreshCart();

            deliveryAddressField.clear();

            loadProducts();
            loadOrders();

            trackingSaleIdField.setText(
                    String.valueOf(result.saleId())
            );

            trackSelectedOrder();

            statusLabel.setText(
                    "Order placed successfully: " + result.invoice()
            );

            Alert success = new Alert(Alert.AlertType.INFORMATION);

            success.setTitle("Order Placement Successful");

            success.setHeaderText("Order Placed Successfully!");

            success.setContentText(
                    "Thank you for shopping with Dumindu Bookshop.\n"
                            + "Your order has been received and will be processed soon.\n\n"
                            + "Order Number: " + result.invoice()
                            + "\nTotal: LKR " + result.total()
                            + "\nPayment: Cash on Delivery"
            );

            success.showAndWait();

        } catch (Exception e) {

            statusLabel.setText(
                    e.getMessage() == null
                            ? "Checkout failed."
                            : e.getMessage()
            );

            new Alert(
                    Alert.AlertType.ERROR,
                    "Could not place order: "
                            + (e.getMessage() == null
                            ? "Please try again."
                            : e.getMessage())
            ).showAndWait();
        }
    }

    @FXML
    private void loadOrders() {

        try {
            ordersList.setItems(
                    FXCollections.observableArrayList(sales.myOrders())
            );

        } catch (Exception e) {
            statusLabel.setText(e.getMessage());
        }
    }


    @FXML
    private void trackSelectedOrder() {

        try {
            String input = trackingSaleIdField.getText();

            if (input == null || input.trim().isEmpty()) {
                statusLabel.setText("Please enter your Order ID.");
                trackingList.getItems().clear();
                return;
            }

            int id = Integer.parseInt(input.trim());

            var trackingHistory = sales.myOrderTracking(id);

            trackingList.setItems(
                    FXCollections.observableArrayList(trackingHistory)
            );

            trackingList.refresh();

            if (trackingHistory == null || trackingHistory.isEmpty()) {
                statusLabel.setText(
                        "No tracking history found for Order ID: " + id
                );
            } else {
                statusLabel.setText(
                        "Tracking history loaded successfully. "
                                + trackingHistory.size() + " update(s) found."
                );
            }

        } catch (NumberFormatException e) {
            trackingList.getItems().clear();
            statusLabel.setText("Enter a valid numeric Order ID.");

        } catch (Exception e) {
            trackingList.getItems().clear();
            statusLabel.setText(
                    "Unable to load tracking: " + e.getMessage()
            );
            e.printStackTrace();
        }
    }


    // Submit Customer Book Request
    @FXML
    private void submitBookRequest() {

        try {

            String title = requestTitleField.getText();

            String author = requestAuthorField.getText();

            String qtyText = requestQtyField.getText();

            if (title == null || title.isBlank()) {
                throw new IllegalArgumentException(
                        "Please enter the book title."
                );
            }

            int qty;

            try {
                qty = Integer.parseInt(qtyText.trim());
            } catch (Exception e) {
                throw new IllegalArgumentException(
                        "Please enter a valid quantity."
                );
            }

            int requestId = operations.submitCustomerRequest(
                    title,
                    author,
                    qty
            );

            requestTitleField.clear();
            requestAuthorField.clear();
            requestQtyField.setText("1");

            statusLabel.setText(
                    "Book request submitted successfully. Request ID: "
                            + requestId
            );

            Alert alert = new Alert(Alert.AlertType.INFORMATION);

            alert.setTitle("Book Request");

            alert.setHeaderText("Request Submitted Successfully!");

            alert.setContentText(
                    "Thank you for your request.\n"
                            + "Our staff will review your book request.\n\n"
                            + "Request ID: " + requestId
            );

            alert.showAndWait();

        } catch (Exception e) {

            statusLabel.setText(
                    e.getMessage() == null
                            ? "Could not submit book request."
                            : e.getMessage()
            );

            new Alert(
                    Alert.AlertType.ERROR,
                    "Book request failed: "
                            + (e.getMessage() == null
                            ? "Please try again."
                            : e.getMessage())
            ).showAndWait();
        }
    }

    @FXML
    private void logout() {

        Session.clear();

        try {

            javafx.fxml.FXMLLoader l =
                    new javafx.fxml.FXMLLoader(
                            getClass().getResource("/fxml/login.fxml")
                    );

            javafx.scene.Scene s =
                    new javafx.scene.Scene(l.load(), 1440, 900);

            s.getStylesheets().add(
                    getClass().getResource("/css/theme.css").toExternalForm()
            );

            javafx.stage.Stage st =
                    (javafx.stage.Stage) welcomeLabel.getScene().getWindow();

            st.setScene(s);

            st.setTitle("Dumindu Bookshop");

        } catch (Exception e) {

            statusLabel.setText(e.getMessage());
        }
    }
}
