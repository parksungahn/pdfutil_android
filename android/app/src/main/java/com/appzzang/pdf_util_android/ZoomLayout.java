package com.appzzang.pdf_util_android;

import android.content.Context;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.OverScroller;
import java.util.function.Consumer;

/**
 * Pinch and double-tap zoom for its single child. A ListView child keeps scrolling while zoomed.
 */
final class ZoomLayout extends FrameLayout {
    static final float MAX=4f;
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private final OverScroller fling;
    private final int slop;
    private float scale=1, downX, downY, remainder, lastX, lastY;
    private boolean dragging, pinched;
    private Consumer<Float> settled=level->{};
    private Runnable tapped;

    ZoomLayout(Context context){
        super(context);
        slop=ViewConfiguration.get(context).getScaledTouchSlop();
        fling=new OverScroller(context);
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector detector){
                zoomTo(scale*detector.getScaleFactor(),detector.getFocusX(),detector.getFocusY());
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector detector){settled.accept(scale);}
        });
        pinch.setQuickScaleEnabled(false);
        gestures=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDoubleTap(MotionEvent e){
                zoomTo(scale>1.05f?1:2.2f,e.getX(),e.getY());
                settled.accept(scale);
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                if(tapped!=null)tapped.run();
                return true;
            }
            @Override public boolean onFling(MotionEvent from,MotionEvent to,float vx,float vy){
                if(scale<=1 || pinched)return false;
                lastX=0; lastY=0;
                fling.fling(0,0,Math.round(vx),Math.round(vy),Integer.MIN_VALUE,Integer.MAX_VALUE,
                    Integer.MIN_VALUE,Integer.MAX_VALUE);
                postInvalidateOnAnimation();
                return true;
            }
        });
    }
    /** Called with the zoom level when a gesture ends, to redraw at that resolution. */
    void onSettled(Consumer<Float> listener){settled=listener;}
    void onTap(Runnable listener){tapped=listener;}
    float scale(){return scale;}

    /** Zooms keeping the point under (x,y) where it is. */
    void zoomTo(float level,float x,float y){
        if(getChildCount()==0)return;
        View child=getChildAt(0);
        float next=Math.max(1,Math.min(MAX,level));
        float contentX=(x-child.getTranslationX())/scale, contentY=(y-child.getTranslationY())/scale;
        scale=next;
        child.setPivotX(0); child.setPivotY(0);
        child.setScaleX(scale); child.setScaleY(scale);
        child.setTranslationX(within(x-contentX*scale,getWidth()));
        child.setTranslationY(within(y-contentY*scale,getHeight()));
    }
    private float within(float translation,int size){return Math.max(size*(1-scale),Math.min(0,translation));}

    /** Moves what is shown by a finger distance; a list scrolls before the picture itself moves. */
    private void pan(float dx,float dy){
        if(getChildCount()==0)return;
        View child=getChildAt(0);
        child.setTranslationX(within(child.getTranslationX()+dx,getWidth()));
        if(child instanceof ListView && child.canScrollVertically(dy<0?1:-1)){
            remainder+=-dy/scale;
            int step=(int)remainder;
            remainder-=step;
            if(step!=0)((ListView)child).scrollListBy(step);
        }else child.setTranslationY(within(child.getTranslationY()+dy,getHeight()));
    }
    @Override public void computeScroll(){
        if(!fling.computeScrollOffset())return;
        pan(fling.getCurrX()-lastX,fling.getCurrY()-lastY);
        lastX=fling.getCurrX(); lastY=fling.getCurrY();
        postInvalidateOnAnimation();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
            fling.forceFinished(true);
            dragging=false; pinched=false;
            downX=event.getX(); downY=event.getY();
        }
        if(event.getPointerCount()>1)pinched=true;
        pinch.onTouchEvent(event);
        gestures.onTouchEvent(event);
        return super.dispatchTouchEvent(event);
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent event){
        if(event.getPointerCount()>1)return true;
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){lastX=event.getX();lastY=event.getY();}
        if(scale>1 && event.getActionMasked()==MotionEvent.ACTION_MOVE
                && Math.hypot(event.getX()-downX,event.getY()-downY)>slop){
            lastX=event.getX(); lastY=event.getY();
            dragging=true;
            return true;
        }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_MOVE && scale>1){
            // After a pinch the remaining finger must not make the page jump.
            if(dragging && event.getPointerCount()==1)pan(event.getX()-lastX,event.getY()-lastY);
            dragging=event.getPointerCount()==1;
            lastX=event.getX(); lastY=event.getY();
        }
        return true;
    }
    // A second finger must still be able to start a pinch after the list has begun scrolling.
    @Override public void requestDisallowInterceptTouchEvent(boolean disallow){}
}
