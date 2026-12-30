package org.saas.logisphere.document.service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Small dependency-free renderer for the fixed, ASCII parcel identifiers allocated by Booking.
 * PDF 1.4 vector geometry, QR Model 2 version 2-L (byte mode), and Code 128-B.
 * Neither external services nor untrusted strings are used in the PDF syntax.
 */
final class ParcelLabelPdf {
    private static final int N = 25;
    private static final String[] CODE128 = (
            "212222 222122 222221 121223 121322 131222 122213 122312 132212 221213 221312 231212 " +
            "112232 122132 122231 113222 123122 123221 223211 221132 221231 213212 223112 312131 " +
            "311222 321122 321221 312212 322112 322211 212123 212321 232121 111323 131123 131321 " +
            "112313 132113 132311 211313 231113 231311 112133 112331 132131 113123 113321 133121 " +
            "313121 211331 231131 213113 213311 213131 311123 311321 331121 312113 312311 332111 " +
            "314111 221411 431111 111224 111422 121124 121421 141122 141221 112214 112412 122114 " +
            "122411 142112 142211 241211 221114 413111 241112 134111 111242 121142 121241 114212 " +
            "124112 124211 411212 421112 421211 212141 214121 412121 111143 111341 131141 114113 " +
            "114311 411113 411311 113141 114131 311141 411131 211412 211214 211232 2331112").split(" ");

    private ParcelLabelPdf() {}

