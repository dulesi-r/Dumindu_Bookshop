package lk.dumindu.bookshop.dao;

import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.service.PermissionService;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;

/** JDBC operations mapped to the existing dumindu_bookshop schema. */
public class ManagementDAO {
    public record Category(int id,String name,String description,String status) { public String toString(){return name;} }
    public record ProductRow(
            int id,
            String sku,
            String name,
            String category,
            BigDecimal price,
            BigDecimal cost,
            int qty,
            int reorder,
            String status,
            String description
    ) {}
    public record Supplier(int id,String name,String contact,String phone,String email,String status) {}

    public List<Category> categories() throws SQLException {
        PermissionService.require(PermissionService.Permission.PRODUCTS_READ);
        List<Category> a=new ArrayList<>();
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT category_id,name,description,status FROM categories ORDER BY name");ResultSet r=p.executeQuery()) { while(r.next()) a.add(new Category(r.getInt(1),r.getString(2),r.getString(3),r.getString(4))); }
        return a;
    }
    public void saveCategory(Integer id,String name,String description,String status) throws SQLException {
        PermissionService.require(PermissionService.Permission.PRODUCTS_WRITE);
        if(name==null || name.isBlank() || name.trim().length()>80) throw new IllegalArgumentException("Category name is required (maximum 80 characters).");
        String sql=id==null?"INSERT INTO categories(name,description,status) VALUES(?,?,?)":"UPDATE categories SET name=?,description=?,status=? WHERE category_id=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setString(1,name.trim());p.setString(2,blankNull(description));p.setString(3,status);if(id!=null)p.setInt(4,id);p.executeUpdate();} audit(id==null?"CREATE":"UPDATE","categories",id==null?name:String.valueOf(id),"Category saved: "+name);
    }
    public void deleteCategory(int id) throws SQLException {
        PermissionService.require(PermissionService.Permission.PRODUCTS_WRITE);
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("DELETE FROM categories WHERE category_id=?")){p.setInt(1,id);p.executeUpdate();} audit("DELETE","categories",String.valueOf(id),"Category deleted");
    }
    public List<ProductRow> products(String filter) throws SQLException {
        PermissionService.require(PermissionService.Permission.PRODUCTS_READ);

        String sql = "SELECT p.product_id, p.sku, p.name, c.name, " +
                "p.unit_price, p.cost_price, p.qty_on_hand, " +
                "p.reorder_level, p.status, p.description " +
                "FROM products p " +
                "JOIN categories c ON c.category_id = p.category_id " +
                "WHERE (? IS NULL OR p.name LIKE ? OR p.sku LIKE ?) " +
                "ORDER BY p.name";

        List<ProductRow> a = new ArrayList<>();

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            String f = filter == null || filter.isBlank()
                    ? null
                    : "%" + filter.trim() + "%";

            p.setString(1, f);
            p.setString(2, f);
            p.setString(3, f);

            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    a.add(new ProductRow(
                            r.getInt(1),
                            r.getString(2),
                            r.getString(3),
                            r.getString(4),
                            r.getBigDecimal(5),
                            r.getBigDecimal(6),
                            r.getInt(7),
                            r.getInt(8),
                            r.getString(9),
                            r.getString(10)
                    ));
                }
            }
        }

        return a;
    }
    public void saveProduct(Integer id,int categoryId,String sku,String name,String description,BigDecimal price,BigDecimal cost,int qty,int reorder,String status) throws SQLException {
        PermissionService.require(PermissionService.Permission.PRODUCTS_WRITE);
        if(sku==null||sku.isBlank()||sku.length()>40||name==null||name.isBlank()||name.length()>180)throw new IllegalArgumentException("SKU and product name are required.");
        if(price==null||cost==null||price.signum()<0||cost.signum()<0||qty<0||reorder<0)throw new IllegalArgumentException("Price, cost and stock values must be zero or greater.");
        try(Connection c=DBConnection.getConnection()){
            c.setAutoCommit(false);
            try{
                int previousQty=0;
                if(id!=null){try(PreparedStatement q=c.prepareStatement("SELECT qty_on_hand FROM products WHERE product_id=? FOR UPDATE")){q.setInt(1,id);try(ResultSet r=q.executeQuery()){if(!r.next())throw new SQLException("Product not found.");previousQty=r.getInt(1);}}}
                String sql=id==null?"INSERT INTO products(category_id,sku,name,description,unit_price,cost_price,qty_on_hand,reorder_level,status) VALUES(?,?,?,?,?,?,?,?,?)":"UPDATE products SET category_id=?,sku=?,name=?,description=?,unit_price=?,cost_price=?,qty_on_hand=?,reorder_level=?,status=? WHERE product_id=?";
                int productId=id==null?0:id;
                try(PreparedStatement p=c.prepareStatement(sql,id==null?Statement.RETURN_GENERATED_KEYS:Statement.NO_GENERATED_KEYS)){
                    p.setInt(1,categoryId);p.setString(2,sku.trim());p.setString(3,name.trim());p.setString(4,blankNull(description));p.setBigDecimal(5,price);p.setBigDecimal(6,cost);p.setInt(7,qty);p.setInt(8,reorder);p.setString(9,status);if(id!=null)p.setInt(10,id);p.executeUpdate();
                    if(id==null)try(ResultSet keys=p.getGeneratedKeys()){if(!keys.next())throw new SQLException("Product was not created.");productId=keys.getInt(1);}
                }
                int delta=qty-previousQty;
                if(delta!=0){try(PreparedStatement a=c.prepareStatement("INSERT INTO stock_adjustments(product_id,user_id,adj_type,qty,reason) VALUES(?,?,'CORRECTION',?,?)")){a.setInt(1,productId);a.setInt(2,lk.dumindu.bookshop.model.Session.current().id());a.setInt(3,Math.abs(delta));a.setString(4,"Product form stock correction for "+sku+" ("+(delta>0?"increase":"decrease")+")");a.executeUpdate();}}
                try(PreparedStatement a=c.prepareStatement("INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)")){a.setInt(1,lk.dumindu.bookshop.model.Session.current().id());a.setString(2,id==null?"CREATE":"UPDATE");a.setString(3,"products");a.setString(4,String.valueOf(productId));a.setString(5,"Product saved: "+name);a.executeUpdate();}
                c.commit();
            }catch(Exception e){c.rollback();if(e instanceof SQLException x)throw x;if(e instanceof RuntimeException x)throw x;throw new SQLException(e);}finally{c.setAutoCommit(true);}
        }
    }
    public void deleteProduct(int id) throws SQLException { PermissionService.require(PermissionService.Permission.PRODUCTS_WRITE); try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE products SET status='INACTIVE' WHERE product_id=?")){p.setInt(1,id);p.executeUpdate();} audit("DEACTIVATE","products",String.valueOf(id),"Product marked inactive"); }
    public List<Supplier> suppliers() throws SQLException { PermissionService.require(PermissionService.Permission.SUPPLIERS_READ);List<Supplier>a=new ArrayList<>();try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT sup_id,company_name,contact_person,contact_no,email,status FROM suppliers ORDER BY company_name");ResultSet r=p.executeQuery()){while(r.next())a.add(new Supplier(r.getInt(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6)));}return a; }
    public void saveSupplier(Integer id,String name,String contact,String phone,String email,String status) throws SQLException { PermissionService.require(PermissionService.Permission.SUPPLIERS_WRITE);if(name==null||name.isBlank())throw new IllegalArgumentException("Supplier company name is required.");String sql=id==null?"INSERT INTO suppliers(company_name,contact_person,contact_no,email,status) VALUES(?,?,?,?,?)":"UPDATE suppliers SET company_name=?,contact_person=?,contact_no=?,email=?,status=? WHERE sup_id=?";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setString(1,name.trim());p.setString(2,blankNull(contact));p.setString(3,blankNull(phone));p.setString(4,blankNull(email));p.setString(5,status);if(id!=null)p.setInt(6,id);p.executeUpdate();}audit(id==null?"CREATE":"UPDATE","suppliers",id==null?name:String.valueOf(id),"Supplier saved: "+name);}
    public void deactivateSupplier(int id) throws SQLException {PermissionService.require(PermissionService.Permission.SUPPLIERS_WRITE);try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE suppliers SET status='INACTIVE' WHERE sup_id=?")){p.setInt(1,id);p.executeUpdate();}audit("DEACTIVATE","suppliers",String.valueOf(id),"Supplier marked inactive");}
    public Map<String,String> dashboard() throws SQLException {PermissionService.require(PermissionService.Permission.DASHBOARD);Map<String,String>m=new LinkedHashMap<>();try(Connection c=DBConnection.getConnection()){m.put("products",scalar(c,"SELECT COUNT(*) FROM products WHERE status='ACTIVE'"));m.put("sales",scalar(c,"SELECT COALESCE((SELECT SUM(total_amount) FROM sales WHERE DATE(sale_date)=CURDATE() AND status IN ('PAID','PARTIAL','REFUNDED')),0)-COALESCE((SELECT SUM(r.amount) FROM refunds r JOIN sales s ON s.sale_id=r.sale_id WHERE DATE(s.sale_date)=CURDATE() AND r.status='COMPLETED'),0)"));m.put("low",scalar(c,"SELECT COUNT(*) FROM products WHERE status='ACTIVE' AND qty_on_hand<=reorder_level"));m.put("requests",scalar(c,"SELECT COUNT(*) FROM customer_requests WHERE status='PENDING'"));}return m;}
    private String scalar(Connection c,String sql)throws SQLException{try(Statement s=c.createStatement();ResultSet r=s.executeQuery(sql)){r.next();return r.getString(1);}}
    public void audit(String action,String table,String record,String description)throws SQLException {
        if(lk.dumindu.bookshop.model.Session.current()==null || !lk.dumindu.bookshop.model.Session.current().isStaff()) return;
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)")){p.setInt(1,lk.dumindu.bookshop.model.Session.current().id());p.setString(2,action);p.setString(3,table);p.setString(4,record);p.setString(5,description);p.executeUpdate();}
    }
    private String blankNull(String s){return s==null||s.isBlank()?null:s.trim();}
}
