package pdfutil;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Random;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProtectAndStampTest {
    private static byte[] pages(int count) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            for (int i = 1; i <= count; i++) {
                PDPage page = new PDPage(new PDRectangle(400, 600));
                doc.addPage(page);
                try (PDPageContentStream s = new PDPageContentStream(doc, page)) {
                    s.beginText(); s.setFont(PDType1Font.HELVETICA, 14); s.newLineAtOffset(20, 570);
                    s.showText("page " + i); s.endText();
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }
    private static byte[] picture(int w, int h, boolean noise, Color color) throws IOException {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(1);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
            image.setRGB(x, y, noise ? random.nextInt(0xffffff) : color.getRGB());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
    private static BufferedImage render(byte[] pdf, int page) throws IOException {
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(pdf);
            return ImageIO.read(new ByteArrayInputStream(engine.png(page, 0, 600)));
        }
    }
    private static boolean red(BufferedImage image, double x, double y) {
        Color c = new Color(image.getRGB((int) (x * image.getWidth()), (int) (y * image.getHeight())));
        return c.getRed() > 200 && c.getGreen() < 80;
    }

    @Test public void passwordIsSetAndRemoved() throws Exception {
        byte[] locked;
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(pages(2));
            assertThrows(IOException.class, () -> engine.process("protect", "", 0, "", "abc", null));
            locked = engine.process("protect", "", 0, "", "pass1234", null);
        }
        try (PdfEngine engine = new PdfEngine()) {
            assertThrows(PdfEngine.PasswordRequired.class, () -> engine.add(locked));
            assertThrows(PdfEngine.PasswordRequired.class, () -> engine.add(locked, "wrong"));
            assertEquals(2, engine.add(locked, "pass1234"));
            try (PDDocument out = PDDocument.load(engine.export("", 0, false))) {
                assertFalse(out.isEncrypted());
                assertTrue(new PDFTextStripper().getText(out).contains("page 2"));
            }
        }
    }

    @Test public void authorRestrictionsNeedTheOwnerPassword() throws Exception {
        byte[] restricted;
        try (PDDocument doc = PDDocument.load(pages(1))) {
            AccessPermission permission = new AccessPermission();
            permission.setCanModify(false);
            StandardProtectionPolicy policy = new StandardProtectionPolicy("owner99", "", permission);
            policy.setEncryptionKeyLength(256);
            doc.protect(policy);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            restricted = out.toByteArray();
        }
        try (PdfEngine engine = new PdfEngine()) {
            assertThrows(PdfEngine.PasswordRequired.class, () -> engine.add(restricted));
            assertEquals(1, engine.add(restricted, "owner99"));
        }
    }

    @Test public void compressShrinksLargeImagesOnly() throws Exception {
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(picture(2000, 1500, true, null));
            int plain = engine.export("", 0, false).length;
            byte[] small = engine.process("compress", "", 0, "", "small", null);
            assertTrue(small.length + " of " + plain, small.length < plain / 4);
            try (PDDocument out = PDDocument.load(small)) { assertEquals(1, out.getNumberOfPages()); }
        }
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(pages(2));
            assertEquals(engine.export("", 0, false).length,
                    engine.process("compress", "", 0, "", "medium", null).length, 64);
        }
    }

    @Test public void stampLandsInTheChosenPlaceOnChosenPages() throws Exception {
        for (int angle : new int[]{0, 90, 180, 270}) try (PdfEngine engine = new PdfEngine()) {
            engine.add(pages(3));
            engine.setStamp(picture(80, 40, false, Color.RED));
            byte[] out = engine.process("sign", "", angle, "0.6,0.7,0.9,0.85", "2", null);
            try (PDDocument doc = PDDocument.load(out)) { assertEquals(3, doc.getNumberOfPages()); }
            assertTrue("angle " + angle, red(render(out, 2), .75, .775));
            assertFalse(red(render(out, 2), .25, .25));
            assertFalse(red(render(out, 1), .75, .775));
        }
    }

    @Test public void watermarkCoversEveryPage() throws Exception {
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(pages(2));
            byte[] text = engine.process("watermark", "", 90, "0.3", "대외비", null);
            try (PDDocument out = PDDocument.load(text)) {
                // diagonal text is extracted one glyph per line
                String found = new PDFTextStripper().getText(out).replaceAll("\\s", "");
                assertEquals(2, found.split("대외비", -1).length - 1);
            }
            engine.setStamp(picture(100, 100, false, Color.RED));
            byte[] image = engine.process("watermark", "", 0, "0.5", "", null);
            Color middle = new Color(render(image, 2).getRGB(200, 300));
            assertEquals(255, middle.getRed(), 3);
            assertEquals(128, middle.getGreen(), 6);
        }
    }
}
