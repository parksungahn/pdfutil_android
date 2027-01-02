package com.appzzang.pdf_util_android;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

/** Full screen reader that renders pages as they scroll into view. */
final class PdfReader {
    /**
     * Takes ownership of file, a private copy that is deleted on close.
     * edit and share may be null.
     */
    static void show(Activity activity,String title,File file,Runnable edit,Runnable share) throws IOException {
        ParcelFileDescriptor fd=null;
        final PdfRenderer renderer;
        try{
            fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            renderer=new PdfRenderer(fd);
        }catch(IOException|SecurityException e){
            if(fd!=null)fd.close();
            file.delete();
            throw new IOException("이 PDF를 열 수 없습니다.",e);
        }
        float density=activity.getResources().getDisplayMetrics().density;
        int pad=Math.round(12*density), pages=renderer.getPageCount();
        ExecutorService worker=Executors.newSingleThreadExecutor(); // PdfRenderer is single threaded.

        LinearLayout root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xffdfe4ec);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()); return i;
        });
        LinearLayout bar=new LinearLayout(activity);
        bar.setBackgroundColor(Color.WHITE);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView close=label(activity,"닫기",pad), name=label(activity,title+"  ·  "+pages+"쪽",pad),
            zoom=label(activity,"확대",pad);
        name.setSingleLine();
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        name.setTextColor(0xff18253a);
        bar.addView(close);
        bar.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        bar.addView(zoom);
        root.addView(bar);

        ListView list=new ListView(activity);
        list.setDividerHeight(pad/2);
        ZoomLayout zoomable=new ZoomLayout(activity);
        zoomable.addView(list,new FrameLayout.LayoutParams(-1,-1));
        root.addView(zoomable,new LinearLayout.LayoutParams(-1,0,1));
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return pages;}
            public Object getItem(int position){return position;}
            public long getItemId(int position){return position;}
            public View getView(int position,View old,ViewGroup parent){
                ImageView view=old==null?new ImageView(activity):(ImageView)old;
                view.setAdjustViewBounds(true);
                view.setMinimumHeight(Math.round(320*density));
                view.setContentDescription((position+1)+"쪽");
                // Keep the old picture while the same page is redrawn sharper.
                if(!Integer.valueOf(position).equals(view.getTag()))view.setImageDrawable(null);
                view.setTag(position);
                int width=Math.min(2400,Math.round(Math.max(parent.getWidth(),
                    activity.getResources().getDisplayMetrics().widthPixels)*zoomable.scale()));
                worker.execute(()->{
                    if(!Integer.valueOf(position).equals(view.getTag()))return;
                    try(PdfRenderer.Page page=renderer.openPage(position)){
                        float scale=Math.min((float)width/page.getWidth(),4096f/page.getHeight());
                        Bitmap bitmap=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*scale)),
                            Math.max(1,Math.round(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                        bitmap.eraseColor(Color.WHITE);
                        page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        view.post(()->{if(Integer.valueOf(position).equals(view.getTag()))view.setImageBitmap(bitmap);});
                    }catch(RuntimeException|OutOfMemoryError e){
                        view.post(()->Toast.makeText(activity,(position+1)+"쪽을 표시하지 못했습니다.",Toast.LENGTH_SHORT).show());
                    }
                });
                return view;
            }
        });

        Dialog dialog=new Dialog(activity,android.R.style.Theme_Material_Light_NoActionBar);
        dialog.setContentView(root);
        // Current page, and a tap to jump elsewhere.
        TextView where=label(activity,"1 / "+pages,pad);
        where.setGravity(Gravity.CENTER);
        where.setOnClickListener(v->{
            EditText number=new EditText(activity);
            number.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); number.setHint("1 ~ "+pages);
            new android.app.AlertDialog.Builder(activity).setTitle("쪽 이동").setView(number)
                .setPositiveButton("이동",(d,id)->{
                    try{list.setSelection(Math.max(1,Math.min(pages,Integer.parseInt(number.getText().toString())))-1);}
                    catch(NumberFormatException ignored){}
                }).setNegativeButton("취소",null).show();
        });
        list.setOnScrollListener(new AbsListView.OnScrollListener(){
            public void onScrollStateChanged(AbsListView view,int state){}
            public void onScroll(AbsListView view,int first,int visible,int total){
                if(total>0)where.setText((first+1)+" / "+pages);
            }
        });
        LinearLayout bottom=new LinearLayout(activity); bottom.setBackgroundColor(Color.WHITE);
        if(edit!=null){
            TextView button=label(activity,"이 파일로 작업",pad);
            button.setOnClickListener(v->{dialog.dismiss();edit.run();});
            bottom.addView(button);
        }
        bottom.addView(where,new LinearLayout.LayoutParams(0,-2,1));
        if(share!=null){
            TextView button=label(activity,"공유",pad);
            button.setOnClickListener(v->share.run());
            bottom.addView(button);
        }
        root.addView(bottom);
        close.setOnClickListener(v->dialog.dismiss());
        float[] drawn={1};
        zoomable.onSettled(level->{
            zoom.setText(level>1.05f?"원래 크기":"확대");
            if(Math.abs(level-drawn[0])>.3f){drawn[0]=level;list.invalidateViews();} // Render again, sharper.
        });
        zoom.setOnClickListener(v->{
            zoomable.zoomTo(zoomable.scale()>1.05f?1:2,zoomable.getWidth()/2f,zoomable.getHeight()/2f);
            zoom.setText(zoomable.scale()>1.05f?"원래 크기":"확대");
            drawn[0]=zoomable.scale(); list.invalidateViews();
        });
        dialog.setOnDismissListener(d->{
            worker.execute(()->{
                renderer.close();
                file.delete();
            });
            worker.shutdown();
        });
        // Rows recycled after dismissal must not reach the closed executor.
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){list.setAdapter(null);}
        });
        dialog.show();
    }
    private static TextView label(Activity activity,String text,int pad){
        TextView view=new TextView(activity);
        view.setText(text); view.setTextSize(16); view.setTextColor(0xff2162df);
        view.setPadding(pad,pad+pad/3,pad,pad+pad/3);
        return view;
    }
}
