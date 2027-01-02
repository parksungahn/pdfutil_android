package com.appzzang.pdf_util_android;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/** Thumbnails of the loaded pages: pick, remove, copy and move them instead of typing numbers. */
final class PageOrganizer {
    /** Renders one source page (numbered from one). Called on the worker thread. */
    interface Renderer { Bitmap page(int number) throws Exception; }

    private static final class Entry {
        final int page; boolean picked;
        Entry(int page){this.page=page;}
    }

    /** "1-3,5,5" for the pages 1,2,3,5,5. */
    static String expression(List<Integer> pages){
        StringBuilder out=new StringBuilder();
        for(int i=0;i<pages.size();){
            int end=i;
            while(end+1<pages.size() && pages.get(end+1)==pages.get(end)+1)end++;
            if(out.length()>0)out.append(',');
            out.append(pages.get(i));
            if(end>i)out.append('-').append(pages.get(end));
            i=end+1;
        }
        return out.toString();
    }

    static void show(Activity activity,ExecutorService worker,List<Integer> current,Renderer renderer,Consumer<String> apply){
        float density=activity.getResources().getDisplayMetrics().density;
        int pad=Math.round(10*density);
        List<Entry> entries=new ArrayList<>();
        for(int page:current)entries.add(new Entry(page));
        LruCache<Integer,Bitmap> cache=new LruCache<Integer,Bitmap>(24*1024*1024){
            @Override protected int sizeOf(Integer key,Bitmap value){return value.getByteCount();}
        };
        boolean[] closed={false};
        TextView count=new TextView(activity);

        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return entries.size();}
            public Object getItem(int position){return entries.get(position);}
            public long getItemId(int position){return position;}
            public View getView(int position,View old,ViewGroup parent){
                LinearLayout cell=(LinearLayout)old;
                if(cell==null){
                    cell=new LinearLayout(activity); cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setPadding(pad/2,pad/2,pad/2,pad/2);
                    ImageView image=new ImageView(activity);
                    cell.addView(image,new LinearLayout.LayoutParams(-1,Math.round(140*density)));
                    TextView label=new TextView(activity);
                    label.setGravity(Gravity.CENTER); label.setTextColor(0xff18253a);
                    cell.addView(label);
                }
                Entry entry=entries.get(position);
                ImageView image=(ImageView)cell.getChildAt(0);
                TextView label=(TextView)cell.getChildAt(1);
                GradientDrawable frame=new GradientDrawable();
                frame.setCornerRadius(10*density);
                frame.setColor(entry.picked?0xffdbe7ff:Color.WHITE);
                frame.setStroke(Math.round((entry.picked?3:1)*density),entry.picked?0xff2162df:0xffd5dbe6);
                cell.setBackground(frame);
                label.setText((entry.picked?"✓ ":"")+entry.page+"쪽");
                cell.setContentDescription(entry.page+"쪽"+(entry.picked?" 선택됨":""));
                image.setTag(entry.page);
                Bitmap ready=cache.get(entry.page);
                image.setImageBitmap(ready);
                if(ready==null){
                    int number=entry.page;
                    worker.execute(()->{
                        if(closed[0] || !Integer.valueOf(number).equals(image.getTag()))return;
                        try{
                            Bitmap made=cache.get(number);
                            if(made==null){made=renderer.page(number);cache.put(number,made);}
                            Bitmap done=made;
                            image.post(()->{if(Integer.valueOf(number).equals(image.getTag()))image.setImageBitmap(done);});
                        }catch(Exception|OutOfMemoryError ignored){}
                    });
                }
                return cell;
            }
        };
        Runnable refresh=()->{
            int picked=0; for(Entry e:entries)if(e.picked)picked++;
            count.setText(entries.size()+"쪽"+(picked>0?"  ·  "+picked+"쪽 선택":"  ·  눌러서 선택"));
            adapter.notifyDataSetChanged();
        };

        LinearLayout root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(0xfff4f6fa);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()); return i;
        });
        Dialog dialog=new Dialog(activity,android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout top=new LinearLayout(activity); top.setBackgroundColor(Color.WHITE); top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(action(activity,"취소",pad,dialog::dismiss));
        count.setTextSize(15); count.setTextColor(0xff18253a); count.setGravity(Gravity.CENTER);
        top.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        top.addView(action(activity,"적용",pad,()->{
            if(entries.isEmpty()){Toast.makeText(activity,"한 쪽 이상 남겨주세요.",Toast.LENGTH_SHORT).show();return;}
            List<Integer> pages=new ArrayList<>(); for(Entry e:entries)pages.add(e.page);
            apply.accept(expression(pages)); dialog.dismiss();
        }));
        root.addView(top);

        GridView grid=new GridView(activity);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(Math.round(108*density));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(pad); grid.setVerticalSpacing(pad);
        grid.setPadding(pad,pad,pad,pad); grid.setClipToPadding(false);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p,v,position,id)->{entries.get(position).picked^=true;refresh.run();});
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout bottom=new LinearLayout(activity); bottom.setBackgroundColor(Color.WHITE);
        String[] names={"전체","◀ 앞으로","뒤로 ▶","복제","삭제"};
        Runnable[] actions={
            ()->{boolean all=entries.stream().allMatch(e->e.picked);for(Entry e:entries)e.picked=!all;},
            ()->{for(int i=1;i<entries.size();i++)if(entries.get(i).picked && !entries.get(i-1).picked)Collections.swap(entries,i,i-1);},
            ()->{for(int i=entries.size()-2;i>=0;i--)if(entries.get(i).picked && !entries.get(i+1).picked)Collections.swap(entries,i,i+1);},
            ()->{for(int i=entries.size()-1;i>=0;i--)if(entries.get(i).picked && entries.size()<10000)entries.add(i+1,new Entry(entries.get(i).page));},
            ()->entries.removeIf(e->e.picked)};
        for(int i=0;i<names.length;i++){
            Runnable change=actions[i];
            TextView button=action(activity,names[i],pad,()->{change.run();refresh.run();});
            button.setGravity(Gravity.CENTER);
            bottom.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        }
        root.addView(bottom);
        dialog.setContentView(root);
        dialog.setOnDismissListener(d->closed[0]=true);
        refresh.run();
        dialog.show();
    }
    private static TextView action(Activity activity,String text,int pad,Runnable run){
        TextView view=new TextView(activity);
        view.setText(text); view.setTextSize(15); view.setTextColor(0xff2162df);
        view.setPadding(pad,pad*3/2,pad,pad*3/2);
        view.setOnClickListener(v->run.run());
        return view;
    }
}
