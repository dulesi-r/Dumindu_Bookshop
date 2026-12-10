package lk.dumindu.bookshop.service;

import lk.dumindu.bookshop.config.AppConfig;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import javax.print.*;
import java.awt.*;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Sinhala-capable receipt rendering using Java2D complex-text shaping,
 * then raster PDF/ESC-POS output.
 */
public class ReceiptService {

    public record ReceiptLine(String name, int qty, BigDecimal unitPrice) {}

    private static final float MM_TO_PT = 72f / 25.4f;
    private static final String FONT_RESOURCE = "/fonts/NotoSansSinhala-Regular.ttf";

    private int paperWidthMm() {
        int mm = Integer.parseInt(AppConfig.get("receipt.paper.width.mm", "58"));

        if (mm < 48 || mm > 120) {
            throw new IllegalStateException(
                    "Receipt paper width must be between 48 and 120 mm."
            );
        }

        return mm;
    }

    private int printDots() {
        int dots = Integer.parseInt(AppConfig.get("receipt.thermal.dots", "384"));

        if (dots < 256 || dots > 832 || dots % 8 != 0) {
            throw new IllegalStateException(
                    "receipt.thermal.dots must be 256-832 and divisible by 8."
            );
        }

        return dots;
    }

    private Font receiptFont(float size) throws IOException {
        try (InputStream in =
                     ReceiptService.class.getResourceAsStream(FONT_RESOURCE)) {

            if (in == null) {
                throw new IOException(
                        "Packaged Sinhala font is missing: " + FONT_RESOURCE
                );
            }

            return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(size);

        } catch (java.awt.FontFormatException e) {
            throw new IOException("Packaged Sinhala font is invalid.", e);
        }
    }

    public Path createPdf(
            String invoice,
            List<ReceiptLine> lines,
            BigDecimal subtotal,
            BigDecimal discount,
            BigDecimal total
    ) throws IOException {

        int width = Math.max(
                320,
                Math.round(paperWidthMm() * 300f / 25.4f)
        );

        BufferedImage receipt = renderReceipt(
                width, 300, invoice, lines, subtotal, discount, total
        );

        Path dir = Path.of("receipts");
        Files.createDirectories(dir);

        Path out = dir.resolve(safeFileName(invoice) + ".pdf");

        float pageWidth = paperWidthMm() * MM_TO_PT;
        float pageHeight = receipt.getHeight() * 72f / 300f;

        try (PDDocument doc = new PDDocument()) {

            PDPage page = new PDPage(
                    new PDRectangle(pageWidth, pageHeight)
            );

            doc.addPage(page);

            PDImageXObject image =
                    LosslessFactory.createFromImage(doc, receipt);

            try (PDPageContentStream cs =
                         new PDPageContentStream(doc, page)) {

                cs.drawImage(image, 0, 0, pageWidth, pageHeight);
            }

            doc.save(out.toFile());
        }

        return out;
    }

    /**
     * Sends ESC/POS raster graphics.
     * Physical printer testing is still required.
     */
    public void printThermal(
            String invoice,
            List<ReceiptLine> lines,
            BigDecimal subtotal,
            BigDecimal discount,
            BigDecimal total
    ) throws PrintException {

        String requested =
                AppConfig.get("receipt.printer.name", "").trim();

        PrintService[] available =
                PrintServiceLookup.lookupPrintServices(
                        DocFlavor.BYTE_ARRAY.AUTOSENSE, null
                );

        PrintService selected = null;

        if (!requested.isEmpty()) {

            for (PrintService service : available) {
                if (service.getName().equalsIgnoreCase(requested)) {
                    selected = service;
                    break;
                }
            }

        } else if (available.length == 1) {
            selected = available[0];
        }

        if (selected == null) {
            throw new PrintException(
                    requested.isEmpty()
                            ? "No printer found or multiple printers are available. "
                            + "Set receipt.printer.name in db.properties."
                            : "Configured printer not found: " + requested
            );
        }

        try {

            int dots = printDots();

            BufferedImage image = renderReceipt(
                    dots,
                    Integer.parseInt(
                            AppConfig.get("receipt.thermal.dpi", "203")
                    ),
                    invoice,
                    lines,
                    subtotal,
                    discount,
                    total
            );

            byte[] raster = toEscPosRaster(image);

            selected.createPrintJob().print(
                    new SimpleDoc(
                            raster,
                            DocFlavor.BYTE_ARRAY.AUTOSENSE,
                            null
                    ),
                    null
            );

        } catch (IOException | RuntimeException e) {
            throw new PrintException(
                    "Could not render thermal receipt: " + e.getMessage()
            );
        }
    }

