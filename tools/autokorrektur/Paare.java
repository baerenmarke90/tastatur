// SPDX-License-Identifier: GPL-3.0-only
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
/** Wie wahrscheinlich ein Wort nach dem Wort davor ist, aus den Häufigkeiten von paare.py. Rechnet wie WordPairs.kt. */
public class Paare {
    final Map<String, Integer> wort = new HashMap<>(), davor = new HashMap<>(); int[] nw, nd; long gesamt; int[] paare; byte[] wieoft;
    static final double K1 = Double.parseDouble(System.getProperty("k1", "2e5")), K2 = Double.parseDouble(System.getProperty("k2", "10")), UNTEN = 0.0607;
    Paare(String datei) throws IOException { try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(datei))))) {
        in.readInt(); gesamt = in.readInt(); nw = lesen(in, wort); nd = lesen(in, davor); int n = in.readInt(); paare = new int[n]; for (int i = 0; i < n; i++) paare[i] = in.readInt(); wieoft = in.readNBytes(n); } }
    static int[] lesen(DataInputStream in, Map<String, Integer> m) throws IOException { int n = in.readInt(); for (int i = 0; i < n; i++) m.put(new String(in.readNBytes(in.readUnsignedByte()), StandardCharsets.UTF_8), i); int[] c = new int[n]; for (int i = 0; i < n; i++) c[i] = in.readInt(); return c; }
    double paar(int d, int w) { int k = d << 16 | w, lo = 0, hi = paare.length - 1; while (lo <= hi) { int m = (lo + hi) >>> 1, c = Integer.compareUnsigned(paare[m], k); if (c == 0) return Math.pow(2, (wieoft[m] & 255) / 12.0); if (c < 0) lo = m + 1; else hi = m - 1; } return 0; }
    static double buch(int p) { return 0.03 * Math.pow(10, UNTEN * (Math.max(p, 0) - 250)); }
    /** Anteil des Wortes nach diesem Wort davor, null heißt keins bekannt */
    double anteil(String w, String vor, int p) { Integer i = wort.get(w), d = vor == null ? null : davor.get(vor.toLowerCase()); double allein = ((i == null ? 0 : nw[i]) + K1 * buch(p)) / (gesamt + K1);
        if (d == null) return allein; return ((i == null ? 0 : paar(d, i)) + K2 * allein) / (nd[d] + K2); }
    double mehr(String w, String vor, int p) { return p < 0 ? 0 : (vor != null && davor.containsKey(vor.toLowerCase()) ? 1 : 0.5) * Math.max(-3, Math.min(3, Math.log10(anteil(w, vor, p) / buch(p)))); }
}
