// SPDX-License-Identifier: GPL-3.0-only
import com.android.inputmethod.latin.*;
import com.android.inputmethod.latin.utils.*;
import java.nio.file.*;
import java.util.*;
/** Lernt Sätze k mal, wie das Verlaufs-Wörterbuch, und sagt dann die nächsten zwei Wörter voraus. */
public class Lernen {
    record P(String w, int s) {}
    static long d;
    static int[][] ctx(List<String> before, boolean[] bos) { int[][] c = new int[3][0]; int k = 0; for (int i = before.size() - 1; i >= 0 && k < 3; i--) c[k++] = before.get(i).codePoints().toArray(); if (k < 3) bos[k] = true; return c; }
    static int n(List<String> b) { return Math.min(3, b.size() + 1); }
    static List<P> next(List<String> before) { boolean[] bos = new boolean[3]; int[][] c = ctx(before, bos);
        int[] count = new int[1], out = new int[48 * 18], sc = new int[18], idx = new int[18], ty = new int[18], conf = new int[1]; float[] w = {-1f};
        BinaryDictionary.getSuggestionsNative(d, Messen.prox, Messen.session, new int[1], new int[1], new int[1], new int[1], new int[48], 0, new int[]{0, 0, 1, 0, 1000}, c, bos, n(before), count, out, sc, idx, ty, conf, w);
        List<P> l = new ArrayList<>(); for (int j = 0; j < count[0]; j++) { int n = 0; while (n < 48 && out[j * 48 + n] != 0) n++; l.add(new P(new String(out, j * 48, n), sc[j])); } l.sort((a, b) -> Integer.compare(b.s, a.s)); return l; }
    public static void main(String[] a) throws Exception {
        System.load(a[0]); Messen.setup(a[1]); List<String[]> S = new ArrayList<>(); for (String x : Files.readAllLines(Path.of(a[2]))) if (!x.startsWith("#") && !x.isBlank()) S.add(x.split(" "));
        for (int k = 1; k <= 6; k++) { int t0 = 1767000000; d = BinaryDictionary.createOnMemoryNative(403, "de", new String[]{"dictionary", "locale", "version", "USES_FORGETTING_CURVE", "HAS_HISTORICAL_INFO"}, new String[]{"h", "de", "" + t0, "1", "1"});
            if (d == 0) throw new IllegalStateException("kein Verlauf"); int t = t0; Random z = new Random(3);
            for (int day = 0; day < k; day++) { List<String[]> o = new ArrayList<>(S); Collections.shuffle(o, z); for (String[] w : o) { t += 300; BinaryDictionaryUtils.setCurrentTimeForTestNative(t); List<String> b = new ArrayList<>();
                for (int i = 0; i < w.length; i++) { boolean[] bos = new boolean[3]; int[][] c = ctx(b, bos); String x = i == 0 ? w[0].toLowerCase() : w[i]; if (i == 0) x = w[0]; BinaryDictionary.updateEntriesForWordWithNgramContextNative(d, java.util.Arrays.copyOf(c, n(b)), java.util.Arrays.copyOf(bos, n(b)), x.codePoints().toArray(), true, 1, t); b.add(x); } } t += 60000; }
            BinaryDictionaryUtils.setCurrentTimeForTestNative(t);
            int all = 0, one = 0; int[] g = {0, 100, 130, 150, 170, 185, 200}; int[] shown = new int[g.length], ok = new int[g.length]; StringBuilder ex = new StringBuilder();
            for (String[] w : S) { List<String> b = new ArrayList<>(); for (int i = 0; i + 1 < w.length; i++) { if (i > 0) { all++; List<P> l = next(b); if (!l.isEmpty()) { P p = l.get(0); if (p.w.equalsIgnoreCase(w[i])) one++; List<String> b2 = new ArrayList<>(b); b2.add(p.w); List<P> q = next(b2); if (!q.isEmpty()) { int m = Math.min(p.s, q.get(0).s); boolean r = (p.w + " " + q.get(0).w).equalsIgnoreCase(w[i] + " " + w[i + 1]); for (int j = 0; j < g.length; j++) if (m >= g[j]) { shown[j]++; if (r) ok[j]++; } if (all % 23 == 0) ex.append("  " + String.join(" ", b) + " → " + p.w + "(" + p.s + ") " + q.get(0).w + "(" + q.get(0).s + ")\n"); } } } b.add(w[i]); } }
            System.out.printf("%d mal geschrieben: Stellen %d, erstes Wort richtig %d%%", k, all, 100 * one / all); for (int j = 0; j < g.length; j++) System.out.printf(" | ab %d: %d gezeigt, %d%% richtig", g[j], shown[j], shown[j] == 0 ? 0 : 100 * ok[j] / shown[j]); System.out.println(); if (k == 3) System.out.print(ex); }
    }
}
