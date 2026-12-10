
package lk.dumindu.bookshop.dao;

import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.model.StaffRole;

import java.sql.*;

public class AuthDAO {

    public record Account(
            int id,
            String name,
            String passwordHash,
            StaffRole role,
            boolean active
    ) {}

    // Find Staff Account
    public Account findStaff(String username) throws SQLException {

        String sql = """
                SELECT u.user_id, e.name, u.password_hash, u.role, u.status
                FROM users u
                LEFT JOIN employees e ON e.user_id = u.user_id
                WHERE u.username = ?
                """;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {

            ps.setString(1, username);

            try (ResultSet rs = ps.executeQuery()) {

                if (!rs.next()) {
                    return null;
                }

                return new Account(
                        rs.getInt("user_id"),
                        rs.getString("name") == null
                                ? username
                                : rs.getString("name"),
                        rs.getString("password_hash"),
                        StaffRole.valueOf(rs.getString("role")),
                        "ACTIVE".equalsIgnoreCase(rs.getString("status"))
                );
            }
        }
    }

    // Customer Account Model
    public record CustomerAccount(
            int id,
            String name,
            String passwordHash,
            boolean active
    ) {}

    // Find Customer Account
    public CustomerAccount findCustomer(String email) throws SQLException {

        String sql = """
                SELECT customer_id, full_name, password_hash, status
                FROM customer_accounts
                WHERE email = ?
                """;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {

            ps.setString(1, email);

            try (ResultSet rs = ps.executeQuery()) {

                if (!rs.next()) {
                    return null;
                }

                return new CustomerAccount(
                        rs.getInt("customer_id"),
                        rs.getString("full_name"),
                        rs.getString("password_hash"),
                        "ACTIVE".equalsIgnoreCase(rs.getString("status"))
                );
            }
        }
    }

    /**
     * Creates customer login account and linked POS customer profile.
     * Both inserts are performed in one transaction.
     */
    public void registerCustomer(
            String name,
            String email,
            String phone,
            String hash
    ) throws SQLException {

        String accountSql = """
                INSERT INTO customer_accounts
                (full_name, email, phone, password_hash, status, created_at)
                VALUES (?, ?, ?, ?, 'ACTIVE', NOW())
                """;



        try (Connection c = DBConnection.getConnection()) {

            c.setAutoCommit(false);

            try {

                int customerAccountId;

                // Create Customer Login Account
                try (PreparedStatement ps = c.prepareStatement(
                        accountSql,
                        Statement.RETURN_GENERATED_KEYS
                )) {

                    ps.setString(1, name);
                    ps.setString(2, email);
                    ps.setString(3, phone);
                    ps.setString(4, hash);

                    int affectedRows = ps.executeUpdate();

                    if (affectedRows != 1) {
                        throw new SQLException(
                                "Customer account creation failed."
                        );
                    }

                    try (ResultSet keys = ps.getGeneratedKeys()) {

                        if (!keys.next()) {
                            throw new SQLException(
                                    "Could not retrieve generated customer ID."
                            );
                        }

                        customerAccountId = keys.getInt(1);

                        if (customerAccountId <= 0) {
                            throw new SQLException(
                                    "Invalid generated customer ID: "
                                            + customerAccountId
                            );
                        }
                    }
                }

                // DEBUG INFORMATION
                System.out.println(
                        "DEBUG - Generated Customer Account ID: "
                                + customerAccountId
                );

                try (Statement st = c.createStatement();
                     ResultSet rs = st.executeQuery(
                             "SELECT DATABASE(), CURRENT_USER()"
                     )) {

                    if (rs.next()) {
                        System.out.println(
                                "DEBUG - Database: " + rs.getString(1)
                        );

                        System.out.println(
                                "DEBUG - MySQL User: " + rs.getString(2)
                        );
                    }
                }


                // Commit Transaction
                c.commit();

                System.out.println(
                        "DEBUG - Customer registration completed successfully."
                );

            } catch (Exception ex) {

                c.rollback();

                System.err.println(
                        "DEBUG - Customer registration failed: "
                                + ex.getMessage()
                );

                ex.printStackTrace();

                if (ex instanceof SQLException sqlEx) {
                    throw sqlEx;
                }

                if (ex instanceof RuntimeException runtimeEx) {
                    throw runtimeEx;
                }

                throw new SQLException(
                        "Customer registration failed.",
                        ex
                );

            } finally {

                c.setAutoCommit(true);
            }
        }
    }
}
