// SPDX-License-Identifier: GPL-3.0-only
import com.android.inputmethod.latin.*;
import java.nio.file.*;
import java.util.*;
/**
 * Tippt ganze Sätze mit ungenauen Fingern und zählt, was am Ende dasteht. Anders als Messen kennt es die Wörter davor, wie Suggest.kt.
 * Aufruf: Saetze lib dict sätze umgangssprache stärke streuung schlampig runden
 */
public class Saetze {
    record Tap(char c, int x, int y) {}
    static Set<String> frei = new HashSet<>();
    static Map<String, List<Messen.Info>> nachWort = new HashMap<>();

    static final boolean SATZANFANG = !"aus".equals(System.getProperty("satzanfang"));
    static String gross(String w) { return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1); }
    static List<Tap> grossAnfangen(List<Tap> taps) { List<Tap> l = new ArrayList<>(taps); if (!l.isEmpty()) { Tap t = l.get(0); l.set(0, new Tap(Character.toUpperCase(t.c()), t.x(), t.y())); } return l; }
    static List<Messen.Info> fragen(List<Tap> taps, List<String> davor) {
        int n = taps.size(); int k = Math.min(3, Math.max(1, davor.size())); int[] cp = new int[48], xs = new int[Math.max(n, 1)], ys = new int[Math.max(n, 1)]; Arrays.fill(cp, -1);
        for (int i = 0; i < n; i++) { cp[i] = taps.get(i).c; xs[i] = taps.get(i).x; ys[i] = taps.get(i).y; }
        int[][] vor = new int[k][]; boolean[] anfang = new boolean[k];
        if (davor.isEmpty()) { vor[0] = new int[0]; anfang[0] = true; } else if (davor.get(davor.size() - 1).equals(",")) { k = 1; vor = new int[][]{{}}; anfang = new boolean[1]; } else for (int i = 0; i < k; i++) vor[i] = davor.get(davor.size() - 1 - i).codePoints().toArray();
        int[] count = new int[1], out = new int[48 * 18], sc = new int[18], idx = new int[18], ty = new int[18], conf = new int[1]; float[] w = {-1f};
        BinaryDictionary.getSuggestionsNative(Messen.dict, Messen.prox, Messen.session, xs, ys, new int[xs.length], new int[xs.length], cp, n, new int[]{0, 0, 1, 0, 1000}, vor, anfang, k, count, out, sc, idx, ty, conf, w);
        List<Messen.Info> l = new ArrayList<>();
        for (int j = 0; j < count[0]; j++) { int len = 0; while (len < 48 && out[j * 48 + len] != 0) len++; if (len > 0) l.add(new Messen.Info(new String(out, j * 48, len), sc[j], ty[j])); }
        l.sort((a, b) -> Integer.compare(b.score(), a.score())); return l;
    }
    static Integer punkte(String wort, List<String> davor) {
        for (var i : nachWort.computeIfAbsent(String.join(" ", davor), x -> fragen(List.of(), davor))) if (i.word().equals(wort)) return i.score();
        return null;
    }

    static final Random verbessert = new Random(11); // eigener Zufall, damit die Finger so tippen wie in früheren Messungen
    static final Muster muster = new Muster(); static int musterGut, musterFalsch;
    static double SCHIEFJETZT = 1;
    /** Daumen, die in der obersten Reihe zu weit links und zu tief landen, als Teil einer Taste */
    static final double SCHIEF = Double.parseDouble(System.getProperty("schief", "0"));
    static List<Messen.Info> zuletzt; static final boolean MUSTER = !"aus".equals(System.getProperty("muster"));
    static String warum = ""; static Paare paare; static final double GEWICHT = Double.parseDouble(System.getProperty("gewicht", "50")), GROSS = Double.parseDouble(System.getProperty("gross", "2")); static final int NEUEXOT = 0;
    static final double SICHER = Double.parseDouble(System.getProperty("sicher", "60")), BREIT = Double.parseDouble(System.getProperty("breit", "0.3"));
    /** Ein richtiges Wort, aber ein Nachbarbuchstabe ergibt ein anderes, das hier viel besser passt: der Finger entscheidet mit. Wie Certainty.neighborWord */
    static String nachbarwort(String typed, List<Tap> taps, List<Messen.Info> l, String vor) {
        if (SICHER == 0 || paare == null || vor == null || vor.equals("^") || !paare.davor.containsKey(vor.toLowerCase()) || Messen.prob(typed) < 0) return null;
        double hier = beide(typed, vor), best = SICHER; String wort = null;
        for (var i : l) { String o = i.word().toLowerCase(); if (o.length() != typed.length() || Messen.prob(i.word()) < 0) continue; int wo = -1, n = 0; for (int j = 0; j < o.length(); j++) if (o.charAt(j) != typed.charAt(j)) { wo = j; n++; } if (n != 1) continue;
            char ca = typed.charAt(wo), cb = o.charAt(wo); var a = Messen.keys.stream().filter(k -> k.code() == ca).findFirst().orElse(null); var b = Messen.keys.stream().filter(k -> k.code() == cb).findFirst().orElse(null); if (a == null || b == null) continue; Tap t = taps.get(wo);
            double w = (weit(t, b) - weit(t, a)) / (2 * BREIT * BREIT), chance = beide(i.word(), vor) / hier * Math.exp(-w); if (chance > best) { best = chance; wort = i.word(); } }
        return wort; }
    /** groß und klein zusammen */
    static double beide(String w, String vor) { String k = w.toLowerCase(), g = Character.toUpperCase(k.charAt(0)) + k.substring(1); return Math.max(paare.anteil(k, vor, Messen.prob(k)), paare.anteil(g, vor, Messen.prob(g))); }
    static double weit(Tap t, Messen.Key k) { double dx = (t.x() - k.x() - k.w() / 2.0) / (k.w() + 12), dy = (t.y() - k.y() - k.h() / 2.0) / 161; return dx * dx + dy * dy; }
    /** wie Suggest.shouldBeAutoCorrected und Certainty, mit den Wörtern davor */
    static String schreiben(String typed, List<Messen.Info> l0, List<String> davor, float c) {
        warum = ""; zuletzt = null;
        if (frei.contains(typed.toLowerCase()) || Messen.verbform(typed.toLowerCase())) return typed;
        var l = Messen.umlaute(typed, l0);
        if (paare != null) { String vor = davor.isEmpty() ? "^" : davor.get(davor.size() - 1); List<Messen.Info> r = new ArrayList<>();
            for (var i : l) if (i.score() < 1000000 || NEUEXOT == 0) r.add(new Messen.Info(i.word(), i.score() + (int) (1000 * GEWICHT * paare.mehr(i.word(), vor, Messen.prob(i.word()))), i.kind())); else r.add(i);
            r.sort((x, y) -> Integer.compare(y.score(), x.score())); l = Messen.abwegig(typed, r, vor);
            // nur groß oder klein: was hier häufiger ist
            if (GROSS > 0 && !davor.isEmpty() && Character.isLowerCase(typed.charAt(0))) { String besser = typed; double best = paare.anteil(typed, vor, Messen.prob(typed)) * GROSS; boolean da = Messen.prob(typed) >= 0;
                if (da) { String g = Character.toUpperCase(typed.charAt(0)) + typed.substring(1); if ((Messen.prob(g) >= 0 || paare.wort.containsKey(g)) && paare.anteil(g, vor, Messen.prob(g)) > best) return g; } } }
        // am Satzanfang schreibt Suggest.kt alle Vorschläge groß und wirft doppelte weg
        if (Character.isUpperCase(typed.charAt(0))) { List<Messen.Info> g = new ArrayList<>(); Set<String> da = new HashSet<>(); for (var i : l) if (da.add(gross(i.word()))) g.add(new Messen.Info(gross(i.word()), i.score(), i.kind())); l = g; }
        zuletzt = l;
        var same = l.stream().filter(i -> i.word().equals(typed)).findFirst().orElse(null);
        var first = l.stream().filter(i -> !i.word().equals(typed)).findFirst().orElse(null);
        if (first == null) return typed;
        int limit = (int) ((1.14 - 0.2 * Math.pow(c + 0.47, 3.5)) * 900000); boolean kontext = false;
        Integer f = punkte(first.word(), davor), t = punkte(typed, davor);
        if (same != null || typed.length() < 2) {
            if (first.score() <= limit) { kontext = true; if ("aus".equals(System.getProperty("kontext"))) return typed; if (f == null || t != null && f - t <= 20) return typed; }
        }
        float th = 0.5f - 0.5f * (float) Math.pow(c, 0.33); if (typed.length() <= 4 && th > 0.036f && !(Messen.KURZ > 0 && Messen.prob(first.word()) >= Messen.KURZ)) th = Math.max(th, Messen.kurzeGrenze(c));
        if (!first.ok() || Messen.norm(typed, first) < th && !Messen.klar(typed, first, l) || first.word().length() > typed.length() + 2 || first.word().length() > 12 && first.word().contains(" ")) return typed;
        if (same != null && same.score() > limit) {
            if (first.score() < limit) return typed;
            if ((f == null ? 0 : f) + 5 + (first.score() > same.score() ? 5 : 0) < (t == null ? 0 : t) + 20) return typed;
        }
        Messen.Info second = null; for (var i : l) if (!i.word().equalsIgnoreCase(first.word()) && !i.word().equalsIgnoreCase(typed)) { second = i; break; }
        if (second != null && !first.word().equalsIgnoreCase(typed)) {
            if (first.score() < 1000000 ? first.score() - second.score() < Messen.KNAPP * 1000 : first.score() < Messen.SELTEN * 1000 && second.score() >= Messen.STARK * 1000 && second.score() < 1000000) return typed;
        }
        warum = same == null ? "unbekannt" : kontext ? "Satz" : "Wert";
        return first.word();
    }

    /** Finger streuen um die Mitte, dazu selten ein Dreher, ein fehlender oder ein doppelter Buchstabe. */
    static List<Tap> tippen(String wort, double streu, double schlampig, Random z) {
        StringBuilder s = new StringBuilder(wort.toLowerCase());
        for (int i = 0; i < s.length(); i++) { double r = z.nextDouble(); if (r < schlampig && i + 1 < s.length()) { char a = s.charAt(i); s.setCharAt(i, s.charAt(i + 1)); s.setCharAt(i + 1, a); i++; }
            else if (r < 2 * schlampig && s.length() > 2) s.deleteCharAt(i--); else if (r < 2.5 * schlampig) { s.insert(i, s.charAt(i)); i++; } }
        List<Tap> l = new ArrayList<>();
        for (char q : s.toString().toCharArray()) { char ch = q == 'ß' ? 's' : q; var k = Messen.keys.stream().filter(e -> e.code() == ch).findFirst().orElseThrow();
            int n = q == 'ß' ? 2 : 1; for (int j = 0; j < n; j++) { double x = k.x() + k.w() / 2.0 + Math.max(-140, Math.min(140, z.nextGaussian() * streu * 97 + (SCHIEF > 0 && k.y() < 100 ? -SCHIEF * SCHIEFJETZT * 97 : 0))), y = k.y() + k.h() / 2.0 + Math.max(-100, Math.min(100, z.nextGaussian() * streu * 115 + 6 + (SCHIEF > 0 && k.y() < 100 ? SCHIEF * SCHIEFJETZT * 132 : 0)));
                Messen.Key hit = null; double best = 1e9; for (var e : Messen.keys) { if (!Character.isLetter(e.code())) continue; double dx = Math.max(0, Math.max(e.x() - 6 - x, x - e.x() - e.w() - 6)), dy = Math.max(0, Math.max(e.y() - 14 - y, y - e.y() - e.h() - 14)), d = dx * dx + dy * dy; if (d < best) { best = d; hit = e; } }
                l.add(new Tap((char) hit.code(), (int) x, (int) y)); } }
        return l;
    }

    public static void main(String[] a) throws Exception {
        System.load(a[0]); Messen.setup(a[1]); for (String w : Files.readString(Path.of(a[3])).split("\\s+")) frei.add(w);
        if (System.getProperty("paare") != null) paare = Messen.paare = new Paare(System.getProperty("paare"));
        float c = Float.parseFloat(a[4]); double streu = Double.parseDouble(a[5]), schlampig = Double.parseDouble(a[6]); int runden = Integer.parseInt(a[7]);
        int n = 0, vertippt = 0, gut = 0, stehen = 0, falsch = 0, kaputt = 0, gross = 0; Map<String, Integer> warumKaputt = new TreeMap<>(), liste = new TreeMap<>(); Random z = new Random(7);
        for (int r = 0; r < runden; r++) for (String line : Files.readAllLines(Path.of(a[2]))) { if (line.startsWith("#") || line.isBlank()) continue; String[] w = line.split(" "); List<String> davor = new ArrayList<>();
            for (int i = 0; i < w.length; i++) { boolean komma = w[i].endsWith(","); String soll = komma ? w[i].substring(0, w[i].length() - 1) : w[i]; var taps = tippen(soll, streu, schlampig, z); if (SATZANFANG && davor.isEmpty()) taps = grossAnfangen(taps); StringBuilder b = new StringBuilder(); taps.forEach(q -> b.append(q.c)); String typed = b.toString();
                var l0 = fragen(taps, davor); String nw = nachbarwort(typed, taps, l0, davor.isEmpty() ? "^" : davor.get(davor.size() - 1)), ist = nw != null ? nw : schreiben(typed, l0, davor, c); if (nw != null) warum = "Nachbar"; if (MUSTER && ist.equals(typed) && zuletzt != null && Messen.prob(typed) < 0) { String mu = muster.suche(typed, zuletzt); if (mu != null) { ist = mu; warum = "Muster"; if (mu.equalsIgnoreCase(soll)) musterGut++; else musterFalsch++; } } n++; boolean fehler = !typed.toLowerCase().equals(soll.toLowerCase()), ok = ist.equalsIgnoreCase(soll);
                if (fehler) { vertippt++; if (ok) gut++; else if (ist.equalsIgnoreCase(typed)) stehen++; else falsch++; } else if (!ok) { kaputt++; warumKaputt.merge(warum, 1, Integer::sum); }
                if (ok && i > 0 && !ist.equals(soll)) gross++;
                if (!ok) liste.merge((fehler ? ist.equals(typed) ? "stehen " : "falsch " : "KAPUTT ") + (i > 0 ? w[i - 1] : "^") + " | " + typed + " → " + ist + " statt " + soll + (fehler ? "" : " (" + warum + ")"), 1, Integer::sum);
                else if (i > 0 && !ist.equals(soll)) liste.merge("GROSS " + w[i - 1] + " | " + typed + " → " + ist + " statt " + soll, 1, Integer::sum);
                if (ok || verbessert.nextDouble() < 0.7) muster.lernen(typed, soll); // was falsch dasteht, verbessert man meist selbst
                davor.add(soll); if (komma) davor.add(","); } }
        System.out.printf(Locale.GERMAN, "Stärke %.2f, Finger %.2f: %d Wörter, vertippt %d (%.1f %%): richtig %.1f %%, stehen %.1f %%, falsch %.1f %% | richtig getippt und verdorben %d (%.2f %%) %s | Groß/klein falsch %d (%.1f %%) | am Ende falsch %.1f %% aller Wörter%n", c, streu, n, vertippt, 100.0 * vertippt / n,
            100.0 * gut / vertippt, 100.0 * stehen / vertippt, 100.0 * falsch / vertippt, kaputt, 100.0 * kaputt / (n - vertippt), warumKaputt, gross, 100.0 * gross / n, 100.0 * (stehen + falsch + kaputt) / n);
        System.out.printf("Muster: zusätzlich richtig %d, zusätzlich falsch %d%n", musterGut, musterFalsch);
        // eigene Wörter, genau so gemeint: keins davon darf sich ändern
        if (System.getProperty("fremd") != null) { int m = 0, k = 0; StringBuilder b = new StringBuilder(); SCHIEFJETZT = 0; for (String w : Files.readAllLines(Path.of(System.getProperty("fremd")))) { w = w.split("\t")[0].toLowerCase(); if (w.isBlank() || Messen.prob(w) >= 0 || !w.matches("[a-zäöü]+")) continue; var taps = tippen(w, 0.12, 0, z); StringBuilder q = new StringBuilder(); taps.forEach(e -> q.append(e.c)); if (!q.toString().equals(w)) continue; m++; if (!schreiben(w, fragen(taps, List.of("ist")), List.of("ist"), c).equals(w) || zuletzt == null) continue; String mu = muster.suche(w, zuletzt); if (mu != null) { k++; if (k < 25) b.append(' ').append(w).append("→").append(mu); } } System.out.println("eigene Wörter " + m + ", durch Muster verdorben " + k + b); }
        if (System.getProperty("zeig") != null) liste.entrySet().stream().filter(e -> e.getKey().startsWith(System.getProperty("zeig"))).sorted((x, y) -> y.getValue() - x.getValue()).limit(Integer.getInteger("zahl", 60)).forEach(e -> System.out.println(e.getValue() + "× " + e.getKey()));
    }
}
