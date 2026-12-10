
package lk.dumindu.bookshop.service;

import lk.dumindu.bookshop.config.DBConnection;

import net.sf.jasperreports.engine.JRResultSetDataSource;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

public class ReportService {

    private static final String REPORT_PATH =
            "/reports/sales-report.jrxml";

    private JasperReport compileSalesReport() throws Exception {

        try (InputStream input =
                     getClass().getResourceAsStream(REPORT_PATH)) {

            if (input == null) {
                throw new IllegalStateException(
                        "Sales report template not found: " + REPORT_PATH
                );
            }

            return JasperCompileManager.compileReport(input);
        }
    }

    public Path exportSalesReport(
            LocalDate fromDate,
            LocalDate toDate,
            Path outputFile
    ) throws Exception {

        if (fromDate == null || toDate == null) {
            throw new IllegalArgumentException(
                    "Please select both start and end dates."
            );
        }

        if (toDate.isBefore(fromDate)) {
            throw new IllegalArgumentException(
                    "End date cannot be before start date."
            );
        }

        if (outputFile == null) {
            throw new IllegalArgumentException(
                    "Output file path is required."
            );
        }

        JasperReport report = compileSalesReport();

        Map<String, Object> parameters = new HashMap<>();

        parameters.put(
                "REPORT_TITLE",
                "DUMINDU BOOKSHOP - SALES REPORT"
        );

        parameters.put("FROM_DATE", fromDate.toString());
        parameters.put("TO_DATE", toDate.toString());

        String sql = """
                SELECT
                    s.invoice_number AS invoiceNo,
                    DATE_FORMAT(s.sale_date, '%Y-%m-%d %H:%i') AS saleDate,
                    COALESCE(c.name, 'Walk-in Customer') AS customerName,
                    s.total_amount AS totalAmount,
                    s.status AS status
                FROM sales s
                LEFT JOIN customers c
                    ON c.cust_id = s.cust_id
                WHERE s.sale_date >= ?
                  AND s.sale_date < ?
                ORDER BY s.sale_date DESC
                """;

        Path absolutePath = outputFile.toAbsolutePath();
        Path parent = absolutePath.getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setDate(1, java.sql.Date.valueOf(fromDate));
            statement.setDate(2, java.sql.Date.valueOf(toDate.plusDays(1)));

            try (ResultSet resultSet = statement.executeQuery()) {

                JRResultSetDataSource dataSource =
                        new JRResultSetDataSource(resultSet);

                JasperPrint jasperPrint =
                        JasperFillManager.fillReport(
                                report,
                                parameters,
                                dataSource
                        );

                JasperExportManager.exportReportToPdfFile(
                        jasperPrint,
                        absolutePath.toString()
                );
            }
        }

        return absolutePath;
    }
}
