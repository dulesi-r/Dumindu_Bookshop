package lk.dumindu.bookshop.dao;

import lk.dumindu.bookshop.config.AppConfig;
import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.model.Session;
import lk.dumindu.bookshop.model.StaffRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;
import java.math.BigDecimal;
import java.sql.*;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in destructive integration test. It refuses to run unless DB URL targets dumindu_bookshop_test_*. */
class MySqlWorkflowE2ETest {
    @Test void productCrudCounterPosCustomerCodTrackingAndCancellation() throws Exception {
        AppConfig.load();
        String url=AppConfig.get("db.url","jdbc:mysql://localhost:3306/dumindu_bookshop");
        Assumptions.assumeTrue(url.contains("dumindu_bookshop_test_"),"Set db.url to an isolated dumindu_bookshop_test_* schema to run DB E2E.");
        String suffix=UUID.randomUUID().toString().replace("-","").substring(0,10);
        int managerId=0,customerAccountId=0,categoryId=0,productId=0;
        java.util.ArrayList<Integer> saleIds=new java.util.ArrayList<>();
        try(Connection c=DBConnection.getConnection()) {
            managerId=insertManager(c,"e2e_mgr_"+suffix);
            Session.staff(managerId,"E2E Manager",StaffRole.MANAGER);
            ManagementDAO management=new ManagementDAO();
            management.saveCategory(null,"E2E Category "+suffix,"integration test","ACTIVE");
            categoryId=scalarInt(c,"SELECT category_id FROM categories WHERE name=?","E2E Category "+suffix);
            management.saveProduct(null,categoryId,"E2E-"+suffix,"E2E Product "+suffix,"temporary integration product",new BigDecimal("100.00"),new BigDecimal("60.00"),10,1,"ACTIVE");
            productId=scalarInt(c,"SELECT product_id FROM products WHERE sku=?","E2E-"+suffix);
            management.saveProduct(productId,categoryId,"E2E-"+suffix,"E2E Product Updated "+suffix,"updated by E2E",new BigDecimal("110.00"),new BigDecimal("65.00"),10,1,"ACTIVE");
            final int testProductId=productId;
            assertTrue(management.products("E2E-"+suffix).stream().anyMatch(p->p.id()==testProductId));

            SalesDAO sales=new SalesDAO();
            SalesDAO.CheckoutResult pos=sales.checkout(List.of(new SalesDAO.CartLine(productId,1)),BigDecimal.ZERO,"CASH","COUNTER");
            saleIds.add(pos.saleId());
            assertEquals("PAID",saleStatus(c,pos.saleId()));
            assertEquals("SUCCESS",paymentStatus(c,pos.saleId(),"CASH"));
            assertEquals(9,productQty(c,productId));

            customerAccountId=insertCustomer(c,"e2e_customer_"+suffix+"@example.test");
            Session.customer(customerAccountId,"E2E Customer");
            SalesDAO.CheckoutResult cod=sales.checkoutCashOnDelivery(List.of(new SalesDAO.CartLine(productId,1)),"No. 10, Main Street, Panadura, 12500");
            saleIds.add(cod.saleId());
            assertEquals("PENDING",saleStatus(c,cod.saleId()));
            assertEquals("PENDING",paymentStatus(c,cod.saleId(),"COD"));
            assertEquals("RECEIVED",deliveryStatus(c,cod.saleId()));
            assertEquals("No. 10, Main Street, Panadura, 12500",deliveryAddress(c,cod.saleId()));
            assertTrue(sales.myOrders().stream().anyMatch(row->row.contains(cod.invoice())));
            assertFalse(sales.myOrderTracking(cod.saleId()).isEmpty());
            assertEquals(8,productQty(c,productId));

            Session.staff(managerId,"E2E Manager",StaffRole.MANAGER);
            assertThrows(IllegalStateException.class,()->sales.updateDeliveryStatus(cod.saleId(),"PACKING","cannot skip CONFIRMED"));
            sales.updateDeliveryStatus(cod.saleId(),"CONFIRMED","Order confirmed");
            sales.updateDeliveryStatus(cod.saleId(),"PACKING","Packed");
            sales.updateDeliveryStatus(cod.saleId(),"READY_FOR_DISPATCH","Ready");
            sales.updateDeliveryStatus(cod.saleId(),"OUT_FOR_DELIVERY","Courier dispatched");
            assertThrows(IllegalStateException.class,()->sales.updateDeliveryStatus(cod.saleId(),"DELIVERED","cash not collected yet"));
            sales.collectCashOnDelivery(cod.saleId());
            sales.updateDeliveryStatus(cod.saleId(),"DELIVERED","Customer received order");
            assertEquals("SUCCESS",paymentStatus(c,cod.saleId(),"COD"));
            assertEquals("DELIVERED",deliveryStatus(c,cod.saleId()));
            assertEquals(6,scalarInt(c,"SELECT COUNT(*) FROM sale_delivery_status_history WHERE sale_id=?",cod.saleId()));

            Session.customer(customerAccountId,"E2E Customer");
            SalesDAO.CheckoutResult cancelled=sales.checkoutCashOnDelivery(List.of(new SalesDAO.CartLine(productId,1)),"No. 10, Main Street, Panadura, 12500");
            saleIds.add(cancelled.saleId());
            Session.staff(managerId,"E2E Manager",StaffRole.MANAGER);
            sales.cancelCashOnDelivery(cancelled.saleId(),"Customer requested cancellation");
            assertEquals("CANCELLED",saleStatus(c,cancelled.saleId()));
            assertEquals("FAILED",paymentStatus(c,cancelled.saleId(),"COD"));
            assertEquals("CANCELLED",deliveryStatus(c,cancelled.saleId()));
            assertEquals(8,productQty(c,productId));
            assertThrows(IllegalStateException.class,()->sales.updateDeliveryStatus(cancelled.saleId(),"CONFIRMED","should fail"));
            management.deleteProduct(productId);
            assertTrue(management.products("E2E-"+suffix).stream().noneMatch(p->p.status().equals("ACTIVE")));
        } finally {
            Session.clear();
            try(Connection c=DBConnection.getConnection()) {
                for(int id:saleIds){try(PreparedStatement p=c.prepareStatement("DELETE FROM payments WHERE sale_id=?")){p.setInt(1,id);p.executeUpdate();}try(PreparedStatement p=c.prepareStatement("DELETE FROM sale_item_details WHERE sale_id=?")){p.setInt(1,id);p.executeUpdate();}try(PreparedStatement p=c.prepareStatement("DELETE FROM sales WHERE sale_id=?")){p.setInt(1,id);p.executeUpdate();}}
                if(productId>0){try(PreparedStatement p=c.prepareStatement("DELETE FROM stock_adjustments WHERE product_id=?")){p.setInt(1,productId);p.executeUpdate();}try(PreparedStatement p=c.prepareStatement("DELETE FROM products WHERE product_id=?")){p.setInt(1,productId);p.executeUpdate();}}
                if(customerAccountId>0){try(PreparedStatement p=c.prepareStatement("DELETE FROM customers WHERE customer_account_id=?")){p.setInt(1,customerAccountId);p.executeUpdate();}try(PreparedStatement p=c.prepareStatement("DELETE FROM customer_accounts WHERE customer_id=?")){p.setInt(1,customerAccountId);p.executeUpdate();}}
                if(categoryId>0){try(PreparedStatement p=c.prepareStatement("DELETE FROM categories WHERE category_id=?")){p.setInt(1,categoryId);p.executeUpdate();}}
                if(managerId>0){try(PreparedStatement p=c.prepareStatement("DELETE FROM audit_logs WHERE user_id=?")){p.setInt(1,managerId);p.executeUpdate();}try(PreparedStatement p=c.prepareStatement("DELETE FROM users WHERE user_id=?")){p.setInt(1,managerId);p.executeUpdate();}}
            }
        }
    }
    private static int insertManager(Connection c,String username)throws SQLException{try(PreparedStatement p=c.prepareStatement("INSERT INTO users(username,password_hash,role,status) VALUES(?,?,'MANAGER','ACTIVE')",Statement.RETURN_GENERATED_KEYS)){p.setString(1,username);p.setString(2,org.mindrot.jbcrypt.BCrypt.hashpw(UUID.randomUUID().toString(),org.mindrot.jbcrypt.BCrypt.gensalt(10)));p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();return r.getInt(1);}}}
    private static int insertCustomer(Connection c,String email)throws SQLException{try(PreparedStatement p=c.prepareStatement("INSERT INTO customer_accounts(full_name,email,phone,password_hash,status) VALUES('E2E Customer',?,'0770000000',?,'ACTIVE')",Statement.RETURN_GENERATED_KEYS)){p.setString(1,email);p.setString(2,org.mindrot.jbcrypt.BCrypt.hashpw(UUID.randomUUID().toString(),org.mindrot.jbcrypt.BCrypt.gensalt(10)));p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();return r.getInt(1);}}}
    private static int scalarInt(Connection c,String sql,Object value)throws SQLException{try(PreparedStatement p=c.prepareStatement(sql)){p.setObject(1,value);try(ResultSet r=p.executeQuery()){r.next();return r.getInt(1);}}}
    private static int productQty(Connection c,int id)throws SQLException{return scalarInt(c,"SELECT qty_on_hand FROM products WHERE product_id=?",id);}
    private static String saleStatus(Connection c,int id)throws SQLException{return scalarString(c,"SELECT status FROM sales WHERE sale_id=?",id);}
    private static String deliveryStatus(Connection c,int id)throws SQLException{return scalarString(c,"SELECT delivery_status FROM sales WHERE sale_id=?",id);}
    private static String deliveryAddress(Connection c,int id)throws SQLException{return scalarString(c,"SELECT delivery_address FROM sales WHERE sale_id=?",id);}
    private static String paymentStatus(Connection c,int id,String method)throws SQLException{try(PreparedStatement p=c.prepareStatement("SELECT status FROM payments WHERE sale_id=? AND method=?")){p.setInt(1,id);p.setString(2,method);try(ResultSet r=p.executeQuery()){assertTrue(r.next());return r.getString(1);}}}
    private static String scalarString(Connection c,String sql,int id)throws SQLException{try(PreparedStatement p=c.prepareStatement(sql)){p.setInt(1,id);try(ResultSet r=p.executeQuery()){assertTrue(r.next());return r.getString(1);}}}
}
