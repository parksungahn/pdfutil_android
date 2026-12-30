package com.appzzang.pdf_util_android;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import pdfutil.PdfEngine;
import pdfutil.Platform;

public final class MainActivity extends Activity {
    private static final int BLUE=0xff2162df, INK=0xff18253a, MUTED=0xff576981,
        WHITE=Color.WHITE, TINT=0xffe9f0ff, BG=0xfff4f6fa, PICK=11, SAVE=12;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final PdfEngine engine=new PdfEngine();
    private final List<String> names=new ArrayList<>();
    private boolean working;
    private final List<Uri> inputs=new ArrayList<>();
    private final List<View> controls=new ArrayList<>();
    private LinearLayout files;
    private TextView status,rotate,save,empty,reset;
    private EditText range;
    private TextView format;
    private Tools current=Tools.MERGE;
    private EditText find;
    private ImageView preview;
    private TextView hint,region;
    private EditText content;
    private String selection="";
    private Uri capture;
    private File temporary;
    private static final int SCAN=13;
    private int angle;
    private byte[] pending;

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private void put(LinearLayout parent,View child,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(top); parent.addView(child,p);
    }
    private void flex(LinearLayout parent,View child){
        parent.addView(child,new LinearLayout.LayoutParams(0,-2,1));
    }
    private TextView text(String label,int size,int color,boolean bold){
        TextView t=new TextView(this);
        t.setText(label); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return t;
    }
    private TextView button(String label,boolean primary,Runnable click){
        TextView b=text(label,16,primary?WHITE:BLUE,true);
        b.setGravity(Gravity.CENTER); b.setMinHeight(dp(48)); b.setPadding(dp(12),0,dp(12),0);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x25234377),shape(primary?BLUE:TINT,13),null));
        b.setOnClickListener(v->click.run()); controls.add(b); return b;
    }
    private LinearLayout card(LinearLayout parent){
        LinearLayout c=box(false); c.setBackground(shape(WHITE,19));
        c.setPadding(dp(18),dp(17),dp(18),dp(17)); put(parent,c,16); return c;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        Platform.init(this);
        LinearLayout root=box(false); root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()); return i;
        });
        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=box(false); scroll.addView(body);
        body.setPadding(dp(20),dp(18),dp(20),dp(16));
        LinearLayout header=box(true); put(body,header,0);
        ImageView logo=new ImageView(this); logo.setImageResource(R.drawable.ic_pdf);
        header.addView(logo,dp(36),dp(36)); flex(header,text("  PDF Util",24,INK,true));
        reset=button("초기화",false,()->task(()->{
            engine.close(); inputs.clear(); names.clear();
            return ()->{clearRegion();content.setText("");find.setText("");files.removeAllViews(); empty.setVisibility(View.VISIBLE); range.setText("");
                angle=0; rotate.setText("회전  0°"); preview.setVisibility(View.GONE); status.setText("파일을 추가하세요.");};
        })); header.addView(reset);
        format=button("",false,this::chooseTool);
        format.setBackground(shape(WHITE,14)); format.setMinHeight(dp(54));
        format.setGravity(Gravity.CENTER_VERTICAL);
        put(body,format,16);
        hint=text("",14,MUTED,false);put(body,hint,10);
        LinearLayout source=card(body);
        put(source,text("원본 파일",19,INK,true),0);
        empty=text("PDF 또는 사진을 선택하면 순서대로 이어집니다.",14,MUTED,false);
        put(source,empty,8); files=box(false); put(source,files,0);
        LinearLayout picking=box(true);put(source,picking,14);
        flex(picking,button("＋ 파일 추가",false,()->startActivityForResult(
            new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
            .putExtra(Intent.EXTRA_MIME_TYPES,current==Tools.PHOTO?new String[]{"image/jpeg","image/png"}:new String[]{"application/pdf","image/jpeg","image/png"}),PICK)));
        picking.addView(new Space(this),dp(10),1);
        flex(picking,button("문서 촬영",false,this::camera));
        LinearLayout edit=card(body); put(edit,text("페이지 구성",19,INK,true),0);
        range=new EditText(this); range.setSingleLine(); range.setTextSize(16); range.setHint("전체 페이지");
        range.setTextColor(INK); range.setHintTextColor(MUTED); range.setBackground(shape(BG,10));
        range.setPadding(dp(14),dp(13),dp(14),dp(13)); put(edit,range,14); controls.add(range);
        range.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){clearRegion();}
            public void afterTextChanged(android.text.Editable s){}
        });
        put(edit,text("예시  3, 1-2, 3    ·    순서 변경과 복제 가능",13,MUTED,false),8);
        region=button("첫 장에서 영역 지정",false,this::chooseRegion);
        put(edit,region,12);
        find=new EditText(this); find.setHint("찾을 문구"); find.setSingleLine();
        find.setBackground(shape(BG,10));find.setPadding(dp(14),dp(12),dp(14),dp(12));
        controls.add(find);put(edit,find,10);
        content=new EditText(this);content.setSingleLine();content.setTextSize(16);
        content.setBackground(shape(BG,10));content.setPadding(dp(14),dp(12),dp(14),dp(12));
        controls.add(content);put(edit,content,10);
        LinearLayout actions=box(true); put(edit,actions,16);
        rotate=button("회전  0°",false,()->{
            clearRegion();angle=(angle+90)%360; rotate.setText("회전  "+angle+"°"); preview.setVisibility(View.GONE);
        });
        actions.addView(rotate); actions.addView(new Space(this),dp(10),1);
        flex(actions,button("첫 장 미리보기",false,()->process(true)));
        preview=new ImageView(this); preview.setVisibility(View.GONE);
        preview.setAdjustViewBounds(true); preview.setMaxHeight(dp(360)); put(edit,preview,12);
        LinearLayout footer=box(false); footer.setBackgroundColor(WHITE);
        footer.setPadding(dp(20),dp(10),dp(20),dp(14)); put(root,footer,0);
        status=text("기기에서만 처리합니다.",14,MUTED,false); put(footer,status,0);
        save=button("새 파일로 저장",true,()->process(false)); put(footer,save,9);
        choose(Tools.MERGE);
        setContentView(root); busy(false);
    }
    private void choose(Tools tool){
        current=tool;
        format.setText("작업   /   "+tool.title+"     ⌄");
        clearRegion();content.setText("");find.setText("");
        hint.setText(tool.hint+(tool.region()?" 선택한 모든 쪽에 같은 위치를 적용합니다.":""));
        region.setVisibility(tool.region()?View.VISIBLE:View.GONE);
        find.setVisibility(tool==Tools.REPLACE?View.VISIBLE:View.GONE);
        content.setVisibility(tool.input()?View.VISIBLE:View.GONE);
        content.setHint(tool==Tools.FORM?"초기값 (선택 사항)":tool==Tools.REPLACE?"바꿀 문구":"입력할 내용");
        save.setText(tool.zip()?"ZIP으로 저장":tool.title+" · PDF 저장");
    }
    private void chooseTool(){
        String[] titles={"문서 정리","변환과 인식","편집","검토와 보안"};
        Tools[][] groups={{Tools.MERGE,Tools.EDIT,Tools.SPLIT,Tools.BATCH},
            {Tools.PNG,Tools.PHOTO,Tools.OCR},{Tools.TEXT,Tools.REPLACE,Tools.CORRECT,Tools.FORM},
            {Tools.NOTE,Tools.HIGHLIGHT,Tools.CLEAR,Tools.REDACT,Tools.COMPARE}};
        LinearLayout body=box(false);body.setPadding(dp(18),dp(6),dp(18),dp(18));
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setView(scroll).create();
        for(int i=0;i<groups.length;i++){
            put(body,text(titles[i],13,MUTED,true),15);
            LinearLayout row=null;
            for(int j=0;j<groups[i].length;j++){
                Tools item=groups[i][j];
                if(j%2==0){row=box(true);put(body,row,7);}
                else row.addView(new Space(this),dp(8),1);
                TextView cell=text(item.title,14,current==item?WHITE:INK,true);
                cell.setGravity(Gravity.CENTER);cell.setMinHeight(dp(48));cell.setBackground(shape(current==item?BLUE:BG,11));
                cell.setOnClickListener(v->{if(current!=item)choose(item);dialog.dismiss();});
                flex(row,cell);
            }
        }
        dialog.show();
    }
    private void busy(boolean active){
        working=active;
        for(View v:controls) v.setEnabled(!active);
        for(View v:new View[]{save,reset}){
            v.setEnabled(!active && files.getChildCount()>0); v.setAlpha(v.isEnabled()?1f:0.46f);
        }
    }
    private void task(Callable<Runnable> operation){
        busy(true); status.setText("처리 중…");
        worker.execute(()->{
            try {
                Runnable done=operation.call();
                runOnUiThread(()->{ if(!isDestroyed()){ busy(false); done.run(); } });
            } catch(Exception e){
                runOnUiThread(()->{refreshFiles(); status.setText("처리 실패  "+e.getMessage());});
            }
        });
    }
    private void clearRegion(){
        selection="";
        if(region!=null)region.setText("첫 장에서 영역 지정");
        if(preview!=null)preview.setVisibility(View.GONE);
    }
    private void camera(){
        try{
            File folder=new File(getCacheDir(),"scan");folder.mkdirs();
            temporary=File.createTempFile("scan-",".jpg",folder);
            capture=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".camera",temporary);
            Intent intent=new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(android.provider.MediaStore.EXTRA_OUTPUT,capture)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(intent,SCAN);
        }catch(Exception e){if(temporary!=null)temporary.delete();status.setText("카메라를 실행할 수 없습니다.");}
    }
    private void chooseRegion(){
        String spec=range.getText().toString(); int degrees=angle;
        task(()->{
            int index=PdfEngine.select(spec,engine.size()).get(0);
            byte[] data=engine.png(index,degrees,1400);
            Bitmap bitmap=BitmapFactory.decodeByteArray(data,0,data.length);
            return ()->{
                RegionView area=new RegionView(this,bitmap);
                status.setText("문서에서 영역을 드래그하세요.");
                android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
                    .setTitle(index+"쪽에서 영역 드래그").setView(area)
                    .setPositiveButton("적용",(d,id)->{
                        clearRegion();selection=area.value();
                        if(!selection.isEmpty())region.setText("영역 다시 지정");
                        status.setText(selection.isEmpty()?"영역을 더 크게 그려주세요.":"선택한 모든 쪽에 적용합니다.");
                    }).setNegativeButton("취소",null).create();
                dialog.show();
                dialog.getWindow().setLayout(-1,(int)(getResources().getDisplayMetrics().heightPixels*.85));
            };
        });
    }
    private void process(boolean view){
        String spec=range.getText().toString(),box=current==Tools.REPLACE?find.getText().toString():selection,txt=content.getText().toString();
        Tools tool=current;
        int degrees=angle;
        if(tool==Tools.COMPARE && names.size()!=2){status.setText("비교할 두 파일을 추가하세요.");return;}
        if(tool.region() && box.isEmpty()){chooseRegion();return;}
        task(()->{
            int limit=tool==Tools.COMPARE && names.size()==2?Math.max(engine.sourceSize(0),engine.sourceSize(1)):
                tool==Tools.BATCH && !names.isEmpty()?engine.sourceSize(0):engine.size();
            int first=PdfEngine.select(spec,limit).get(0);
            String scope=view?String.valueOf(first):spec;
            byte[] data;
            if(view && (tool.zip() || tool.mode.equals("pdf"))){
                data=engine.png(first,degrees,960);
            }else{
                if(tool==Tools.PNG)data=engine.images(scope,degrees);
                else if(tool==Tools.SPLIT||tool.mode.equals("pdf"))data=engine.export(scope,degrees,tool==Tools.SPLIT);
                else if(tool==Tools.OCR){
                    try(KoreanOcr ocr=new KoreanOcr()){data=engine.process("ocr",scope,degrees,box,txt,ocr);}
                }else data=engine.process(tool.mode,scope,degrees,box,txt,null);
                if(view){
                    try(PdfEngine result=new PdfEngine()){
                        result.add(data);data=result.png(1,0,960);
                    }
                }
            }
            if(view){
                Bitmap image=BitmapFactory.decodeByteArray(data,0,data.length);
                return ()->{preview.setImageBitmap(image);preview.setVisibility(View.VISIBLE);
                    status.setText("결과 미리보기 · 첫 장");};
            }
            byte[] result=data;
            return ()->{pending=result;status.setText("저장 위치를 선택하세요.");
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType(tool.zip()?"application/zip":"application/pdf")
                    .putExtra(Intent.EXTRA_TITLE,tool.zip()?"documents.zip":"result.pdf"),SAVE);};
        });
    }
    private void add(Uri uri) throws IOException {
        String name="문서";
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null && c.moveToFirst()) name=c.getString(0);
        }
        try(InputStream in=getContentResolver().openInputStream(uri)){
            if(in==null) throw new IOException("원본을 열 수 없습니다.");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buf=new byte[16384];
            for(int n;(n=in.read(buf))!=-1;) out.write(buf,0,n);
            engine.add(out.toByteArray());
        }
        inputs.add(uri); names.add(uri.equals(capture)?"촬영 문서 "+inputs.size():name);
    }
    private void reorder(int i,int delta){
        if(working)return;
        if(delta==0){
            inputs.remove(i); names.remove(i);
            try{engine.remove(i);}catch(IOException e){status.setText("파일 닫기 실패");}
        }else{
            Collections.swap(inputs,i,i+delta); Collections.swap(names,i,i+delta); engine.swap(i,i+delta);
        }
        range.setText(""); refreshFiles();
    }
    private TextView icon(String symbol,String hint,int i,int delta){
        TextView b=text(symbol,19,BLUE,true); b.setGravity(Gravity.CENTER);
        b.setContentDescription(names.get(i)+" "+hint);
        b.setOnClickListener(v->reorder(i,delta));
        if(i+delta<0 || i+delta>=names.size()) b.setVisibility(View.INVISIBLE);
        return b;
    }
    private void refreshFiles(){
        files.removeAllViews(); empty.setVisibility(names.isEmpty()?View.VISIBLE:View.GONE);
        int start=1;
        for(int i=0;i<names.size();i++){
            int end=start+engine.sourceSize(i)-1;
            LinearLayout row=box(true);
            LinearLayout labels=box(false);
            TextView title=text(names.get(i),15,INK,true);
            title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            put(labels,title,0);put(labels,text(start+"–"+end+"쪽",13,MUTED,false),3);flex(row,labels);
            row.addView(icon("↑","위로",i,-1),dp(44),dp(48));
            row.addView(icon("↓","아래로",i,1),dp(44),dp(48));
            row.addView(icon("×","제거",i,0),dp(44),dp(48));
            put(files,row,10); start=end+1;
        }
        busy(false);status.setText("원본 "+names.size()+"개  ·  전체 "+engine.size()+"쪽");
    }
    @Override protected void onActivityResult(int code,int result,Intent intent){
        super.onActivityResult(code,result,intent);
        if(code==SCAN){
            if(temporary==null)return;
            if(result!=RESULT_OK){temporary.delete();return;}
            clearRegion();
            task(()->{
                try {add(capture);} finally {temporary.delete();}
                return this::refreshFiles;
            });
            return;
        }
        if(result!=RESULT_OK || intent==null){pending=null;status.setText("취소했습니다.");return;}
        if(code==PICK)clearRegion();
        if(code==PICK) task(()->{
            if(intent.getClipData()==null) add(intent.getData());
            else for(int i=0;i<intent.getClipData().getItemCount();i++)add(intent.getClipData().getItemAt(i).getUri());
            return this::refreshFiles;
        });
        if(code==SAVE){
            byte[] data=pending; pending=null; Uri uri=intent.getData();
            if(data==null || uri==null || inputs.contains(uri)){status.setText("새 파일로 다시 저장하세요.");return;}
            task(()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("저장 위치를 확인하세요.");
                    out.write(data);
                }
                return ()->status.setText("저장했습니다.");
            });
        }
    }
    @Override protected void onDestroy(){
        worker.execute(()->{try{engine.close();}catch(IOException ignored){}});
        worker.shutdown(); super.onDestroy();
    }
}
