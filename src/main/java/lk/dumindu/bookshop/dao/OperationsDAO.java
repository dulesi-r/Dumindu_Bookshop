
package lk.dumindu.bookshop.dao;

import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.model.Session;
import lk.dumindu.bookshop.service.PermissionService;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/**
 * Staff/customer, sales, purchase, finance and audit operations.
 */
public final class OperationsDAO {

    // =========================================================
    // DATA RECORDS
    // =========================================================

    public record Row(String value) {
        @Override
        public String toString() {
            return value;
        }
    }

    public record CustomerRow(
            int id,
            String name,
            String phone,
            String email,
            String address
    ) {
        @Override
        public String toString() {
            return "#" + id + " | " + name + " | " + phone
                    + " | " + email + " | " + address;
        }
    }

    public record RequestRow(
            int id,
            String customer,
            String title,
            String author,
            int qty,
            String requestDate,
            String status,
            String staffNote
    ) {}

    public record CustomerDetails(
            int id,
            String name,
            String phone,
            String email,
            String address
    ) {}

    public record StaffDetails(
            int id,
            String username,
            String role,
            String status,
            String name,
            String phone,
            String email
    ) {}

    public record RecentSale(
            String saleId,
            String invoice,
            String dateTime,
            String total,
            String status,
            String customer
    ) {}

    // =========================================================
    // STAFF ACCOUNTS
    // =========================================================

    public List<Row> staff() throws SQLException {

        PermissionService.require(PermissionService.Permission.USERS_WRITE);

        return query(
                "SELECT u.user_id,u.username,u.role,u.status,COALESCE(e.name,''),COALESCE(e.contact_no,'') " +
                        "FROM users u LEFT JOIN employees e ON e.user_id=u.user_id ORDER BY u.user_id",
                r -> new Row("#" + r.getInt(1) + " | " + r.getString(2) + " | " +
                        r.getString(3) + " | " + r.getString(4) + " | " +
                        r.getString(5) + " | " + r.getString(6))
        );
    }

    public StaffDetails getStaffDetails(int id) throws SQLException {

        PermissionService.require(PermissionService.Permission.USERS_WRITE);

        String sql = """
                SELECT u.user_id,
                       u.username,
                       u.role,
                       u.status,
                       COALESCE(e.name,''),
                       COALESCE(e.contact_no,''),
                       COALESCE(e.email,'')
                FROM users u
                LEFT JOIN employees e ON e.user_id = u.user_id
                WHERE u.user_id = ?
                """;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, id);

