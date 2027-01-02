package pdfutil;

/** Reads the orientation tag of a JPEG. PDF viewers ignore it, so it has to be applied on the page. */
final class Exif {
    /** 1 to 8 as defined by EXIF; 1 when absent or unreadable. */
    static int orientation(byte[] d) {
        try {
            for (int at = 2; (d[at] & 255) == 0xff;) {
                int marker = d[at + 1] & 255, length = (d[at + 2] & 255) << 8 | (d[at + 3] & 255);
                if (marker == 0xda || length < 2) break;
                if (marker == 0xe1 && d[at + 4] == 'E' && d[at + 5] == 'x' && d[at + 6] == 'i' && d[at + 7] == 'f') {
                    int tiff = at + 10;
                    boolean little = d[tiff] == 'I';
                    int directory = tiff + number(d, tiff + 4, 4, little);
                    int count = number(d, directory, 2, little);
                    for (int i = 0; i < count; i++) {
                        int entry = directory + 2 + i * 12;
                        if (number(d, entry, 2, little) == 0x0112) {
                            int value = number(d, entry + 8, 2, little);
                            return value >= 1 && value <= 8 ? value : 1;
                        }
                    }
                }
                at += 2 + length;
            }
        } catch (IndexOutOfBoundsException e) {
            return 1;
        }
        return 1;
    }

    private static int number(byte[] d, int at, int size, boolean little) {
        int value = 0;
        for (int i = 0; i < size; i++) value = value << 8 | (d[at + (little ? size - 1 - i : i)] & 255);
        return value;
    }
}
