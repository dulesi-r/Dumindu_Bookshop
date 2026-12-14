package lk.dumindu.bookshop.dao;
import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.model.Session;
import lk.dumindu.bookshop.service.PermissionService;
import java.sql.*;
public class PurchaseDAO {
 /** Receives a quantity against an approved/ordered PO line, with stock and audit in one transaction. */
 public int createDraft(int supplierId,java.util.List<PurchaseLine> lines,java.time.LocalDate orderDate,java.time.LocalDate expectedDate,String notes)throws SQLException{
  PermissionService.require(PermissionService.Permission.PURCHASES_WRITE);
  if(lines==null||lines.isEmpty())throw new IllegalArgumentException("Add at least one purchase item.");
  try(Connection c=DBConnection.getConnection()){c.setAutoCommit(false);try{
   String poNumber="PO-"+System.currentTimeMillis();int poId;java.math.BigDecimal total=java.math.BigDecimal.ZERO;
   for(PurchaseLine line:lines){if(line.quantity()<=0||line.unitCost()==null||line.unitCost().signum()<0)throw new IllegalArgumentException("Purchase quantities and unit costs must be valid.");total=total.add(line.unitCost().multiply(java.math.BigDecimal.valueOf(line.quantity())));}
   try(PreparedStatement p=c.prepareStatement("INSERT INTO purchase_orders(po_number,sup_id,user_id,order_date,expected_date,total_amount,status,notes) VALUES(?,?,?,?,?,?,'DRAFT',?)",Statement.RETURN_GENERATED_KEYS)){p.setString(1,poNumber);p.setInt(2,supplierId);p.setInt(3,Session.current().id());p.setDate(4,java.sql.Date.valueOf(orderDate));if(expectedDate==null)p.setNull(5,Types.DATE);else p.setDate(5,java.sql.Date.valueOf(expectedDate));p.setBigDecimal(6,total);p.setString(7,notes);p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();poId=r.getInt(1);}}
   for(PurchaseLine line:lines)try(PreparedStatement p=c.prepareStatement("INSERT INTO purchase_order_details(po_id,product_id,qty,unit_cost) VALUES(?,?,?,?)")){p.setInt(1,poId);p.setInt(2,line.productId());p.setInt(3,line.quantity());p.setBigDecimal(4,line.unitCost());p.executeUpdate();}
   try(PreparedStatement a=c.prepareStatement("INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)")){a.setInt(1,Session.current().id());a.setString(2,"CREATE");a.setString(3,"purchase_orders");a.setString(4,String.valueOf(poId));a.setString(5,"Draft purchase order "+poNumber+" created");a.executeUpdate();}
   c.commit();return poId;
  }catch(Exception e){c.rollback();if(e instanceof SQLException x)throw x;if(e instanceof RuntimeException x)throw x;throw new SQLException(e);}finally{c.setAutoCommit(true);}}
 }
 public record PurchaseLine(int productId,int quantity,java.math.BigDecimal unitCost){}

 public void approve(String poNumber) throws SQLException {

  PermissionService.require(PermissionService.Permission.PURCHASES_APPROVE);

  if (poNumber == null || poNumber.isBlank()) {
   throw new IllegalArgumentException("Select a valid purchase order.");
  }

  int poId;

  String sql = "SELECT po_id FROM purchase_orders WHERE po_number = ?";

  try (Connection c = DBConnection.getConnection();
       PreparedStatement p = c.prepareStatement(sql)) {

   p.setString(1, poNumber.trim());

   try (ResultSet r = p.executeQuery()) {

    if (!r.next()) {
     throw new SQLException("Purchase order not found: " + poNumber);
    }

    poId = r.getInt("po_id");
   }
  }

  approve(poId);
 }

 public void approve(int poId)throws SQLException{
  PermissionService.require(PermissionService.Permission.PURCHASES_APPROVE);
  try(Connection c=DBConnection.getConnection()){
   c.setAutoCommit(false);
   try{
    int creatorId;
    try(PreparedStatement q=c.prepareStatement("SELECT user_id,status FROM purchase_orders WHERE po_id=? FOR UPDATE")){
     q.setInt(1,poId);try(ResultSet r=q.executeQuery()){
      if(!r.next())throw new SQLException("Purchase order not found.");
      if(!"DRAFT".equals(r.getString("status")))throw new SQLException("Only a draft purchase order can be approved.");
      creatorId=r.getInt("user_id");
     }
    }
    if(creatorId==Session.current().id())throw new SecurityException("The staff member who created a purchase order cannot approve the same order.");
    try(PreparedStatement p=c.prepareStatement("UPDATE purchase_orders SET status='ORDERED' WHERE po_id=? AND status='DRAFT'")){
     p.setInt(1,poId);if(p.executeUpdate()!=1)throw new SQLException("Purchase order approval conflict; refresh and try again.");
    }
    try(PreparedStatement a=c.prepareStatement("INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)")){
     a.setInt(1,Session.current().id());a.setString(2,"APPROVE");a.setString(3,"purchase_orders");a.setString(4,String.valueOf(poId));a.setString(5,"Purchase order approved by a different authorized staff member");a.executeUpdate();
    }
    c.commit();
   }catch(Exception e){c.rollback();if(e instanceof SQLException x)throw x;if(e instanceof RuntimeException x)throw x;throw new SQLException(e);}
   finally{c.setAutoCommit(true);}
  }
 }
 public void receive(int poDetailId,int receivedNow,String reason)throws SQLException{
  PermissionService.require(PermissionService.Permission.PURCHASES_WRITE);
  if(receivedNow<=0)throw new IllegalArgumentException("Received quantity must be greater than zero.");
  try(Connection c=DBConnection.getConnection()){
   c.setAutoCommit(false);
   try{
    int poId,productId,ordered,already;String status;
    String sql="SELECT d.po_id,d.product_id,d.qty,d.received_qty,o.status FROM purchase_order_details d JOIN purchase_orders o ON o.po_id=d.po_id WHERE d.po_detail_id=? FOR UPDATE";
    try(PreparedStatement p=c.prepareStatement(sql)){p.setInt(1,poDetailId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Purchase order line not found.");poId=r.getInt(1);productId=r.getInt(2);ordered=r.getInt(3);already=r.getInt(4);status=r.getString(5);}}
    if(!"ORDERED".equals(status)&&!"PARTIALLY_RECEIVED".equals(status))throw new IllegalStateException("Only approved/ordered purchase orders can be received.");
    if(already+receivedNow>ordered)throw new IllegalArgumentException("Received quantity exceeds outstanding quantity.");
    try(PreparedStatement p=c.prepareStatement("UPDATE purchase_order_details SET received_qty=received_qty+? WHERE po_detail_id=?")){p.setInt(1,receivedNow);p.setInt(2,poDetailId);p.executeUpdate();}
    try(PreparedStatement p=c.prepareStatement("UPDATE products SET qty_on_hand=qty_on_hand+? WHERE product_id=?")){p.setInt(1,receivedNow);p.setInt(2,productId);if(p.executeUpdate()!=1)throw new SQLException("Product for this purchase line no longer exists.");}
    try(PreparedStatement p=c.prepareStatement("INSERT INTO stock_adjustments(product_id,user_id,adj_type,qty,reason) VALUES(?,?,'RECEIVED',?,?)")){p.setInt(1,productId);p.setInt(2,Session.current().id());p.setInt(3,receivedNow);p.setString(4,reason==null||reason.isBlank()?"Purchase order receipt #"+poId:reason.trim());p.executeUpdate();}
    int remaining;try(PreparedStatement p=c.prepareStatement("SELECT COALESCE(SUM(qty-received_qty),0) FROM purchase_order_details WHERE po_id=?")){p.setInt(1,poId);try(ResultSet r=p.executeQuery()){r.next();remaining=r.getInt(1);}}
    String next=remaining==0?"RECEIVED":"PARTIALLY_RECEIVED";try(PreparedStatement p=c.prepareStatement("UPDATE purchase_orders SET status=? WHERE po_id=?")){p.setString(1,next);p.setInt(2,poId);p.executeUpdate();}
    try(PreparedStatement a=c.prepareStatement("INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)")){a.setInt(1,Session.current().id());a.setString(2,"RECEIVE");a.setString(3,"purchase_orders");a.setString(4,String.valueOf(poId));a.setString(5,"Received quantity "+receivedNow+" against purchase line #"+poDetailId);a.executeUpdate();}
    c.commit();
   }catch(Exception e){c.rollback();if(e instanceof SQLException x)throw x;if(e instanceof RuntimeException x)throw x;throw new SQLException(e);}finally{c.setAutoCommit(true);}
  }
 }
}
