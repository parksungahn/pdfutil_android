package pdfutil;

import java.io.*;
import java.util.Arrays;
import java.util.zip.DeflaterOutputStream;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/** Only visible pixels are carried into newly constructed, flattened documents. */
final class Raster {
    final int w,h;
    final int[] pixels;
    Raster(int width,int height) {
        w=width; h=height; pixels=new int[w*h];
    }
    void fill(float[] r,int color) {
        int left=(int)(r[0]*w),right=(int)Math.ceil(r[2]*w);
        for (int y=(int)(r[1]*h);y<(int)Math.ceil(r[3]*h);y++)
            Arrays.fill(pixels,y*w+left,y*w+right,color);
    }
    void diff(Raster prior) {
        for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
            int pos=y*w+x, a=pixels[pos];
            int b=prior==null ? 0 : prior.pixels[(y*prior.h/h)*prior.w+x*prior.w/w];
            int distance=Math.abs((a&255)-(b&255))+Math.abs(((a>>8)&255)-((b>>8)&255))
                +Math.abs(((a>>16)&255)-((b>>16)&255));
            if(prior==null) {
                int gray=(((a>>16)&255)+((a>>8)&255)+(a&255))/3;
                pixels[pos]=0xff000000 | (Math.min(255,gray+90)<<16) | ((gray*3/4)<<8) | (gray*3/4);
            } else if(distance>90) pixels[pos]=0xffed3355;
            else pixels[pos]=((a>>1)&0x7f7f7f)+0x808080;
        }
    }
    PDPage append(PDDocument doc,float width,float height) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DeflaterOutputStream stream=new DeflaterOutputStream(bytes)){
            byte[] row=new byte[3*w];
            for(int y=0;y<h;y++){
                for(int x=0;x<w;x++){
                    int p=pixels[y*w+x];
                    row[x*3]=(byte)(p>>16);row[x*3+1]=(byte)(p>>8);row[x*3+2]=(byte)p;
                }
                stream.write(row);
            }
        }
        PDPage page=new PDPage(new PDRectangle(width,height));
        doc.addPage(page);
        PDImageXObject img=new PDImageXObject(doc,new ByteArrayInputStream(bytes.toByteArray()),
            COSName.FLATE_DECODE,w,h,8,PDDeviceRGB.INSTANCE);
        try(PDPageContentStream stream=new PDPageContentStream(doc,page)){
            stream.drawImage(img,0,0,width,height);
        }
        return page;
    }
}