    private BufferedImage renderReceipt(
            int width,
            int dpi,
            String invoice,
            List<ReceiptLine> lines,
            BigDecimal subtotal,
            BigDecimal discount,
            BigDecimal total
    ) throws IOException {

        if (dpi < 150 || dpi > 600) {
            throw new IllegalArgumentException(
                    "Receipt DPI must be 150-600."
            );
        }

        int margin = Math.max(12, width / 24);
        int contentWidth = width - margin * 2;

        Font regular = receiptFont(Math.max(17f, width / 18f));
        Font small = receiptFont(Math.max(14f, width / 24f));
        Font bold = regular.deriveFont(Font.BOLD);

        BufferedImage measure = new BufferedImage(
                width, 64, BufferedImage.TYPE_INT_RGB
        );

        Graphics2D mg = measure.createGraphics();
        configure(mg);

        int lineHeight = Math.max(
                regular.getSize() + 8,
                mg.getFontMetrics(regular).getHeight() + 5
        );

        int smallHeight =
                mg.getFontMetrics(small).getHeight() + 5;

        int itemRows = 0;

        double approxCharsPerLine = Math.max(
                8.0,
                contentWidth / (small.getSize() * 0.72)
        );

        for (ReceiptLine item : lines) {

            int nameLength = item.name().codePointCount(
                    0, item.name().length()
            );

            itemRows += Math.max(
                    1,
                    (int) Math.ceil(nameLength / approxCharsPerLine)
            ) + 2;
        }

        /*
         * Allocate additional space so the receipt content
         * will not be clipped at the bottom.
         */
        int height =
                28
                        + lineHeight * 3
                        + smallHeight * 3
                        + (itemRows * smallHeight)
                        + lineHeight * 3
                        + 28
                        + Math.max(1200, width * 2);

        mg.dispose();

        BufferedImage image = new BufferedImage(
                width, height, BufferedImage.TYPE_INT_RGB
        );

        Graphics2D g = image.createGraphics();

        configure(g);

        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);

        g.setColor(Color.BLACK);

        int y = margin;

        y = drawCentered(
                g, bold, width, y,
                "DUMINDU BOOKSHOP", contentWidth
        ) + lineHeight;

        y = drawText(
                g, small, margin, y,
                "Invoice: " + invoice, contentWidth
        ) + smallHeight;

        y = drawText(
                g, small, margin, y,
                LocalDateTime.now().format(
                        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                ),
                contentWidth
        ) + smallHeight;

        y = drawText(
                g, small, margin, y,
                "--------------------------------",
                contentWidth
        ) + smallHeight / 2;

        for (ReceiptLine item : lines) {

            String label =
                    item.name() + "  x" + item.qty();

            y = drawText(
                    g, small, margin, y,
                    label, contentWidth
            ) + 2;

            String amount =
                    "LKR " + item.unitPrice()
                            .multiply(BigDecimal.valueOf(item.qty()))
                            .toPlainString();

            y = drawText(
                    g, small, margin, y,
                    amount, contentWidth
            ) + smallHeight / 2;
        }

        y += 4;

        y = drawText(
                g, small, margin, y,
                "--------------------------------",
                contentWidth
        ) + smallHeight / 2;

        y = drawText(
                g, small, margin, y,
                "Subtotal: LKR " + subtotal.toPlainString(),
                contentWidth
        ) + smallHeight / 2;

        y = drawText(
                g, small, margin, y,
                "Discount: LKR " + discount.toPlainString(),
                contentWidth
        ) + smallHeight / 2;

        /*
         * TOTAL line
         */
        y = drawText(
                g, bold, margin, y,
                "TOTAL: LKR " + total.toPlainString(),
                contentWidth
        ) + lineHeight;

        /*
         * Thank-you message below TOTAL
         */
        y = drawCentered(
                g, small, width, y,
                "Thank you for shopping!",
                contentWidth
        );

        g.dispose();

        /*
         * IMPORTANT FIX:
         * Keep extra bottom space after the final text.
         * This prevents the TOTAL and thank-you message
         * from being cut off in the generated PDF.
         */
        int finalHeight = Math.min(
                height,
                y + (lineHeight * 3) + margin
        );

