package pdfutil;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.regex.*;
import javax.imageio.ImageIO;
import org.apache.pdfbox.cos.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.junit.Test;
import static org.junit.Assert.*;

public class RegressionTest {
    /** Every page links to the next one, the last back to the first. */
    private static byte[] linked(int count) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            for (int i = 1; i <= count; i++) {
                PDPage page = new PDPage(new PDRectangle(400, 600));
                doc.addPage(page);
                try (PDPageContentStream s = new PDPageContentStream(doc, page)) {
                    s.beginText(); s.setFont(PDType1Font.HELVETICA, 20); s.newLineAtOffset(40, 500);
                    s.showText("SECRET-" + i + "-END"); s.endText();
                }
            }
            for (int i = 0; i < count; i++) {
                PDAnnotationLink link = new PDAnnotationLink();
                link.setRectangle(new PDRectangle(10, 10, 50, 50));
                PDPageFitDestination target = new PDPageFitDestination();
                target.setPage(doc.getPage((i + 1) % count));
                link.setDestination(target);
                link.setPage(doc.getPage(i));
                doc.getPage(i).getAnnotations().add(link);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static String stored(PDDocument doc) throws IOException {
        StringBuilder found = new StringBuilder();
        int pages = 0;
        for (COSObject object : doc.getDocument().getObjects()) {
            COSBase base = object.getObject();
            if (base instanceof COSStream) try (InputStream in = ((COSStream) base).createInputStream()) {
                Matcher m = Pattern.compile("SECRET-\\d+-END").matcher(new String(in.readAllBytes(), "ISO-8859-1"));
                while (m.find()) found.append(m.group()).append(' ');
            }
            if (base instanceof COSDictionary
                    && COSName.PAGE.equals(((COSDictionary) base).getCOSName(COSName.TYPE))) pages++;
        }
        return pages + " " + found.toString().trim();
    }

    @Test public void excludedPagesAreNotStored() throws Exception {
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(linked(5));
            try (PDDocument out = PDDocument.load(engine.export("2", 0, false))) {
                assertEquals("1 SECRET-2-END", stored(out));
            }
            // the sources must stay untouched for the next export
            try (PDDocument out = PDDocument.load(engine.export("", 0, false))) {
                assertEquals(5, out.getNumberOfPages());
                for (int i = 0; i < 5; i++) {
                    PDAnnotationLink link = (PDAnnotationLink) out.getPage(i).getAnnotations().get(0);
                    PDPageDestination target = (PDPageDestination) link.getDestination();
                    assertEquals((i + 1) % 5, out.getPages().indexOf(target.getPage()));
                }
            }
        }
    }

    @Test public void repeatedPagesGetSeparateAnnotations() throws Exception {
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(linked(2));
            byte[] data = engine.process("note", "1,1", 0, "0.1,0.1,0.2,0.2", "note", null);
            try (PDDocument out = PDDocument.load(data)) {
                assertEquals(2, out.getPage(0).getAnnotations().size());
                assertEquals(2, out.getPage(1).getAnnotations().size());
            }
        }
    }

    @Test public void photoOrientationIsApplied() throws Exception {
        BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(java.awt.Color.RED); g.fillRect(0, 0, 20, 20);
        g.setColor(java.awt.Color.BLUE); g.fillRect(20, 0, 20, 20);
        g.dispose();
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", plain);
        byte[] jpeg = plain.toByteArray();
        int app0 = 4 + ((jpeg[4] & 255) << 8 | (jpeg[5] & 255));
        for (int orientation : new int[]{3, 6, 8}) {
            byte[] exif = {(byte) 0xff, (byte) 0xe1, 0, 34, 'E', 'x', 'i', 'f', 0, 0, 'M', 'M', 0, 42, 0, 0, 0, 8,
                    0, 1, 1, 18, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0};
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(jpeg, 0, app0); out.write(exif); out.write(jpeg, app0, jpeg.length - app0);
            try (PdfEngine engine = new PdfEngine()) {
                engine.add(out.toByteArray());
                BufferedImage page = ImageIO.read(new ByteArrayInputStream(engine.png(1, 0, 400)));
                int w = page.getWidth(), h = page.getHeight();
                assertEquals(orientation != 3, h > w);
                // red is stored on the left: 3 moves it right, 6 to the top, 8 to the bottom
                int x = orientation == 3 ? w * 3 / 4 : w / 2;
                int y = orientation == 6 ? h / 4 : orientation == 8 ? h * 3 / 4 : h / 2;
                java.awt.Color seen = new java.awt.Color(page.getRGB(x, y));
                assertTrue("orientation " + orientation, seen.getRed() > 200 && seen.getBlue() < 60);
            }
        }
    }

    @Test public void formStaysUprightOnRotatedPages() throws Exception {
        for (int angle : new int[]{0, 90, 180, 270}) {
            try (PdfEngine engine = new PdfEngine()) {
                engine.add(linked(1));
                byte[] data = engine.process("form", "", angle, "0.1,0.4,0.9,0.5", "value", null);
                try (PDDocument out = PDDocument.load(data)) {
                    PDAnnotationWidget widget = (PDAnnotationWidget) out.getPage(0).getAnnotations().get(1);
                    assertEquals(angle, widget.getCOSObject().getCOSDictionary(COSName.getPDFName("MK"))
                            .getInt(COSName.R));
                    PDRectangle box = widget.getNormalAppearanceStream().getBBox();
                    assertTrue("angle " + angle, box.getWidth() > box.getHeight() * 4);
                }
            }
        }
    }
}
