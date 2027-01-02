package pdfutil;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class SplitPlanTest {
    @Test public void fixedSizeKeepsRemainder(){
        assertEquals(List.of(List.of(1,2),List.of(3,4),List.of(5)),PdfEngine.splitPlan("",5,2));
        assertEquals(List.of(List.of(4,3,2),List.of(2)),PdfEngine.splitPlan("4-2,2",5,3));
    }
    @Test public void badRequests(){
        for(String s:new String[]{"","1,","6","1,,3"})
            assertThrows(IllegalArgumentException.class,()->PdfEngine.splitPlan(s,5,0));
        for(int n:new int[]{-1,10001})
            assertThrows(IllegalArgumentException.class,()->PdfEngine.splitPlan("1",5,n));
    }
    @Test public void customRangeZip() throws Exception {
        try(PdfEngine e=new PdfEngine()){
            e.add(PdfEngineTest.sample(100,200,300,400));
            try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(e.split("3-2,1,4-3",90,0)))){
                for(int[] expected:new int[][]{{300,200},{100},{400,300}}){
                    assertNotNull(zip.getNextEntry());
                    try(PDDocument d=PDDocument.load(zip.readAllBytes())){
                        assertEquals(expected.length,d.getNumberOfPages());
                        for(int i=0;i<expected.length;i++){
                            assertEquals(expected[i],d.getPage(i).getMediaBox().getWidth(),0);
                            assertEquals(90,d.getPage(i).getRotation());
                        }
                    }
                }
                assertNull(zip.getNextEntry());
            }
        }
    }
}
