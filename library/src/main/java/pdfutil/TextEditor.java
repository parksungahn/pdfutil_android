package pdfutil;

import java.io.*;
import java.util.*;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.*;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdfwriter.ContentStreamWriter;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.font.PDFont;

/** Limited replacement inside a single visible text run. No fallback font or reflow. */
final class TextEditor {
    private static String decode(PDFont font, byte[] bytes) throws IOException {
        ByteArrayInputStream in=new ByteArrayInputStream(bytes);
        StringBuilder result=new StringBuilder();
        while(in.available()>0) {
            String value=font.toUnicode(font.readCode(in));
            if(value==null) return null;
            result.append(value);
        }
        return result.toString();
    }
    private static boolean replace(PDFont font,COSString token,String find,String replacement) throws IOException {
        String old=decode(font,token.getBytes());
        if(old==null || !old.contains(find))return false;
        String edited=old.replace(find,replacement);
        try {
            byte[] bytes=font.encode(edited);
            if(!edited.equals(decode(font,bytes))) throw new IOException("원본 글꼴 인코딩이 맞지 않습니다.");
            token.setValue(bytes);
            return true;
        }catch(IllegalArgumentException|UnsupportedOperationException ex){
            throw new IOException("원본 글꼴에 없는 문자입니다. 영역 글자 교체를 사용하세요.",ex);
        }
    }
    static boolean change(PDDocument doc,PDPage page,String find,String replacement) throws IOException {
        if(find.isEmpty() || find.equals(replacement))throw new IOException("찾을 글자와 새 글자를 다르게 입력하세요.");
        if(page.getResources()==null || !page.hasContents())return false;
        PDFStreamParser parser=new PDFStreamParser(page);
        List<Object> tokens;
        try { parser.parse(); tokens=parser.getTokens(); }
        finally {Platform.closeParser(parser);}
        PDFont font=null;
        int rendering=0;
        List<PDFont> fonts=new ArrayList<>();
        List<Integer> renderModes=new ArrayList<>();
        boolean changed=false;
        for(int i=0;i<tokens.size();i++){
            if(!(tokens.get(i) instanceof Operator))continue;
            String op=((Operator)tokens.get(i)).getName();
            if("q".equals(op)){fonts.add(font);renderModes.add(rendering);}
            if("Q".equals(op) && !fonts.isEmpty()){
                font=fonts.remove(fonts.size()-1);rendering=renderModes.remove(renderModes.size()-1);
            }
            if("Tf".equals(op) && i>=2 && tokens.get(i-2) instanceof COSName)
                font=page.getResources().getFont((COSName)tokens.get(i-2));
            if("Tr".equals(op) && i>0 && tokens.get(i-1) instanceof COSNumber)
                rendering=((COSNumber)tokens.get(i-1)).intValue();
            if(i==0 || font==null || rendering==3 || rendering==7)continue;
            Object arg=tokens.get(i-1);
            if("Tj".equals(op) && arg instanceof COSString)
                changed|=replace(font,(COSString)arg,find,replacement);
            if("TJ".equals(op) && arg instanceof COSArray)
                for(COSBase value:(COSArray)arg)if(value instanceof COSString)
                    changed|=replace(font,(COSString)value,find,replacement);
        }
        if(changed){
            PDStream stream=new PDStream(doc);
            try(OutputStream out=stream.createOutputStream(COSName.FLATE_DECODE)){
                new ContentStreamWriter(out).writeTokens(tokens);
            }
            page.setContents(stream);
        }
        return changed;
    }
}
