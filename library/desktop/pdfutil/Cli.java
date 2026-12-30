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

    public static void main(String[] args) {
        try (PdfEngine engine = new PdfEngine()) {
            if (args.length < 4) throw new IllegalArgumentException("파일을 선택하세요.");
            String mode=args[0], range=args[1];
            int rotation=Integer.parseInt(args[2]);
            for(int i=3;i<args.length;i++) engine.add(Files.readAllBytes(Path.of(args[i])));
            byte[] result = switch (mode) {
                case "pdf","split" -> engine.export(range,rotation,mode.equals("split"));
                case "png" -> engine.images(range,rotation);
                case "preview" -> engine.png(PdfEngine.select(range,engine.size()).get(0),rotation,1100);
                case "count" -> Integer.toString(engine.size()).getBytes(StandardCharsets.UTF_8);
                case "replace","clearNotes","text","correct","note","form","redact","highlight","batch","compare","ocr" -> {
                    BufferedReader settings=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
                    String region=settings.readLine(),content=settings.readLine();
                    yield engine.process(mode,range,rotation,region==null?"":region,content==null?"":content,Cli::recognize);
                }
                default -> throw new IllegalArgumentException("지원하지 않는 형식입니다.");
            };
            System.out.write(result);
            System.out.flush();
            if(System.out.checkError()) throw new java.io.IOException("저장 실패");
        } catch (Exception e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }
}
