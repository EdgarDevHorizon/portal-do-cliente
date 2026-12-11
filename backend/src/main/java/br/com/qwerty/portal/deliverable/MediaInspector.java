package br.com.qwerty.portal.deliverable;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Confere se o conteudo do arquivo bate com o tipo declarado (assinatura dos primeiros bytes)
 * e le as dimensoes de imagens sem decodificar o arquivo inteiro.
 */
final class MediaInspector {

    private MediaInspector() {
    }

    static boolean matches(MediaKind kind, String mimeType, InputStream in) throws IOException {
        byte[] h = in.readNBytes(16);
        return switch (kind) {
            case VIDEO -> "video/webm".equals(mimeType) ? startsWith(h, 0x1A, 0x45, 0xDF, 0xA3)
                    : h.length >= 8 && new String(Arrays.copyOfRange(h, 4, 8), java.nio.charset.StandardCharsets.US_ASCII)
                            .equals("ftyp");
            case IMAGE -> switch (mimeType) {
                case "image/png" -> startsWith(h, 0x89, 0x50, 0x4E, 0x47);
                case "image/jpeg" -> startsWith(h, 0xFF, 0xD8, 0xFF);
                case "image/webp" -> startsWith(h, 'R', 'I', 'F', 'F') && h.length >= 12
                        && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P';
                default -> false;
            };
            case PDF -> startsWith(h, '%', 'P', 'D', 'F', '-');
        };
    }

    /** Largura e altura, ou null se o formato nao tem leitor no Java (ex.: WebP). */
    static int[] imageSize(InputStream in) throws IOException {
        try (ImageInputStream iis = ImageIO.createImageInputStream(in)) {
            if (iis == null) {
                return null;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                return new int[] {reader.getWidth(0), reader.getHeight(0)};
            } finally {
                reader.dispose();
            }
        }
    }

    private static boolean startsWith(byte[] h, int... signature) {
        if (h.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((h[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
