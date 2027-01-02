package com.appzzang.pdf_util_android;

import android.content.Context;
import android.graphics.*;
import android.view.*;

final class RegionView extends View {
    private final Bitmap page;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF frame=new RectF(), selection=new RectF();
    private float startX,startY;

    RegionView(Context context,Bitmap bitmap){
        super(context);page=bitmap;setBackgroundColor(0xffedf1f7);
        setContentDescription("시작점에서 끝점까지 드래그해 영역 선택");
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){selection.setEmpty();}
    @Override protected void onDraw(Canvas canvas){
        float w=getWidth(), h=getHeight(), scale=Math.min(w/page.getWidth(),h/page.getHeight());
        float dx=(w-page.getWidth()*scale)/2,dy=(h-page.getHeight()*scale)/2;
        frame.set(dx,dy,w-dx,h-dy);
        canvas.drawBitmap(page,null,frame,null);
        if(!selection.isEmpty()){
            brush.setColor(0x552266ff);brush.setStyle(Paint.Style.FILL);canvas.drawRect(selection,brush);
            brush.setColor(0xff2162df);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(4);
            canvas.drawRect(selection,brush);
        }
    }
    public boolean onTouchEvent(MotionEvent e){
        float x=Math.min(frame.right,Math.max(frame.left,e.getX()));
        float y=Math.min(frame.bottom,Math.max(frame.top,e.getY()));
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){startX=x;startY=y;}
        selection.set(Math.min(startX,x),Math.min(startY,y),Math.max(startX,x),Math.max(startY,y));
        invalidate();return true;
    }
    String value(){
        if(selection.width()<5 || selection.height()<5)return "";
        return (selection.left-frame.left)/frame.width()+","+(selection.top-frame.top)/frame.height()+","+
            (selection.right-frame.left)/frame.width()+","+(selection.bottom-frame.top)/frame.height();
    }
}
