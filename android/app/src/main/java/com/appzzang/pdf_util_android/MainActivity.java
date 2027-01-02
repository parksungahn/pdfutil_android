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
import android.view.ViewGroup;
import pdfutil.PdfEngine;
import pdfutil.Platform;

public final class MainActivity extends Activity {
    private static final int BLUE=0xff2162df, INK=0xff18253a, MUTED=0xff576981,
        WHITE=Color.WHITE, TINT=0xffe9f0ff, BG=0xfff4f6fa, PICK=11, SAVE=12, STAMP=14, VIEW=15;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final PdfEngine engine=new PdfEngine();
    private final List<String> names=new ArrayList<>();
    private boolean working;
    private final List<Uri> inputs=new ArrayList<>();
    private final List<View> controls=new ArrayList<>();
    private LinearLayout files,saved;
    private SavedFiles history;
    private TextView status,rotate,save,empty,reset,option,drawSign,pickImage,heading,organize;
    private PreviewStrip originalView,resultView;
    private String originalKey="";
    private volatile int previewRound;
    private final Runnable previewLater=this::renderPreviews;
    private TextView pickBig,startNote;
    private LinearLayout startCard;
    private boolean allSaved;
    private LinearLayout root,sourceCard,optionCard,storedCard,footerBar,stampRow;
    private ImageView stampView;
    private byte[] stamp;
    private int choice;
    private boolean home=true;
    private Object backCallback;
    private final Set<Uri> unlocked=new HashSet<>();
    private EditText range,chunkSize;
    private TextView splitSummary;
    private LinearLayout splitOptions;
    private RadioGroup splitMode;
    private Tools.Group category;
    private int totalPages;
    private Tools current=Tools.MERGE;
    private EditText find;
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
        history=new SavedFiles(this);
        root=box(false); root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()); return i;
        });
        createParts();
        choose(Tools.MERGE);
        layoutScreen();
        setContentView(root); busy(false);
        if(state==null)receive(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        receive(intent);
    }
    /** "Open with" shows the reader; "share to" loads the files so a tool can be chosen. */
    @SuppressWarnings("deprecation")
    private void receive(Intent intent){
        if(intent==null || intent.getAction()==null || working)return;
        List<Uri> shared=new ArrayList<>();
        switch(intent.getAction()){
            case Intent.ACTION_VIEW:
                if(intent.getData()!=null)read(intent.getData(),displayName(intent.getData()));
                return;
            case Intent.ACTION_SEND:
                Uri one=intent.getParcelableExtra(Intent.EXTRA_STREAM);
                if(one!=null)shared.add(one);
                break;
            case Intent.ACTION_SEND_MULTIPLE:
                ArrayList<Uri> many=intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if(many!=null)shared.addAll(many);
                break;
            default: return;
        }
        // Only documents another app offers through a provider, never a path into this app.
        shared.removeIf(uri->!"content".equals(uri.getScheme()) || uri.getAuthority()==null || uri.getAuthority().startsWith(getPackageName()));
        if(!shared.isEmpty())load(shared);
    }
    private void load(List<Uri> uris){
        task(()->{
            for(Uri uri:uris)add(uri);
            return ()->{refreshFiles();home=true;layoutScreen();};
        });
    }
    private void pickFiles(){
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
            .putExtra(Intent.EXTRA_MIME_TYPES,current.photos()?new String[]{"image/jpeg","image/png"}
                :new String[]{"application/pdf","image/jpeg","image/png"}),PICK);
    }
    /** Only the large picker until there is a file; then the files, the settings and saving. */
    private void updateStage(){
        boolean none=names.isEmpty();
        startCard.setVisibility(none?View.VISIBLE:View.GONE);
        for(View view:new View[]{sourceCard,optionCard,save,reset})view.setVisibility(none?View.GONE:View.VISIBLE);
        pickBig.setText(current.photos()?"사진 선택":"PDF 파일 선택");
        startNote.setText(current==Tools.COMPARE?"원본과 수정본 두 개를 선택하세요."
            :current.photos()?"JPG·PNG를 여러 장 고를 수 있습니다.":"여러 파일을 고를 수 있습니다. JPG·PNG도 됩니다.");
    }
    /** Views that keep their content when the screen is rearranged. */
    private void createParts(){
        reset=button("초기화",false,()->task(()->{
            engine.close(); inputs.clear(); names.clear(); unlocked.clear();
            return ()->{clearRegion();content.setText("");find.setText("");setStamp(null);files.removeAllViews(); empty.setVisibility(View.VISIBLE); range.setText("");
                splitMode.check(splitMode.getChildAt(0).getId());chunkSize.setText("1");
                angle=0; rotate.setText("회전  0°"); originalKey=""; busy(false); status.setText("파일을 추가하세요.");};
        }));
        heading=text("",22,INK,true);
        hint=text("",14,MUTED,false);
        sourceCard=card();
        put(sourceCard,text("원본 파일",19,INK,true),0);
        empty=text("PDF 또는 사진을 선택하면 순서대로 이어집니다.",14,MUTED,false);
        put(sourceCard,empty,8); files=box(false); put(sourceCard,files,0);
        LinearLayout picking=box(true);put(sourceCard,picking,14);
        flex(picking,button("＋ 파일 추가",false,this::pickFiles));
        picking.addView(new Space(this),dp(10),1);
        flex(picking,button("문서 촬영",false,this::camera));

        startCard=card(); startCard.setGravity(Gravity.CENTER_HORIZONTAL);
        startCard.setPadding(dp(18),dp(40),dp(18),dp(40));
        pickBig=button("PDF 파일 선택",true,this::pickFiles);
        pickBig.setTextSize(20); pickBig.setMinHeight(dp(76));
        put(startCard,pickBig,0);
        TextView shoot=button("문서 촬영",false,this::camera); put(startCard,shoot,12);
        startNote=text("",14,MUTED,false); startNote.setGravity(Gravity.CENTER);
        put(startCard,startNote,14);

        optionCard=card(); put(optionCard,text("작업 설정",19,INK,true),0);
        splitOptions=box(false); put(optionCard,splitOptions,8);
        splitMode=new RadioGroup(this);
        splitMode.setOrientation(RadioGroup.HORIZONTAL);
        for(String title:new String[]{"쪽수로 나누기","범위별로 나누기"}){
            RadioButton tab=new RadioButton(this);
            tab.setId(View.generateViewId());tab.setText(title);tab.setTextSize(14);
            tab.setTextColor(INK);controls.add(tab);
            splitMode.addView(tab,new RadioGroup.LayoutParams(0,dp(48),1));
        }
        splitMode.check(splitMode.getChildAt(0).getId());
        put(splitOptions,splitMode,0);
        chunkSize=field("파일당 쪽수");
        chunkSize.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        chunkSize.setText("1");
        chunkSize.setSelectAllOnFocus(true);
        LinearLayout perFile=box(true);
        perFile.addView(text("파일당   ",15,INK,true));flex(perFile,chunkSize);perFile.addView(text("   쪽",15,INK,true));
        put(splitOptions,perFile,4);
        splitSummary=text("",14,BLUE,true);put(splitOptions,splitSummary,9);
        splitMode.setOnCheckedChangeListener((g,id)->updateSplit());
        range=field("전체 페이지"); put(optionCard,range,14);
        android.text.TextWatcher watcher=new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){clearRegion();updateSplit();}
            public void afterTextChanged(android.text.Editable s){}
        };
        range.addTextChangedListener(watcher);chunkSize.addTextChangedListener(watcher);
        put(optionCard,text("페이지 예시  3, 1-2, 3    ·    순서 변경과 복제 가능",13,MUTED,false),8);
        organize=button("▦  페이지 보며 고르기",false,this::organizePages);
        put(optionCard,organize,10);
        LinearLayout stamps=box(true); put(optionCard,stamps,10);
        drawSign=button("직접 그리기",false,this::drawSignature);
        pickImage=button("이미지 선택",false,()->startActivityForResult(
            new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/jpeg","image/png"}),STAMP));
        flex(stamps,drawSign); stamps.addView(new Space(this),dp(10),1); flex(stamps,pickImage);
        stampRow=box(true);
        stampView=new ImageView(this); stampView.setBackground(shape(BG,10)); stampView.setContentDescription("넣을 이미지");
        stampRow.addView(stampView,new LinearLayout.LayoutParams(0,dp(72),1));
        TextView drop=text("×",19,BLUE,true); drop.setGravity(Gravity.CENTER); drop.setContentDescription("이미지 빼기");
        drop.setOnClickListener(v->{setStamp(null);schedulePreview();});
        stampRow.addView(drop,dp(44),dp(48));
        put(optionCard,stampRow,8);
        option=button("",false,()->{choice=(choice+1)%(current==Tools.NUMBER?PLACES.length:3);showChoice();schedulePreview();});
        put(optionCard,option,10);
        region=button("첫 장에서 영역 지정",false,this::chooseRegion);
        put(optionCard,region,12);
        find=field("찾을 문구"); put(optionCard,find,10);
        content=field(""); put(optionCard,content,10);
        LinearLayout actions=box(true); put(optionCard,actions,16);
        rotate=button("회전  0°",false,()->{
            clearRegion();angle=(angle+90)%360; rotate.setText("회전  "+angle+"°"); schedulePreview();
        });
        actions.addView(rotate); actions.addView(new Space(this),dp(10),1);
        rotate.setMinWidth(dp(140));

        originalView=new PreviewStrip(this,"원본 미리보기");
        resultView=new PreviewStrip(this,"결과 미리보기");
        originalView.setVisibility(View.GONE);resultView.setVisibility(View.GONE);
        android.text.TextWatcher typed=new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){schedulePreview();}
            public void afterTextChanged(android.text.Editable s){}
        };
        content.addTextChangedListener(typed);find.addTextChangedListener(typed);
        range.addTextChangedListener(typed);chunkSize.addTextChangedListener(typed);

        storedCard=card(); put(storedCard,text("저장한 파일",19,INK,true),0);
        saved=box(false); put(storedCard,saved,0); refreshSaved();

        footerBar=box(false); footerBar.setBackgroundColor(WHITE);
        footerBar.setPadding(dp(20),dp(10),dp(20),dp(14));
        status=text("기기에서만 처리합니다.",14,MUTED,false); put(footerBar,status,0);
        save=button("새 파일로 저장",true,()->process()); put(footerBar,save,9);
    }
    private EditText field(String hintText){
        EditText e=new EditText(this); e.setSingleLine(); e.setTextSize(16); e.setHint(hintText);
        e.setTextColor(INK); e.setHintTextColor(MUTED); e.setBackground(shape(BG,10));
        e.setPadding(dp(14),dp(13),dp(14),dp(13)); controls.add(e); return e;
    }
    private LinearLayout card(){
        LinearLayout c=box(false); c.setBackground(shape(WHITE,19));
        c.setPadding(dp(18),dp(17),dp(18),dp(17)); return c;
    }
    private static void detach(View view){
        if(view.getParent() instanceof ViewGroup)((ViewGroup)view.getParent()).removeView(view);
    }
    private ScrollView scrolling(LinearLayout column){
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.addView(column); return scroll;
    }
    private LinearLayout column(int side){
        LinearLayout c=box(false); c.setGravity(Gravity.TOP); c.setPadding(dp(side),dp(14),dp(side),dp(20)); return c;
    }
    private ImageView badge(Tools tool,int size){
        ImageView icon=new ImageView(this); icon.setImageResource(tool.icon);
        icon.setBackground(shape(tool.group.color,size/4));
        icon.setPadding(dp(size/6),dp(size/6),dp(size/6),dp(size/6));
        return icon;
    }
    private LinearLayout brand(){
        LinearLayout header=box(true);
        ImageView logo=new ImageView(this); logo.setImageResource(R.drawable.ic_pdf);
        header.addView(logo,dp(36),dp(36)); flex(header,text("  PDF Util",24,INK,true));
        return header;
    }
    /** Phone: home grid or one tool. Unfolded and tablet: sidebar, settings and preview side by side. */
    private void layoutScreen(){
        for(View view:new View[]{reset,heading,hint,startCard,sourceCard,optionCard,storedCard,footerBar,originalView,resultView})detach(view);
        root.removeAllViews();
        int width=getResources().getConfiguration().screenWidthDp;
        boolean wide=width>=600;
        if(home){
            LinearLayout body=column(wide?22:14);
            put(body,brand(),2);
            put(body,text("무엇을 할까요? 모든 문서는 기기에서만 처리합니다.",14,MUTED,false),8);
            put(body,button("PDF 열어 보기",true,()->startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf"),VIEW)),14);
            if(!names.isEmpty())put(body,text("불러온 파일 "+names.size()+"개 ("+String.join(", ",names)+") · 작업을 고르세요.",14,BLUE,true),12);
            int columns=Math.max(2,Math.min(6,width/180));
            refreshSaved();
            LinearLayout catalogue=box(false);
            HorizontalScrollView strip=new HorizontalScrollView(this);
            strip.setHorizontalScrollBarEnabled(false);
            LinearLayout chips=box(true);
            strip.addView(chips);
            put(body,strip,14); put(body,catalogue,0);
            addFilter(chips,catalogue,null,columns);
            for(Tools.Group group:Tools.Group.values())addFilter(chips,catalogue,group,columns);
            fillCatalogue(chips,catalogue,columns);
            root.addView(scrolling(body),new LinearLayout.LayoutParams(-1,0,1));
        }else{
            LinearLayout bar=box(true);
            if(!wide){
                TextView back=text("‹  홈",17,BLUE,true); back.setGravity(Gravity.CENTER_VERTICAL);
                back.setPadding(0,0,dp(14),0); back.setMinHeight(dp(48));
                back.setOnClickListener(v->goHome());
                bar.addView(back);
            }
            bar.addView(badge(current,32),dp(32),dp(32));
            heading.setPadding(dp(10),0,0,0); flex(bar,heading); bar.addView(reset);
            LinearLayout body=column(wide?14:20);
            put(body,bar,0); put(body,hint,10); put(body,startCard,14); put(body,sourceCard,14);
            if(!wide)put(body,originalView,14);
            put(body,optionCard,14);
            LinearLayout main=box(false);
            if(!wide){
                put(body,resultView,14);
                put(body,storedCard,14);
            }
            main.addView(scrolling(body),new LinearLayout.LayoutParams(-1,0,1));
            put(main,footerBar,0);
            if(!wide)root.addView(main,new LinearLayout.LayoutParams(-1,0,1));
            else{
                LinearLayout row=box(true);
                root.addView(row,new LinearLayout.LayoutParams(-1,0,1));
                row.addView(sidebar(),new LinearLayout.LayoutParams(dp(164),-1));
                row.addView(main,new LinearLayout.LayoutParams(0,-1,1.35f));
                LinearLayout side=column(14); side.setBackgroundColor(0xffebeef4);
                put(side,originalView,0);
                put(side,resultView,14);
                put(side,storedCard,18);
                row.addView(scrolling(side),new LinearLayout.LayoutParams(0,-1,1));
            }
        }
        updateBack();
    }
    /** The tools this person has actually used, most used first. */
    private void addFrequent(LinearLayout body,int columns){
        android.content.SharedPreferences usage=getSharedPreferences("usage",MODE_PRIVATE);
        List<Tools> used=new ArrayList<>();
        for(Tools tool:Tools.values())if(usage.getInt(tool.name(),0)>0)used.add(tool);
        used.sort((a,b)->usage.getInt(b.name(),0)-usage.getInt(a.name(),0));
        if(!used.isEmpty())addSection(body,"자주 쓰는 작업",used.subList(0,Math.min(columns,used.size())),columns);
    }
    private void addFilter(LinearLayout chips,LinearLayout catalogue,Tools.Group group,int columns){
        TextView chip=text(group==null?"전체":group.title,14,INK,true);
        chip.setTag(group);chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(14),0,dp(14),0);
        chip.setOnClickListener(v->{category=group;fillCatalogue(chips,catalogue,columns);});
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(44));
        p.rightMargin=dp(7);chips.addView(chip,p);
    }
    private void fillCatalogue(LinearLayout chips,LinearLayout body,int columns){
        for(int i=0;i<chips.getChildCount();i++){
            TextView chip=(TextView)chips.getChildAt(i);
            boolean active=category==chip.getTag();
            chip.setSelected(active);chip.setTextColor(active?WHITE:INK);
            chip.setBackground(shape(active?BLUE:WHITE,22));
            if(active)chip.post(()->chip.requestRectangleOnScreen(new Rect(0,0,chip.getWidth(),chip.getHeight())));
        }
        body.removeAllViews();
        if(category==null){
            if(!history.list().isEmpty())put(body,storedCard,14);
            addFrequent(body,columns);
        }
        addGrid(body,columns);
    }
    private void addGrid(LinearLayout body,int columns){
        for(Tools.Group group:Tools.Group.values()){
            if(category!=null && category!=group)continue;
            List<Tools> members=new ArrayList<>();
            for(Tools tool:Tools.values())if(tool.group==group)members.add(tool);
            addSection(body,group.title,members,columns);
        }
    }
    private void addSection(LinearLayout body,String title,List<Tools> tools,int columns){
            put(body,text(title,15,MUTED,true),18);
            LinearLayout row=null; int used=0;
            for(Tools tool:tools){
                if(used%columns==0){row=box(true);row.setBaselineAligned(false);put(body,row,8);}
                LinearLayout cell=box(false); cell.setGravity(Gravity.TOP);
                cell.setPadding(dp(14),dp(14),dp(14),dp(14));
                GradientDrawable outline=shape(WHITE,14); outline.setStroke(dp(1),0xffdde2eb);
                cell.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x22234377),outline,null));
                cell.addView(badge(tool,40),dp(40),dp(40));
                put(cell,text(tool.title,16,INK,true),10);
                put(cell,text(tool.hint,12,MUTED,false),5);
                cell.setContentDescription(tool.title+". "+tool.hint);
                cell.setOnClickListener(v->openTool(tool));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);
                if(used%columns>0)p.leftMargin=dp(8);
                row.addView(cell,p); used++;
            }
            for(;used%columns!=0;used++){
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1); p.leftMargin=dp(8);
                row.addView(new Space(this),p);
            }
    }
    private View sidebar(){
        LinearLayout list=column(8); list.setBackgroundColor(WHITE);
        TextView top=text("‹  홈",17,BLUE,true); top.setPadding(dp(8),dp(10),dp(8),dp(10));
        top.setOnClickListener(v->goHome()); put(list,top,0);
        ScrollView scroll=scrolling(list);
        Tools.Group group=null;
        for(Tools tool:Tools.values()){
            if(tool.group!=group){group=tool.group;put(list,text(group.title,12,MUTED,true),12);}
            LinearLayout row=box(true); row.setPadding(dp(8),dp(7),dp(6),dp(7));
            row.setBackground(shape(tool==current?TINT:WHITE,9));
            row.addView(badge(tool,24),dp(24),dp(24));
            TextView name=text(tool.title,13,tool==current?BLUE:INK,tool==current);
            name.setPadding(dp(8),0,0,0); flex(row,name);
            row.setOnClickListener(v->openTool(tool));
            put(list,row,2);
            if(tool==current)row.post(()->scroll.scrollTo(0,Math.max(0,row.getTop()-dp(160))));
        }
        return scroll;
    }
    private void openTool(Tools tool){
        if(working)return;
        if(current!=tool)choose(tool);
        home=false; layoutScreen();
    }
    private void goHome(){
        if(working)return;
        home=true; layoutScreen();
    }
    private void updateBack(){
        if(android.os.Build.VERSION.SDK_INT<33)return;
        if(!home && backCallback==null){
            android.window.OnBackInvokedCallback callback=this::goHome;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
            backCallback=callback;
        }else if(home && backCallback!=null){
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback)backCallback);
            backCallback=null;
        }
    }
    // Only reached below API 33; newer versions use the callback registered in updateBack.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed(){
        if(home)super.onBackPressed(); else goHome();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        layoutScreen();
    }
    /** Redraws the previews shortly after the last change, so typing is not interrupted. */
    private void schedulePreview(){
        if(resultView==null)return;
        previewRound++;
        root.removeCallbacks(previewLater);
        root.postDelayed(previewLater,500);
    }
    private static final int PREVIEW_PAGES=8, ORIGINAL_PAGES=20;
    private static Bitmap picture(PdfEngine source,int page,int degrees) throws IOException {
        byte[] png=source.png(page,degrees,700);
        return BitmapFactory.decodeByteArray(png,0,png.length);
    }
    /** What still has to be chosen before there is a result, or null. */
    private String missing(){
        if(current==Tools.COMPARE && names.size()!=2)return "원본과 수정본 두 파일을 추가하세요.";
        if(current==Tools.SIGN && stamp==null)return "서명을 그리거나 이미지를 고르면 표시됩니다.";
        if(current==Tools.WATERMARK && stamp==null && content.getText().toString().trim().isEmpty())
            return "워터마크 글자나 이미지를 넣으면 표시됩니다.";
        if(current.region() && selection.isEmpty())return "영역을 지정하면 표시됩니다.";
        if(current==Tools.REPLACE && find.getText().length()==0)return "찾을 문구를 입력하면 표시됩니다.";
        if((current==Tools.TEXT||current==Tools.CORRECT||current==Tools.NOTE) && content.getText().toString().trim().isEmpty())
            return "내용을 입력하면 표시됩니다.";
        return null;
    }
    private void renderPreviews(){
        boolean none=names.isEmpty();
        originalView.setVisibility(none?View.GONE:View.VISIBLE);
        resultView.setVisibility(none?View.GONE:View.VISIBLE);
        if(none){originalKey="";originalView.clear("");resultView.clear("");return;}
        if(working)return; // busy(false) asks again
        int round=previewRound;
        String key=inputs.toString();
        boolean originals=!key.equals(originalKey);
        if(originals)originalView.clear("불러오는 중…");
        String waiting=missing();
        if(waiting!=null)resultView.clear(waiting); else resultView.say("만드는 중…");
        Tools tool=current;
        String spec=range.getText().toString(), txt=content.getText().toString(), found=find.getText().toString();
        String box=tool==Tools.NUMBER?PLACES[choice]:tool==Tools.REPLACE?found:tool==Tools.WATERMARK?OPACITIES[choice]:selection;
        String param=tool==Tools.COMPRESS?LEVELS[choice]:txt;
        byte[] image=stamp;
        int degrees=angle, perFile=groupSize();
        worker.execute(()->{
            if(originals && round==previewRound){
                List<Bitmap> pages=new ArrayList<>();
                try{
                    int total=engine.size();
                    for(int n=1;n<=Math.min(total,ORIGINAL_PAGES) && round==previewRound;n++)pages.add(picture(engine,n,0));
                    String note="전체 "+total+"쪽"+(total>pages.size()?"  ·  앞 "+pages.size()+"쪽 표시":"")+"  ·  눌러서 크게 보기";
                    runOnUiThread(()->{
                        if(round!=previewRound)return;
                        originalKey=key; originalView.show(pages,note);
                    });
                }catch(Exception|OutOfMemoryError e){runOnUiThread(()->originalView.clear("미리보기를 만들 수 없습니다."));}
            }
            if(waiting!=null || round!=previewRound)return;
            try{
                int limit=tool==Tools.COMPARE?Math.max(engine.sourceSize(0),engine.sourceSize(1)):
                    tool==Tools.BATCH?engine.sourceSize(0):engine.size();
                List<Integer> chosen=PdfEngine.select(spec,limit);
                int most=tool==Tools.COMPARE||tool==Tools.REDACT||tool==Tools.CORRECT?3:PREVIEW_PAGES;
                List<Bitmap> pages=new ArrayList<>();
                String note="저장될 "+chosen.size()+"쪽"+(chosen.size()>most?"  ·  앞 "+most+"쪽 표시":"");
                // These only package or protect pages, so the pages themselves are the result.
                boolean plain=tool.mode.equals("pdf") || tool.zip() || tool==Tools.PROTECT || tool==Tools.OCR;
                if(plain){
                    for(int i=0;i<Math.min(most,chosen.size()) && round==previewRound;i++)
                        pages.add(picture(engine,chosen.get(i),degrees));
                    if(tool==Tools.SPLIT)note="PDF "+PdfEngine.splitPlan(spec,limit,perFile).size()+"개로 나눕니다  ·  "+note;
                    if(tool==Tools.PROTECT)note+="  ·  저장할 때 암호를 겁니다.";
                    if(tool==Tools.OCR)note+="  ·  글자 인식은 저장할 때 합니다.";
                }else{
                    // Signing, replacing and clearing look at the whole selection.
                    boolean whole=tool==Tools.SIGN||tool==Tools.REPLACE||tool==Tools.CLEAR;
                    String scope=spec;
                    if(!whole){
                        StringBuilder first=new StringBuilder();
                        for(int i=0;i<Math.min(most,chosen.size());i++)first.append(i>0?",":"").append(chosen.get(i));
                        scope=first.toString();
                    }
                    engine.setStamp(image);
                    byte[] data=engine.process(tool.mode,scope,degrees,box,param,null);
                    try(PdfEngine result=new PdfEngine()){
                        result.add(data);
                        for(int n=1;n<=Math.min(most,result.size()) && round==previewRound;n++)pages.add(picture(result,n,0));
                    }
                }
                String message=note;
                runOnUiThread(()->{if(round==previewRound)resultView.show(pages,message);});
            }catch(Exception e){
                runOnUiThread(()->{if(round==previewRound)resultView.clear(String.valueOf(e.getMessage()));});
            }catch(OutOfMemoryError e){
                runOnUiThread(()->resultView.clear("메모리가 부족해 미리보기를 만들 수 없습니다."));
            }
        });
    }
    private int groupSize(){
        if(splitMode.getCheckedRadioButtonId()==splitMode.getChildAt(1).getId())return 0;
        try {
            int n=Integer.parseInt(chunkSize.getText().toString());
            if(n>0 && n<=10000)return n;
        } catch(NumberFormatException ignored){}
        return -1;
    }
    private void updateSplit(){
        if(current!=Tools.SPLIT || splitSummary==null)return;
        int n=groupSize();
        ((View)chunkSize.getParent()).setVisibility(n==0?View.GONE:View.VISIBLE);
        range.setHint(n==0?"예시  1-3, 4-6, 7":"전체 페이지");
        organize.setVisibility(n==0?View.GONE:View.VISIBLE);
        if(totalPages==0){splitSummary.setText(n==0?"쉼표로 구분한 범위마다 PDF 하나를 만듭니다.":"파일을 추가하면 결과 개수가 표시됩니다.");return;}
        try{
            int files=PdfEngine.splitPlan(range.getText().toString(),totalPages,n).size();
            splitSummary.setText("PDF "+files+"개를 ZIP 하나로 저장합니다.");
        }catch(IllegalArgumentException e){splitSummary.setText(e.getMessage());}
    }
    private void choose(Tools tool){
        current=tool;
        heading.setText(tool.title);
        splitOptions.setVisibility(tool==Tools.SPLIT?View.VISIBLE:View.GONE);
        range.setHint("전체 페이지");
        clearRegion();content.setText("");find.setText("");setStamp(null);choice=0;
        hint.setText(tool.hint+(tool==Tools.CROP?" 가려진 부분은 파일에 남으므로 지울 때는 개인정보 삭제를 쓰세요."
            :tool==Tools.SIGN?" 인증서 전자서명은 아닙니다."
            :tool.region()?" 선택한 모든 쪽에 같은 위치를 적용합니다.":""));
        region.setVisibility(tool.region()?View.VISIBLE:View.GONE);
        find.setVisibility(tool==Tools.REPLACE||tool==Tools.PROTECT?View.VISIBLE:View.GONE);
        content.setVisibility(tool.input()?View.VISIBLE:View.GONE);
        int secret=android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;
        int plain=android.text.InputType.TYPE_CLASS_TEXT;
        content.setInputType(tool==Tools.PROTECT?secret:plain);
        find.setInputType(tool==Tools.PROTECT?secret:plain);
        content.setHint(tool==Tools.FORM?"초기값 (선택 사항)":tool==Tools.REPLACE?"바꿀 문구"
            :tool==Tools.PROTECT?"새 암호 (4자 이상)":tool==Tools.SIGN?"서명할 쪽 (비우면 전체)"
            :tool==Tools.WATERMARK?"워터마크 글자 (이미지만 쓰려면 비움)"
            :tool==Tools.NUMBER?"시작 번호 (비우면 1)":"입력할 내용");
        find.setHint(tool==Tools.PROTECT?"암호 다시 입력":"찾을 문구");
        ((View)drawSign.getParent()).setVisibility(tool==Tools.SIGN||tool==Tools.WATERMARK?View.VISIBLE:View.GONE);
        drawSign.setVisibility(tool==Tools.SIGN?View.VISIBLE:View.GONE);
        option.setVisibility(tool==Tools.NUMBER||tool==Tools.COMPRESS||tool==Tools.WATERMARK?View.VISIBLE:View.GONE);
        showChoice();
        save.setText(tool.zip()?"ZIP으로 저장":tool.title+" · PDF 저장");
        organize.setVisibility(tool==Tools.BATCH||tool==Tools.COMPARE?View.GONE:View.VISIBLE);
        updateSplit();
        content.setInputType(tool==Tools.NUMBER?android.text.InputType.TYPE_CLASS_NUMBER:content.getInputType());
        updateStage();
    }
    private static final String[] PLACES={"bottom-center","bottom-right","bottom-left","top-center","top-right","top-left"},
        PLACE_NAMES={"아래 가운데","아래 오른쪽","아래 왼쪽","위 가운데","위 오른쪽","위 왼쪽"};
    private static final String[] LEVELS={"medium","small","high"}, OPACITIES={"0.3","0.15","0.5"};
    private void showChoice(){
        if(current==Tools.NUMBER){option.setText("위치  "+PLACE_NAMES[choice]);return;}
        option.setText(current==Tools.WATERMARK?"진하기  "+new String[]{"보통","옅게","진하게"}[choice]
            :"화질  "+new String[]{"보통","작게 (화질 낮음)","고화질"}[choice]);
    }
    private void setStamp(byte[] data){
        stamp=data;
        if(data==null){stampRow.setVisibility(View.GONE);stampView.setImageDrawable(null);return;}
        BitmapFactory.Options size=new BitmapFactory.Options(); size.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,0,data.length,size);
        BitmapFactory.Options small=new BitmapFactory.Options();
        small.inSampleSize=Math.max(1,Integer.highestOneBit(Math.max(size.outWidth,size.outHeight)/400));
        stampView.setImageBitmap(BitmapFactory.decodeByteArray(data,0,data.length,small));
        stampRow.setVisibility(View.VISIBLE);
    }
    private void drawSignature(){
        SignaturePad pad=new SignaturePad(this);
        LinearLayout holder=box(false); holder.setPadding(dp(12),dp(8),dp(12),0); holder.setBackgroundColor(BG);
        holder.addView(pad,new LinearLayout.LayoutParams(-1,dp(220)));
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("흰 칸에 서명하세요").setView(holder)
            .setPositiveButton("사용",(d,id)->{
                byte[] png=pad.png();
                if(png==null){status.setText("서명을 그려주세요.");return;}
                setStamp(png);schedulePreview();
            }).setNeutralButton("지우기",null).setNegativeButton("취소",null).create();
        dialog.show();
        dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->pad.clear());
    }
    /** Called on the worker thread. Returns null when the person cancels. */
    private String askPassword(String title) throws InterruptedException {
        String[] answer={null};
        CountDownLatch closed=new CountDownLatch(1);
        runOnUiThread(()->{
            if(isDestroyed()){closed.countDown();return;}
            EditText input=new EditText(this); input.setSingleLine(); input.setHint("암호");
            input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
                .setTitle(title).setView(input)
                .setPositiveButton("확인",(d,id)->answer[0]=input.getText().toString())
                .setNegativeButton("취소",null).create();
            dialog.setOnDismissListener(d->closed.countDown());
            dialog.show();
        });
        closed.await();
        return answer[0];
    }
    /** Adds a document, asking for its password as often as needed. Returns whether it was protected. */
    private boolean addAsking(PdfEngine target,byte[] data,String name) throws IOException {
        String password="", title=name+" 의 암호";
        while(true){
            try{target.add(data,password);return !password.isEmpty();}
            catch(PdfEngine.PasswordRequired e){
                if(!password.isEmpty())title=e.getMessage();
                try{password=askPassword(title);}
                catch(InterruptedException stop){throw new IOException("취소했습니다.",stop);}
                if(password==null || password.isEmpty())throw new IOException("암호를 입력하지 않았습니다.");
            }
        }
    }
    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[16384];
        for(int n;(n=in.read(buf))!=-1;) out.write(buf,0,n);
        return out.toByteArray();
    }
    private static String sizeText(long bytes){
        return bytes<1024*1024?Math.max(1,bytes/1024)+"KB":String.format(Locale.ROOT,"%.1fMB",bytes/1048576.0);
    }
    private void busy(boolean active){
        working=active;
        if(!active){totalPages=engine.size();updateSplit();}
        for(View v:controls) v.setEnabled(!active);
        for(View v:new View[]{save,reset}){
            v.setEnabled(!active && !names.isEmpty()); v.setAlpha(v.isEnabled()?1f:0.46f);
        }
        updateStage();
        if(!active)schedulePreview();
    }
    private void task(Callable<Runnable> operation){
        busy(true); status.setText("처리 중…");
        worker.execute(()->{
            try {
                Runnable done=operation.call();
                runOnUiThread(()->{ if(!isDestroyed()){ busy(false); done.run(); } });
            } catch(Exception e){
                runOnUiThread(()->{refreshFiles(); status.setText("처리 실패  "+e.getMessage());});
            } catch(OutOfMemoryError e){
                runOnUiThread(()->{refreshFiles(); status.setText("메모리가 부족합니다. 페이지 범위를 나눠 주세요.");});
            }
        });
    }
    private void clearRegion(){
        selection="";
        if(region!=null)region.setText("첫 장에서 영역 지정");
        schedulePreview();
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
        String spec=range.getText().toString(),targets=content.getText().toString(); int degrees=angle;
        boolean signing=current==Tools.SIGN;
        task(()->{
            List<Integer> output=PdfEngine.select(spec,engine.size());
            int index=output.get(signing?PdfEngine.select(targets,output.size()).get(0)-1:0);
            byte[] data=engine.png(index,degrees,1400);
            Bitmap bitmap=BitmapFactory.decodeByteArray(data,0,data.length);
            return ()->{
                RegionView area=new RegionView(this,bitmap);
                status.setText("문서에서 영역을 드래그하세요.");
                android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
                    .setTitle(index+"쪽에서 영역 드래그").setView(area)
                    .setPositiveButton("적용",(d,id)->{
                        clearRegion();selection=area.value();schedulePreview();
                        if(!selection.isEmpty())region.setText("영역 다시 지정");
                        status.setText(selection.isEmpty()?"영역을 더 크게 그려주세요.":"영역을 정했습니다.");
                    }).setNegativeButton("취소",null).create();
                dialog.show();
                dialog.getWindow().setLayout(-1,(int)(getResources().getDisplayMetrics().heightPixels*.85));
            };
        });
    }
    private void process(){
        String spec=range.getText().toString(),txt=content.getText().toString();
        Tools tool=current;
        int perFile=groupSize();
        {
            android.content.SharedPreferences usage=getSharedPreferences("usage",MODE_PRIVATE);
            usage.edit().putInt(tool.name(),usage.getInt(tool.name(),0)+1).apply();
        }
        String box=tool==Tools.NUMBER?PLACES[choice]:tool==Tools.REPLACE?find.getText().toString():tool==Tools.WATERMARK?OPACITIES[choice]:selection;
        String param=tool==Tools.COMPRESS?LEVELS[choice]:txt;
        byte[] image=stamp;
        int degrees=angle;
        boolean opened=!unlocked.isEmpty();
        if(names.isEmpty()){status.setText("원본 파일을 추가하세요.");return;}
        if(tool==Tools.COMPARE && names.size()!=2){status.setText("비교할 두 파일을 추가하세요.");return;}
        if(tool==Tools.SIGN && image==null){status.setText("서명을 그리거나 이미지를 선택하세요.");return;}
        if(tool==Tools.WATERMARK && image==null && txt.trim().isEmpty()){status.setText("워터마크 글자나 이미지를 넣으세요.");return;}
        if(tool==Tools.PROTECT && (txt.length()<4 || !txt.equals(find.getText().toString()))){
            status.setText(txt.length()<4?"암호를 4자 이상 입력하세요.":"두 암호가 서로 다릅니다.");return;
        }
        if(tool.region() && box.isEmpty()){chooseRegion();return;}
        task(()->{
            engine.setStamp(image);
            byte[] data;
            String note="저장 위치를 선택하세요.";
            if(tool==Tools.PNG)data=engine.images(spec,degrees);
            else if(tool==Tools.JPG)data=engine.images(spec,degrees,true);
            else if(tool==Tools.SPLIT)data=engine.split(spec,degrees,perFile);
            else if(tool.mode.equals("pdf"))data=engine.export(spec,degrees,false);
            else if(tool==Tools.OCR){
                try(KoreanOcr ocr=new KoreanOcr()){data=engine.process("ocr",spec,degrees,box,param,ocr);}
            }else data=engine.process(tool.mode,spec,degrees,box,param,null);
            if(tool==Tools.COMPRESS){
                long before=engine.export(spec,degrees,false).length;
                note=data.length<before?"압축 "+sizeText(before)+" → "+sizeText(data.length)+". 저장 위치를 선택하세요."
                    :"더 줄일 이미지가 없습니다 ("+sizeText(before)+").";
            }
            byte[] result=data;
            String message=opened && tool!=Tools.PROTECT?note+" 저장본에는 암호가 없습니다.":note;
            return ()->{pending=result;status.setText(message);
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType(tool.zip()?"application/zip":"application/pdf")
                    .putExtra(Intent.EXTRA_TITLE,tool.zip()?"documents.zip":"result.pdf"),SAVE);};
        });
    }
    private void add(Uri uri) throws IOException {
        String name=displayName(uri);
        try(InputStream in=getContentResolver().openInputStream(uri)){
            if(in==null) throw new IOException("원본을 열 수 없습니다.");
            if(addAsking(engine,readAll(in),name))unlocked.add(uri);
        }
        inputs.add(uri); names.add(uri.equals(capture)?"촬영 문서 "+inputs.size():name);
    }
    private void reorder(int i,int delta){
        if(working)return;
        if(delta==0){
            unlocked.remove(inputs.remove(i)); names.remove(i);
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
    private void refreshSaved(){
        saved.removeAllViews();
        List<SavedFiles.Item> items=history.list();
        if(items.isEmpty())put(saved,text("새로 저장한 파일이 여기에 표시됩니다.",14,MUTED,false),8);
        java.text.DateFormat when=java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT);
        boolean shorten=home && !allSaved && items.size()>3;
        for(SavedFiles.Item item:shorten?items.subList(0,3):items){
            LinearLayout row=box(true); row.setMinimumHeight(dp(56));
            LinearLayout labels=box(false);
            TextView title=text(item.name,15,INK,true);
            title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            long size=fileSize(item.uri);
            put(labels,title,0);
            put(labels,text((size<0?"파일 없음":sizeText(size))+"  ·  "+when.format(new Date(item.time)),13,MUTED,false),3);
            flex(row,labels);
            labels.setOnClickListener(v->open(item));
            TextView forget=text("×",19,BLUE,true); forget.setGravity(Gravity.CENTER);
            forget.setContentDescription(item.name+" 목록에서 지우기");
            forget.setOnClickListener(v->{history.remove(item.uri);refreshSaved();});
            TextView send=text("공유",14,BLUE,true); send.setGravity(Gravity.CENTER);
            send.setContentDescription(item.name+" 공유");
            send.setOnClickListener(v->share(item.uri,item.name));
            row.addView(send,dp(48),dp(48));
            row.addView(forget,dp(44),dp(48));
            put(saved,row,8);
        }
        if(shorten){
            TextView more=text("모두 보기 ("+items.size()+")",14,BLUE,true);
            more.setPadding(0,dp(12),0,dp(4));
            more.setOnClickListener(v->{allSaved=true;refreshSaved();});
            put(saved,more,4);
        }
    }
    /** -1 when the file was moved or deleted, or access to it has lapsed. */
    private long fileSize(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){
            if(c!=null && c.moveToFirst() && !c.isNull(0))return c.getLong(0);
        }catch(Exception ignored){}
        return -1;
    }
    private void open(SavedFiles.Item item){
        if(working)return;
        if(item.name.toLowerCase(Locale.ROOT).endsWith(".zip")){
            try{
                startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(item.uri,"application/zip")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            }catch(android.content.ActivityNotFoundException|SecurityException e){
                status.setText("ZIP을 열 앱이 없습니다. 파일 앱에서 확인하세요.");
            }
            return;
        }
        read(item.uri,item.name);
    }
    private void read(Uri uri,String name){
        task(()->{
            File copy=File.createTempFile("read-",".pdf",getCacheDir());
            try(InputStream in=getContentResolver().openInputStream(uri);
                OutputStream out=new FileOutputStream(copy)){
                if(in==null)throw new IOException();
                byte[] buffer=new byte[16384];
                for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);
            }catch(IOException|SecurityException e){
                copy.delete();
                throw new IOException("파일을 찾을 수 없습니다. 옮기거나 삭제했는지 확인하세요.",e);
            }
            try{decryptForReading(copy,name);}
            catch(IOException e){copy.delete();throw e;}
            return ()->{
                try{
                    PdfReader.show(this,name,copy,()->{if(!inputs.contains(uri))load(Collections.singletonList(uri));},
                        ()->share(uri,name));
                    status.setText("파일을 열었습니다.");
                }catch(IOException e){status.setText(e.getMessage());}
            };
        });
    }
    private void share(Uri uri,String name){
        Intent send=new Intent(Intent.ACTION_SEND)
            .setType(name.toLowerCase(Locale.ROOT).endsWith(".zip")?"application/zip":"application/pdf")
            .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(android.content.ClipData.newRawUri(name,uri));
        try{startActivity(Intent.createChooser(send,name));}
        catch(android.content.ActivityNotFoundException|SecurityException e){status.setText("이 파일을 공유할 수 없습니다.");}
    }
    /** What people usually do next with a file they just made. */
    private void offerResult(Uri uri,String name){
        SavedFiles.Item item=new SavedFiles.Item(uri,name,System.currentTimeMillis());
        long size=fileSize(uri);
        new android.app.AlertDialog.Builder(this).setTitle("저장했습니다")
            .setMessage(name+(size<0?"":"  ·  "+sizeText(size)))
            .setPositiveButton("열기",(d,id)->open(item))
            .setNeutralButton("공유",(d,id)->share(uri,name))
            .setNegativeButton("닫기",null).show();
    }
    private void organizePages(){
        if(names.isEmpty()){status.setText("원본 파일을 먼저 추가하세요.");return;}
        String spec=range.getText().toString(); int degrees=angle;
        task(()->{
            List<Integer> current=PdfEngine.select(spec,engine.size());
            return ()->PageOrganizer.show(this,worker,current,number->{
                byte[] png=engine.png(number,degrees,280);
                return BitmapFactory.decodeByteArray(png,0,png.length);
            },chosen->{
                range.setText(chosen.equals("1-"+engine.size())?"":chosen);
                status.setText("페이지를 정했습니다.");
            });
        });
    }
    /** The system renderer cannot open protected files, so the private reading copy is unlocked first. */
    private void decryptForReading(File copy,String name) throws IOException {
        try(android.os.ParcelFileDescriptor fd=android.os.ParcelFileDescriptor.open(copy,android.os.ParcelFileDescriptor.MODE_READ_ONLY);
            android.graphics.pdf.PdfRenderer probe=new android.graphics.pdf.PdfRenderer(fd)){
            return;
        }catch(SecurityException protectedFile){ /* ask for the password below */ }
        byte[] data;
        try(InputStream in=new FileInputStream(copy)){data=readAll(in);}
        try(PdfEngine opened=new PdfEngine()){
            addAsking(opened,data,name);
            try(OutputStream out=new FileOutputStream(copy)){out.write(opened.export("",0,false));}
        }
    }
    private String displayName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null && c.moveToFirst()) return c.getString(0);
        }
        return "문서";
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
        if(code==VIEW){read(intent.getData(),displayName(intent.getData()));return;}
        if(code==STAMP){
            Uri chosen=intent.getData();
            task(()->{
                byte[] data;
                try(InputStream in=getContentResolver().openInputStream(chosen)){
                    if(in==null)throw new IOException("이미지를 열 수 없습니다.");
                    data=readAll(in);
                }
                if(data.length>10*1024*1024 || BitmapFactory.decodeByteArray(data,0,data.length)==null)
                    throw new IOException("10MB 이하의 JPG·PNG 이미지를 선택하세요.");
                return ()->{setStamp(data);schedulePreview();busy(false);status.setText("이미지를 선택했습니다.");};
            });
            return;
        }
        if(code==PICK)clearRegion();
        if(code==PICK) task(()->{
            if(intent.getClipData()==null) add(intent.getData());
            else for(int i=0;i<intent.getClipData().getItemCount();i++)add(intent.getClipData().getItemAt(i).getUri());
            return this::refreshFiles;
        });
        if(code==SAVE){
            byte[] data=pending; pending=null; Uri uri=intent.getData();
            String fallback=current.zip()?"documents.zip":"result.pdf";
            if(data==null || uri==null || inputs.contains(uri)){status.setText("새 파일로 다시 저장하세요.");return;}
            task(()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("저장 위치를 확인하세요.");
                    out.write(data);
                }
                String name=displayName(uri);
                history.add(uri,name.equals("문서")?fallback:name);
                String shown=name.equals("문서")?fallback:name;
                return ()->{refreshSaved();status.setText("저장했습니다.");offerResult(uri,shown);};
            });
        }
    }
    @Override protected void onDestroy(){
        worker.execute(()->{try{engine.close();}catch(IOException ignored){}});
        worker.shutdown(); super.onDestroy();
    }
}
