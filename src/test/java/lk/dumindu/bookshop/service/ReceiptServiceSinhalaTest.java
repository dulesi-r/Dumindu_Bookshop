package lk.dumindu.bookshop.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.Loader;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ReceiptServiceSinhalaTest {
    @Test void createsSinhalaPdfWithoutRejectingSinhalaText() throws Exception {
        String invoice = "DB-SI-TEST-" + System.nanoTime();
        Path pdf = new ReceiptService().createPdf(invoice,
                List.of(new ReceiptService.ReceiptLine("සිංහල පොත් සහ ලිපිද්‍රව්‍ය", 2, new BigDecimal("125.00"))),
                new BigDecimal("250.00"), BigDecimal.ZERO, new BigDecimal("250.00"));
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            assertEquals(1, doc.getNumberOfPages());
            assertNotNull(doc.getPage(0).getResources());
            assertTrue(doc.getPage(0).getMediaBox().getWidth() > 0);
        } finally { Files.deleteIfExists(pdf); }
    }
}
