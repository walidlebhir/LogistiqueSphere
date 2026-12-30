package org.saas.logisphere;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import static org.assertj.core.api.Assertions.assertThat;

/** Output-level verification: recover both machine-readable payloads from the downloaded vector PDF.
 * The decoder does not call the renderer or use its matrices, masks or codewords.
 */
final class LabelPdfContractAssertions {
    private record Rectangle(double x, double y, double w, double h) {}
    private static final String[] CODE128 = """
            212222 222122 222221 121223 121322 131222 122213 122312 132212 221213 221312 231212
            112232 122132 122231 113222 123122 123221 223211 221132 221231 213212 223112 312131
            311222 321122 321221 312212 322112 322211 212123 212321 232121 111323 131123 131321
            112313 132113 132311 211313 231113 231311 112133 112331 132131 113123 113321 133121
            313121 211331 231131 213113 213311 213131 311123 311321 331121 312113 312311 332111
            314111 221411 431111 111224 111422 121124 121421 141122 141221 112214 112412 122114
            122411 142112 142211 241211 221114 413111 241112 134111 111242 121142 121241 114212
            124112 124211 411212 421112 421211 212141 214121 412121 111143 111341 131141 114113
            114311 411113 411311 113141 114131 311141 411131 211412 211214 211232 2331112
            """.strip().split("\\s+");

    private LabelPdfContractAssertions() {}

    static void assertParcelCodes(byte[] pdf, String expected) {
        var m = Pattern.compile("(?m)^([0-9.]+) ([0-9.]+) ([0-9.]+) ([0-9.]+) re f$").matcher(
                new String(pdf, StandardCharsets.US_ASCII));
        var qr = new ArrayList<Rectangle>();
        var bars = new ArrayList<Rectangle>();
        while (m.find()) {
            var r = new Rectangle(Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)),
                    Double.parseDouble(m.group(3)), Double.parseDouble(m.group(4)));
            (r.w == r.h ? qr : bars).add(r);
        }
        assertThat(decodeQr(qr)).isEqualTo(expected);
        assertThat(decodeCode128(bars)).isEqualTo(expected);
    }

    private static String decodeQr(List<Rectangle> squares) {
        assertThat(squares).isNotEmpty();
        double module = squares.getFirst().w;
        double minX = squares.stream().mapToDouble(Rectangle::x).min().orElseThrow();
        double maxY = squares.stream().mapToDouble(Rectangle::y).max().orElseThrow();
        boolean[][] grid = new boolean[25][25];
        for (var r : squares) grid[(int)Math.round((maxY-r.y)/module)][(int)Math.round((r.x-minX)/module)] = true;
        // Format copy next to the top-right and bottom-left finder squares: error correction L, mask 0.
        int format = 0;
        for (int i=0; i<8; i++) if (grid[8][24-i]) format |= 1 << i;
        for (int i=8; i<15; i++) if (grid[10+i][8]) format |= 1 << i;
        assertThat(format).isEqualTo(0x77c4);
        var bits = new StringBuilder();
        int[] columns = {24,22,20,18,16,14,12,10,8,5,3,1};
        for (int pair=0; pair<columns.length; pair++) {
            for (int row=0;row<25;row++) {
                int y = pair%2==0 ? 24-row : row;
                for (int x : new int[]{columns[pair],columns[pair]-1}) {
                    if (reserved(x,y)) continue;
                    bits.append(grid[y][x] ^ ((x+y)%2==0) ? '1' : '0');
                }
            }
        }
        assertThat(bits.length()).isEqualTo(359);
        assertThat(bits.substring(0,4)).isEqualTo("0100");
        int count = Integer.parseInt(bits.substring(4,12),2);
        var decoded = new StringBuilder();
        for (int i=0;i<count;i++) decoded.append((char)Integer.parseInt(bits.substring(12+i*8,20+i*8),2));
        // Reed-Solomon verification via polynomial evaluation (all 10 syndromes must be zero).
        int[] exponent = new int[512], log = new int[256];
        for (int i=0,v=1;i<255;i++) {
            exponent[i]=v; log[v]=i; v*=2; if(v>=256) v^=285;
        }
        for (int i=255;i<512;i++) exponent[i]=exponent[i-255];
        for (int root=0;root<10;root++) {
            int syndrome=0;
            for (int i=0;i<44;i++) {
                int codeword = Integer.parseInt(bits.substring(i*8,i*8+8),2);
                syndrome = (syndrome==0 ? 0 : exponent[log[syndrome]+root]) ^ codeword;
            }
            assertThat(syndrome).as("QR RS syndrome %s", root).isZero();
        }
        return decoded.toString();
    }

    private static boolean reserved(int x,int y) {
        return (x<=8 && y<=8) || (x>=17 && y<=8) || (x<=8 && y>=17)
                || x==6 || y==6 || (x>=16 && x<=20 && y>=16 && y<=20);
    }

    private static String decodeCode128(List<Rectangle> bars) {
        assertThat(bars).isNotEmpty();
        bars.sort(Comparator.comparingDouble(Rectangle::x));
        double module = bars.getFirst().w / 2;
        var runs = new StringBuilder();
        double previousEnd = bars.getFirst().x;
        for (int i=0;i<bars.size();i++) {
            var r = bars.get(i);
            if (i>0) runs.append(Math.round((r.x-previousEnd)/module));
            runs.append(Math.round(r.w/module));
            previousEnd=r.x+r.w;
        }
        assertThat(runs.toString()).startsWith("211214").endsWith("2331112");
        var decoded = new StringBuilder();
        int checksum=104;
        for (int i=6;i<runs.length()-13;i+=6) {
            int code = List.of(CODE128).indexOf(runs.substring(i,i+6));
            assertThat(code).isBetween(0,94);
            checksum+=(i/6)*code;
            decoded.append((char)(code+32));
        }
        assertThat(runs.substring(runs.length()-13,runs.length()-7)).isEqualTo(CODE128[checksum%103]);
        return decoded.toString();
    }
}
