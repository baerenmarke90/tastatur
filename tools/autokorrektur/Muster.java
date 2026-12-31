// SPDX-License-Identifier: GPL-3.0-only
import java.util.*;
/** Welche Taste jemand oft statt welcher trifft. Dieselbe Regel wie MixUps.kt und Certainty.mixUp, hier zum Messen. */
public class Muster {
    static final double GEWICHT = zahl("mgewicht", 40), VORSPRUNG = zahl("mvorsprung", 100), WERT = zahl("mwert", -150), TEIL = zahl("mteil", 4), ANTEIL = zahl("manteil", 0.06), GEWOHNT = zahl("mkosten", 0.2);
    static final int LANG = (int) zahl("mlang", 4), OFT = (int) zahl("moft", 3), VIEL = (int) zahl("mviel", 200);
    static double zahl(String n, double d) { return Double.parseDouble(System.getProperty(n, "" + d)); }
    final Map<Character, Map<Character, Double>> zahl = new HashMap<>();

    void lernen(String typed, String meant) {
        String t = typed.toLowerCase(), m = meant.toLowerCase(); if (t.length() != m.length() || t.length() < 2) return;
        int n = 0; for (int i = 0; i < t.length(); i++) if (t.charAt(i) != m.charAt(i)) n++; if (n > Math.max(1, t.length() / 2)) return;
        for (int i = 0; i < t.length(); i++) { var z = zahl.computeIfAbsent(m.charAt(i), k -> new HashMap<>()); z.merge(t.charAt(i), 1.0, Double::sum); if (z.values().stream().mapToDouble(x -> x).sum() > VIEL) z.replaceAll((k, v) -> v / 2); }
    }
    /** Wie oft statt [meant] wirklich [typed] kam, 0 solange es Zufall sein kann. */
    double anteil(char meant, char typed) { var z = zahl.get(meant); if (z == null) return 0; double n = z.getOrDefault(typed, 0.0); if (n < OFT) return 0; double s = n / (z.values().stream().mapToDouble(x -> x).sum() + 6); return s < ANTEIL ? 0 : s; }
    static boolean neben(char a, char b) { return Messen.daneben(a, b); }
    /** {Abstand, Aufschlag, gewohnte Fehler} */
    double[] vergleich(String t, String w) {
        int n = t.length(), m = w.length(); double[][] d = new double[n + 1][m + 1], b = new double[n + 1][m + 1], g = new double[n + 1][m + 1];
        for (int i = 0; i <= n; i++) for (int j = 0; j <= m; j++) { if (i == 0 || j == 0) { d[i][j] = i + j; continue; }
            char x = t.charAt(i - 1), y = w.charAt(j - 1); double s = x == y ? 0 : anteil(y, x), c = x == y ? 0 : s > 0 ? GEWOHNT : neben(x, y) ? 0.5 : 1;
            double e = d[i - 1][j - 1] + c, f = d[i - 1][j] + 1, h = d[i][j - 1] + 1;
            if (e <= f && e <= h) { d[i][j] = e; b[i][j] = b[i - 1][j - 1] + (s > 0 ? Math.log(s / 0.02) : 0); g[i][j] = g[i - 1][j - 1] + (s > 0 ? 1 : 0); }
            else if (f <= h) { d[i][j] = f; b[i][j] = b[i - 1][j]; g[i][j] = g[i - 1][j]; } else { d[i][j] = h; b[i][j] = b[i][j - 1]; g[i][j] = g[i][j - 1]; } }
        return new double[]{d[n][m], b[n][m], g[n][m]};
    }
    String suche(String typed, List<Messen.Info> l) {
        if (typed.length() < LANG) return null; String t = typed.toLowerCase(), wort = null; double best = -1e9, second = -1e9, dist = 0, oft = 0; List<Object[]> r = new ArrayList<>();
        for (var i : l) { String w = i.word().toLowerCase(); if (w.equals(t)) return null; if (w.contains(" ")) { r.add(new Object[]{w, i.word(), i.score() / 1000.0, 9.0, 0.0}); continue; } double[] v = vergleich(t, w); r.add(new Object[]{w, i.word(), i.score() / 1000.0 + GEWICHT * v[1], v[0], v[2]}); }
        r.sort((x, y) -> Double.compare((double) y[2], (double) x[2])); if (r.isEmpty()) return null; var f = r.get(0); String w = (String) f[0];
        if ((double) f[2] < WERT || (double) f[4] < 1 || (double) f[3] > t.length() / TEIL) return null;
        for (var o : r) { String x = (String) o[0]; if (x.equals(w) || x.startsWith(w) || w.startsWith(x) && w.length() - x.length() <= 2) continue; if ((double) f[2] - (double) o[2] < VORSPRUNG) return null; break; }
        return (String) f[1];
    }
}
