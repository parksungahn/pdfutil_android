package pdfutil;

import java.io.*;
import java.util.*;
import org.apache.pdfbox.cos.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/**
 * Shrinks a document by re-encoding large images. Text and vector drawing stay as they are,
 * and so do images with transparency, masks, one-bit scans or special colour spaces.
 */
final class Compressor {
    private final PDDocument doc;
    private final int maxSide;
    private final float quality;
    private final Map<COSBase,PDImageXObject> replaced = new IdentityHashMap<>();
    private final Set<COSBase> visited = Collections.newSetFromMap(new IdentityHashMap<>());

    private Compressor(PDDocument doc, String level) {
        this.doc = doc;
        maxSide = "high".equals(level) ? 2400 : "small".equals(level) ? 1100 : 1700;
        quality = "high".equals(level) ? .82f : "small".equals(level) ? .45f : .65f;
    }

    /** level is high, medium or small. Returns the input when nothing gets smaller. */
    static byte[] compress(byte[] data, String level) throws IOException {
        try (PDDocument doc = PDDocument.load(data)) {
            Compressor compressor = new Compressor(doc, level);
            for (PDPage page : doc.getPages()) compressor.walk(page.getResources());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.size() < data.length ? out.toByteArray() : data;
        }
    }

    private void walk(PDResources resources) throws IOException {
        if (resources == null) return;
        for (COSName name : resources.getXObjectNames()) {
            PDXObject object = resources.getXObject(name);
            if (object instanceof PDFormXObject) {
                if (visited.add(object.getCOSObject())) walk(((PDFormXObject) object).getResources());
            } else if (object instanceof PDImageXObject) {
                COSBase key = object.getCOSObject();
                if (!replaced.containsKey(key)) replaced.put(key, smaller((PDImageXObject) object));
                PDImageXObject image = replaced.get(key);
                if (image != null) resources.put(name, image);
            }
        }
    }

    /** null when the image should be left alone. */
    private PDImageXObject smaller(PDImageXObject image) throws IOException {
        COSStream stream = (COSStream) image.getCOSObject();
        if (image.isStencil() || image.getBitsPerComponent() != 8 || stream.containsKey(COSName.SMASK)
                || stream.containsKey(COSName.MASK) || stream.containsKey(COSName.DECODE)
                || stream.getLength() < 20_000) return null;
        String colour = image.getColorSpace().getName();
        int channels = image.getColorSpace().getNumberOfComponents();
        if (!(colour.equals("DeviceRGB") || colour.equals("DeviceGray") || colour.equals("ICCBased"))
                || channels != 1 && channels != 3) return null;
        byte[] jpeg = Platform.jpeg(image, maxSide, quality);
        return jpeg.length < stream.getLength() * .9 ? JPEGFactory.createFromByteArray(doc, jpeg) : null;
    }
}
