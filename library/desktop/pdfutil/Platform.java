package pdfutil;

import java.io.*;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;

final class Platform {
    static void png(PDDocument doc, float scale, OutputStream out) throws IOException {
        ImageIO.write(new PDFRenderer(doc).renderImage(0,scale), "png", out);
    }
    static byte[] toJpeg(byte[] png) throws IOException {
        java.awt.image.BufferedImage source=ImageIO.read(new ByteArrayInputStream(png));
        java.awt.image.BufferedImage opaque=new java.awt.image.BufferedImage(
            source.getWidth(),source.getHeight(),java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g=opaque.createGraphics();
        g.drawImage(source,0,0,java.awt.Color.WHITE,null);
        g.dispose();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        if(!ImageIO.write(opaque,"jpg",out)) throw new IOException("JPG 변환 실패");
        return out.toByteArray();
    }
    static Raster decode(byte[] data) throws IOException {
        java.awt.image.BufferedImage img=ImageIO.read(new ByteArrayInputStream(data));
        Raster r=new Raster(img.getWidth(),img.getHeight());
        img.getRGB(0,0,r.w,r.h,r.pixels,0,r.w);
        return r;
    }
    /** Re-encodes an image as JPEG no larger than maxSide, keeping grey images grey. */
    static byte[] jpeg(org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject image,int maxSide,float quality) throws IOException {
        java.awt.image.BufferedImage source=image.getImage();
        double scale=Math.min(1,(double)maxSide/Math.max(source.getWidth(),source.getHeight()));
        int w=Math.max(1,(int)Math.round(source.getWidth()*scale)), h=Math.max(1,(int)Math.round(source.getHeight()*scale));
        boolean grey=image.getColorSpace().getNumberOfComponents()==1;
        java.awt.image.BufferedImage small=new java.awt.image.BufferedImage(w,h,grey
            ?java.awt.image.BufferedImage.TYPE_BYTE_GRAY:java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g=small.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source,0,0,w,h,null);
        g.dispose();
        javax.imageio.ImageWriter writer=ImageIO.getImageWritersByFormatName("jpg").next();
        javax.imageio.ImageWriteParam settings=writer.getDefaultWriteParam();
        settings.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
        settings.setCompressionQuality(quality);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(javax.imageio.stream.ImageOutputStream target=ImageIO.createImageOutputStream(out)){
            writer.setOutput(target);
            writer.write(null,new javax.imageio.IIOImage(small,null,null),settings);
        } finally { writer.dispose(); }
        return out.toByteArray();
    }
    static void closeParser(org.apache.pdfbox.pdfparser.PDFStreamParser parser) throws IOException { parser.close(); }
}
