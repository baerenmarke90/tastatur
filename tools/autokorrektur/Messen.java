// SPDX-License-Identifier: GPL-3.0-only
import com.android.inputmethod.keyboard.ProximityInfo;
import com.android.inputmethod.latin.*;
import com.android.inputmethod.latin.utils.*;
import java.nio.file.*;
import java.util.*;

/** Der Vorschlags-Teil der Tastatur am Mac, ohne Handy: Wörterbuch und die Maße der deutschen Tastatur. */
public class Messen {
    record Key(int code, int x, int y, int w, int h) {}
    record Info(String word, int score, int kind) { boolean ok() { return (kind & 0x10000000) != 0; } }
    static final int W = 1080, H = 684, GW = 32, GH = 16, MAX = 48, RES = 18;
    static final List<Key> keys = new ArrayList<>();
    static long dict, prox, session;
    static int[] pc;

    static void row(String s, double x, double w, int y) { for (char c : s.toCharArray()) { keys.add(new Key(c, (int) x + 6, y, (int) w - 12, 132)); x += w; } }

    public static void setup(String path) throws Exception {
        double b = 1068;
        row("qwertzuiopü", 6, b / 11, 15); row("asdfghjklöä", 6, b / 11, 176); row("yxcvbnm", 6 + .15 * b, b * .1, 337);
        row(",", 6 + .15 * b, b * .1, 498); keys.add(new Key(' ', (int) (6 + .35 * b) + 6, 498, (int) (.4 * b) - 12, 132)); row(".", 6 + .75 * b, b * .1, 498);
        int cw = (W + GW - 1) / GW, ch = (H + GH - 1) / GH, common = 97; double t = (int) (common * 1.2);
        pc = new int[GW * GH * 16]; Arrays.fill(pc, -1);
        for (int gy = 0; gy < GH; gy++) for (int gx = 0; gx < GW; gx++) { int n = 0, i = gy * GW + gx, cx = gx * cw + cw / 2, cy = gy * ch + ch / 2;
            for (Key k : keys) { int ex = Math.max(k.x, Math.min(cx, k.x + k.w)), ey = Math.max(k.y, Math.min(cy, k.y + k.h)); if ((cx - ex) * (cx - ex) + (cy - ey) * (cy - ey) < t * t && n < 16) pc[i * 16 + n++] = k.code; } }
        int n = keys.size(); int[] xs = new int[n], ys = new int[n], ws = new int[n], hs = new int[n], cs = new int[n];
        for (int i = 0; i < n; i++) { Key k = keys.get(i); xs[i] = k.x; ys[i] = k.y; ws[i] = k.w; hs[i] = k.h; cs[i] = k.code; }
        // touch_position_correction_data_holo, wie ProximityInfo.java: in vierreihigen Tastaturen an
        double[][] t3 = {{.0038756, -.0005677, .1577026}, {-.0236678, .0381731, .1529972}, {-.0086827, .0880847, .1522819}};
        float[] sx = new float[n], sy = new float[n], sr = new float[n];
        for (int i = 0; i < n; i++) { Key k = keys.get(i); double hw = k.w + 13, hh = 161, x0 = k.x - 6, y0 = k.y; int r = (int) (y0 / 161);
            sx[i] = (float) (x0 + hw / 2); sy[i] = (float) (y0 + hh / 2); sr[i] = (float) (.15 * Math.hypot(common, 161));
            if (r < 3) { sx[i] += t3[r][0] * hw; sy[i] += t3[r][1] * hh; sr[i] = (float) (t3[r][2] * Math.hypot(hw, hh)); } }
        boolean korr = !"aus".equals(System.getProperty("korrektur"));
        prox = ProximityInfo.setProximityInfoNative(W, H, GW, GH, common, 161, pc, n, xs, ys, ws, hs, cs, korr ? sx : null, korr ? sy : null, korr ? sr : null);
        long size = Files.size(Path.of(path));
        dict = BinaryDictionary.openNative(path, 0, size, false);
        if (dict == 0) throw new IllegalStateException("Wörterbuch nicht geöffnet");
        session = DicTraverseSession.setDicTraverseSessionNative("de", size);
        DicTraverseSession.initDicTraverseSessionNative(session, dict, null, 0);
    }

    /** Häufigkeit im Wörterbuch von 0 bis 255, -1 wenn es das Wort nicht kennt */
    static int prob(String w) { return BinaryDictionary.getProbabilityNative(dict, w.codePoints().toArray()); }
    static double[] platz(char c) { String[] r = {"qwertzuiopü", "asdfghjklöä", "yxcvbnm"}; for (int i = 0; i < 3; i++) { int j = r[i].indexOf(c); if (j >= 0) return new double[]{i == 2 ? 1.65 + j * 1.1 : j, i}; } return null; }
    /** liegt auf der Tastatur direkt daneben, wie Certainty.isNeighbor */
    static boolean daneben(char a, char b) { double[] p = platz(a), q = platz(b); return p != null && q != null && Math.abs(p[0] - q[0]) <= 1.2 && Math.abs(p[1] - q[1]) <= 1; }
}
