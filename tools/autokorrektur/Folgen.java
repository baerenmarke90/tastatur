// SPDX-License-Identifier: GPL-3.0-only
import java.io.*; import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.util.*;
/** Wie wahrscheinlich ein Wort nach den beiden davor ist, aus den Häufigkeiten von folgen.py. Rechnet wie WordSequences.kt. */
public class Folgen {
    final Map<String, Integer> nr = new HashMap<>(); final int[] zahl, folgt, zwei, dreiVor; final short[] drei; final byte[] n2, n3, schrift; final int gesamt; static final double KB = Double.parseDouble(System.getProperty("kb", "3e6")), KEINS = 1e-9;
    static final int ANFANG = 0, KOMMA = 1, SELTEN = 2; static final double[] HOCH = new double[256]; static { for (int i = 0; i < 256; i++) HOCH[i] = Math.pow(2, i / 12.0); }
    Folgen(String datei) throws IOException { try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(datei)), 1 << 16))) { in.readInt(); gesamt = in.readInt(); int n = in.readInt(); for (int i = 0; i < n; i++) nr.put(new String(in.readNBytes(in.readUnsignedByte()), StandardCharsets.UTF_8), i); zahl = new int[n]; for (int i = 0; i < n; i++) zahl[i] = in.readInt(); folgt = new int[n]; for (int i = 0; i < n; i++) folgt[i] = in.readInt();
        zwei = new int[in.readInt()]; for (int i = 0; i < zwei.length; i++) zwei[i] = in.readInt(); n2 = in.readNBytes(zwei.length); dreiVor = new int[in.readInt()]; for (int i = 0; i < dreiVor.length; i++) dreiVor[i] = in.readInt(); drei = new short[dreiVor.length]; for (int i = 0; i < drei.length; i++) drei[i] = in.readShort(); n3 = in.readNBytes(drei.length); schrift = in.readNBytes(1024); } }
    /** erste Stelle, an der [davor, wort] stehen müsste */
    int stelle2(int davor, int wort) { int k = davor << 16 | wort, lo = 0, hi = zwei.length; while (lo < hi) { int m = (lo + hi) >>> 1; if (Integer.compareUnsigned(zwei[m], k) < 0) lo = m + 1; else hi = m; } return lo; }
    int stelle3(int paar, int wort) { int lo = 0, hi = drei.length; while (lo < hi) { int m = (lo + hi) >>> 1; if (dreiVor[m] < paar || dreiVor[m] == paar && (drei[m] & 0xffff) < wort) lo = m + 1; else hi = m; } return lo; }
    /** [0] wie oft etwas folgt, [1] wie viele verschiedene Wörter. Was wegen Seltenheit fehlt, kam je einmal vor. */
    double[] rest(byte[] n, int von, int bis, double alle) { double da = 0; for (int i = von; i < bis; i++) da += HOCH[n[i] & 255]; return new double[]{Math.max(alle, da), bis - von + Math.max(0, alle - da)}; }
    final Map<Integer, double[]> m2 = new java.util.concurrent.ConcurrentHashMap<>(), m3 = new java.util.concurrent.ConcurrentHashMap<>();
    /** Anteil eines Worts mit dieser Häufigkeit im Wörterbuch, geeicht an den Sätzen von Tatoeba mit Eich.java */
    static double buch(int p) { return p < 0 ? KEINS : Math.pow(10, -8.05 + .0272 * p - Math.max(0, 20 - p) * .05); }
    int nummer(String w) { return nr.getOrDefault(w, SELTEN); }
    double anteil(int a, int b, String wort, int imWoerterbuch) { int w = nummer(wort); double buch = buch(imWoerterbuch), p = ((w == SELTEN ? 0 : zahl[w]) + KB * buch) / (gesamt + KB);
        double[] r = m2.computeIfAbsent(b, x -> rest(n2, stelle2(x, 0), x == 65535 ? zwei.length : stelle2(x + 1, 0), folgt[x])); int i = stelle2(b, w); double c = w != SELTEN && i < zwei.length && zwei[i] == (b << 16 | w) ? HOCH[n2[i] & 255] : 0; if (r[0] > 0) p = (c + (r[1] + 1) * p) / (r[0] + r[1] + 1);
        if (a >= 0) { int v = stelle2(a, b); if (v < zwei.length && zwei[v] == (a << 16 | b)) { double[] q = m3.computeIfAbsent(v, x -> rest(n3, stelle3(x, 0), stelle3(x + 1, 0), HOCH[n2[x] & 255])); int j = stelle3(v, w); double d = w != SELTEN && j < drei.length && dreiVor[j] == v && (drei[j] & 0xffff) == w ? HOCH[n3[j] & 255] : 0; p = (d + (q[1] + 1) * p) / (q[0] + q[1] + 1); } }
        return p; }
    double schrift(String t) { int vor = 30; double o = 0; for (char c : t.toLowerCase().toCharArray()) { int z = Finger.nummer(c); o -= (schrift[vor * 32 + z] & 255) / 16.0; vor = z; } return o - (schrift[vor * 32 + 31] & 255) / 16.0; }
    /** am Satzanfang zählt die Schreibweise, die das Wort sonst hat */
    String ueblich(String w) { String k = Character.toLowerCase(w.charAt(0)) + w.substring(1); int i = nummer(k), j = nummer(w); return i != SELTEN && (j == SELTEN || zahl[i] > zahl[j]) ? k : w; }
}
