package lk.dumindu.bookshop.dao;
import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.model.Session;
import lk.dumindu.bookshop.service.PermissionService;
import java.math.BigDecimal;
import java.sql.*;
public class RefundDAO {
 public void refund(int saleId,BigDecimal amount,String reason)throws SQLException{ refund(saleId,amount,reason,null,0); }
 public void refund(int saleId,BigDecimal amount,String reason,Integer productId,int returnedQty)throws SQLException{
  PermissionService.require(PermissionService.Permission.REFUNDS);
  if(amount==null||amount.signum()<=0||reason==null||reason.isBlank())throw new IllegalArgumentException("Enter a positive refund amount and reason.");
  if((productId==null&&returnedQty!=0)||(productId!=null&&returnedQty<=0))throw new IllegalArgumentException("For a stock return, enter both product ID and a positive returned quantity.");
  try(Connection c=DBConnection.getConnection()){
   c.setAutoCommit(false);
   try{
    BigDecimal paid,refunded,total;
    try(PreparedStatement p=c.prepareStatement("SELECT total_amount FROM sales WHERE sale_id=? FOR UPDATE")){p.setInt(1,saleId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Sale not found.");total=r.getBigDecimal(1);}}
    try(PreparedStatement p=c.prepareStatement("SELECT COALESCE(SUM(amount),0) FROM payments WHERE sale_id=? AND status='SUCCESS'")){p.setInt(1,saleId);try(ResultSet r=p.executeQuery()){r.next();paid=r.getBigDecimal(1);}}
    try(PreparedStatement p=c.prepareStatement("SELECT COALESCE(SUM(amount),0) FROM refunds WHERE sale_id=? AND status='COMPLETED'")){p.setInt(1,saleId);try(ResultSet r=p.executeQuery()){r.next();refunded=r.getBigDecimal(1);}}
    if(amount.compareTo(paid.subtract(refunded))>0)throw new IllegalArgumentException("Refund exceeds remaining paid amount.");
    long newRefundId;try(PreparedStatement p=c.prepareStatement("INSERT INTO refunds(sale_id,amount,reason,refunded_by) VALUES(?,?,?,?)",Statement.RETURN_GENERATED_KEYS)){p.setInt(1,saleId);p.setBigDecimal(2,amount);p.setString(3,reason.trim());p.setInt(4,Session.current().id());p.executeUpdate();try(ResultSet keys=p.getGeneratedKeys()){if(!keys.next())throw new SQLException("Refund record was not created.");newRefundId=keys.getLong(1);}}
    if(productId!=null){
     int saleItemId, soldQty;try(PreparedStatement p=c.prepareStatement("SELECT sale_item_id,qty FROM sale_item_details WHERE sale_id=? AND product_id=? FOR UPDATE")){p.setInt(1,saleId);p.setInt(2,productId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("This product is not part of the selected sale.");saleItemId=r.getInt(1);soldQty=r.getInt(2);}}
     int alreadyReturned;try(PreparedStatement p=c.prepareStatement("SELECT COALESCE(SUM(ri.qty),0) FROM refund_items ri JOIN refunds rf ON rf.refund_id=ri.refund_id WHERE rf.sale_id=? AND ri.sale_item_id=? AND rf.status='COMPLETED'")){p.setInt(1,saleId);p.setInt(2,saleItemId);try(ResultSet r=p.executeQuery()){r.next();alreadyReturned=r.getInt(1);}}
     if(alreadyReturned+returnedQty>soldQty)throw new IllegalArgumentException("Returned quantity exceeds quantity sold less previous returns.");
     try(PreparedStatement p=c.prepareStatement("INSERT INTO refund_items(refund_id,sale_item_id,product_id,qty) VALUES(?,?,?,?)")){p.setLong(1,newRefundId);p.setInt(2,saleItemId);p.setInt(3,productId);p.setInt(4,returnedQty);p.executeUpdate();}
     try(PreparedStatement p=c.prepareStatement("UPDATE products SET qty_on_hand=qty_on_hand+? WHERE product_id=?")){p.setInt(1,returnedQty);p.setInt(2,productId);p.executeUpdate();}
     try(PreparedStatement p=c.prepareStatement("INSERT INTO stock_adjustments(product_id,user_id,adj_type,qty,reason) VALUES(?,?,'RETURNED',?,?)")){p.setInt(1,productId);p.setInt(2,Session.current().id());p.setInt(3,returnedQty);p.setString(4,"Customer return for sale #"+saleId+": "+reason.trim());p.executeUpdate();}
    }
    String nextStatus=refunded.add(amount).compareTo(paid)>=0?"REFUNDED":"PARTIAL";try(PreparedStatement p=c.prepareStatement("UPDATE sales SET status=? WHERE sale_id=?")){p.setString(1,nextStatus);p.setInt(2,saleId);p.executeUpdate();}
    try(PreparedStatement p=c.prepareStatement("INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)")){p.setInt(1,Session.current().id());p.setString(2,"REFUND");p.setString(3,"sales");p.setString(4,String.valueOf(saleId));p.setString(5,"Refund LKR "+amount+" — "+reason);p.executeUpdate();}
    c.commit();
   }catch(Exception e){c.rollback();if(e instanceof SQLException x)throw x;if(e instanceof RuntimeException x)throw x;throw new SQLException(e);}finally{c.setAutoCommit(true);}
  }
 }
}
