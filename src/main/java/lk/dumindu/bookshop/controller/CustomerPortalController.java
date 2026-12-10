package lk.dumindu.bookshop.controller;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import lk.dumindu.bookshop.dao.ProductDAO;
import lk.dumindu.bookshop.dao.SalesDAO;
import lk.dumindu.bookshop.dao.SalesDAO.CartLine;
import lk.dumindu.bookshop.model.Product;
import lk.dumindu.bookshop.model.Session;
import java.math.BigDecimal;
import java.util.*;

public class CustomerPortalController {
    @FXML private Label welcomeLabel,cartCountLabel,statusLabel;
    @FXML private TextField searchField,trackingSaleIdField;
    @FXML private TextArea deliveryAddressField;
    @FXML private ListView<String> trackingList;
    @FXML private ComboBox<String> categoryBox,paymentMethodBox;
    @FXML private ListView<Product> productList;
    @FXML private ListView<String> cartList,ordersList;
    private final ProductDAO products=new ProductDAO();
    private final SalesDAO sales=new SalesDAO();
    private final Map<Integer,Integer> cart=new LinkedHashMap<>();
    @FXML public void initialize(){
        if(Session.current()==null || !Session.current().isCustomer()) { statusLabel.setText("Customer access required."); return; }
        welcomeLabel.setText("Welcome, "+Session.current().displayName());
        categoryBox.setItems(FXCollections.observableArrayList("All","Books","Textbooks","Novels","Reference Books","Stationery","Office Supplies","Art & Crafts"));categoryBox.getSelectionModel().selectFirst();
        paymentMethodBox.setItems(FXCollections.observableArrayList("CASH ON DELIVERY"));paymentMethodBox.setValue("CASH ON DELIVERY");paymentMethodBox.setDisable(true);ordersList.getSelectionModel().selectedItemProperty().addListener((obs,oldValue,newValue)->{if(newValue!=null){java.util.regex.Matcher m=java.util.regex.Pattern.compile("^#(\\d+)").matcher(newValue);if(m.find())trackingSaleIdField.setText(m.group(1));}});loadProducts();loadOrders();
    }
    @FXML private void search(){loadProducts();}
    @FXML private void loadProducts(){try{productList.setItems(FXCollections.observableArrayList(products.findAvailable(searchField.getText(),categoryBox.getValue())));statusLabel.setText(productList.getItems().size()+" products found.");}catch(Exception e){statusLabel.setText("Could not load products: "+e.getMessage());}}
    @FXML private void addToCart(){Product p=productList.getSelectionModel().getSelectedItem();if(p==null){statusLabel.setText("Select a product first.");return;}cart.merge(p.getId(),1,Integer::sum);refreshCart();}
    private void refreshCart(){cartList.getItems().clear();int count=0;for(var e:cart.entrySet()){count+=e.getValue();Product p=productList.getItems().stream().filter(x->x.getId()==e.getKey()).findFirst().orElse(null);cartList.getItems().add((p==null?"Product #"+e.getKey():p.getName())+" × "+e.getValue());}cartCountLabel.setText(String.valueOf(count));statusLabel.setText("Cart updated.");}
    @FXML private void checkout(){try{if(cart.isEmpty())throw new IllegalArgumentException("Your cart is empty.");List<CartLine> lines=cart.entrySet().stream().map(e->new CartLine(e.getKey(),e.getValue())).toList();var result=sales.checkoutCashOnDelivery(lines,deliveryAddressField.getText());cart.clear();refreshCart();deliveryAddressField.clear();loadProducts();loadOrders();trackingSaleIdField.setText(String.valueOf(result.saleId()));trackSelectedOrder();statusLabel.setText("Order placed successfully: "+result.invoice());Alert success=new Alert(Alert.AlertType.INFORMATION);success.setTitle("Order Placement Successful");success.setHeaderText("Order Placed Successfully!");success.setContentText("Thank you for shopping with Dumindu Bookshop.\nYour order has been received and will be processed soon.\n\nOrder Number: "+result.invoice()+"\nTotal: LKR "+result.total()+"\nPayment: Cash on Delivery");success.showAndWait();}catch(Exception e){statusLabel.setText(e.getMessage()==null?"Checkout failed.":e.getMessage());new Alert(Alert.AlertType.ERROR,"Could not place order: "+(e.getMessage()==null?"Please try again.":e.getMessage())).showAndWait();}}
    @FXML private void loadOrders(){try{ordersList.setItems(FXCollections.observableArrayList(sales.myOrders()));}catch(Exception e){statusLabel.setText(e.getMessage());}}
    @FXML private void trackSelectedOrder(){try{int id=Integer.parseInt(trackingSaleIdField.getText().trim());trackingList.setItems(FXCollections.observableArrayList(sales.myOrderTracking(id)));if(trackingList.getItems().isEmpty())statusLabel.setText("No tracking history for this order yet.");}catch(Exception e){statusLabel.setText(e.getMessage()==null?"Enter a valid order ID.":e.getMessage());}}
    @FXML private void logout(){Session.clear();try{javafx.fxml.FXMLLoader l=new javafx.fxml.FXMLLoader(getClass().getResource("/fxml/login.fxml"));javafx.scene.Scene s=new javafx.scene.Scene(l.load(),1440,900);s.getStylesheets().add(getClass().getResource("/css/theme.css").toExternalForm());javafx.stage.Stage st=(javafx.stage.Stage)welcomeLabel.getScene().getWindow();st.setScene(s);st.setTitle("Dumindu Bookshop");}catch(Exception e){statusLabel.setText(e.getMessage());}}
}
