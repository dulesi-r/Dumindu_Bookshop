package lk.dumindu.bookshop.dao;

import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.model.Product;
import java.sql.*;
import java.util.*;

public class ProductDAO {
    public List<Product> findAvailable(String search, String category) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT p.product_id,p.name,c.name AS category,p.description,p.unit_price,p.qty_on_hand FROM products p LEFT JOIN categories c ON c.category_id=p.category_id WHERE p.status='ACTIVE' AND p.qty_on_hand>0");
        if(search!=null && !search.isBlank()) sql.append(" AND (p.name LIKE ? OR p.description LIKE ?)");
        if(category!=null && !category.equals("All")) sql.append(" AND c.name=?");
        sql.append(" ORDER BY p.name");
        try(Connection c=DBConnection.getConnection(); PreparedStatement ps=c.prepareStatement(sql.toString())){
            int i=1;
            if(search!=null && !search.isBlank()){ps.setString(i++,"%"+search+"%");ps.setString(i++,"%"+search+"%");}
            if(category!=null && !category.equals("All")) ps.setString(i,category);
            List<Product> out=new ArrayList<>();
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next()) out.add(new Product(rs.getInt("product_id"),rs.getString("name"),rs.getString("category"),
                    rs.getString("description"),rs.getDouble("unit_price"),rs.getInt("qty_on_hand")));
            }
            return out;
        }
    }
}
