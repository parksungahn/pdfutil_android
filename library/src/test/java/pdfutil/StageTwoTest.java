package pdfutil;

import static org.junit.Assert.*;
import org.junit.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.rendering.PDFRenderer;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class StageTwoTest {
    private final PdfEngine engine=new PdfEngine();
    static final String rect="0.1,0.1,0.8,0.2";
    @Before public void init() throws Exception { engine.add(PdfEngineTest.sample(300)); }
    @After public void done() throws Exception { engine.close(); }
    @Test public void textAndMask() throws Exception {
        byte[] original=engine.process("text","",0,rect,"비밀 123",null);
        try(PDDocument doc=PDDocument.load(original)){
            assertTrue(new PDFTextStripper().getText(doc).contains("비밀"));
        }
        engine.close(); engine.add(original);
        for(String op:new String[]{"redact","correct"}){
            try(PDDocument d=PDDocument.load(engine.process(op,"",0,rect,"수정",null))){
                String text=new PDFTextStripper().getText(d);
                assertFalse(text.contains("비밀"));
                assertEquals(op.equals("correct"),text.contains("수정"));
                if(op.equals("redact")) {
                    assertEquals(0,new PDFRenderer(d).renderImage(0).getRGB(60,60)&0xffffff);
                    assertTrue(d.getPage(0).getAnnotations().isEmpty());
                    assertTrue(text.trim().isEmpty());
                }
            }
        }
    }
    @Test public void annotationAndForm() throws Exception {
        for(String mode:new String[]{"note","highlight","form"}){
            try(PDDocument d=PDDocument.load(engine.process(mode,"",0,rect,"테스트",null))){
                assertEquals(1,d.getPage(0).getAnnotations().size());
                if(mode.equals("form"))assertEquals("테스트",d.getDocumentCatalog().getAcroForm().getField("Field1").getValueAsString());
            }
        }
    }
    @Test public void ocrLayer() throws Exception {
        try(PDDocument d=PDDocument.load(engine.process("ocr","",0,"","",png->Collections.singletonList("0.1\t0.1\t0.8\t0.2\t한글 ABC")))){
            assertTrue(new PDFTextStripper().getText(d).contains("한글 ABC"));
            assertEquals(0xffffff,new PDFRenderer(d).renderImage(0).getRGB(50,50)&0xffffff);
        }
    }
    @Test public void batchAndDiff() throws Exception {
        engine.add(engine.process("text","",0,rect,"TEST",null));
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(engine.process("batch","1",90,"","",null)))){
            for(int i=0;i<2;i++){
                assertNotNull(zip.getNextEntry());
                try(PDDocument d=PDDocument.load(zip.readAllBytes())) {assertEquals(90,d.getPage(0).getRotation());}
            }
        }
        try(PDDocument d=PDDocument.load(engine.process("compare","",0,"","",null))){
            java.awt.image.BufferedImage im=new PDFRenderer(d).renderImage(0);
            boolean red=false;
            for(int y=40;y<80;y++) for(int x=30;x<240;x++) {
                int rgb=im.getRGB(x,y);
                if(((rgb>>16)&255)>(rgb&255)+50) red=true;
            }
            assertTrue(red);
        }
    }
    @Test public void badRegion() {
        for(String bad:new String[]{"","0,0,0,0","0,0,2,2","NaN,0,.3,.3"})
            assertThrows(IllegalArgumentException.class,()->engine.process("redact","",0,bad,"",null));
    }

    @Test public void replaceAndClearNotes() throws Exception {
        try(PDDocument doc=new PDDocument()){
            PDPage page=new PDPage();doc.addPage(page);
            try(PDPageContentStream s=new PDPageContentStream(doc,page)){
                s.beginText();s.setFont(org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA,14);
                s.newLineAtOffset(40,300);s.showText("Before");s.endText();
            }
            ByteArrayOutputStream out=new ByteArrayOutputStream();doc.save(out);
            engine.close();engine.add(out.toByteArray());
        }
        try(PDDocument doc=PDDocument.load(engine.process("replace","",0,"Before","After",null))){
            assertEquals("After",new PDFTextStripper().getText(doc).trim());
        }
        byte[] note=engine.process("note","",0,rect,"메모",null);
        engine.close();engine.add(note);
        try(PDDocument doc=PDDocument.load(engine.process("clearNotes","",0,"","",null))){
            assertTrue(doc.getPage(0).getAnnotations().isEmpty());
            assertEquals("Before",new PDFTextStripper().getText(doc).trim());
        }
    }
}