            try (ResultSet r = p.executeQuery()) {

                if (!r.next()) {
                    throw new SQLException("Staff account #" + id + " not found.");
                }

                return new StaffDetails(
                        r.getInt(1),
                        r.getString(2),
                        r.getString(3),
                        r.getString(4),
                        r.getString(5),
                        r.getString(6),
                        r.getString(7)
                );
            }
        }
    }

    public void resetStaffPassword(int id, String newPassword) throws SQLException {

        PermissionService.require(PermissionService.Permission.USERS_WRITE);

        if (id <= 0) {
            throw new IllegalArgumentException("Select a valid staff account.");
        }

        if (newPassword == null || newPassword.length() < 10) {
            throw new IllegalArgumentException(
                    "New password must contain at least 10 characters."
            );
        }

        String hash = org.mindrot.jbcrypt.BCrypt.hashpw(
                newPassword,
                org.mindrot.jbcrypt.BCrypt.gensalt(12)
        );

        try (Connection c = DBConnection.getConnection()) {

            c.setAutoCommit(false);

            try {

                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE users SET password_hash=? WHERE user_id=?"
                )) {

                    p.setString(1, hash);
                    p.setInt(2, id);

                    if (p.executeUpdate() != 1) {
                        throw new SQLException("Staff account not found.");
                    }
                }

                audit(
                        c,
                        "PASSWORD_RESET",
                        "users",
                        String.valueOf(id),
                        "Staff account password reset by an authorized manager."
                );

                c.commit();

            } catch (Exception e) {

                c.rollback();

                if (e instanceof SQLException sqlException) {
                    throw sqlException;
                }

                if (e instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }

                throw new SQLException("Could not reset staff password.", e);

            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public void createStaff(
            String username,
            String password,
            String role,
            String name,
            String phone,
            String email
    ) throws SQLException {

        PermissionService.require(PermissionService.Permission.USERS_WRITE);

        if (username == null || !username.matches("[A-Za-z0-9._-]{3,60}")
                || password == null || password.length() < 10
                || name == null || name.isBlank()) {

            throw new IllegalArgumentException(
                    "Username (3-60), password (10+ characters) and employee name are required."
            );
        }

        if (!Set.of("MANAGER", "CASHIER", "STOCK_KEEPER", "PURCHASING_STAFF").contains(role)) {
            throw new IllegalArgumentException("Invalid staff role.");
        }

        String hash = org.mindrot.jbcrypt.BCrypt.hashpw(
                password,
                org.mindrot.jbcrypt.BCrypt.gensalt(12)
        );

        try (Connection c = DBConnection.getConnection()) {

            c.setAutoCommit(false);

            try {

                int uid;

                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO users(username,password_hash,role,status) VALUES(?,?,?,'ACTIVE')",
                        Statement.RETURN_GENERATED_KEYS
                )) {

                    p.setString(1, username.trim());
                    p.setString(2, hash);
                    p.setString(3, role);
                    p.executeUpdate();

                    try (ResultSet k = p.getGeneratedKeys()) {

                        if (!k.next()) {
                            throw new SQLException("Could not retrieve the new staff user ID.");
                        }

                        uid = k.getInt(1);
                    }
                }

                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO employees(user_id,name,contact_no,email,position,join_date,employment_status) " +
                                "VALUES(?,?,?,?,?,CURDATE(),'ACTIVE')"
                )) {

                    p.setInt(1, uid);
                    p.setString(2, name.trim());
                    p.setString(3, blank(phone));
                    p.setString(4, blank(email));
                    p.setString(5, role.replace('_', ' '));
                    p.executeUpdate();
                }

                audit(
                        c,
                        "CREATE",
                        "users",
                        String.valueOf(uid),
                        "Created staff account " + username
                );

                c.commit();

            } catch (Exception e) {

                c.rollback();

                if (e instanceof SQLException sqlException) {
                    throw sqlException;
                }

                if (e instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }

                throw new SQLException(e);

            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    /**
     * Updates the selected staff account and employee details.
     */
    public void updateStaffAccount(
            int id,
            String username,
            String role,
            String name,
            String phone,
            String email
    ) throws SQLException {

        PermissionService.require(PermissionService.Permission.USERS_WRITE);

        if (id <= 0) {
            throw new IllegalArgumentException("Select a valid staff account.");
        }

        String cleanUsername = username == null ? "" : username.trim();
        String cleanRole = role == null ? "" : role.trim();
        String cleanName = name == null ? "" : name.trim();
        String cleanPhone = blank(phone);
        String cleanEmail = blank(email);

        if (!cleanUsername.matches("[A-Za-z0-9._-]{3,60}")) {
            throw new IllegalArgumentException(
                    "Username must contain 3-60 valid characters."
            );
        }

        if (!Set.of(
                "MANAGER",
                "CASHIER",
                "STOCK_KEEPER",
                "PURCHASING_STAFF"
        ).contains(cleanRole)) {
            throw new IllegalArgumentException("Invalid staff role.");
        }

        if (cleanName.isBlank()) {
            throw new IllegalArgumentException("Employee name is required.");
        }

        try (Connection c = DBConnection.getConnection()) {

            c.setAutoCommit(false);

            try {

                try (PreparedStatement check = c.prepareStatement(
                        "SELECT user_id FROM users WHERE user_id=?"
                )) {

                    check.setInt(1, id);

                    try (ResultSet r = check.executeQuery()) {
                        if (!r.next()) {
                            throw new SQLException(
                                    "Staff account #" + id + " not found."
                            );
                        }
                    }
                }

                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE users SET username=?, role=? WHERE user_id=?"
                )) {

                    p.setString(1, cleanUsername);
                    p.setString(2, cleanRole);
                    p.setInt(3, id);

                    if (p.executeUpdate() != 1) {
                        throw new SQLException("Could not update staff account.");
                    }
                }

                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE employees SET name=?, contact_no=?, email=?, position=? " +
                                "WHERE user_id=?"
                )) {

                    p.setString(1, cleanName);
                    p.setString(2, cleanPhone);
                    p.setString(3, cleanEmail);
                    p.setString(4, cleanRole.replace('_', ' '));
                    p.setInt(5, id);

                    if (p.executeUpdate() != 1) {
                        throw new SQLException(
                                "Employee record not found for staff account #" + id
                        );
                    }
                }

                audit(
                        c,
                        "UPDATE",
                        "users",
                        String.valueOf(id),
                        "Updated staff account details for " + cleanUsername
                );

                c.commit();

            } catch (Exception e) {

                c.rollback();

                if (e instanceof SQLException sqlException) {
                    throw sqlException;
                }

                if (e instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }

                throw new SQLException(
                        "Could not update staff account.",
                        e
                );

            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public void setStaffStatus(int id, String status) throws SQLException {

        PermissionService.require(PermissionService.Permission.USERS_WRITE);

        if (id == Session.current().id() && "INACTIVE".equals(status)) {
            throw new IllegalArgumentException(
                    "You cannot deactivate your own signed-in account."
            );
        }

        if (!Set.of("ACTIVE", "INACTIVE").contains(status)) {
            throw new IllegalArgumentException("Invalid status.");
        }

        try (Connection c = DBConnection.getConnection()) {

            c.setAutoCommit(false);

            try {

                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE users SET status=? WHERE user_id=?"
                )) {

                    p.setString(1, status);
                    p.setInt(2, id);

                    if (p.executeUpdate() != 1) {
                        throw new SQLException("Staff account not found.");
                    }
                }

                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE employees SET employment_status=? WHERE user_id=?"
                )) {

                    p.setString(1, status);
                    p.setInt(2, id);
                    p.executeUpdate();
                }

                try (PreparedStatement a = c.prepareStatement(
                        "INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)"
                )) {

                    a.setInt(1, Session.current().id());
                    a.setString(2, "STATUS");
                    a.setString(3, "users");
                    a.setString(4, String.valueOf(id));
                    a.setString(5, "Staff account status set to " + status);
                    a.executeUpdate();
                }

                c.commit();

            } catch (Exception e) {

                c.rollback();

                if (e instanceof SQLException sqlException) {
                    throw sqlException;
                }

                if (e instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }

                throw new SQLException(e);

            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    // =========================================================
    // EMPLOYEES
    // =========================================================

    public List<Row> employees() throws SQLException {

        PermissionService.require(PermissionService.Permission.EMPLOYEES_READ);

        return query(
                "SELECT emp_id,name,COALESCE(position,''),COALESCE(contact_no,'')," +
                        "COALESCE(email,''),employment_status FROM employees ORDER BY emp_id ASC",
                r -> new Row("#" + r.getInt(1) + " | " + r.getString(2) + " | " +
                        r.getString(3) + " | " + r.getString(4) + " | " +
                        r.getString(5) + " | " + r.getString(6))
        );
    }

    // =========================================================
    // CUSTOMER REQUESTS
    // =========================================================

    public List<Row> customerRequests() throws SQLException {

        PermissionService.require(PermissionService.Permission.REQUESTS_READ);

        return query(
                "SELECT r.request_id,c.name,r.requested_title,COALESCE(r.requested_author,'')," +
                        "r.qty,r.request_date,r.status,COALESCE(r.staff_note,'') AS staff_note " +
                        "FROM customer_requests r JOIN customers c ON c.cust_id=r.cust_id " +
                        "ORDER BY r.request_date DESC LIMIT 500",
                r -> new Row("#" + r.getInt(1) + " | " + r.getString(2) + " | " +
                        r.getString(3) + " | " + r.getString(4) + " | Qty " +
                        r.getInt(5) + " | " + r.getTimestamp(6) + " | " +
                        r.getString(7) + " | " + r.getString(8))
        );
    }

    public List<RequestRow> customerRequestRows() throws SQLException {

        PermissionService.require(PermissionService.Permission.REQUESTS_READ);

        String sql = """
        SELECT r.request_id,
               c.name,
               r.requested_title,
               COALESCE(r.requested_author,''),
               r.qty,
               r.request_date,
               r.status,
               COALESCE(r.staff_note,'') AS staff_note
        FROM customer_requests r
        JOIN customers c ON c.cust_id = r.cust_id
        ORDER BY r.request_date DESC
        LIMIT 500
        """;

        List<RequestRow> rows = new ArrayList<>();

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql);
             ResultSet r = p.executeQuery()) {

            while (r.next()) {

                Timestamp timestamp = r.getTimestamp("request_date");

                rows.add(new RequestRow(
                        r.getInt("request_id"),
                        r.getString("name"),
                        r.getString("requested_title"),
                        r.getString(4),
                        r.getInt("qty"),
                        timestamp == null ? "" : timestamp.toString(),
                        r.getString("status"),
                        r.getString("staff_note")
                ));
            }
        }

        return rows;
    }

    public void updateCustomerRequestStatus(int requestId, String status)
            throws SQLException {

        PermissionService.require(PermissionService.Permission.REQUESTS_WRITE);

        if (requestId <= 0) {
            throw new IllegalArgumentException("Invalid request ID.");
        }

        if (status == null || !Set.of(
                "PENDING", "ORDERED", "ARRIVED", "INFORMED", "CANCELLED"
        ).contains(status.trim().toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Invalid request status.");
        }

        String cleanStatus = status.trim().toUpperCase(Locale.ROOT);

        String sql = "UPDATE customer_requests SET status = ? WHERE request_id = ?";

        try (Connection c = DBConnection.getConnection()) {

            c.setAutoCommit(false);

            try (PreparedStatement ps = c.prepareStatement(sql)) {

                ps.setString(1, cleanStatus);
                ps.setInt(2, requestId);

                if (ps.executeUpdate() == 0) {
                    throw new SQLException("Customer request not found.");
                }

                audit(
                        c,
                        "UPDATE_STATUS",
                        "customer_requests",
                        String.valueOf(requestId),
                        "Customer request status changed to " + cleanStatus
                );

                c.commit();

            } catch (Exception e) {

                c.rollback();

                if (e instanceof SQLException sqlException) {
                    throw sqlException;
                }

                if (e instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }

                throw new SQLException("Could not update customer request status.", e);

            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public void saveCustomerRequestNote(int requestId, String staffNote)
            throws SQLException {

        PermissionService.require(PermissionService.Permission.REQUESTS_WRITE);

        if (requestId <= 0) {
            throw new IllegalArgumentException("Invalid request ID.");
        }

        String cleanNote = staffNote == null ? "" : staffNote.trim();

        if (cleanNote.length() > 500) {
            throw new IllegalArgumentException(
                    "Staff note cannot exceed 500 characters."
            );
        }

        String sql = "UPDATE customer_requests SET staff_note = ? WHERE request_id = ?";

        try (Connection c = DBConnection.getConnection()) {

            c.setAutoCommit(false);

            try (PreparedStatement ps = c.prepareStatement(sql)) {

                ps.setString(1, cleanNote);
                ps.setInt(2, requestId);

                if (ps.executeUpdate() == 0) {
                    throw new SQLException("Customer request not found.");
                }

                audit(
                        c,
                        "UPDATE_NOTE",
                        "customer_requests",
                        String.valueOf(requestId),
                        "Staff note updated for customer request."
                );

                c.commit();

            } catch (Exception e) {

                c.rollback();

                if (e instanceof SQLException sqlException) {
                    throw sqlException;
                }

                if (e instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }

                throw new SQLException("Could not save customer request note.", e);

            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    // =========================================================
    // CUSTOMERS
    // =========================================================

    public List<CustomerRow> customers() throws SQLException {

        PermissionService.require(PermissionService.Permission.CUSTOMERS_READ);

        String sql = "SELECT cust_id,name,COALESCE(contact_no,'') AS contact_no," +
                "COALESCE(email,'') AS email,COALESCE(address,'') AS address " +
                "FROM customers ORDER BY cust_id DESC";

        List<CustomerRow> rows = new ArrayList<>();

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql);
             ResultSet r = p.executeQuery()) {

            while (r.next()) {

                rows.add(new CustomerRow(
                        r.getInt("cust_id"),
                        r.getString("name"),
                        r.getString("contact_no"),
                        r.getString("email"),
                        r.getString("address")
                ));
            }
        }

        return rows;
    }

    public CustomerDetails getCustomer(int id) throws SQLException {

        PermissionService.require(PermissionService.Permission.CUSTOMERS_READ);

        String sql = "SELECT cust_id,name,COALESCE(contact_no,'') AS contact_no," +
                "COALESCE(email,'') AS email,COALESCE(address,'') AS address " +
                "FROM customers WHERE cust_id=?";

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            p.setInt(1, id);

            try (ResultSet r = p.executeQuery()) {

                if (!r.next()) {
                    throw new SQLException("Customer #" + id + " was not found.");
                }

                return new CustomerDetails(
                        r.getInt("cust_id"),
                        r.getString("name"),
                        r.getString("contact_no"),
                        r.getString("email"),
                        r.getString("address")
                );
            }
        }
    }

    public void saveCustomer(
            Integer id,
            String name,
            String phone,
            String email,
            String address
    ) throws SQLException {

        PermissionService.require(PermissionService.Permission.CUSTOMERS_WRITE);

        String cleanName = blank(name);
        String cleanPhone = blank(phone);
        String cleanEmail = blank(email);
        String cleanAddress = blank(address);

        if (cleanName == null || cleanName.length() > 120) {
            throw new IllegalArgumentException("Customer name is required (maximum 120 characters).");
        }

        if (cleanPhone != null && cleanPhone.length() > 30) {
            throw new IllegalArgumentException("Phone number cannot exceed 30 characters.");
        }

        if (cleanEmail != null && cleanEmail.length() > 150) {
            throw new IllegalArgumentException("Email cannot exceed 150 characters.");
        }

        if (cleanAddress != null && cleanAddress.length() > 255) {
            throw new IllegalArgumentException("Address cannot exceed 255 characters.");
        }

        if (id != null && id <= 0) {
            throw new IllegalArgumentException("Customer ID must be a positive number.");
        }

        try (Connection c = DBConnection.getConnection()) {

            c.setAutoCommit(false);

            try {

                int customerId;

                if (id == null) {

                    try (PreparedStatement p = c.prepareStatement(
                            "INSERT INTO customers(name,contact_no,email,address) VALUES(?,?,?,?)",
                            Statement.RETURN_GENERATED_KEYS
                    )) {

                        p.setString(1, cleanName);
                        p.setString(2, cleanPhone);
                        p.setString(3, cleanEmail);
                        p.setString(4, cleanAddress);

                        if (p.executeUpdate() != 1) {
                            throw new SQLException("Customer was not inserted.");
                        }

                        try (ResultSet keys = p.getGeneratedKeys()) {

                            if (!keys.next()) {
                                throw new SQLException("Customer was saved but its ID could not be read.");
                            }

                            customerId = keys.getInt(1);
                        }
                    }

                } else {

                    try (PreparedStatement p = c.prepareStatement(
                            "UPDATE customers SET name=?,contact_no=?,email=?,address=? WHERE cust_id=?"
                    )) {

                        p.setString(1, cleanName);
                        p.setString(2, cleanPhone);
                        p.setString(3, cleanEmail);
                        p.setString(4, cleanAddress);
                        p.setInt(5, id);

                        if (p.executeUpdate() != 1) {
                            throw new SQLException(
                                    "Customer #" + id + " was not found; refresh the customer list and try again."
                            );
                        }

                        customerId = id;
                    }
                }

                audit(
                        c,
                        id == null ? "CREATE" : "UPDATE",
                        "customers",
                        String.valueOf(customerId),
                        "Customer saved: " + cleanName
                );

                c.commit();

            } catch (Exception e) {

                c.rollback();

                if (e instanceof SQLException sqlException) {
                    throw sqlException;
                }

                if (e instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }

                throw new SQLException("Could not save customer.", e);

            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public void deleteCustomer(int id) throws SQLException {

        PermissionService.require(PermissionService.Permission.CUSTOMERS_WRITE);

        try (Connection c = DBConnection.getConnection()) {

            try (PreparedStatement p = c.prepareStatement(
                    "DELETE FROM customers WHERE cust_id=?"
            )) {

                p.setInt(1, id);

                if (p.executeUpdate() != 1) {
                    throw new SQLException(
                            "Customer not found or already used by sales."
                    );
                }
            }

            try (PreparedStatement a = c.prepareStatement(
                    "INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)"
            )) {

                a.setInt(1, Session.current().id());
                a.setString(2, "DELETE");
                a.setString(3, "customers");
                a.setString(4, String.valueOf(id));
                a.setString(5, "Customer deleted");
                a.executeUpdate();
            }
        }
    }

    // =========================================================
    // SALES
    // =========================================================

    public List<RecentSale> recentSales() throws SQLException {

        PermissionService.require(PermissionService.Permission.SALES_READ);

        List<RecentSale> out = new ArrayList<>();

        String sql = "SELECT s.sale_id,s.invoice_number,s.sale_date,s.total_amount,s.status," +
                "COALESCE(c.name,'Walk-in customer') AS customer " +
                "FROM sales s LEFT JOIN customers c ON c.cust_id=s.cust_id " +
                "ORDER BY s.sale_date DESC LIMIT 8";

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql);
             ResultSet r = p.executeQuery()) {

            while (r.next()) {

                Timestamp ts = r.getTimestamp("sale_date");

                String date = ts == null ? ""
                        : ts.toLocalDateTime().format(
                        java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")
                );

                BigDecimal total = r.getBigDecimal("total_amount");

                out.add(new RecentSale(
                        "#" + r.getInt("sale_id"),
                        r.getString("invoice_number"),
                        date,
                        total == null ? "0.00" : total.toPlainString(),
                        r.getString("status"),
                        r.getString("customer")
                ));
            }
        }

        return out;
    }

    public List<Row> sales() throws SQLException {

        PermissionService.require(PermissionService.Permission.SALES_READ);

        return query(
                "SELECT s.sale_id,s.invoice_number,s.sale_date,s.total_amount,s.status," +
                        "COALESCE(c.name,'Walk-in'),COALESCE(s.delivery_status,'')," +
                        "COALESCE(s.delivery_address,''),COALESCE(s.delivery_contact_name,'')," +
                        "COALESCE(s.delivery_phone,'') " +
                        "FROM sales s LEFT JOIN customers c ON c.cust_id=s.cust_id " +
                        "ORDER BY s.sale_date DESC LIMIT 500",

                r -> new Row("#" + r.getInt(1) + " | " + r.getString(2) + " | " +
                        r.getTimestamp(3) + " | LKR " + r.getBigDecimal(4) + " | " +
                        r.getString(5) + " | " + r.getString(6) + " | Delivery: " +
                        r.getString(7) + " | " + r.getString(8) + " | " +
                        r.getString(9) + " | " + r.getString(10))
        );
    }

    // =========================================================
    // PURCHASE ORDERS
    // =========================================================

    public List<Row> purchaseOrders() throws SQLException {

        PermissionService.require(PermissionService.Permission.PURCHASES_WRITE);

        return query(
                "SELECT o.po_id,o.po_number,s.company_name,o.order_date,o.total_amount,o.status " +
                        "FROM purchase_orders o JOIN suppliers s ON s.sup_id=o.sup_id " +
                        "ORDER BY o.order_date DESC LIMIT 300",

                r -> new Row("#" + r.getInt(1) + " | " + r.getString(2) + " | " +
                        r.getString(3) + " | " + r.getDate(4) + " | LKR " +
                        r.getBigDecimal(5) + " | " + r.getString(6))
        );
    }

    public List<Row> purchaseLines(int poId) throws SQLException {

        PermissionService.require(PermissionService.Permission.PURCHASES_WRITE);

        return query(
                "SELECT d.po_detail_id,p.sku,p.name,d.qty,d.received_qty,d.unit_cost " +
                        "FROM purchase_order_details d JOIN products p ON p.product_id=d.product_id " +
                        "WHERE d.po_id=? ORDER BY d.po_detail_id",
                poId,

                r -> new Row("Line #" + r.getInt(1) + " | " + r.getString(2) + " | " +
                        r.getString(3) + " | ordered " + r.getInt(4) + " | received " +
                        r.getInt(5) + " | cost LKR " + r.getBigDecimal(6))
        );
    }


    public List<Row> purchaseLines(String poNumber) throws SQLException {

        PermissionService.require(PermissionService.Permission.PURCHASES_WRITE);

        if (poNumber == null || poNumber.isBlank()) {
            throw new IllegalArgumentException("Select a purchase order first.");
        }

        String sql =
                "SELECT d.po_detail_id,p.sku,p.name,d.qty,d.received_qty,d.unit_cost " +
                        "FROM purchase_order_details d " +
                        "JOIN products p ON p.product_id=d.product_id " +
                        "JOIN purchase_orders o ON o.po_id=d.po_id " +
                        "WHERE o.po_number=? " +
                        "ORDER BY d.po_detail_id";

        return query(
                sql,
                p -> p.setString(1, poNumber.trim()),
                r -> new Row("Line #" + r.getInt(1) + " | " + r.getString(2) + " | " +
                        r.getString(3) + " | ordered " + r.getInt(4) + " | received " +
                        r.getInt(5) + " | cost LKR " + r.getBigDecimal(6))
        );
    }


    // =========================================================
    // EXPENSES
    // =========================================================

    public void recordExpense(
            LocalDate date,
            String category,
            String description,
            BigDecimal amount
    ) throws SQLException {

        PermissionService.require(PermissionService.Permission.SETTINGS);

        if (date == null || category == null || category.isBlank()
                || description == null || description.isBlank()
                || amount == null || amount.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Enter date, category, description and a positive amount."
            );
        }

        try (Connection c = DBConnection.getConnection()) {

            try (PreparedStatement p = c.prepareStatement(
                    "INSERT INTO expenses(expense_date,category,description,amount,recorded_by) VALUES(?,?,?,?,?)"
            )) {

                p.setDate(1, java.sql.Date.valueOf(date));
                p.setString(2, category.trim());
                p.setString(3, description.trim());
                p.setBigDecimal(4, amount);
                p.setInt(5, Session.current().id());
                p.executeUpdate();
            }

            try (PreparedStatement a = c.prepareStatement(
                    "INSERT INTO audit_logs(user_id,action,table_name,description) VALUES(?,?,?,?)"
            )) {

                a.setInt(1, Session.current().id());
                a.setString(2, "CREATE");
                a.setString(3, "expenses");
                a.setString(4, "Expense recorded: " + category + " LKR " + amount);
                a.executeUpdate();
            }
        }
    }

    public List<Row> expenses(LocalDate from, LocalDate to) throws SQLException {

        PermissionService.require(PermissionService.Permission.REPORTS_READ);

        if (from == null || to == null || from.isAfter(to)) {
            throw new IllegalArgumentException("A valid expense date range is required.");
        }

        return query(
                "SELECT expense_id,expense_date,category,description,amount " +
                        "FROM expenses WHERE expense_date BETWEEN ? AND ? ORDER BY expense_date DESC",

                p -> {
                    p.setDate(1, java.sql.Date.valueOf(from));
                    p.setDate(2, java.sql.Date.valueOf(to));
                },

                r -> new Row("#" + r.getLong(1) + " | " + r.getDate(2) + " | " +
                        r.getString(3) + " | " + r.getString(4) + " | LKR " +
                        r.getBigDecimal(5))
        );
    }

    // =========================================================
    // AUDIT LOGS
    // =========================================================

    public List<Row> audit() throws SQLException {

        PermissionService.require(PermissionService.Permission.AUDIT_READ);

        return query(
                "SELECT a.audit_id,COALESCE(u.username,'system'),a.action," +
                        "COALESCE(a.table_name,''),COALESCE(a.record_id,'')," +
                        "COALESCE(a.description,''),a.created_at " +
                        "FROM audit_logs a LEFT JOIN users u ON u.user_id=a.user_id " +
                        "ORDER BY a.created_at DESC LIMIT 500",

                r -> new Row("#" + r.getLong(1) + " | " + r.getTimestamp(7) +
                        " | " + r.getString(2) + " | " + r.getString(3) +
                        " | " + r.getString(4) + " #" + r.getString(5) +
                        " | " + r.getString(6))
        );
    }

    // =========================================================
    // PAYMENT RECONCILIATION
    // =========================================================

    public List<Row> reconciliation() throws SQLException {

        PermissionService.require(PermissionService.Permission.REPORTS_READ);

        return query(
                "SELECT sale_id,invoice_number,total_amount,paid_amount,refunded_amount,net_paid,status " +
                        "FROM v_payment_reconciliation ORDER BY sale_id DESC LIMIT 500",

                r -> new Row("Sale #" + r.getInt(1) + " | " + r.getString(2) +
                        " | total LKR " + r.getBigDecimal(3) +
                        " | paid LKR " + r.getBigDecimal(4) +
                        " | refunded LKR " + r.getBigDecimal(5) +
                        " | net LKR " + r.getBigDecimal(6) +
                        " | " + r.getString(7))
        );
    }

    // =========================================================
    // DASHBOARD CHART DATA
    // =========================================================

    public Map<String, BigDecimal> monthlySales() throws SQLException {

        PermissionService.require(PermissionService.Permission.DASHBOARD);

        String[] months = {
                "Jan", "Feb", "Mar", "Apr", "May", "Jun",
                "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        };

        Map<String, BigDecimal> result = new LinkedHashMap<>();

        for (String month : months) {
            result.put(month, BigDecimal.ZERO);
        }

        String sql = "SELECT MONTH(s.sale_date) AS month_no, " +
                "COALESCE(SUM(s.total_amount-COALESCE((" +
                "SELECT SUM(r.amount) FROM refunds r " +
                "WHERE r.sale_id=s.sale_id AND r.status='COMPLETED'),0)),0) AS total " +
                "FROM sales s WHERE YEAR(s.sale_date)=YEAR(CURDATE()) " +
                "AND s.status IN ('PAID','PARTIAL','REFUNDED') " +
                "GROUP BY MONTH(s.sale_date) ORDER BY MONTH(s.sale_date)";

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql);
             ResultSet r = p.executeQuery()) {

            while (r.next()) {

                int monthNumber = r.getInt("month_no");

                if (monthNumber >= 1 && monthNumber <= 12) {

                    BigDecimal total = r.getBigDecimal("total");

                    result.put(
                            months[monthNumber - 1],
                            total == null ? BigDecimal.ZERO : total
                    );
                }
            }
        }

        return result;
    }

    public Map<String, Integer> stockByCategory() throws SQLException {

        PermissionService.require(PermissionService.Permission.DASHBOARD);

        Map<String, Integer> result = new LinkedHashMap<>();

        String sql = "SELECT c.name, COALESCE(SUM(p.qty_on_hand),0) AS units " +
                "FROM categories c LEFT JOIN products p " +
                "ON p.category_id=c.category_id AND p.status='ACTIVE' " +
                "WHERE c.status='ACTIVE' GROUP BY c.category_id,c.name " +
                "ORDER BY units DESC,c.name";

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql);
             ResultSet r = p.executeQuery()) {

            while (r.next()) {
                result.put(r.getString("name"), r.getInt("units"));
            }
        }

        return result;
    }

    // =========================================================
    // COMMON DATABASE HELPERS
    // =========================================================

    private interface Mapper {
        Row map(ResultSet r) throws SQLException;
    }

    private interface Binder {
        void bind(PreparedStatement p) throws SQLException;
    }

    private List<Row> query(String sql, Mapper mapper) throws SQLException {
        return query(sql, p -> { }, mapper);
    }

    private List<Row> query(String sql, int id, Mapper mapper) throws SQLException {
        return query(sql, p -> p.setInt(1, id), mapper);
    }

    private List<Row> query(String sql, Binder binder, Mapper mapper) throws SQLException {

        List<Row> out = new ArrayList<>();

        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(sql)) {

            binder.bind(p);

            try (ResultSet r = p.executeQuery()) {

                while (r.next()) {
                    out.add(mapper.map(r));
                }
            }
        }

        return out;
    }

    private void audit(
            Connection c,
            String action,
            String table,
            String id,
            String description
    ) throws SQLException {

        try (PreparedStatement p = c.prepareStatement(
                "INSERT INTO audit_logs(user_id,action,table_name,record_id,description) VALUES(?,?,?,?,?)"
        )) {

            p.setInt(1, Session.current().id());
            p.setString(2, action);
            p.setString(3, table);
            p.setString(4, id);
            p.setString(5, description);
            p.executeUpdate();
        }
    }



    public int submitCustomerRequest(
            String title,
            String author,
            int qty
    ) throws SQLException {

        Session session = Session.current();

        if (session == null || !session.isCustomer()) {
            throw new SecurityException("Customer login required.");
        }

        if (title == null || title.isBlank() || title.trim().length() > 180) {
            throw new IllegalArgumentException("Enter a valid book title.");
        }

        if (author != null && author.trim().length() > 120) {
            throw new IllegalArgumentException("Author name is too long.");
        }

        if (qty < 1) {
            throw new IllegalArgumentException("Quantity must be at least 1.");
        }

        String sql = """
        INSERT INTO customer_requests
            (cust_id, requested_title, requested_author, qty)
        SELECT cust_id, ?, ?, ?
        FROM customers
        WHERE customer_account_id = ?
        """;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, title.trim());
            ps.setString(2, blank(author));
            ps.setInt(3, qty);
            ps.setInt(4, session.id());

            if (ps.executeUpdate() != 1) {
                throw new SQLException("Customer profile not found.");
            }

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }

            throw new SQLException("Could not retrieve request ID.");
        }
    }



    private String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