    static byte[] render(String tracking, String parcel) {
        if (!tracking.matches("[A-Z0-9-]{1,30}") || !parcel.equals(tracking + "-1")) {
            throw new IllegalArgumentException("Unsupported parcel identifier");
        }
        var out = new StringBuilder("0 g\n");
        out.append("BT /F1 16 Tf 22 265 Td (LogiFlow - Etiquette colis) Tj ET\n");
        text(out, 22, 238, 12, "Suivi : " + tracking);
        text(out, 22, 218, 11, "Colis : " + parcel);
        // 4-module QR quiet zone, 10-module Code 128 quiet zones, no decorative marks around either.
        boolean[][] matrix = qr(parcel);
        for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
            if (matrix[y][x]) rect(out, 130 + 4 * x, 95 + 4 * (N - 1 - y), 4, 4);
        }
        String bars = code128(parcel);
        int total = bars.chars().map(c -> c - '0').sum();
        double scale = 300.0 / (total + 20);
        double x = 30 + 10 * scale;
        for (int i = 0; i < bars.length(); i++) {
            double width = (bars.charAt(i) - '0') * scale;
            if (i % 2 == 0) rect(out, x, 38, width, 40);
            x += width;
        }
        text(out, 22, 17, 10, parcel);
        byte[] stream = ascii(out.toString());
        return pdf(stream);
    }

    static String code128(String value) {
        int checksum = 104;
        var result = new StringBuilder(CODE128[104]);
        for (int i = 0; i < value.length(); i++) {
            int symbol = value.charAt(i) - 32;
            if (symbol < 0 || symbol > 94) throw new IllegalArgumentException("Code 128-B requires printable ASCII");
            result.append(CODE128[symbol]);
            checksum += (i + 1) * symbol;
        }
        return result.append(CODE128[checksum % 103]).append(CODE128[106]).toString();
    }

    static boolean[][] qr(String value) {
        byte[] input = ascii(value);
        if (input.length > 32) throw new IllegalArgumentException("QR version 2-L capacity exceeded");
        int[] words = new int[44]; // 34 data + 10 Reed-Solomon ECC; one block.
        int bit = writeBits(words, 0, 4, 4); // byte mode
        bit = writeBits(words, bit, input.length, 8);
        for (byte b : input) bit = writeBits(words, bit, b & 255, 8);
        bit += Math.min(4, 272 - bit);
        bit = (bit + 7) / 8 * 8;
        for (int i = bit / 8, pad = 0; i < 34; i++, pad++) words[i] = pad % 2 == 0 ? 236 : 17;
        addEcc(words);

        var matrix = new boolean[N][N];
        var reserved = new boolean[N][N];
        for (int i = 0; i < N; i++) {
            set(matrix, reserved, 6, i, i % 2 == 0);
            set(matrix, reserved, i, 6, i % 2 == 0);
        }
        finder(matrix, reserved, 3, 3);
        finder(matrix, reserved, N - 4, 3);
        finder(matrix, reserved, 3, N - 4);
        for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
            set(matrix, reserved, 18 + dx, 18 + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
        }
        // L error correction, mask 0; BCH format bits XOR 0x5412.
        int format = 0x77c4;
        for (int i = 0; i <= 5; i++) set(matrix, reserved, 8, i, flag(format, i));
        set(matrix, reserved, 8, 7, flag(format, 6));
        set(matrix, reserved, 8, 8, flag(format, 7));
        set(matrix, reserved, 7, 8, flag(format, 8));
        for (int i = 9; i < 15; i++) set(matrix, reserved, 14 - i, 8, flag(format, i));
        for (int i = 0; i < 8; i++) set(matrix, reserved, N - 1 - i, 8, flag(format, i));
        for (int i = 8; i < 15; i++) set(matrix, reserved, 8, N - 15 + i, flag(format, i));
        set(matrix, reserved, 8, N - 8, true);
        int index = 0;
        for (int right = N - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            boolean up = ((right + 1) & 2) == 0;
            for (int row = 0; row < N; row++) {
                int y = up ? N - 1 - row : row;
                for (int x = right; x >= right - 1; x--) {
                    if (reserved[y][x]) continue;
                    boolean data = index < 352 && flag(words[index / 8], 7 - index % 8);
                    matrix[y][x] = data ^ ((x + y) % 2 == 0);
                    index++;
                }
            }
        }
        if (index != 359) throw new IllegalStateException("Invalid QR layout");
        return matrix;
    }

    private static void finder(boolean[][] m, boolean[][] r, int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int x = cx + dx, y = cy + dy, d = Math.max(Math.abs(dx), Math.abs(dy));
            if (x >= 0 && x < N && y >= 0 && y < N) set(m, r, x, y, d != 2 && d != 4);
        }
    }

    private static boolean flag(int n, int bit) { return ((n >>> bit) & 1) != 0; }
    private static void set(boolean[][] m, boolean[][] r, int x, int y, boolean color) {
        m[y][x] = color; r[y][x] = true;
    }
    private static int writeBits(int[] words, int offset, int value, int count) {
        for (int i = count - 1; i >= 0; i--, offset++) if (flag(value, i)) words[offset / 8] |= 1 << (7 - offset % 8);
        return offset;
    }
    private static int multiply(int a, int b) {
        int result = 0;
        while (b != 0) {
            if ((b & 1) != 0) result ^= a;
            b >>>= 1;
            a <<= 1;
            if ((a & 256) != 0) a ^= 0x11d;
        }
        return result;
    }
    private static void addEcc(int[] words) {
        int[] divisor = new int[10];
        divisor[9] = 1;
        int root = 1;
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 10; j++) {
                divisor[j] = multiply(divisor[j], root);
                if (j < 9) divisor[j] ^= divisor[j + 1];
            }
            root = multiply(root, 2);
        }
        int[] remainder = new int[10];
        for (int i = 0; i < 34; i++) {
            int factor = words[i] ^ remainder[0];
            for (int j = 0; j < 10; j++) {
                remainder[j] = (j == 9 ? 0 : remainder[j + 1]) ^ multiply(divisor[j], factor);
            }
        }
        System.arraycopy(remainder, 0, words, 34, 10);
    }

    private static void text(StringBuilder out, int x, int y, int size, String text) {
        out.append("BT /F1 ").append(size).append(" Tf ").append(x).append(' ').append(y)
                .append(" Td (").append(text).append(") Tj ET\n");
    }
    private static void rect(StringBuilder out, double x, double y, double w, double h) {
        out.append(String.format(Locale.ROOT, "%.3f %.3f %.3f %.3f re f\n", x, y, w, h));
    }
    private static byte[] ascii(String text) { return text.getBytes(StandardCharsets.US_ASCII); }
    private static byte[] pdf(byte[] stream) {
        var out = new ByteArrayOutputStream();
        out.writeBytes(ascii("%PDF-1.4\n"));
        String[] objects = {
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 360 290] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
                "<< /Length " + stream.length + " >>\nstream\n" + new String(stream, StandardCharsets.US_ASCII) + "endstream"
        };
        int[] offsets = new int[objects.length + 1];
        for (int i = 0; i < objects.length; i++) {
            offsets[i + 1] = out.size();
            out.writeBytes(ascii((i + 1) + " 0 obj\n" + objects[i] + "\nendobj\n"));
        }
        int xref = out.size();
        out.writeBytes(ascii("xref\n0 6\n0000000000 65535 f \n"));
        for (int i = 1; i < offsets.length; i++) out.writeBytes(ascii(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i])));
        out.writeBytes(ascii("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n"));
        return out.toByteArray();
    }
}
