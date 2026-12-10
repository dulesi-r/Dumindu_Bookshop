package lk.dumindu.bookshop.dao;
import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.model.Session;
import lk.dumindu.bookshop.service.PermissionService;
import java.math.BigDecimal;import java.sql.*;import java.time.LocalDate;
public class FinanceDAO {
 public record DailySummary(BigDecimal revenue,BigDecimal cost,BigDecimal grossProfit,BigDecimal expenses,BigDecimal netProfit){}
 public void recordExpense(LocalDate date,String category,String description,BigDecimal amount)throws SQLException{PermissionService.require(PermissionService.Permission.SETTINGS);if(amount==null||amount.signum()<=0||category==null||category.isBlank()||description==null||description.isBlank())throw new IllegalArgumentException("Enter expense date, category, description and a positive amount.");try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("INSERT INTO expenses(expense_date,category,description,amount,recorded_by) VALUES(?,?,?,?,?)")){p.setDate(1,Date.valueOf(date));p.setString(2,category.trim());p.setString(3,description.trim());p.setBigDecimal(4,amount);p.setInt(5,Session.current().id());p.executeUpdate();}}
 public DailySummary daily(LocalDate date)throws SQLException{
  PermissionService.require(PermissionService.Permission.REPORTS_READ);
  String revenueSql="SELECT COALESCE((SELECT SUM(s.total_amount) FROM sales s WHERE DATE(s.sale_date)=? AND s.status IN('PAID','PARTIAL','REFUNDED')),0)-COALESCE((SELECT SUM(r.amount) FROM refunds r JOIN sales s ON s.sale_id=r.sale_id WHERE DATE(s.sale_date)=? AND r.status='COMPLETED'),0)";
  String costSql="SELECT COALESCE(SUM(i.unit_cost_snapshot*i.qty),0),COALESCE(SUM((i.unit_price-COALESCE(i.unit_cost_snapshot,0))*i.qty-i.line_discount),0) FROM sales s JOIN sale_item_details i ON i.sale_id=s.sale_id WHERE DATE(s.sale_date)=? AND s.status IN('PAID','PARTIAL','REFUNDED')";
  BigDecimal revenue,cost,gross,expenses;
  try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(revenueSql)){p.setDate(1,Date.valueOf(date));p.setDate(2,Date.valueOf(date));try(ResultSet r=p.executeQuery()){r.next();revenue=r.getBigDecimal(1);}}
  try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(costSql)){p.setDate(1,Date.valueOf(date));try(ResultSet r=p.executeQuery()){r.next();cost=r.getBigDecimal(1);gross=r.getBigDecimal(2).subtract(refundsGrossAdjustment(c,date));}}
  try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE expense_date=?")){p.setDate(1,Date.valueOf(date));try(ResultSet r=p.executeQuery()){r.next();expenses=r.getBigDecimal(1);}}
  return new DailySummary(revenue,cost,gross,expenses,gross.subtract(expenses));
 }
 private BigDecimal refundsGrossAdjustment(Connection c,LocalDate date)throws SQLException{
  String sql="SELECT COALESCE(SUM(r.amount * CASE WHEN s.total_amount>0 THEN COALESCE((SELECT SUM((i.unit_price-COALESCE(i.unit_cost_snapshot,0))*i.qty-i.line_discount) FROM sale_item_details i WHERE i.sale_id=s.sale_id)/s.total_amount,0) ELSE 0 END),0) FROM refunds r JOIN sales s ON s.sale_id=r.sale_id WHERE DATE(s.sale_date)=? AND r.status='COMPLETED'";
  try(PreparedStatement p=c.prepareStatement(sql)){p.setDate(1,Date.valueOf(date));try(ResultSet r=p.executeQuery()){r.next();return r.getBigDecimal(1);}}
 }

}
