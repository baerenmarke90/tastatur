// SPDX-License-Identifier: GPL-3.0-only
import com.android.inputmethod.keyboard.ProximityInfo;
import com.android.inputmethod.latin.*;
import com.android.inputmethod.latin.utils.*;
import java.nio.file.*;
import java.util.*;

/** Fragt den Vorschlags-Teil der Tastatur ohne Handy. Aufruf: Messen lib dict tsv|- stärke [wörter...] */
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

    static List<Info> suggest(String typed) { return suggest(typed, null); }
    static final float RAND = Float.parseFloat(System.getProperty("rand", "0"));
    static final double STREU = Double.parseDouble(System.getProperty("streu", "0"));
    /** [meant] nur bei der Nachbartaste: der Finger liegt dann ein Stück in Richtung der richtigen Taste */
    static List<Info> suggest(String typed, String meant) {
        int[] cp = new int[MAX]; Arrays.fill(cp, -1); int[] in = typed.codePoints().toArray(); int n = in.length;
        int[] xs = new int[n], ys = new int[n];
        for (int i = 0; i < n; i++) { cp[i] = in[i]; int c = Character.toLowerCase(in[i]); Key k = keys.stream().filter(q -> q.code == c).findFirst().orElse(null); xs[i] = k == null ? -1 : k.x + k.w / 2; ys[i] = k == null ? -1 : k.y + k.h / 2; }
        if (meant != null && meant.length() == n && RAND > 0) for (int i = 0; i < n; i++) { char m = Character.toLowerCase(meant.charAt(i)); if (m != typed.charAt(i)) { Key k = keys.stream().filter(q -> q.code == m).findFirst().orElse(null); if (k != null) { xs[i] += RAND * (k.x + k.w / 2 - xs[i]); ys[i] += RAND * (k.y + k.h / 2 - ys[i]); } } }
        if (STREU > 0) { Random z = new Random(typed.hashCode()); for (int i = 0; i < n; i++) if (xs[i] >= 0) { xs[i] += (int) Math.max(-45, Math.min(45, z.nextGaussian() * STREU * 97)); ys[i] += (int) Math.max(-70, Math.min(70, z.nextGaussian() * STREU * 110 + 6)); } }
        if ("aus".equals(System.getProperty("finger"))) { Arrays.fill(xs, -1); Arrays.fill(ys, -1); }
        int[] count = new int[1], out = new int[MAX * RES], scores = new int[RES], idx = new int[RES], types = new int[RES], conf = new int[1]; float[] w = {-1f};
        BinaryDictionary.getSuggestionsNative(dict, prox, session, xs, ys, new int[n], new int[n], cp, n, new int[]{0, 0, 1, 0, 1000}, new int[3][0], new boolean[3], 0, count, out, scores, idx, types, conf, w);
        List<Info> l = new ArrayList<>();
        for (int j = 0; j < count[0]; j++) { int len = 0; while (len < MAX && out[j * MAX + len] != 0) len++; if (len > 0) l.add(new Info(new String(out, j * MAX, len), scores[j], types[j])); }
        l.sort((a, b) -> Integer.compare(b.score, a.score)); return l;
    }

    static float norm(String a, Info i) { return BinaryDictionaryUtils.calcNormalizedScoreNative(a.codePoints().toArray(), i.word.codePoints().toArray(), i.score); }
    static int prob(String w) { return BinaryDictionary.getProbabilityNative(dict, w.codePoints().toArray()); }

    static final float MUTIG = Float.parseFloat(System.getProperty("mutig", "0.1"));
    /** kurze Wörter brauchen einen besseren Treffer, außer bei jemandem, der Verbesserungen immer wieder selbst nachholt */
    static float kurzeGrenze(float c) { return c <= 0.6f ? 0.188f : 0.188f + (MUTIG - 0.188f) * Math.min(1, (c - 0.6f) / 0.19f); }
    static final boolean FORM = !"aus".equals(System.getProperty("form")), FERN = !"aus".equals(System.getProperty("fern"));
    /** „ich turne“, „ich turn“: Die Form steht nicht im Wörterbuch, aber die Grundform */
    static boolean verbform(String t) { return FORM && t.length() >= 4 && prob(t) < 0 && prob(Character.toUpperCase(t.charAt(0)) + t.substring(1)) < 0 && prob(t + (t.endsWith("e") ? "n" : "en")) >= 0; }
    /** auch „Sie“ am Satzanfang, obwohl im Wörterbuch nur „sie“ steht */
    static boolean bekannt(String t) { return prob(t) >= 0 || prob(Character.toLowerCase(t.charAt(0)) + t.substring(1)) >= 0; }
    /** Ein Wort mit denselben Buchstaben, das hier so gut wie nie steht, gegen eins, das hier ständig steht */
    static List<Info> abwegig(String typed, List<Info> l, String vor) { if (!FERN || paare == null || vor == null || l.isEmpty() || !paare.davor.containsKey(vor.toLowerCase()) || bekannt(typed)) return l; Info f = l.get(0); if (f.score < 850000 || f.word.equals(typed)) return l;
        double hier = paare.anteil(f.word, vor, prob(f.word)); for (Info i : l) if (i.score < 850000 && i.score >= 450000 && prob(i.word) >= 0 && paare.anteil(i.word, vor, prob(i.word)) > 1000 * hier) { List<Info> r = new ArrayList<>(l); r.removeIf(q -> q.score >= 850000 && paare.anteil(q.word, vor, prob(q.word)) <= hier); return r; } return l; }
    static final boolean HALB = !"aus".equals(System.getProperty("halb"));
    static double[] platz(char c) { String[] r = {"qwertzuiopü", "asdfghjklöä", "yxcvbnm"}; for (int i = 0; i < 3; i++) { int j = r[i].indexOf(c); if (j >= 0) return new double[]{i == 2 ? 1.65 + j * 1.1 : j, i}; } return null; }
    /** liegt auf der Tastatur direkt daneben, wie Certainty.isNeighbor */
    static boolean daneben(char a, char b) { double[] p = platz(a), q = platz(b); return p != null && q != null && Math.abs(p[0] - q[0]) <= 1.2 && Math.abs(p[1] - q[1]) <= 1; }
    /** wie Typos.distance, nur zählt eine Taste daneben halb */
    static double abstand(String a, String b) { double[][] d = new double[a.length() + 1][b.length() + 1]; for (int i = 0; i <= a.length(); i++) for (int j = 0; j <= b.length(); j++) { if (i == 0 || j == 0) { d[i][j] = i + j; continue; }
        d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : HALB && daneben(a.charAt(i - 1), b.charAt(j - 1)) ? 0.5 : 1)); if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1); } return d[a.length()][b.length()]; }
    static final int VORSPRUNG = Integer.getInteger("vorsprung", 100), WERT = Integer.getInteger("wert", -100), LANG = Integer.getInteger("lang", 3);
    /** weit und breit kein zweites Wort, das ähnlich gut passt, und das getippte ist keins */
    static boolean klar(String typed, Info first, List<Info> l) { if (VORSPRUNG == 0 || typed.length() < LANG || first.score < WERT * 1000 || prob(typed) >= 0 || first.word.contains(" ") || abstand(typed.toLowerCase(), first.word.toLowerCase()) > typed.length() / 2.0) return false;
        for (Info i : l) if (!i.word.equalsIgnoreCase(first.word) && !i.word.equalsIgnoreCase(typed)) { String a = i.word.toLowerCase(), b = first.word.toLowerCase(); if (a.startsWith(b) || b.startsWith(a) && b.length() - a.length() <= 2) continue; return first.score - i.score >= VORSPRUNG * 1000; } return true; }
    /** wie Suggest.shouldBeAutoCorrected, ohne Gelerntes */
    static String write(String typed, List<Info> l0, float c) {
        List<Info> l = gewichten(umlaute(typed, l0), null);
        Info same = l.stream().filter(i -> i.word.equals(typed)).findFirst().orElse(null);
        Info first = l.stream().filter(i -> !i.word.equals(typed)).findFirst().orElse(null);
        if (first == null || typed.length() < 2 || verbform(typed)) return typed;
        int limit = (int) ((1.14 - 0.2 * Math.pow(c + 0.47, 3.5)) * 900000);
        if (same != null && first.score <= limit) return typed;
        float th = 0.5f - 0.5f * (float) Math.pow(c, 0.33); if (typed.length() <= 4 && th > 0.036f && !(KURZ > 0 && prob(first.word) >= KURZ)) th = Math.max(th, kurzeGrenze(c));
        if (!first.ok() || norm(typed, first) < th && !klar(typed, first, l) || first.word.length() > typed.length() + 2) return typed;
        if (first.word.length() > 12 && first.word.contains(" ")) return typed;
        if (same != null && same.score > limit) return typed;
        // ein seltenes Wort, das nur durch ss oder fehlende Umlaute passt, gegen ein gutes anderes
        if (SELTEN > 0 && first.score >= 1000000 && first.score < SELTEN * 1000) for (Info i : l) if (!i.word.equalsIgnoreCase(first.word) && !i.word.equals(typed) && i.score < 1000000) { if (i.score > STARK * 1000) return typed; break; }
        // liegt ein anderes Wort fast gleichauf, ist es geraten
        if (KNAPP > 0 && first.score < 1000000) for (Info i : l) if (!i.word.equalsIgnoreCase(first.word) && !i.word.equals(typed)) { if (first.score - i.score < KNAPP * 1000) return typed; break; }
        return first.word;
    }

    static final int UM = Integer.getInteger("um", 100), WEG = Integer.getInteger("weg", 250), SELTEN = Integer.getInteger("selten", 1620), STARK = Integer.getInteger("stark", 450);
    static int zahl(String s, String of) { int n = 0; for (char c : s.toCharArray()) if (of.indexOf(c) >= 0) n++; return n; }
    /** Abzug, wenn ein Umlaut dazukommt oder ein getippter verschwindet */
    static int abzug(String typed, Info i) {
        if (i.score >= 1000000) return 0;
        String t = typed.toLowerCase(), w = i.word.toLowerCase(); int a = 0;
        for (String u : new String[]{"äa", "öo", "üu"}) { int du = zahl(w, u.substring(0, 1)) - zahl(t, u.substring(0, 1)), db = zahl(w, u.substring(1)) - zahl(t, u.substring(1));
            if (du < 0 && db > 0) a = Math.max(a, WEG); if (du > 0 && db < 0) a = Math.max(a, UM); }
        return a * 1000;
    }
    static final int KURZ = Integer.getInteger("kurz", 0), DREH = Integer.getInteger("dreh", 80), EXOT = Integer.getInteger("exot", 115), OFT = Integer.getInteger("oft", 165), NAH = Integer.getInteger("nah", 200);
    /** zwei Nachbarbuchstaben vertauscht, sonst gleich */
    static boolean dreher(String a, String b) { if (a.length() != b.length()) return false; int i = 0; while (i < a.length() && a.charAt(i) == b.charAt(i)) i++; return i + 1 < a.length() && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i) && a.substring(i + 2).equals(b.substring(i + 2)); }
    /** klein getippt, aber es gibt nur ein seltenes kurzes Wort mit Großbuchstaben oder Umlaut: ein häufiges anderes ist wahrscheinlicher */
    static List<Info> exoten(String typed, List<Info> l) { if (EXOT == 0 || typed.length() > 4 || !typed.equals(typed.toLowerCase())) return l; Info f = l.isEmpty() ? null : l.get(0); if (f == null || f.score < 1000000 || f.word.equals(typed) || prob(f.word) > EXOT || l.stream().anyMatch(i -> i.word.equals(typed))) return l;
        if (l.stream().noneMatch(i -> i.score < 1000000 && i.score >= NAH * 1000 && prob(i.word) >= OFT)) return l; List<Info> r = new ArrayList<>(l); r.removeIf(i -> i.score >= 1000000 && prob(i.word) <= EXOT); return r; }
    static List<Info> umlaute(String typed, List<Info> l1) { List<Info> l = exoten(typed, l1), r = new ArrayList<>(); for (Info i : l) r.add(new Info(i.word, i.score - abzug(typed, i) + (i.score < 1000000 && dreher(typed.toLowerCase(), i.word.toLowerCase()) ? DREH * 1000 : 0), i.kind)); r.sort((a, b) -> Integer.compare(b.score, a.score)); return r; }
    static Paare paare; static final int EINZELN = Integer.getInteger("einzeln", 50000);
    /** wie Certainty.weighPairs. Ein einzelnes Wort hat keins davor, dann zählt nur die Alltagssprache. */
    static List<Info> gewichten(List<Info> l, String vor) { if (paare == null) return l; List<Info> r = new ArrayList<>(); for (Info i : l) r.add(new Info(i.word, i.score + (int) (EINZELN * paare.mehr(i.word, vor, prob(i.word))), i.kind)); r.sort((a, b) -> Integer.compare(b.score, a.score)); return r; }

    static final double KNAPP = Double.parseDouble(System.getProperty("knapp", "30"));

    static String top(String t, List<Info> l, int n) { StringBuilder b = new StringBuilder(); for (Info i : l.subList(0, Math.min(n, l.size()))) b.append(String.format(Locale.ROOT, " %s(%d %.2f p%d%s)", i.word, i.score / 1000, norm(t, i), prob(i.word), i.ok() ? "" : " x")); return b.toString(); }

    public static void main(String[] a) throws Exception {
        System.load(a[0]); setup(a[1]); if (System.getProperty("paare") != null) paare = new Paare(System.getProperty("paare")); float c = Float.parseFloat(a[3]);
        for (int i = 4; i < a.length; i++) { var l = suggest(a[i]); System.out.println(a[i] + " → " + write(a[i], l, c) + "   |" + top(a[i], l, 6)); }
        if (a[2].equals("-")) return;
        Map<String, int[]> r = new TreeMap<>(); boolean detail = System.getProperty("zeig") != null;
        for (String line : Files.readAllLines(Path.of(a[2]))) { if (line.startsWith("#") || line.isBlank()) continue; String[] f = line.split("\t"); var l = suggest(f[1], f[0].equals("nachbar") ? f[2] : null); String w = write(f[1], l, c); int[] q = r.computeIfAbsent(f[0], k -> new int[3]);
            boolean right = w.equalsIgnoreCase(f[2]); q[right ? 0 : w.equals(f[1]) ? 1 : 2]++;
            if (detail && !right) System.out.println(f[0] + " " + f[1] + " → " + w + " statt " + f[2] + (w.equals(f[1]) ? " [stehen]" : " [falsch]") + "   |" + top(f[1], l, 4)); }
        r.forEach((k, q) -> System.out.println(k + ": richtig " + q[0] + ", stehen geblieben " + q[1] + ", falsch " + q[2]));
    }
}
