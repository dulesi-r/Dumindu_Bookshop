package lk.dumindu.bookshop.dao;

import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.model.Session;
import lk.dumindu.bookshop.service.PermissionService;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;

/** Atomic checkout: sale, lines, stock deduction and payment commit or roll back together. */
public class SalesDAO {
    public record CartLine(int productId,int quantity) {}
    public record CheckoutResult(int saleId,String invoice,BigDecimal total) {}
    public List<String> myOrders() throws SQLException {
        Session s=Session.current(); if(s==null||!s.isCustomer()) throw new SecurityException("Customer login required.");
        List<String> rows=new ArrayList<>();
        String sql="SELECT s.sale_id,s.invoice_number,s.sale_date,s.total_amount,s.status,COALESCE(p.status,'PENDING') payment_status,COALESCE(s.delivery_status,'RECEIVED'),COALESCE(s.delivery_address,'') FROM sales s JOIN customers c ON c.cust_id=s.cust_id LEFT JOIN payments p ON p.sale_id=s.sale_id AND p.method='COD' WHERE c.customer_account_id=? AND s.sale_channel='ONLINE' ORDER BY s.sale_date DESC";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setInt(1,s.id());try(ResultSet r=p.executeQuery()){while(r.next())rows.add("#"+r.getInt(1)+" · "+r.getString(2)+" | "+r.getTimestamp(3)+" | LKR "+r.getBigDecimal(4)+" | Order: "+r.getString(5)+" | Payment: "+r.getString(6)+" | Delivery: "+r.getString(7)+" | "+r.getString(8));}}
        return rows;
    }
    public CheckoutResult checkout(List<CartLine> lines,BigDecimal discount,String paymentMethod,String channel) throws SQLException {
        if ("ONLINE".equalsIgnoreCase(paymentMethod))
            throw new IllegalArgumentException("Online payments are disabled. Customer orders use Cash on Delivery.");
        return checkoutInternal(lines, discount, paymentMethod, channel, false);
    }

    /** Customer portal checkout: reserve stock and create an unpaid COD order atomically. */
    public CheckoutResult checkoutCashOnDelivery(List<CartLine> lines, String deliveryAddress) throws SQLException {
        Session session = Session.current();
        if (session == null || !session.isCustomer())
            throw new SecurityException("Customer login is required for Cash on Delivery.");
        if (deliveryAddress == null || deliveryAddress.trim().length() < 8 || deliveryAddress.trim().length() > 255)
            throw new IllegalArgumentException("Enter a complete delivery address (8-255 characters).");
        return checkoutInternal(lines, BigDecimal.ZERO, "COD", "ONLINE", true, deliveryAddress.trim());
    }

    private CheckoutResult checkoutInternal(List<CartLine> lines,BigDecimal discount,String paymentMethod,String channel,boolean cashOnDelivery) throws SQLException {
        return checkoutInternal(lines, discount, paymentMethod, channel, cashOnDelivery, null);
    }
    private CheckoutResult checkoutInternal(List<CartLine> lines,BigDecimal discount,String paymentMethod,String channel,boolean cashOnDelivery,String deliveryAddress) throws SQLException {
        Session session=Session.current();
        if(session==null) throw new SecurityException("Please sign in before checkout.");
        if(session.isStaff()) PermissionService.require(PermissionService.Permission.POS_SELL);
        if(session.isCustomer() && !cashOnDelivery)
            throw new SecurityException("Customer Portal orders must use Cash on Delivery.");
        if(!Set.of("COUNTER","ONLINE").contains(channel))
            throw new IllegalArgumentException("Invalid sales channel.");
        if(lines==null||lines.isEmpty())throw new IllegalArgumentException("Your cart is empty.");
        if(discount==null||discount.signum()<0)throw new IllegalArgumentException("Discount cannot be negative.");
        if(cashOnDelivery && (!session.isCustomer() || !"COD".equals(paymentMethod) || !"ONLINE".equals(channel)))
            throw new SecurityException("Invalid Cash on Delivery checkout.");
        if(!cashOnDelivery && !Set.of("CASH","CARD","BANK_TRANSFER").contains(paymentMethod))throw new IllegalArgumentException("Select a valid payment method.");
        try(Connection c=DBConnection.getConnection()){
            c.setAutoCommit(false);
            try {
                Integer customerId=null,userId=null; String deliveryName=null, deliveryPhone=null;
                if(session.isCustomer()){
                    try(PreparedStatement p=c.prepareStatement("SELECT c.cust_id,a.full_name,a.phone FROM customers c JOIN customer_accounts a ON a.customer_id=c.customer_account_id WHERE c.customer_account_id=?")){p.setInt(1,session.id());try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Customer profile is not linked to a POS customer record.");customerId=r.getInt(1);deliveryName=r.getString(2);deliveryPhone=r.getString(3);}}
                } else userId=session.id();
                Map<Integer,BigDecimal> prices=new LinkedHashMap<>();BigDecimal subtotal=BigDecimal.ZERO;
                for(CartLine line:lines){if(line.quantity()<=0)throw new IllegalArgumentException("Quantity must be greater than zero.");try(PreparedStatement p=c.prepareStatement("SELECT unit_price,qty_on_hand,status FROM products WHERE product_id=? FOR UPDATE")){p.setInt(1,line.productId());try(ResultSet r=p.executeQuery()){if(!r.next()||!"ACTIVE".equals(r.getString("status")))throw new SQLException("A selected product is unavailable.");if(r.getInt("qty_on_hand")<line.quantity())throw new SQLException("Insufficient stock for product #"+line.productId());BigDecimal price=r.getBigDecimal("unit_price");prices.put(line.productId(),price);subtotal=subtotal.add(price.multiply(BigDecimal.valueOf(line.quantity())));}}}
                BigDecimal total=subtotal.subtract(discount);if(total.signum()<0)throw new IllegalArgumentException("Discount cannot exceed subtotal.");
                String invoice="DB-"+java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)+"-"+java.util.UUID.randomUUID().toString().substring(0,8).toUpperCase(java.util.Locale.ROOT);int saleId;
                String saleStatus = cashOnDelivery ? "PENDING" : "PAID";
                try(PreparedStatement p=c.prepareStatement("INSERT INTO sales(invoice_number,cust_id,user_id,sale_channel,sub_total,discount,total_amount,status,delivery_address,delivery_contact_name,delivery_phone,delivery_status,delivery_updated_at,notes) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,CURRENT_TIMESTAMP,?)",Statement.RETURN_GENERATED_KEYS)){p.setString(1,invoice);if(customerId==null)p.setNull(2,Types.INTEGER);else p.setInt(2,customerId);if(userId==null)p.setNull(3,Types.INTEGER);else p.setInt(3,userId);p.setString(4,channel);p.setBigDecimal(5,subtotal);p.setBigDecimal(6,discount);p.setBigDecimal(7,total);p.setString(8,saleStatus);p.setString(9,deliveryAddress);p.setString(10,deliveryName);p.setString(11,deliveryPhone);p.setString(12,cashOnDelivery?"RECEIVED":"RECEIVED");p.setString(13,cashOnDelivery?"Cash on Delivery order - payment due on delivery":null);p.executeUpdate();try(ResultSet k=p.getGeneratedKeys()){k.next();saleId=k.getInt(1);}}
                for(CartLine line:lines){try(PreparedStatement p=c.prepareStatement("INSERT INTO sale_item_details(sale_id,product_id,qty,unit_price,unit_cost_snapshot,line_discount) SELECT ?,p.product_id,?,?,p.cost_price,0 FROM products p WHERE p.product_id=?")){p.setInt(1,saleId);p.setInt(2,line.quantity());p.setBigDecimal(3,prices.get(line.productId()));p.setInt(4,line.productId());p.executeUpdate();}try(PreparedStatement p=c.prepareStatement("UPDATE products SET qty_on_hand=qty_on_hand-? WHERE product_id=? AND qty_on_hand>=?")){p.setInt(1,line.quantity());p.setInt(2,line.productId());p.setInt(3,line.quantity());if(p.executeUpdate()!=1)throw new SQLException("Stock changed during checkout. Please retry.");}}
                if(total.signum()>0)try(PreparedStatement p=c.prepareStatement("INSERT INTO payments(sale_id,amount,method,status) VALUES(?,?,?,?)")){p.setInt(1,saleId);p.setBigDecimal(2,total);p.setString(3,paymentMethod);p.setString(4,cashOnDelivery?"PENDING":"SUCCESS");p.executeUpdate();}
                if(cashOnDelivery)try(PreparedStatement p=c.prepareStatement("INSERT INTO sale_delivery_status_history(sale_id,delivery_status,note) VALUES(?,'RECEIVED','Order placed by customer')")){p.setInt(1,saleId);p.executeUpdate();}
                if(userId!=null)try(PreparedStatement p=c.prepareStatement("INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)")){p.setInt(1,userId);p.setString(2,"CHECKOUT");p.setString(3,"sales");p.setString(4,String.valueOf(saleId));p.setString(5,"Counter sale "+invoice+" total LKR "+total);p.executeUpdate();}
                c.commit();return new CheckoutResult(saleId,invoice,total);
            }catch(Exception ex){c.rollback();if(ex instanceof SQLException se)throw se;if(ex instanceof RuntimeException re)throw re;throw new SQLException(ex);}
            finally{c.setAutoCommit(true);}
        }
    }
    public List<String> myOrderTracking(int saleId) throws SQLException {

        Session s = Session.current();

        if (s == null || !s.isCustomer()) {
            throw new SecurityException("Customer login required.");
        }

        System.out.println("========== TRACKING DEBUG ==========");
        System.out.println("Sale ID: " + saleId);
        System.out.println("Session Customer ID: " + s.id());

        List<String> rows = new ArrayList<>();

        String sql = """
        SELECT h.delivery_status, h.note, h.changed_at
        FROM sale_delivery_status_history h
        JOIN sales x ON x.sale_id = h.sale_id
        JOIN customers c ON c.cust_id = x.cust_id
        WHERE h.sale_id = ?
          AND c.customer_account_id = ?
        ORDER BY h.changed_at DESC
        """;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, saleId);
            p.setInt(2, s.id());

            System.out.println("Query Sale ID: " + saleId);
            System.out.println("Query Customer Account ID: " + s.id());

            try (ResultSet r = p.executeQuery()) {

                while (r.next()) {

                    String item = r.getTimestamp("changed_at")
                            + " · " + r.getString("delivery_status")
                            + (r.getString("note") == null
                            ? ""
                            : " · " + r.getString("note"));

                    rows.add(item);

                    System.out.println("TRACKING FOUND: " + item);
                }
            }
        }

        System.out.println("Tracking rows found: " + rows.size());
        System.out.println("====================================");

        return rows;
    }
    /** Staff fulfillment progression is monotonic and each transition is audited. */
    public void updateDeliveryStatus(int saleId, String nextStatus, String note) throws SQLException {
        PermissionService.require(PermissionService.Permission.COD_ORDERS);
        List<String> states=List.of("RECEIVED","CONFIRMED","PACKING","READY_FOR_DISPATCH","OUT_FOR_DELIVERY","DELIVERED");
        if(!states.contains(nextStatus)) throw new IllegalArgumentException("Invalid delivery status.");
        if(note!=null && note.trim().length()>500) throw new IllegalArgumentException("Delivery note must be 500 characters or fewer.");
        try(Connection c=DBConnection.getConnection()) { c.setAutoCommit(false); try {
            String current;
            try(PreparedStatement p=c.prepareStatement("SELECT delivery_status,status FROM sales WHERE sale_id=? AND sale_channel='ONLINE' FOR UPDATE")){p.setInt(1,saleId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Customer order not found.");if("CANCELLED".equals(r.getString(2)))throw new IllegalStateException("Cancelled orders cannot be fulfilled.");current=r.getString(1);}}
            int oldIndex=states.indexOf(current),newIndex=states.indexOf(nextStatus);
            if(newIndex<0 || newIndex<oldIndex || newIndex>oldIndex+1) throw new IllegalStateException("Delivery status must move forward one step at a time. Current: "+current);
            if("DELIVERED".equals(nextStatus)) {
                try(PreparedStatement p=c.prepareStatement("SELECT COUNT(*) FROM payments WHERE sale_id=? AND method='COD' AND status='SUCCESS'")){p.setInt(1,saleId);try(ResultSet r=p.executeQuery()){r.next();if(r.getInt(1)==0)throw new IllegalStateException("Collect COD cash before marking an order delivered.");}}
            }
            try(PreparedStatement p=c.prepareStatement("UPDATE sales SET delivery_status=?,delivery_updated_at=CURRENT_TIMESTAMP WHERE sale_id=?")){p.setString(1,nextStatus);p.setInt(2,saleId);p.executeUpdate();}
            try(PreparedStatement p=c.prepareStatement("INSERT INTO sale_delivery_status_history(sale_id,delivery_status,note,changed_by_user_id) VALUES(?,?,?,?)")){p.setInt(1,saleId);p.setString(2,nextStatus);p.setString(3,note==null||note.isBlank()?null:note.trim());p.setInt(4,Session.current().id());p.executeUpdate();}
            auditStaff(c,"DELIVERY_STATUS",saleId,"Delivery status changed from "+current+" to "+nextStatus+". "+(note==null?"":note)); c.commit();
        } catch(Exception e){c.rollback();if(e instanceof SQLException x)throw x;if(e instanceof RuntimeException x)throw x;throw new SQLException(e);} finally {c.setAutoCommit(true);} }
    }

    /** Mark a COD order as paid only after staff physically collects the cash. */
    public void collectCashOnDelivery(int saleId) throws SQLException {
        PermissionService.require(PermissionService.Permission.COD_ORDERS);
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                String status; BigDecimal total;
                try (PreparedStatement p = c.prepareStatement("SELECT status,total_amount FROM sales WHERE sale_id=? AND sale_channel='ONLINE' FOR UPDATE")) {
                    p.setInt(1, saleId);
                    try (ResultSet r = p.executeQuery()) {
                        if (!r.next()) throw new SQLException("COD order not found.");
                        status = r.getString(1); total = r.getBigDecimal(2);
                    }
                }
                if (!"PENDING".equals(status)) throw new IllegalStateException("Only pending COD orders can be marked as paid.");
                if (total.signum() <= 0) throw new IllegalStateException("A zero-value COD order requires manager review.");
                try (PreparedStatement p = c.prepareStatement("UPDATE payments SET status='SUCCESS',payment_date=CURRENT_TIMESTAMP WHERE sale_id=? AND method='COD' AND status='PENDING'")) {
                    p.setInt(1, saleId);
                    if (p.executeUpdate() != 1) throw new SQLException("Pending COD payment record not found.");
                }
                try (PreparedStatement p = c.prepareStatement("UPDATE sales SET status='PAID' WHERE sale_id=? AND status='PENDING'")) {
                    p.setInt(1, saleId); if (p.executeUpdate() != 1) throw new SQLException("Order state changed; refresh and retry.");
                }
                auditStaff(c, "COD_CASH_COLLECTED", saleId, "Cash collected for COD order #" + saleId + ", LKR " + total);
                c.commit();
            } catch (Exception e) { c.rollback(); if (e instanceof SQLException x) throw x; if (e instanceof RuntimeException x) throw x; throw new SQLException(e); }
            finally { c.setAutoCommit(true); }
        }
    }

    /** Cancel an unpaid COD order and release its reserved stock in the same transaction. */
    public void cancelCashOnDelivery(int saleId, String reason) throws SQLException {
        PermissionService.require(PermissionService.Permission.COD_ORDERS);
        if (reason == null || reason.isBlank() || reason.trim().length() > 450)
            throw new IllegalArgumentException("A cancellation reason (1-450 characters) is required.");
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                String status;
                try (PreparedStatement p = c.prepareStatement("SELECT s.status FROM sales s WHERE s.sale_id=? AND s.sale_channel='ONLINE' AND EXISTS (SELECT 1 FROM payments pay WHERE pay.sale_id=s.sale_id AND pay.method='COD' AND pay.status='PENDING') FOR UPDATE")) {
                    p.setInt(1, saleId); try (ResultSet r = p.executeQuery()) { if (!r.next()) throw new SQLException("Pending COD order/payment not found."); status = r.getString(1); }
                }
                if (!"PENDING".equals(status)) throw new IllegalStateException("Only unpaid pending COD orders can be cancelled.");
                try (PreparedStatement p = c.prepareStatement("SELECT product_id,SUM(qty) qty FROM sale_item_details WHERE sale_id=? GROUP BY product_id")) {
                    p.setInt(1, saleId);
                    try (ResultSet r = p.executeQuery()) {
                        while (r.next()) try (PreparedStatement u = c.prepareStatement("UPDATE products SET qty_on_hand=qty_on_hand+? WHERE product_id=?")) {
                            u.setInt(1, r.getInt("qty")); u.setInt(2, r.getInt("product_id"));
                            if (u.executeUpdate() != 1) throw new SQLException("Could not restore stock for product #" + r.getInt("product_id"));
                        }
                    }
                }
                try (PreparedStatement p = c.prepareStatement("UPDATE payments SET status='FAILED' WHERE sale_id=? AND method='COD' AND status='PENDING'")) {
                    p.setInt(1, saleId);
                    if (p.executeUpdate() != 1) throw new SQLException("Pending COD payment changed; cancellation rolled back.");
                }
                try (PreparedStatement p = c.prepareStatement("UPDATE sales SET status='CANCELLED',delivery_status='CANCELLED',delivery_updated_at=CURRENT_TIMESTAMP,notes=CONCAT(COALESCE(notes,''),' | Cancelled: ',?) WHERE sale_id=? AND status='PENDING'")) {
                    p.setString(1, reason.trim()); p.setInt(2, saleId); if (p.executeUpdate() != 1) throw new SQLException("Order state changed; refresh and retry.");
                }
                try (PreparedStatement p = c.prepareStatement("INSERT INTO sale_delivery_status_history(sale_id,delivery_status,note,changed_by_user_id) VALUES(?,'CANCELLED',?,?)")) { p.setInt(1,saleId); p.setString(2,"Cancelled: "+reason.trim()); p.setInt(3,Session.current().id()); p.executeUpdate(); }
                auditStaff(c, "COD_CANCELLED", saleId, "COD order cancelled; stock restored. Reason: " + reason.trim());
                c.commit();
            } catch (Exception e) { c.rollback(); if (e instanceof SQLException x) throw x; if (e instanceof RuntimeException x) throw x; throw new SQLException(e); }
            finally { c.setAutoCommit(true); }
        }
    }

    private void auditStaff(Connection c, String action, int saleId, String description) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)")) {
            p.setInt(1, Session.current().id()); p.setString(2, action); p.setString(3, "sales"); p.setString(4, String.valueOf(saleId)); p.setString(5, description); p.executeUpdate();
        }
    }

}
