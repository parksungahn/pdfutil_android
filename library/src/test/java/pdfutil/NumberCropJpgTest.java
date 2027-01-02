package pdfutil;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.zip.*;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.Test;
import static org.junit.Assert.*;

public class NumberCropJpgTest {
    private static PdfEngine engine(int count) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            for (int i = 0; i < count; i++) doc.addPage(new PDPage(new PDRectangle(400, 600)));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            PdfEngine engine = new PdfEngine();
            engine.add(out.toByteArray());
            return engine;
        }
    }
    @Test public void numbersFollowOutputOrderFromTheChosenStart() throws Exception {
        try (PdfEngine e = engine(3); PDDocument doc = PDDocument.load(e.process("number","3,1",90,"top-right","7",null))) {
            assertEquals(2, doc.getNumberOfPages());
            assertEquals("7\n8", new PDFTextStripper().getText(doc).trim().replace("\r",""));
        }
    }
    @Test(expected = IOException.class) public void rejectsUnknownPosition() throws Exception {
        try (PdfEngine e = engine(1)) { e.process("number","",0,"middle","1",null); }
    }
    @Test public void cropUsesThePageAsShown() throws Exception {
        try (PdfEngine e = engine(1); PDDocument doc = PDDocument.load(e.process("crop","",90,"0,0,0.5,1",null,null))) {
            // Shown 600x400 after rotating; the left half is 300x400 on screen.
            PDRectangle box = doc.getPage(0).getCropBox();
            assertEquals(400, box.getWidth(), .01);
            assertEquals(300, box.getHeight(), .01);
        }
    }
    @Test public void jpgExportHasOneJpegPerPage() throws Exception {
        try (PdfEngine e = engine(2);
             ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(e.images("",0,true)))) {
            int count = 0;
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                assertTrue(entry.getName().endsWith(".jpg"));
                byte[] data = zip.readAllBytes();
                assertEquals((byte) 0xff, data[0]); assertEquals((byte) 0xd8, data[1]);
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
                assertTrue((image.getRGB(10,10) & 0xff) > 240);
                count++;
            }
            assertEquals(2, count);
        }
    }
}
