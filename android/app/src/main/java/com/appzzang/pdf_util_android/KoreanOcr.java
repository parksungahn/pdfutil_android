package com.appzzang.pdf_util_android;

import android.graphics.*;
import java.io.IOException;
import java.util.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import pdfutil.PdfEngine;

final class KoreanOcr implements PdfEngine.Recognizer, AutoCloseable {
    private final TextRecognizer reader=TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());
    public List<String> lines(byte[] png) throws IOException {
        Bitmap bitmap=BitmapFactory.decodeByteArray(png,0,png.length);
        List<String> lines=new ArrayList<>();
        try {
            Text text=Tasks.await(reader.process(InputImage.fromBitmap(bitmap,0)));
            float w=bitmap.getWidth(),h=bitmap.getHeight();
            for(Text.TextBlock block:text.getTextBlocks()) for(Text.Line line:block.getLines()){
                Rect b=line.getBoundingBox();
                if(b==null || !b.intersect(0,0,(int)w,(int)h)) continue;
                lines.add(b.left/w+"\t"+b.top/h+"\t"+b.right/w+"\t"+b.bottom/h+"\t"+line.getText());
            }
            return lines;
        } catch(Exception e){throw new IOException("문자 인식을 완료하지 못했습니다.",e);}
        finally{bitmap.recycle();}
    }
    public void close(){reader.close();}
}
