package pdfutil;

import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public final class Cli {
    // stdout carries binary document data only. Never pass user filenames to a shell.
    private static List<String> recognize(byte[] image) throws IOException {
        String helper=System.getProperty("pdfutil.ocr");
        if(helper==null) throw new IOException("OCR 실행 파일이 필요합니다.");
        Process process=new ProcessBuilder(helper).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try {
            try(OutputStream in=process.getOutputStream()){ in.write(image); }
            try(BufferedReader reader=process.inputReader(StandardCharsets.UTF_8)){
                List<String> lines=reader.lines().toList();
                if(process.waitFor()!=0) throw new IOException("OCR 실패");
                return lines;
            }
        } catch(InterruptedException ex) {
            Thread.currentThread().interrupt(); throw new IOException(ex);
        } finally {process.destroy();}
    }

    private static String line(BufferedReader in) throws IOException {
        String value=in.readLine();
        return value==null?"":value;
    }

    public static void main(String[] args) {
        try (PdfEngine engine = new PdfEngine()) {
            if (args.length < 4) throw new IllegalArgumentException("파일을 선택하세요.");
            String mode=args[0], range=args[1];
            int rotation=Integer.parseInt(args[2]);
            // Secrets and images arrive on stdin, never as arguments: region, text, base64 stamp,
            // then one password line per input file. Missing lines mean empty.
            BufferedReader settings=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
            String region=line(settings),content=line(settings),stamp=line(settings);
            if(!stamp.isEmpty()) engine.setStamp(Base64.getDecoder().decode(stamp));
            for(int i=3;i<args.length;i++) engine.add(Files.readAllBytes(Path.of(args[i])),line(settings));
            byte[] result = switch (mode) {
                case "pdf" -> engine.export(range,rotation,false);
                case "split" -> engine.split(range,rotation,content.isEmpty()?1:Integer.parseInt(content));
                case "png" -> engine.images(range,rotation);
                case "jpg" -> engine.images(range,rotation,true);
                case "preview" -> engine.png(PdfEngine.select(range,engine.size()).get(0),rotation,1100);
                case "count" -> Integer.toString(engine.size()).getBytes(StandardCharsets.UTF_8);
                case "number","crop","sign","watermark","protect","compress","replace","clearNotes","text","correct","note",
                     "form","redact","highlight","batch","compare","ocr" ->
                    engine.process(mode,range,rotation,region,content,Cli::recognize);
                default -> throw new IllegalArgumentException("지원하지 않는 형식입니다.");
            };
            System.out.write(result);
            System.out.flush();
            if(System.out.checkError()) throw new java.io.IOException("저장 실패");
        } catch (PdfEngine.PasswordRequired e) {
            System.err.println(e.getMessage());
            System.exit(3);
        } catch (Exception e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }
}
