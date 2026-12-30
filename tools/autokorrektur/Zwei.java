// SPDX-License-Identifier: GPL-3.0-only
import com.android.inputmethod.latin.*;
import java.nio.file.*;
import java.util.*;
/** Wie oft stimmt das nächste Wort, wie oft die nächsten zwei? */
public class Zwei {
    record P(String w, int s) {}
    static Map<String, List<P>> cache = new HashMap<>();
    static List<P> next(String w0, boolean start) { return cache.computeIfAbsent(w0 + start, k -> {
        int[] count = new int[1], out = new int[48 * 18], sc = new int[18], idx = new int[18], ty = new int[18], conf = new int[1]; float[] w = {-1f};
        BinaryDictionary.getSuggestionsNative(Messen.dict, Messen.prox, Messen.session, new int[1], new int[1], new int[1], new int[1], new int[48], 0, new int[]{0, 0, 1, 0, 1000}, new int[][]{w0.codePoints().toArray()}, new boolean[]{start}, 1, count, out, sc, idx, ty, conf, w);
        List<P> l = new ArrayList<>(); for (int j = 0; j < count[0]; j++) { int n = 0; while (n < 48 && out[j * 48 + n] != 0) n++; l.add(new P(new String(out, j * 48, n), sc[j])); }
        l.sort((a, b) -> Integer.compare(b.s, a.s)); return l; }); }
    public static void main(String[] a) throws Exception {
        System.load(a[0]); Messen.setup(a[1]); int n = 0, t1 = 0, t3 = 0, n2 = 0, both = 0; List<double[]> r = new ArrayList<>(); List<String> show = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(a[2]))) { if (line.startsWith("#") || line.isBlank()) continue; String[] w = line.split(" ");
            for (int i = 1; i < w.length; i++) { List<P> l = next(w[i - 1], false); n++; String m = w[i];
                if (!l.isEmpty() && l.get(0).w.equalsIgnoreCase(m)) t1++; if (l.stream().limit(3).anyMatch(p -> p.w.equalsIgnoreCase(m))) t3++;
                if (l.isEmpty()) continue; String best = null; double bs = -1; int ps = 0, qs = 0;
                for (P p : l.subList(0, Math.min(3, l.size()))) { List<P> q = next(p.w, false); if (q.isEmpty()) continue; double s = p.s + q.get(0).s; if (s > bs) { bs = s; best = p.w + " " + q.get(0).w; ps = p.s; qs = q.get(0).s; } }
                if (best == null) continue; boolean ok = i + 1 < w.length && best.equalsIgnoreCase(m + " " + w[i + 1]); boolean half = best.toLowerCase().startsWith(m.toLowerCase() + " ");
                r.add(new double[]{Math.min(ps, qs), ok ? 1 : 0, half ? 1 : 0, bs}); show.add(String.format("%-14s → %-26s %d %d %s", w[i - 1], best, ps, qs, ok ? "RICHTIG" : half ? "halb" : "")); } }
        System.out.printf("Wörter %d, erstes richtig %.1f %%, unter drei %.1f %%%n", n, 100.0 * t1 / n, 100.0 * t3 / n);
        for (int g : new int[]{0, 120, 140, 150, 160, 170, 180, 190, 200}) { long c = r.stream().filter(x -> x[0] >= g).count(), ok = r.stream().filter(x -> x[0] >= g && x[1] == 1).count(), h = r.stream().filter(x -> x[0] >= g && x[2] == 1).count();
            System.out.printf("ab %3d: gezeigt %3d mal, beide richtig %d (%.0f %%), erstes richtig %d%n", g, c, ok, c == 0 ? 0 : 100.0 * ok / c, h); }
        show.stream().filter(s -> s.contains("RICHTIG") || s.contains("halb")).limit(40).forEach(System.out::println); System.out.println("--"); show.stream().filter(s -> !s.contains("RICHTIG") && !s.contains("halb")).limit(25).forEach(System.out::println);
    }
}
