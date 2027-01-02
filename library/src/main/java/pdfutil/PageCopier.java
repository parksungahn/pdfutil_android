package pdfutil;

import java.io.*;
import java.util.*;
import org.apache.pdfbox.cos.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;

/**
 * Deep copy of selected pages that never follows a reference into a page that was not selected.
 * PDDocument.importPage keeps links, fields and threads pointing at the source document,
 * so saving its result stores excluded pages inside the new file.
 */
final class PageCopier {
    private final PDDocument target;
    /** Objects shared by all copied pages: fonts, images, and source page to copied page. */
    private final Map<COSBase,COSBase> shared = new IdentityHashMap<>();

    private PageCopier(PDDocument target) { this.target = target; }

    static void copy(PDDocument target, List<PDPage> pages) throws IOException {
        PageCopier copier = new PageCopier(target);
        List<COSDictionary> copies = new ArrayList<>();
        for (PDPage source : pages) {
            COSDictionary copy = new COSDictionary();
            copy.setItem(COSName.TYPE, COSName.PAGE);
            target.addPage(new PDPage(copy));
            copies.add(copy);
            if (!copier.shared.containsKey(source.getCOSObject())) copier.shared.put(source.getCOSObject(), copy);
        }
        for (int i = 0; i < pages.size(); i++) copier.fill(pages.get(i), copies.get(i));
    }

    private void fill(PDPage source, COSDictionary copy) throws IOException {
        for (Map.Entry<COSName,COSBase> entry : source.getCOSObject().entrySet()) {
            String key = entry.getKey().getName();
            // B (article beads) chains to other pages. The rest is set below.
            if (!Arrays.asList("Type","Parent","Annots","B","Resources","MediaBox","CropBox","Rotate").contains(key))
                copy.setItem(entry.getKey(), clone(entry.getValue(), null));
        }
        // These may be inherited from the source page tree.
        if (source.getResources() != null)
            copy.setItem(COSName.RESOURCES, clone(source.getResources().getCOSObject(), null));
        PDPage page = new PDPage(copy);
        page.setMediaBox(new PDRectangle((COSArray) clone(source.getMediaBox().getCOSArray(), null)));
        page.setCropBox(new PDRectangle((COSArray) clone(source.getCropBox().getCOSArray(), null)));

        COSBase annotations = source.getCOSObject().getDictionaryObject(COSName.ANNOTS);
        if (!(annotations instanceof COSArray)) return;
        COSArray list = (COSArray) annotations, result = new COSArray();
        // A page selected twice gets its own annotations, so edits do not apply twice.
        Map<COSBase,COSBase> own = new IdentityHashMap<>();
        own.put(source.getCOSObject(), copy);
        for (int i = 0; i < list.size(); i++) {
            COSBase item = list.getObject(i);
            if (item instanceof COSDictionary) own.put(item, new COSDictionary());
        }
        for (int i = 0; i < list.size(); i++) {
            COSBase item = list.getObject(i);
            if (!(item instanceof COSDictionary)) continue;
            COSDictionary from = (COSDictionary) item, to = (COSDictionary) own.get(item);
            boolean widget = COSName.getPDFName("Widget").equals(from.getCOSName(COSName.SUBTYPE));
            for (Map.Entry<COSName,COSBase> entry : from.entrySet()) {
                // A widget's parent field holds the values of fields on other pages.
                if (widget && entry.getKey().equals(COSName.PARENT)) continue;
                to.setItem(entry.getKey(), clone(entry.getValue(), own));
            }
            result.add(to);
        }
        copy.setItem(COSName.ANNOTS, result);
    }

    private COSBase clone(COSBase value, Map<COSBase,COSBase> own) throws IOException {
        if (value instanceof COSObject) value = ((COSObject) value).getObject();
        if (value == null) return COSNull.NULL;
        if (own != null && own.containsKey(value)) return own.get(value);
        COSBase done = shared.get(value);
        if (done != null) return done;
        if (value instanceof COSArray) {
            COSArray copy = new COSArray();
            shared.put(value, copy);
            for (COSBase item : (COSArray) value) copy.add(clone(item, own));
            return copy;
        }
        if (!(value instanceof COSDictionary)) return value;
        COSDictionary from = (COSDictionary) value;
        COSName type = from.getCOSName(COSName.TYPE);
        // Selected pages are already mapped, so any page reached here was excluded.
        if (COSName.PAGE.equals(type) || COSName.PAGES.equals(type)) return COSNull.NULL;
        COSDictionary copy;
        if (from instanceof COSStream) {
            COSStream stream = target.getDocument().createCOSStream();
            try (InputStream in = ((COSStream) from).createRawInputStream();
                 OutputStream out = stream.createRawOutputStream()) {
                byte[] buffer = new byte[16384];
                for (int n; (n = in.read(buffer)) != -1;) out.write(buffer, 0, n);
            }
            copy = stream;
        } else copy = new COSDictionary();
        shared.put(value, copy);
        for (Map.Entry<COSName,COSBase> entry : from.entrySet())
            if (!(from instanceof COSStream && entry.getKey().equals(COSName.LENGTH)))
                copy.setItem(entry.getKey(), clone(entry.getValue(), own));
        return copy;
    }
}