        finalHeight = Math.max(1, finalHeight);

        BufferedImage cropped = image.getSubimage(
                0, 0, width, finalHeight
        );

        BufferedImage mono = new BufferedImage(
                width,
                cropped.getHeight(),
                BufferedImage.TYPE_BYTE_BINARY
        );

        Graphics2D mg2 = mono.createGraphics();
        mg2.drawImage(cropped, 0, 0, null);
        mg2.dispose();

        return mono;
    }

    private static void configure(Graphics2D g) {

        g.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON
        );

        g.setRenderingHint(
                RenderingHints.KEY_FRACTIONALMETRICS,
                RenderingHints.VALUE_FRACTIONALMETRICS_ON
        );

        g.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON
        );
    }

    private static java.text.AttributedString attributedText(
            String text,
            Font primary
    ) {

        java.text.AttributedString attributed =
                new java.text.AttributedString(text);

        Font fallback = new Font(
                Font.SANS_SERIF,
                primary.getStyle(),
                primary.getSize()
        );

        int runStart = 0;
        Font runFont = null;

        for (int offset = 0; offset < text.length();) {

            int cp = text.codePointAt(offset);
            int next = offset + Character.charCount(cp);

            Font selected =
                    primary.canDisplay(cp) ? primary : fallback;

            if (runFont != null && !runFont.equals(selected)) {

                attributed.addAttribute(
                        java.awt.font.TextAttribute.FONT,
                        runFont,
                        runStart,
                        offset
                );

                runStart = offset;
            }

            runFont = selected;
            offset = next;
        }

        if (runFont != null && runStart < text.length()) {

            attributed.addAttribute(
                    java.awt.font.TextAttribute.FONT,
                    runFont,
                    runStart,
                    text.length()
            );
        }

        return attributed;
    }

    private static int drawCentered(
            Graphics2D g,
            Font f,
            int width,
            int y,
            String text,
            int maxWidth
    ) {

        TextLayout layout = new TextLayout(
                attributedText(text, f).getIterator(),
                g.getFontRenderContext()
        );

        int x = Math.max(
                4,
                Math.round((width - layout.getAdvance()) / 2)
        );

        int yy = y + Math.round(layout.getAscent());

        layout.draw(g, x, yy);

        return yy + Math.round(
                layout.getDescent() + layout.getLeading()
        );
    }

    private static int drawText(
            Graphics2D g,
            Font f,
            int x,
            int y,
            String text,
            int maxWidth
    ) {

        java.text.AttributedCharacterIterator iterator =
                attributedText(text, f).getIterator();

        java.awt.font.LineBreakMeasurer measurer =
                new java.awt.font.LineBreakMeasurer(
                        iterator,
                        g.getFontRenderContext()
                );

        int yy = y;

        while (measurer.getPosition() < iterator.getEndIndex()) {

            TextLayout layout = measurer.nextLayout(maxWidth);

            if (layout == null) {
                break;
            }

            yy += Math.round(layout.getAscent());

            layout.draw(g, x, yy);

            yy += Math.round(
                    layout.getDescent() + layout.getLeading()
            );
        }

        return yy;
    }

    private static byte[] toEscPosRaster(
            BufferedImage image
    ) throws IOException {

        int width = image.getWidth();
        int height = image.getHeight();

        int bytesPerRow = (width + 7) / 8;

        ByteArrayOutputStream out = new ByteArrayOutputStream();

        out.write(new byte[]{0x1B, 0x40});

        out.write(new byte[]{
                0x1D, 0x76, 0x30, 0x00,
                (byte) (bytesPerRow & 255),
                (byte) ((bytesPerRow >> 8) & 255),
                (byte) (height & 255),
                (byte) ((height >> 8) & 255)
        });

        for (int y = 0; y < height; y++) {

            for (int bx = 0; bx < bytesPerRow; bx++) {

                int value = 0;

                for (int bit = 0; bit < 8; bit++) {

                    int x = bx * 8 + bit;

                    if (x < width
                            && (image.getRGB(x, y) & 0xFFFFFF) == 0) {

                        value |= (0x80 >> bit);
                    }
                }

                out.write(value);
            }
        }

        out.write(new byte[]{
                0x0A, 0x0A, 0x0A,
                0x1D, 0x56, 0x00
        });

        return out.toByteArray();
    }

    private static String safeFileName(String s) {
        return s.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
