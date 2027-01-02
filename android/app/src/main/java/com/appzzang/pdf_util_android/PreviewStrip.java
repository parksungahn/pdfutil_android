package com.appzzang.pdf_util_android;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.List;

/** A titled card with a sideways row of page pictures. Tap a page to enlarge it. */
final class PreviewStrip extends LinearLayout {
    private final Activity activity;
    private final TextView note;
    private final LinearLayout row;
    private final HorizontalScrollView scroll;

    PreviewStrip(Activity activity,String title){
        super(activity);
        this.activity=activity;
        setOrientation(VERTICAL);
        GradientDrawable card=new GradientDrawable(); card.setColor(Color.WHITE); card.setCornerRadius(dp(19));
        setBackground(card);
        setPadding(dp(18),dp(15),dp(18),dp(15));
        TextView heading=new TextView(activity);
        heading.setText(title); heading.setTextSize(17); heading.setTextColor(0xff18253a);
        heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        addView(heading);
        note=new TextView(activity); note.setTextSize(13); note.setTextColor(0xff576981);
        LayoutParams p=new LayoutParams(-1,-2); p.topMargin=dp(5); addView(note,p);
        scroll=new HorizontalScrollView(activity);
        row=new LinearLayout(activity);
        scroll.addView(row);
        LayoutParams q=new LayoutParams(-1,-2); q.topMargin=dp(8); addView(scroll,q);
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}

    /** Keeps the current pictures and only changes the line under the title. */
    void say(String message){note.setText(message);}

    void clear(String message){note.setText(message);row.removeAllViews();scroll.setVisibility(GONE);}

    void show(List<Bitmap> pages,String message){
        note.setText(message); row.removeAllViews(); scroll.setVisibility(VISIBLE);
        for(int i=0;i<pages.size();i++){
            Bitmap page=pages.get(i);
            ImageView image=new ImageView(activity);
            image.setImageBitmap(page);
            image.setBackgroundColor(0xffd5dbe6);
            image.setPadding(dp(1),dp(1),dp(1),dp(1));
            image.setAdjustViewBounds(true);
            image.setContentDescription(getContentDescriptionFor(i));
            image.setOnClickListener(v->enlarge(page));
            LayoutParams p=new LayoutParams(-2,dp(170)); p.rightMargin=dp(10);
            row.addView(image,p);
        }
        scroll.scrollTo(0,0);
    }
    private String getContentDescriptionFor(int index){return "미리보기 "+(index+1)+"번째 쪽, 눌러서 크게 보기";}

    private void enlarge(Bitmap page){
        Dialog dialog=new Dialog(activity,android.R.style.Theme_Material_Light_NoActionBar);
        ImageView large=new ImageView(activity);
        large.setImageBitmap(page);
        large.setBackgroundColor(0xff222833);
        large.setContentDescription("크게 보기. 두 손가락으로 확대하고, 누르면 닫습니다.");
        ZoomLayout zoomable=new ZoomLayout(activity);
        zoomable.addView(large,new FrameLayout.LayoutParams(-1,-1));
        zoomable.onTap(dialog::dismiss);
        dialog.setContentView(zoomable,new ViewGroup.LayoutParams(-1,-1));
        dialog.show();
    }
}
