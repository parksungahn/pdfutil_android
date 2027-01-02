package com.appzzang.pdf_util_android;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.io.ByteArrayOutputStream;

/** Finger or pen drawing, exported as a tightly cropped transparent PNG. */
final class SignaturePad extends View {
    private final Path path=new Path();
    private final RectF bounds=new RectF();
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float x,y;
    private boolean drawn;

    SignaturePad(Context context){
        super(context);
        setBackgroundColor(Color.WHITE);
        setContentDescription("서명 그리는 곳");
        pen.setStyle(Paint.Style.STROKE); pen.setColor(0xff10182c);
        pen.setStrokeCap(Paint.Cap.ROUND); pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeWidth(3*getResources().getDisplayMetrics().density);
    }
    void clear(){path.reset();drawn=false;invalidate();}
    @Override protected void onDraw(Canvas canvas){canvas.drawPath(path,pen);}
    @Override public boolean onTouchEvent(MotionEvent e){
        getParent().requestDisallowInterceptTouchEvent(true);
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
            x=e.getX();y=e.getY();path.moveTo(x,y);path.lineTo(x+.1f,y);
        }else if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
            path.quadTo(x,y,(x+e.getX())/2,(y+e.getY())/2);
            x=e.getX();y=e.getY();
        }
        drawn=true; invalidate(); return true;
    }
    /** null when nothing was drawn. */
    byte[] png(){
        if(!drawn || getWidth()<1)return null;
        path.computeBounds(bounds,true);
        float margin=pen.getStrokeWidth()*2;
        bounds.inset(-margin,-margin);
        if(!bounds.intersect(0,0,getWidth(),getHeight()))return null;
        Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)bounds.width()),Math.max(1,(int)bounds.height()),Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        canvas.translate(-bounds.left,-bounds.top);
        canvas.drawPath(path,pen);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG,100,out);
        bitmap.recycle();
        return out.toByteArray();
    }
}
