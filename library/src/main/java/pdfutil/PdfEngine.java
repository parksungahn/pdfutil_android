package pdfutil;

import java.io.*;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.interactive.annotation.*;
import org.apache.pdfbox.pdmodel.interactive.form.*;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.color.*;
import org.apache.pdfbox.util.Matrix;
import java.util.*;
import java.util.zip.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;

/** One session per worker. Input pages are numbered consecutively from one. */
public final class PdfEngine implements Closeable {
    private final List<PDDocument> sources = new ArrayList<>();
    private final List<PDPage> pages = new ArrayList<>();

    /** The document cannot be edited until the right password is supplied. */
    public static final class PasswordRequired extends IOException {
        PasswordRequired(String message, Throwable cause) { super(message, cause); }
    }

    private byte[] stamp;

    /** PNG or JPEG used by the sign and watermark modes. */
    public void setStamp(byte[] image) { stamp = image; }

    public int add(byte[] data) throws IOException { return add(data, ""); }

    public int add(byte[] data, String password) throws IOException {
        PDDocument doc = null;
        try {
            if (data.length > 3 && ((data[0] == -1 && data[1] == -40)
                    || (data[0] == -119 && data[1] == 'P' && data[2] == 'N'))) {
                doc = new PDDocument();
                PDImageXObject image = PDImageXObject.createFromByteArray(doc, data, "image");
                int turn = data[0] == -1 ? Exif.orientation(data) : 1;
                int shownWidth = turn > 4 ? image.getHeight() : image.getWidth();
                int shownHeight = turn > 4 ? image.getWidth() : image.getHeight();
                float scale = Math.min(595f / shownWidth, 842f / shownHeight);
                float w = scale * shownWidth, h = scale * shownHeight;
                PDPage page = new PDPage(new PDRectangle(w, h));
                doc.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
                    stream.transform(upright(turn, w, h));
                    stream.drawImage(image, 0, 0, 1, 1);
                }
            } else {
                try { doc = PDDocument.load(data, password); }
                catch (InvalidPasswordException e) {
                    throw new PasswordRequired(password.isEmpty() ? "암호가 필요한 PDF입니다." : "암호가 맞지 않습니다.", e);
                }
                if (doc.isEncrypted()) {
                    AccessPermission allowed = doc.getCurrentAccessPermission();
                    // Restrictions set by the author are only lifted with the owner password.
                    if (password.isEmpty() || !(allowed.isOwnerPermission() || allowed.canModify()
                            && allowed.canAssembleDocument() && allowed.canExtractContent()))
                        throw new PasswordRequired("편집이 제한된 PDF입니다. 권한 암호를 입력하세요.", null);
                    doc.setAllSecurityToBeRemoved(true);
                }
                if (!doc.getSignatureDictionaries().isEmpty()) throw new IOException("전자서명된 문서는 편집할 수 없습니다.");
            }
            if (doc.getNumberOfPages() == 0) throw new IOException("빈 문서입니다.");
            List<PDPage> added = new ArrayList<>();
            for (PDPage page : doc.getPages()) added.add(page);
            sources.add(doc);
            pages.addAll(added);
            return added.size();
        } catch (IOException | RuntimeException e) {
            if (doc != null) doc.close();
            throw e;
        }
    }

    /** Maps the unit square of a stored photo onto a w by h page according to its EXIF orientation. */
    private static Matrix upright(int orientation, float w, float h) {
        switch (orientation) {
            case 2: return new Matrix(-w, 0, 0, h, w, 0);
            case 3: return new Matrix(-w, 0, 0, -h, w, h);
            case 4: return new Matrix(w, 0, 0, -h, 0, h);
            case 5: return new Matrix(0, -h, -w, 0, w, h);
            case 6: return new Matrix(0, -h, w, 0, 0, h);
            case 7: return new Matrix(0, h, w, 0, 0, 0);
            case 8: return new Matrix(0, h, -w, 0, w, 0);
            default: return new Matrix(w, 0, 0, h, 0, 0);
        }
    }

    public int sourceSize(int index) { return sources.get(index).getNumberOfPages(); }

    private void refresh() {
        pages.clear();
        for (PDDocument doc : sources) for (PDPage p : doc.getPages()) pages.add(p);
    }

    public void swap(int a, int b) {
        Collections.swap(sources,a,b);
        refresh();
    }

    public void remove(int index) throws IOException {
        PDDocument doc = sources.remove(index);
        refresh();
        doc.close();
    }

    public int size() { return pages.size(); }

    public static List<Integer> select(String expression, int count) {
        if (count < 1) throw new IllegalArgumentException("문서를 추가하세요.");
        List<Integer> result = new ArrayList<>();
        String value = expression.trim();
        if (value.isEmpty()) value = "1-" + count;
        for (String token : value.split(",", -1)) {
            String[] bounds = token.trim().split("-", -1);
            try {
                if (bounds.length > 2) throw new NumberFormatException();
                int a = Integer.parseInt(bounds[0].trim());
                int b = Integer.parseInt(bounds[bounds.length - 1].trim());
                if (Math.min(a,b) < 1 || Math.max(a,b) > count) throw new NumberFormatException();
                for (int i = a; ; i += Integer.compare(b,a)) {
                    if (result.size() >= 10000) throw new IllegalArgumentException("한 번에 최대 10,000장까지 저장할 수 있습니다.");
                    result.add(i);
                    if (i == b) break;
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("1~" + count + " 사이의 페이지를 입력하세요. 예: 1, 3-5");
            }
        }
        return result;
    }

    private void write(List<Integer> selection, int rotation, OutputStream out) throws IOException {
        if (rotation % 90 != 0) throw new IllegalArgumentException("90도 단위로 회전하세요.");
        try (PDDocument target = new PDDocument()) {
            List<PDPage> chosen = new ArrayList<>();
            for (int index : selection) chosen.add(pages.get(index - 1));
            PageCopier.copy(target, chosen);
            for (int i = 0; i < chosen.size(); i++)
                target.getPage(i).setRotation(Math.floorMod(chosen.get(i).getRotation() + rotation, 360));
            target.save(out);
        }
    }

    public byte[] export(String expression, int rotation, boolean split) throws IOException {
        if (split) return split(expression,rotation,1);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(select(expression,size()),rotation,out);
        return out.toByteArray();
    }

    /** A zero group size preserves each comma-delimited range as one output file. */
    public static List<List<Integer>> splitPlan(String expression, int count, int groupSize) {
        if(groupSize<0 || groupSize>10000) throw new IllegalArgumentException("묶음 크기는 1~10,000쪽입니다.");
        List<Integer> pages=select(expression,count);
        List<List<Integer>> result=new ArrayList<>();
        if(groupSize==0){
            if(expression.trim().isEmpty()) throw new IllegalArgumentException("쉼표로 나눌 범위를 입력하세요. 예: 1-3, 4-6");
            for(String token:expression.split(",")) result.add(select(token,count));
        } else {
            for(int i=0;i<pages.size();i+=groupSize)
                result.add(pages.subList(i,Math.min(i+groupSize,pages.size())));
        }
        return result;
    }

    public byte[] split(String expression, int rotation, int groupSize) throws IOException {
        List<List<Integer>> groups=splitPlan(expression,size(),groupSize);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(out)){
            int n=0;
            for(List<Integer> group:groups){
                zip.putNextEntry(new ZipEntry(String.format(Locale.ROOT,
                    groupSize==1?"page-%04d.pdf":"part-%04d.pdf",++n)));
                ByteArrayOutputStream single=new ByteArrayOutputStream();
                write(group,rotation,single);
                single.writeTo(zip);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    public byte[] png(int page, int rotation, int maxSide) throws IOException {
        if (maxSide < 1 || maxSide > 4096) throw new IllegalArgumentException("잘못된 출력 크기입니다.");
        try (PDDocument doc = PDDocument.load(export(String.valueOf(page), rotation, false))) {
            PDRectangle box = doc.getPage(0).getCropBox();
            float side = Math.max(box.getWidth(), box.getHeight());
            if (!(side > 0 && Float.isFinite(side))) throw new IOException("페이지 크기를 확인하세요.");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Platform.png(doc, maxSide / side, out);
            return out.toByteArray();
        }
    }

    public byte[] images(String expression, int rotation) throws IOException { return images(expression,rotation,false); }

    /** A ZIP with one picture per chosen page, as PNG or JPEG. */
    public byte[] images(String expression, int rotation, boolean jpeg) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            int n = 0;
            for (int page : select(expression, size())) {
                zip.putNextEntry(new ZipEntry(String.format(Locale.ROOT, "page-%04d.%s", ++n, jpeg?"jpg":"png")));
                byte[] picture=png(page, rotation, 2000);
                zip.write(jpeg?Platform.toJpeg(picture):picture);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    public interface Recognizer {
        // Normalized left, top, right, bottom, and text, separated by tabs.
        List<String> lines(byte[] png) throws IOException;
    }

    private static float[] rectangle(String value) {
        String[] parts=value.split(",",-1);
        if(parts.length!=4) throw new IllegalArgumentException("영역을 먼저 선택하세요.");
        float[] r=new float[4];
        for(int i=0;i<4;i++) {
            r[i]=Float.parseFloat(parts[i]);
            if(!(r[i]>=0 && r[i]<=1)) throw new IllegalArgumentException("잘못된 영역입니다.");
        }
        if(r[2]<=r[0] || r[3]<=r[1]) throw new IllegalArgumentException("영역을 넓게 선택하세요.");
        return r;
    }

    private static PDType0Font font(PDDocument doc,boolean subset) throws IOException {
        try(InputStream in=PdfEngine.class.getResourceAsStream("/NanumGothic-Regular.ttf")){
            if(in==null) throw new IOException("한글 글꼴을 찾지 못했습니다.");
            return PDType0Font.load(doc,in,subset);
        }
    }

    private static void drawText(PDPageContentStream s,PDType0Font font,String text,
                                 PDRectangle area,boolean hidden) throws IOException {
        StringBuilder usable=new StringBuilder();
        for(int i=0;i<text.length();) {
            int cp=text.codePointAt(i);
            String ch=new String(Character.toChars(cp));
            try { font.encode(ch); usable.append(ch); }
            catch(IllegalArgumentException e) {
                if(!hidden) throw new IOException("지원하지 않는 글자입니다. "+ch);
                usable.append(' ');
            }
            i+=Character.charCount(cp);
        }
        String line=usable.toString().trim();
        if(line.isEmpty()) return;
        float size=Math.min(area.getHeight()*.81f,area.getWidth()*1000/Math.max(1,font.getStringWidth(line)));
        s.beginText();
        s.setFont(font,size);
        if(hidden) s.setRenderingMode(org.apache.pdfbox.pdmodel.graphics.state.RenderingMode.NEITHER);
        s.newLineAtOffset(area.getLowerLeftX(),area.getLowerLeftY()+area.getHeight()*.18f);
        s.showText(line);
        s.endText();
    }

    // Map a rectangle from the displayed page (top-left origin) into PDF user space.
    private static PDRectangle area(PDPage page,float[] r) {
        PDRectangle b=page.getCropBox();
        float l=r[0],t=r[1],x=r[2],y=r[3];
        for(int i=0;i<page.getRotation()/90;i++){
            float prev=l; l=t;t=1-x;x=y;y=1-prev;
        }
        return new PDRectangle(b.getLowerLeftX()+l*b.getWidth(),b.getLowerLeftY()+(1-y)*b.getHeight(),
                (x-l)*b.getWidth(),(y-t)*b.getHeight());
    }

    private static void textOnPage(PDDocument doc,PDPage page,float[] r,PDType0Font f,String text) throws IOException {
        try(PDPageContentStream s=new PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true)){
            float[] size=asDisplayed(s,page);
            float w=size[0],h=size[1];
            drawText(s,f,text,new PDRectangle(r[0]*w,(1-r[3])*h,(r[2]-r[0])*w,(r[3]-r[1])*h),false);
        }
    }

    /** Switches to the coordinates of the page as it is shown and returns its width and height. */
    private static float[] asDisplayed(PDPageContentStream s,PDPage page) throws IOException {
        PDRectangle b=page.getCropBox();
        float w=b.getWidth(),h=b.getHeight();
        s.transform(Matrix.getTranslateInstance(b.getLowerLeftX(),b.getLowerLeftY()));
        switch(page.getRotation()){
            case 90: s.transform(new Matrix(0,1,-1,0,w,0)); break;
            case 180:s.transform(new Matrix(-1,0,0,-1,w,h)); break;
            case 270:s.transform(new Matrix(0,-1,1,0,0,h)); break;
        }
        return page.getRotation()%180==0 ? new float[]{w,h} : new float[]{h,w};
    }

    /** Draws the stamp inside a box of the displayed page, keeping its aspect ratio. */
    private void drawStamp(PDPageContentStream s,PDImageXObject image,float x,float y,float w,float h) throws IOException {
        int turn=stamp[0]==-1 ? Exif.orientation(stamp) : 1;
        float iw=turn>4?image.getHeight():image.getWidth(), ih=turn>4?image.getWidth():image.getHeight();
        float scale=Math.min(w/iw,h/ih);
        s.saveGraphicsState();
        s.transform(Matrix.getTranslateInstance(x+(w-iw*scale)/2,y+(h-ih*scale)/2));
        s.transform(upright(turn,iw*scale,ih*scale));
        s.drawImage(image,0,0,1,1);
        s.restoreGraphicsState();
    }

    /** Places the stamp on the chosen output pages. targets is a page expression; blank means all. */
    private byte[] sign(String range,int angle,float[] r,String targets) throws IOException {
        if(stamp==null) throw new IOException("서명이나 도장 이미지를 넣으세요.");
        try(PDDocument doc=PDDocument.load(export(range,angle,false))){
            PDImageXObject image=PDImageXObject.createFromByteArray(doc,stamp,"stamp");
            for(int number:new LinkedHashSet<>(select(targets,doc.getNumberOfPages()))){
                PDPage page=doc.getPage(number-1);
                try(PDPageContentStream s=new PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true)){
                    float[] size=asDisplayed(s,page);
                    drawStamp(s,image,r[0]*size[0],(1-r[3])*size[1],(r[2]-r[0])*size[0],(r[3]-r[1])*size[1]);
                }
            }
            return bytes(doc);
        }
    }

    /** A centred diagonal text, or the stamp image when no text is given. */
    private byte[] watermark(String range,int angle,float opacity,String text) throws IOException {
        String line=text.trim();
        if(line.isEmpty() && stamp==null) throw new IOException("워터마크 글자나 이미지를 넣으세요.");
        if(!(opacity>0 && opacity<=1)) throw new IOException("투명도를 확인하세요.");
        try(PDDocument doc=PDDocument.load(export(range,angle,false))){
            PDType0Font f=line.isEmpty()?null:font(doc,true);
            if(f!=null) for(int i=0;i<line.length();i=line.offsetByCodePoints(i,1)){
                String ch=new String(Character.toChars(line.codePointAt(i)));
                try{f.encode(ch);}catch(IllegalArgumentException e){throw new IOException("지원하지 않는 글자입니다. "+ch);}
            }
            PDImageXObject image=f==null?PDImageXObject.createFromByteArray(doc,stamp,"watermark"):null;
            PDExtendedGraphicsState faint=new PDExtendedGraphicsState();
            faint.setNonStrokingAlphaConstant(opacity);
            for(PDPage page:doc.getPages()){
                try(PDPageContentStream s=new PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true)){
                    float[] size=asDisplayed(s,page);
                    float w=size[0],h=size[1];
                    s.setGraphicsStateParameters(faint);
                    if(image!=null){ drawStamp(s,image,w*.2f,h*.2f,w*.6f,h*.6f); continue; }
                    float width=f.getStringWidth(line)/1000;
                    float points=Math.min(Math.min(w,h)*.18f,(float)Math.hypot(w,h)*.7f/Math.max(.1f,width));
                    s.transform(Matrix.getRotateInstance(Math.atan2(h,w),w/2,h/2));
                    s.setNonStrokingColor(.35f,.35f,.35f);
                    s.beginText();
                    s.setFont(f,points);
                    s.newLineAtOffset(-width*points/2,-points*.35f);
                    s.showText(line);
                    s.endText();
                }
            }
            return bytes(doc);
        }
    }

    private byte[] protect(String range,int angle,String password) throws IOException {
        if(password.length()<4) throw new IOException("암호를 4자 이상 입력하세요.");
        try(PDDocument doc=PDDocument.load(export(range,angle,false))){
            StandardProtectionPolicy policy=new StandardProtectionPolicy(password,password,new AccessPermission());
            policy.setEncryptionKeyLength(256);
            doc.protect(policy);
            return bytes(doc);
        }
    }

    /** Writes consecutive numbers on every output page. position is like "bottom-center". */
    private byte[] number(String range,int angle,String position,String first) throws IOException {
        String[] place=position.split("-",-1);
        if(place.length!=2 || !Arrays.asList("top","bottom").contains(place[0])
                || !Arrays.asList("left","center","right").contains(place[1]))
            throw new IOException("번호 위치를 선택하세요.");
        int start;
        try{ start=first.trim().isEmpty()?1:Integer.parseInt(first.trim()); }
        catch(NumberFormatException e){ throw new IOException("시작 번호는 숫자로 입력하세요.",e); }
        if(start<0 || start>1000000) throw new IOException("시작 번호는 0~1,000,000입니다.");
        try(PDDocument doc=PDDocument.load(export(range,angle,false))){
            int n=start;
            for(PDPage page:doc.getPages()){
                String label=String.valueOf(n++);
                try(PDPageContentStream s=new PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true)){
                    float[] size=asDisplayed(s,page);
                    float points=Math.max(6,Math.min(12,Math.min(size[0],size[1])*.025f)), margin=points*2;
                    float width=PDType1Font.HELVETICA.getStringWidth(label)/1000*points;
                    float x=place[1].equals("left")?margin:place[1].equals("right")?size[0]-margin-width:(size[0]-width)/2;
                    float y=place[0].equals("bottom")?margin:size[1]-margin-points;
                    // A white patch keeps the number readable over dark pages.
                    s.setNonStrokingColor(1f,1f,1f);
                    s.addRect(x-3,y-3,width+6,points+4);
                    s.fill();
                    s.setNonStrokingColor(0f,0f,0f);
                    s.beginText();
                    s.setFont(PDType1Font.HELVETICA,points);
                    s.newLineAtOffset(x,y);
                    s.showText(label);
                    s.endText();
                }
            }
            return bytes(doc);
        }
    }

    /** Narrows what is shown to the rectangle. The hidden content stays in the file. */
    private byte[] crop(String range,int angle,float[] r) throws IOException {
        try(PDDocument doc=PDDocument.load(export(range,angle,false))){
            for(PDPage page:doc.getPages()) page.setCropBox(area(page,r));
            return bytes(doc);
        }
    }

    private static byte[] bytes(PDDocument doc) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        doc.save(out);
        return out.toByteArray();
    }

    private byte[] batch(String range,int angle) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(out)){
            int offset=0,n=0;
            for(PDDocument doc:sources){
                List<Integer> chosen=select(range,doc.getNumberOfPages());
                for(int i=0;i<chosen.size();i++) chosen.set(i,chosen.get(i)+offset);
                ByteArrayOutputStream item=new ByteArrayOutputStream();
                write(chosen,angle,item);
                zip.putNextEntry(new ZipEntry(String.format(Locale.ROOT,"document-%03d.pdf",++n)));
                item.writeTo(zip); zip.closeEntry();
                offset+=doc.getNumberOfPages();
            }
        }
        return out.toByteArray();
    }

    public byte[] process(String mode,String range,int angle,String box,String text,Recognizer ocr) throws IOException {
        if(size()==0) throw new IOException("원본 파일을 추가하세요.");
        if("batch".equals(mode)) return batch(range,angle);
        if("sign".equals(mode)) return sign(range,angle,rectangle(box),text);
        if("watermark".equals(mode)) return watermark(range,angle,Float.parseFloat(box),text);
        if("protect".equals(mode)) return protect(range,angle,text);
        if("number".equals(mode)) return number(range,angle,box,text);
        if("crop".equals(mode)) return crop(range,angle,rectangle(box));
        if("compress".equals(mode)) return Compressor.compress(export(range,angle,false),text);
        if("replace".equals(mode) || "clearNotes".equals(mode)){
            try(PDDocument doc=PDDocument.load(export(range,angle,false))){
                boolean changed=false;
                for(PDPage page:doc.getPages()){
                    if(mode.equals("replace")) changed|=TextEditor.change(doc,page,box,text);
                    else {
                        List<PDAnnotation> annotations=new ArrayList<>(page.getAnnotations());
                        changed|=annotations.removeIf(a->a instanceof PDAnnotationText ||
                        "Highlight".equals(a.getSubtype()) ||
                        (a instanceof PDAnnotationPopup && ((PDAnnotationPopup)a).getParent()!=null &&
                        Arrays.asList("Text","Highlight").contains(((PDAnnotationPopup)a).getParent().getSubtype())));
                        page.setAnnotations(annotations);
                    }
                }
                if(!changed)throw new IOException("변경할 내용을 찾지 못했습니다.");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                doc.save(bytes);
                return bytes.toByteArray();
            }
        }
        if("compare".equals(mode) && sources.size()!=2) throw new IOException("비교할 두 파일을 추가하세요.");
        if(Arrays.asList("text","correct","note").contains(mode) && text.trim().isEmpty())
            throw new IOException("내용을 입력하세요.");
        if(!Arrays.asList("compare","ocr","text","correct","note","form","redact","highlight").contains(mode))
            throw new IOException("지원하지 않는 작업입니다.");
        boolean compare=mode.equals("compare"), scan=mode.equals("ocr");
        boolean flatten=compare || scan || mode.equals("redact") || mode.equals("correct");
        float[] r=compare || scan ? null : rectangle(box);
        int limit=compare?Math.max(sourceSize(0),sourceSize(1)):size();
        List<Integer> chosen=select(range,limit);
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        try(PDDocument doc=flatten ? new PDDocument() : PDDocument.load(export(range,angle,false))){
            PDType0Font f=Arrays.asList("text","correct","ocr","form").contains(mode)?font(doc,!mode.equals("form")):null;
            PDAcroForm form=null;
            if(mode.equals("form")){
                form=new PDAcroForm(doc);
                doc.getDocumentCatalog().setAcroForm(form);
                PDResources res=new PDResources();
                res.put(COSName.getPDFName("Nanum"),f);
                form.setDefaultResources(res);
                form.setDefaultAppearance("/Nanum 11 Tf 0 g");
            }
            int recognized=0;
            for(int i=0;i<chosen.size();i++){
                int index=chosen.get(i);
                PDPage page;
                if(flatten){
                    int first=compare?sourceSize(0):0;
                    boolean secondExists=compare && index<=sourceSize(1);
                    int current=secondExists?first+index:index;
                    byte[] image=png(current,angle,compare?1400:2000);
                    Raster bitmap=Platform.decode(image);
                    if(compare) {
                        Raster old=secondExists && index<=first?Platform.decode(png(index,angle,1400)):null;
                        bitmap.diff(old);
                    } else if(!scan) bitmap.fill(r,mode.equals("redact")?0:0xffffff);
                    PDPage src=pages.get(current-1);
                    PDRectangle b=src.getCropBox();
                    boolean swap=(src.getRotation()+angle)%180!=0;
                    page=bitmap.append(doc,swap?b.getHeight():b.getWidth(),swap?b.getWidth():b.getHeight());
                    if(scan){
                        if(ocr==null) throw new IOException("문자 인식 엔진이 필요합니다.");
                        try(PDPageContentStream s=new PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true)){
                            for(String line:ocr.lines(image)){
                                String[] fields=line.split("\t",5);
                                if(fields.length!=5 || fields[4].trim().isEmpty()) continue;
                                float[] pos=rectangle(String.join(",",Arrays.copyOf(fields,4)));
                                drawText(s,f,fields[4],area(page,pos),true);
                                recognized++;
                            }
                        }
                    }
                } else page=doc.getPage(i);
                if(mode.equals("text") || mode.equals("correct")) textOnPage(doc,page,r,f,text);
                if(mode.equals("note")){
                    PDAnnotationText note=new PDAnnotationText();
                    note.setContents(text);note.setRectangle(area(page,r));note.setPrinted(true);
                    note.setName(PDAnnotationText.NAME_COMMENT);
                    page.getAnnotations().add(note);
                }
                if(mode.equals("highlight")){
                    PDRectangle a=area(page,r);
                    PDAnnotationTextMarkup mark=new PDAnnotationTextMarkup("Highlight");
                    mark.setRectangle(a);
                    float l=a.getLowerLeftX(),b=a.getLowerLeftY(),x=a.getUpperRightX(),y=a.getUpperRightY();
                    mark.setQuadPoints(new float[]{l,y,x,y,l,b,x,b});
                    mark.setColor(new PDColor(new float[]{1,.83f,0},PDDeviceRGB.INSTANCE));
                    mark.setConstantOpacity(.42f); mark.setPrinted(true); page.getAnnotations().add(mark);
                    mark.constructAppearances();
                }
                if(form!=null){
                    PDTextField field=new PDTextField(form);
                    field.setPartialName("Field"+(i+1));
                    form.getFields().add(field);
                    PDAnnotationWidget w=field.getWidgets().get(0);
                    w.setRectangle(area(page,r)); w.setPage(page); w.setPrinted(true);
                    // Counter the page rotation so the field reads upright. Must precede setValue.
                    PDAppearanceCharacteristicsDictionary look=new PDAppearanceCharacteristicsDictionary(new COSDictionary());
                    look.setRotation(page.getRotation());
                    w.setAppearanceCharacteristics(look);
                    page.getAnnotations().add(w);
                    field.setValue(text);
                }
            }
            if(scan && recognized==0) throw new IOException("인식한 글자가 없습니다.");
            doc.save(output);
        }
        return output.toByteArray();
    }

    @Override public void close() throws IOException {
        IOException failure = null;
        for (PDDocument doc : sources) {
            try { doc.close(); } catch (IOException e) { failure = e; }
        }
        pages.clear();
        sources.clear();
        if (failure != null) throw failure;
    }
}
