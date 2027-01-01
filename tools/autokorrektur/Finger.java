// SPDX-License-Identifier: GPL-3.0-only
import com.android.inputmethod.latin.*;
import java.util.*;
import java.util.regex.Pattern;
/** Tippt Wörter mit ungenauen Fingern und fragt das Wörterbuch der Tastatur nach Kandidaten, mit den Wörtern davor wie Suggest.kt. */
public class Finger {
    record Tap(char c, int x, int y) {}
    static final Pattern WORT = Pattern.compile("[\\p{L}]+(?:['’-][\\p{L}]+)*"), TEIL = Pattern.compile("[^.!?:;,„“”\"()–—]+");
    static final Messen.Key[] taste = new Messen.Key[600];
    static void laden(String lib, String dict) throws Exception { System.load(lib); Messen.setup(dict); for (var k : Messen.keys) if (Character.isLetter(k.code())) taste[k.code()] = k; }
    static int nummer(char c) { return c >= 'a' && c <= 'z' ? c - 'a' : c == 'ä' ? 26 : c == 'ö' ? 27 : c == 'ü' ? 28 : 29; }
    static List<Tap> grossAnfangen(List<Tap> taps) { List<Tap> l = new ArrayList<>(taps); if (!l.isEmpty()) { Tap t = l.get(0); l.set(0, new Tap(Character.toUpperCase(t.c()), t.x(), t.y())); } return l; }

    static List<Messen.Info> fragen(List<Tap> taps, List<String> davor) {
        int n = taps.size(), k = Math.min(3, Math.max(1, davor.size())); int[] cp = new int[48], xs = new int[Math.max(n, 1)], ys = new int[Math.max(n, 1)]; Arrays.fill(cp, -1);
        for (int i = 0; i < n; i++) { cp[i] = taps.get(i).c; xs[i] = taps.get(i).x; ys[i] = taps.get(i).y; }
        int[][] vor = new int[k][]; boolean[] anfang = new boolean[k];
        if (davor.isEmpty()) { vor[0] = new int[0]; anfang[0] = true; } else if (davor.get(davor.size() - 1).equals(",")) { k = 1; vor = new int[][]{{}}; anfang = new boolean[1]; } else for (int i = 0; i < k; i++) vor[i] = davor.get(davor.size() - 1 - i).codePoints().toArray();
        int[] count = new int[1], out = new int[48 * 18], sc = new int[18], idx = new int[18], ty = new int[18], conf = new int[1]; float[] w = {-1f};
        BinaryDictionary.getSuggestionsNative(Messen.dict, Messen.prox, Messen.session, xs, ys, new int[xs.length], new int[xs.length], cp, n, new int[]{0, 0, 1, 0, 1000}, vor, anfang, k, count, out, sc, idx, ty, conf, w);
        List<Messen.Info> l = new ArrayList<>();
        for (int j = 0; j < count[0]; j++) { int len = 0; while (len < 48 && out[j * 48 + len] != 0) len++; if (len > 0) l.add(new Messen.Info(new String(out, j * 48, len), sc[j], ty[j])); }
        l.sort((a, b) -> Integer.compare(b.score(), a.score())); return l;
    }

    /** Finger streuen um die Mitte, dazu selten ein Dreher, ein fehlender oder ein doppelter Buchstabe. */
    static List<Tap> tippen(String wort, double streu, double schlampig, Random z) {
        StringBuilder s = new StringBuilder(wort.toLowerCase());
        for (int i = 0; i < s.length(); i++) { double r = z.nextDouble(); if (r < schlampig && i + 1 < s.length()) { char a = s.charAt(i); s.setCharAt(i, s.charAt(i + 1)); s.setCharAt(i + 1, a); i++; }
            else if (r < 2 * schlampig && s.length() > 2) s.deleteCharAt(i--); else if (r < 2.5 * schlampig) { s.insert(i, s.charAt(i)); i++; } }
        List<Tap> l = new ArrayList<>();
        for (char q : s.toString().toCharArray()) { Messen.Key k = taste[q == 'ß' ? 's' : q]; for (int j = 0; j < (q == 'ß' ? 2 : 1); j++) { double x = k.x() + k.w() / 2.0 + Math.max(-140, Math.min(140, z.nextGaussian() * streu * 97)), y = k.y() + k.h() / 2.0 + Math.max(-100, Math.min(100, z.nextGaussian() * streu * 115 + 6));
            Messen.Key hit = null; double best = 1e9; for (var e : Messen.keys) { if (!Character.isLetter(e.code())) continue; double dx = Math.max(0, Math.max(e.x() - 6 - x, x - e.x() - e.w() - 6)), dy = Math.max(0, Math.max(e.y() - 14 - y, y - e.y() - e.h() - 14)), d = dx * dx + dy * dy; if (d < best) { best = d; hit = e; } }
            l.add(new Tap((char) hit.code(), (int) x, (int) y)); } }
        return l;
    }
}
