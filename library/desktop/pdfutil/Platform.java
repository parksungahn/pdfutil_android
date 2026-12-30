package pdfutil;

import java.io.*;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;

final class Platform {
    static void png(PDDocument doc, float scale, OutputStream out) throws IOException {
        ImageIO.write(new PDFRenderer(doc).renderImage(0,scale), "png", out);
    }
    static Raster decode(byte[] data) throws IOException {
        java.awt.image.BufferedImage img=ImageIO.read(new ByteArrayInputStream(data));
        Raster r=new Raster(img.getWidth(),img.getHeight());
        img.getRGB(0,0,r.w,r.h,r.pixels,0,r.w);
        return r;
    }
    static void closeParser(org.apache.pdfbox.pdfparser.PDFStreamParser parser) throws IOException { parser.close(); }
}
