package pdfutil;

import java.io.*;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.interactive.annotation.*;
import org.apache.pdfbox.pdmodel.interactive.form.*;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.color.*;
import org.apache.pdfbox.util.Matrix;
import java.util.*;
import java.util.zip.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

/** One session per worker. Input pages are numbered consecutively from one. */
public final class PdfEngine implements Closeable {
    private final List<PDDocument> sources = new ArrayList<>();
    private final List<PDPage> pages = new ArrayList<>();

    public int add(byte[] data) throws IOException {
        PDDocument doc = null;
        try {
            if (data.length > 3 && ((data[0] == -1 && data[1] == -40)
                    || (data[0] == -119 && data[1] == 'P' && data[2] == 'N'))) {
                doc = new PDDocument();
                PDImageXObject image = PDImageXObject.createFromByteArray(doc, data, "image");
                float scale = Math.min(595f / image.getWidth(), 842f / image.getHeight());
                float w = scale * image.getWidth(), h = scale * image.getHeight();
                PDPage page = new PDPage(new PDRectangle(w, h));
                doc.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
                    stream.drawImage(image, 0, 0, w, h);
                }
            } else {
                try { doc = PDDocument.load(data); }
                catch (InvalidPasswordException e) { throw new IOException("암호가 필요한 PDF입니다.", e); }
                if (doc.isEncrypted()) throw new IOException("보호된 PDF는 지원하지 않습니다.");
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
            for (int index : selection) {
                PDPage source = pages.get(index - 1);
                PDPage copy = target.importPage(source);
                copy.setResources(source.getResources());
                copy.setRotation(Math.floorMod(source.getRotation() + rotation, 360));
            }
            target.save(out);
        }
    }

    public byte[] export(String expression, int rotation, boolean split) throws IOException {
        List<Integer> selection = select(expression, size());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!split) write(selection, rotation, out);
        else try (ZipOutputStream zip = new ZipOutputStream(out)) {
            int n = 0;
            for (int page : selection) {
                zip.putNextEntry(new ZipEntry(String.format(Locale.ROOT, "page-%04d.pdf", ++n)));
                ByteArrayOutputStream single = new ByteArrayOutputStream();
                write(Collections.singletonList(page), rotation, single);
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

    public byte[] images(String expression, int rotation) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            int n = 0;
            for (int page : select(expression, size())) {
                zip.putNextEntry(new ZipEntry(String.format(Locale.ROOT, "page-%04d.png", ++n)));
                zip.write(png(page, rotation, 2000));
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
        PDRectangle b=page.getCropBox();
        float w=b.getWidth(),h=b.getHeight();
        try(PDPageContentStream s=new PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true)){
            s.transform(Matrix.getTranslateInstance(b.getLowerLeftX(),b.getLowerLeftY()));
            switch(page.getRotation()){
                case 90: s.transform(new Matrix(0,1,-1,0,w,0)); break;
                case 180:s.transform(new Matrix(-1,0,0,-1,w,h)); break;
                case 270:s.transform(new Matrix(0,-1,1,0,0,h)); break;
            }
            if(page.getRotation()%180!=0){float old=w;w=h;h=old;}
            drawText(s,f,text,new PDRectangle(r[0]*w,(1-r[3])*h,(r[2]-r[0])*w,(r[3]-r[1])*h),false);
        }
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
