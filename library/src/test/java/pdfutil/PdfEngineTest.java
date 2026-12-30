package pdfutil;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public class PdfEngineTest {
    static byte[] sample(int... widths) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            for (int w : widths) doc.addPage(new PDPage(new PDRectangle(w, 400)));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }
    @Test public void ranges() {
        assertEquals(Arrays.asList(1,2,3), PdfEngine.select("",3));
        assertEquals(Arrays.asList(3,2,1,2), PdfEngine.select("3-1, 2",3));
        for (String s : new String[]{"0","4","1,","1-","1--2","x"})
            assertThrows(IllegalArgumentException.class, () -> PdfEngine.select(s,3));
    }
    @Test public void mergeRotateAndRepeat() throws Exception {
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(sample(100,200));
            engine.add(sample(300));
            try (PDDocument out = PDDocument.load(engine.export("3,1,3",270,false))) {
                assertEquals(3, out.getNumberOfPages());
                for (int i=0;i<3;i++) {
                    assertEquals(i==1?100:300, out.getPage(i).getMediaBox().getWidth(),0);
                    assertEquals(270,out.getPage(i).getRotation());
                }
            }
            try (PDDocument out = PDDocument.load(engine.export("1",0,false))) {
                assertEquals(0,out.getPage(0).getRotation());
            }
        }
    }
    @Test public void split() throws Exception {
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(sample(120,140));
            ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(engine.export("2-1",90,true)));
            for (int w : new int[]{140,120}) {
                assertNotNull(in.getNextEntry());
                try (PDDocument d = PDDocument.load(in.readAllBytes())) {
                    assertEquals(1,d.getNumberOfPages());
                    assertEquals(w,d.getPage(0).getMediaBox().getWidth(),0);
                }
            }
            assertNull(in.getNextEntry());
        }
    }
    @Test public void images() throws Exception {
        try (PdfEngine engine = new PdfEngine()) {
            for (String type : new String[]{"png","jpg"}) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                ImageIO.write(new BufferedImage(60,40,BufferedImage.TYPE_INT_RGB),type,b);
                engine.add(b.toByteArray());
            }
            try (PDDocument d = PDDocument.load(engine.export("",0,false))) {
                assertEquals(2,d.getNumberOfPages());
                assertTrue(d.getPage(1).getResources().getXObjectNames().iterator().hasNext());
            }
        }
    }

    @Test public void sourceOrderAndPreview() throws Exception {
        try (PdfEngine engine = new PdfEngine()) {
            engine.add(sample(100,200));
            engine.add(sample(300));
            engine.swap(0,1);
            assertEquals(1,engine.sourceSize(0));
            engine.remove(1);
            assertEquals(1,engine.size());
            BufferedImage preview = ImageIO.read(new ByteArrayInputStream(engine.png(1,90,400)));
            assertEquals(400,preview.getWidth());
            assertEquals(300,preview.getHeight());
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(engine.images("",0)))) {
                assertEquals("page-0001.png",zip.getNextEntry().getName());
                assertEquals(2000,ImageIO.read(zip).getHeight());
            }
        }
    }
    @Test public void badInputDoesNotBreakSession() throws Exception {
        try(PdfEngine engine = new PdfEngine()) {
            engine.add(sample(100));
            assertThrows(IOException.class, () -> engine.add(new byte[]{1,2,3}));
            assertEquals(1,engine.size());
            assertThrows(IllegalArgumentException.class, () -> engine.export("1",17,false));
        }
    }
}
