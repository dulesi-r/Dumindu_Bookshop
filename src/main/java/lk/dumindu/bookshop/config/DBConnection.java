package lk.dumindu.bookshop.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Database access fails closed when private credentials are not configured. */
public final class DBConnection {
    private DBConnection() {}

    public static Connection getConnection() throws SQLException {
        String url = AppConfig.get("db.url", "jdbc:mysql://localhost:3306/dumindu_bookshop?serverTimezone=Asia/Colombo&useUnicode=true&characterEncoding=UTF-8");
        String user = AppConfig.get("db.username", "").trim();
        String password = AppConfig.get("db.password", "");
        if (user.isEmpty() || password.isEmpty() || password.contains("CHANGE_ME") || password.contains("REPLACE_WITH")) {
            throw new SQLException("Database credentials are not configured. Set db.username and db.password in the private db.properties file or environment variables.");
        }
        return DriverManager.getConnection(url, user, password);
    }
}
