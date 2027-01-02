package pdfutil;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.*;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;

public final class Platform {
    private static File cache;

    public static void init(Context context) {
        cache = context.getApplicationContext().getCacheDir();
        PDFBoxResourceLoader.init(context.getApplicationContext());
    }

    static void png(PDDocument doc, float scale, OutputStream out) throws IOException {
        File file = File.createTempFile("preview-", ".pdf", cache);
        try {
            doc.save(file);
            try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer renderer = new PdfRenderer(fd);
                 PdfRenderer.Page page = renderer.openPage(0)) {
                int w = Math.max(1, Math.round(page.getWidth()*scale));
                int h = Math.max(1, Math.round(page.getHeight()*scale));
                if (w > 4096 || h > 4096) throw new IOException("페이지 크기를 확인하세요.");
                Bitmap image = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                try {
                    image.eraseColor(Color.WHITE);
                    page.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    if (!image.compress(Bitmap.CompressFormat.PNG,100,out)) throw new IOException("PNG 변환 실패");
                } finally { image.recycle(); }
            }
        } finally { if (!file.delete()) file.deleteOnExit(); }
    }
    static byte[] toJpeg(byte[] png) throws IOException {
        Bitmap image=android.graphics.BitmapFactory.decodeByteArray(png,0,png.length);
        if(image==null) throw new IOException("이미지를 읽을 수 없습니다.");
        try {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            if(!image.compress(Bitmap.CompressFormat.JPEG,92,out)) throw new IOException("JPG 변환 실패");
            return out.toByteArray();
        } finally { image.recycle(); }
    }
    static Raster decode(byte[] data) throws IOException {
        Bitmap b=android.graphics.BitmapFactory.decodeByteArray(data,0,data.length);
        if(b==null) throw new IOException("이미지를 읽을 수 없습니다.");
        try {
            Raster r=new Raster(b.getWidth(),b.getHeight());
            b.getPixels(r.pixels,0,r.w,0,0,r.w,r.h);
            return r;
        } finally { b.recycle(); }
    }
    static byte[] jpeg(com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject image,int maxSide,float quality) throws IOException {
        Bitmap source=image.getImage();
        float scale=Math.min(1f,(float)maxSide/Math.max(source.getWidth(),source.getHeight()));
        Bitmap small=Bitmap.createScaledBitmap(source,Math.max(1,Math.round(source.getWidth()*scale)),
            Math.max(1,Math.round(source.getHeight()*scale)),true);
        try {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            if(!small.compress(Bitmap.CompressFormat.JPEG,Math.round(quality*100),out)) throw new IOException("이미지 압축 실패");
            return out.toByteArray();
        } finally {
            if(small!=source) small.recycle();
        }
    }
    static void closeParser(com.tom_roush.pdfbox.pdfparser.PDFStreamParser parser) { /* This port closes the stream during parse(). */ }
}
