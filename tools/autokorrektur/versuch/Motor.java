// SPDX-License-Identifier: GPL-3.0-only
import java.io.*; import java.nio.file.*; import java.util.*; import java.util.regex.*;
/** Versuch: Finger, Wort und Satz in einer Wahrscheinlichkeit. */
public class Motor {
 static class P { double sx=.24*97, sy=.22*150, ein=Math.log(.004), aus=Math.log(.006), ausd=Math.log(.02), tausch=Math.log(.008), uml=Math.log(.05), zufall=Math.log(.0008), lm=1, fremd=Math.log(.012), schwelle=0, treu=0, letzt=0; double[] v(){return new double[]{sx,sy,ein,aus,ausd,tausch,uml,zufall,lm,fremd,schwelle,treu,letzt};} static P von(double[] v){P p=new P();p.sx=v[0];p.sy=v[1];p.ein=v[2];p.aus=v[3];p.ausd=v[4];p.tausch=v[5];p.uml=v[6];p.zufall=v[7];p.lm=v[8];p.fremd=v[9];p.schwelle=v[10];p.treu=v[11];p.letzt=v[12];return p;} }
 static P std = new P();
 record Fall(String typed, List<Saetze.Tap> t, int a, int b, String soll, String vor, boolean erst, List<String> davor) {}
    static class Zahl { long[] k; int[] v; int n, m; Zahl(int c) { int s = Integer.highestOneBit(c * 2) * 2; k = new long[s]; v = new int[s]; m = s - 1; Arrays.fill(k, -1); }
        int slot(long q) { int i = (int) ((q * 0x9E3779B97F4A7C15L) >>> 33) & m; while (k[i] != -1 && k[i] != q) i = (i + 1) & m; return i; }
        void plus(long q, int d) { int i = slot(q); if (k[i] == -1) { k[i] = q; if (++n > k.length * .7) { v[i] += d; gross(); return; } } v[i] += d; }
        void gross() { long[] ok = k; int[] ov = v; k = new long[ok.length * 2]; v = new int[k.length]; m = k.length - 1; Arrays.fill(k, -1); for (int i = 0; i < ok.length; i++) if (ok[i] != -1) { int s = slot(ok[i]); k[s] = ok[i]; v[s] = ov[i]; } }
        int get(long q) { int i = slot(q); return k[i] == -1 ? 0 : v[i]; } }
    static final Map<String, Integer> id = new HashMap<>(); static final List<String> wort = new ArrayList<>(); static int[] c1; static double[] buch; static double N, B;
    static Zahl c2 = new Zahl(1 << 20), c3 = new Zahl(1 << 21), t1 = new Zahl(1 << 16), t2 = new Zahl(1 << 20), s1 = new Zahl(1 << 16), s2 = new Zahl(1 << 20);
    static final Pattern W = Pattern.compile("[\\p{L}]+(?:['’-][\\p{L}]+)*"), TEIL = Pattern.compile("[^.!?:;,„“”\"()–—]+");
    static int nr(String w) { return id.computeIfAbsent(w, x -> { wort.add(x); return wort.size() - 1; }); }
    static final int ANF = nr("^"), KOMMA = nr(","), FREMD = nr("?");
    // Trie
    static class K { char c; String text = ""; K[] kind = new K[0]; int[] w = new int[0]; K kindVon(char q) { for (K x : kind) if (x.c == q) return x; return null; } K neu(char q) { K x = kindVon(q); if (x == null) { x = new K(); x.c = q;  kind = Arrays.copyOf(kind, kind.length + 1); kind[kind.length - 1] = x; } return x; } }
    static final K wurzel = new K();
    static double[][] z2 = new double[32][32]; static int zi(char c) { return c >= 'a' && c <= 'z' ? c - 'a' : c == 'ä' ? 26 : c == 'ö' ? 27 : c == 'ü' ? 28 : 29; }
    static void bauen(String sätze) throws Exception {
        Map<String, Integer> zahl = new HashMap<>(); List<String[]> teile = new ArrayList<>();
        try (var in = new BufferedReader(new InputStreamReader(new FileInputStream(sätze), "UTF-8"))) { String l; while ((l = in.readLine()) != null) { Matcher m = TEIL.matcher(l); int end = 0; while (m.find()) { String gap = l.substring(end, m.start()); String vor = m.start() == 0 ? "^" : gap.equals(",") ? "," : "^"; end = m.end(); List<String> q = new ArrayList<>(); q.add(vor.intern()); Matcher u = W.matcher(m.group()); while (u.find()) q.add(u.group().replace('’', '\'').intern()); if (q.size() > 1) { teile.add(q.toArray(new String[0])); for (int i = 1; i < q.size(); i++) if (i > 1 || q.get(0) != "^") zahl.merge(q.get(i), 1, Integer::sum); } } } }
        // Wörter des Wörterbuchs
        int[] tok = {0}, out = new int[48]; boolean[] anf = new boolean[1]; Set<String> dict = new HashSet<>(); int t = 0; do { Arrays.fill(out, 0); t = com.android.inputmethod.latin.BinaryDictionary.getNextWordNative(Messen.dict, t, out, anf); int n = 0; while (n < 48 && out[n] != 0) n++; if (n > 0) dict.add(new String(out, 0, n)); } while (t != 0);
        for (String w : dict) if (W.matcher(w).matches() && Messen.prob(w) >= 0) nr(w);
        for (var e : zahl.entrySet()) if (e.getValue() >= 3 || dict.contains(e.getKey())) nr(e.getKey());
        int n = wort.size(); c1 = new int[n]; buch = new double[n]; for (int i = 3; i < n; i++) { int p = Messen.prob(wort.get(i)); buch[i] = p < 0 ? 1e-9 : Paare.buch(p); B += buch[i]; }
        for (String[] q : teile) { int a = -1, b = nr(q[0]); for (int i = 1; i < q.length; i++) { String w = q[i]; if (i == 1 && q[0] == "^") { String k = Character.toLowerCase(w.charAt(0)) + w.substring(1); if (zahl.getOrDefault(k, 0) > zahl.getOrDefault(w, 0)) w = k; } Integer g = id.get(w); int c = g == null ? FREMD : g;
            if (c < c1.length) c1[c]++; N++; long k2 = (long) b << 21 | c; if (c2.get(k2) == 0) t1.plus(b, 1); c2.plus(k2, 1); s1.plus(b, 1);
            if (a >= 0) { long k3 = ((long) a << 21 | b) << 21 | c, h = (long) a << 21 | b; if (c3.get(k3) == 0) t2.plus(h, 1); c3.plus(k3, 1); s2.plus(h, 1); } a = b; b = c; } }
        for (int i = 3; i < n; i++) { String w = wort.get(i), k = w.toLowerCase().replace("ß", "ss"); boolean ok = true; for (char q : k.toCharArray()) if (zi(q) == 29) ok = false; if (!ok) continue; if (buch[i] < 2e-9 && c1[i] < 3) continue; K x = wurzel; int vor = 30; double g = 1 + c1[i]; for (char q : k.toCharArray()) { x = x.neu(q); z2[vor][zi(q)] += Math.log(1 + g); vor = zi(q); } z2[vor][31] += Math.log(1 + g); x.text = k; x.w = Arrays.copyOf(x.w, x.w.length + 1); x.w[x.w.length - 1] = i; }
        for (double[] r : z2) { double s = 0; for (int i = 0; i < 32; i++) { r[i] += 1; s += r[i]; } for (int i = 0; i < 32; i++) r[i] /= s; }
        System.out.printf("Wörter %d, Wörterbuch %d, Folgen zu zweit %d, zu dritt %d, Speicher %d MB%n", n, dict.size(), c2.n, c3.n, (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20);
    }
    static final double KB = d("kb", 3e5), K2 = d("k2", 1.0), K3 = d("k3", 1.0);
    static double d(String n, double v) { return Double.parseDouble(System.getProperty("m." + n, "" + v)); }
    static double satz(int a, int b, int w) { double p = (c1[w] + KB * buch[w] / B) / (N + KB); int s = s1.get(b); if (s > 0) { double k = K2 * t1.get(b) + 1; p = (c2.get((long) b << 21 | w) + k * p) / (s + k); } if (a >= 0) { long h = (long) a << 21 | b; s = s2.get(h); if (s > 0) { double k = K3 * t2.get(h) + 1; p = (c3.get(h << 21 | w) + k * p) / (s + k); } } return Math.log(p); }
    // Finger
    static final Messen.Key[] taste = new Messen.Key[600];
    static double finger(P p, Saetze.Tap t, char c) { if (c >= 600 || taste[c] == null) return -99; Messen.Key k = taste[c]; double dx = (t.x() - k.x() - k.w() / 2.0) / p.sx, dy = (t.y() - k.y() - k.h() / 2.0 - 5) / p.sy, g = -(dx * dx + dy * dy) / 2; double r = Math.max(g, p.zufall); return r; }
    record Fund(int w, double p, double finger) {}
    static List<Fund> suchen(P p, List<Saetze.Tap> t, int a, int b) { StringBuilder gb = new StringBuilder(); for (var q : t) gb.append(q.c()); String getippt = gb.toString();
        int n = t.size(); List<Map<K, Double>> s = new ArrayList<>(); for (int i = 0; i <= n; i++) s.add(new HashMap<>()); s.get(0).put(wurzel, 0.0);
        for (int i = 0; i <= n; i++) { Map<K, Double> m = s.get(i); List<Map.Entry<K, Double>> l = new ArrayList<>(m.entrySet()); // ausgelassene Buchstaben
            double best = -1e9; for (var e : l) best = Math.max(best, e.getValue());
            for (var e : l) if (e.getValue() > best - 9) for (K x : e.getKey().kind) { boolean dop = e.getKey().c == x.c; m.merge(x, e.getValue() + (dop ? p.ausd : p.aus), Math::max); }
            if (i == n) break; l = new ArrayList<>(m.entrySet()); if (l.size() > 600) { l.sort((x, y) -> Double.compare(y.getValue(), x.getValue())); l = l.subList(0, 600); }
            Saetze.Tap q = t.get(i); Map<K, Double> nn = s.get(i + 1);
            for (var e : l) { double v = e.getValue(); if (v < best - 14) continue; nn.merge(e.getKey(), v + p.ein + (e.getKey().c == q.c() ? 1.5 : 0), Math::max);
                for (K x : e.getKey().kind) { double f = finger(p, q, x.c); char u = x.c == 'ä' ? 'a' : x.c == 'ö' ? 'o' : x.c == 'ü' ? 'u' : 0; if (u != 0) f = Math.max(f, finger(p, q, u) + p.uml); nn.merge(x, v + f, Math::max);
                    if (i + 1 < n && x.c != q.c()) { double f1 = finger(p, t.get(i + 1), x.c); if (f1 > -4) for (K y : x.kind) { double f2 = finger(p, q, y.c); if (f2 > -4) s.get(i + 2).merge(y, v + f1 + f2 + p.tausch, Math::max); } } } } }
        List<Fund> r = new ArrayList<>(); for (var e : s.get(n).entrySet()) for (int w : e.getKey().w) r.add(new Fund(w, e.getValue() + p.lm * satz(a, b, w) + (getippt.equals(e.getKey().text) ? p.treu : 0), e.getValue())); r.sort((x, y) -> Double.compare(y.p, x.p)); return r; }
    static String schreiben(P p, String typed, List<Saetze.Tap> t, int a, int b) { var l = suchen(p, t, a, b); if (l.isEmpty()) return typed; double f = 0; for (var q : t) f += finger(p, q, q.c()); int vor = 30; double o = f + p.fremd; for (char q : typed.toCharArray()) { o += Math.log(z2[vor][zi(q)]); vor = zi(q); } o += Math.log(z2[vor][31]);
        // alle Schreibweisen desselben Worts zählen zusammen
        Map<String, Double> sum = new HashMap<>(); double best = l.get(0).p, ges = Math.exp(o - best); for (var q : l) { if (q.p < best - 12) break; double e = Math.exp(q.p - best); ges += e; sum.merge(wort.get(q.w).toLowerCase(), e, Double::sum); }
        String w = wort.get(l.get(0).w); if (w.equalsIgnoreCase(typed)) return w; double an = sum.get(w.toLowerCase()) / ges; if (an >= p.schwelle && best > o) return w; for (var q : l) if (wort.get(q.w).equalsIgnoreCase(typed)) return wort.get(q.w); return typed; }
    static int nummer(String w) { if (w.equals("^")) return ANF; Integer i = id.get(w); return i == null ? FREMD : i; }

    static class Z { int n, vert, gut, stehen, falsch, kaputt, gross; Map<String, Integer> liste = new TreeMap<>();
        void zu(String typed, String ist, String soll, String vor, boolean erst) { n++; boolean feh = !typed.equals(soll.toLowerCase().replace("ß", "ss")), ok = ist.toLowerCase().equals(soll.toLowerCase()); if (!feh && !ok && ist.equals(typed)) feh = true; if (feh) { vert++; if (ok) gut++; else if (ist.equalsIgnoreCase(typed)) stehen++; else falsch++; } else if (!ok) kaputt++; if (ok && !erst && !ist.equals(soll)) gross++; if (!ok) liste.merge((feh ? ist.equalsIgnoreCase(typed) ? "stehen " : "falsch " : "KAPUTT ") + vor + " | " + typed + " → " + ist + " statt " + soll, 1, Integer::sum); }
        void aus(String name) { System.out.printf(Locale.GERMAN, "%-7s %d Wörter, vertippt %.1f %%: richtig %.1f, stehen %.1f, falsch %.1f | richtig Getipptes verdorben %.2f %% | groß/klein falsch %.1f %% | am Ende falsch %.2f %%%n", name, n, 100. * vert / n, 100. * gut / vert, 100. * stehen / vert, 100. * falsch / vert, 100. * kaputt / (n - vert), 100. * gross / n, 100. * (stehen + falsch + kaputt) / n); } }
    static List<Fall> faelle(List<String> held, double streu, int samen) { Random z = new Random(samen); List<Fall> r = new ArrayList<>();
        for (String zeile : held) { if (zeile.matches(".*\\b(Toms?|Maria|Mary|Johannes)\\b.*") || zeile.matches(".*[0-9].*")) continue; Matcher m = TEIL.matcher(zeile); int end = 0; while (m.find()) { String gap = zeile.substring(end, m.start()), anf = m.start() != 0 && gap.equals(",") ? "," : "^"; end = m.end(); List<String> davor = new ArrayList<>(); if (anf.equals(",")) davor.add(","); int x = -1, y = nummer(anf); Matcher u = W.matcher(m.group()); boolean erst = anf.equals("^");
            while (u.find()) { String soll = u.group(); boolean geht = true; for (char q : soll.toLowerCase().toCharArray()) if (zi(q) == 29 && q != 'ß') geht = false; String vor = davor.isEmpty() ? "^" : davor.get(davor.size() - 1);
                if (geht && soll.length() < 30) { var taps = Saetze.tippen(soll, streu, .008, z); StringBuilder sb = new StringBuilder(); for (var q : taps) sb.append(q.c()); r.add(new Fall(sb.toString(), taps, x, y, soll, vor, erst, List.copyOf(davor))); }
                davor.add(soll); String norm = soll; if (erst) { String k = Character.toLowerCase(soll.charAt(0)) + soll.substring(1); int i1 = nummer(k), i2 = nummer(soll); if (i1 != FREMD && (i2 == FREMD || c1[i1] > c1[i2])) norm = k; } x = y; y = nummer(norm); erst = false; } } } return r; }
    static Z neu(P p, List<Fall> f) { String[] w = new String[f.size()]; java.util.stream.IntStream.range(0, w.length).parallel().forEach(i -> { var q = f.get(i); w[i] = schreiben(p, q.typed, q.t, q.a, q.b); }); Z z = new Z(); for (int i = 0; i < w.length; i++) { var q = f.get(i); z.zu(q.typed, w[i], q.soll, q.vor, q.erst); } return z; }
    static Z alt(List<Fall> f) { Z z = new Z(); for (var q : f) { var l0 = Saetze.fragen(q.t, q.davor); String nw = Saetze.nachbarwort(q.typed, q.t, l0, q.vor), ist = nw != null ? nw : Saetze.schreiben(q.typed, l0, q.davor, .6f); z.zu(q.typed, ist, q.soll, q.vor, q.erst); } return z; }
    static double kosten(Z z) { return 100. * (z.stehen + 1.5 * z.falsch + 3 * z.kaputt + .5 * z.gross) / z.n; }
    static void laden(String[] a) throws Exception { System.load(a[0]); Messen.setup(a[1]); for (var k : Messen.keys) if (Character.isLetter(k.code())) taste[k.code()] = k; for (String w : Files.readString(Path.of(a[2])).split("\\s+")) Saetze.frei.add(w); Saetze.paare = Messen.paare = new Paare(a[3]); bauen(a[4]); if (Files.exists(Path.of("werte.txt"))) std = P.von(Arrays.stream(Files.readString(Path.of("werte.txt")).trim().split(" ")).mapToDouble(Double::parseDouble).toArray()); }
    public static void main(String[] a) throws Exception { laden(a); List<String> held = Files.readAllLines(Path.of(a[5]));
        if (a[6].equals("stell")) { long ende = System.nanoTime() + 1000000000L * Long.parseLong(a[7]); List<Fall> f = new ArrayList<>(); f.addAll(faelle(held.subList(0, 350), .2, 1)); f.addAll(faelle(held.subList(350, 700), .26, 2)); Random z = new Random(Long.parseLong(a[8])); double[] v = std.v(); double best = kosten(neu(std, f)); System.out.println("Anfang " + best); int n = 0;
            while (System.nanoTime() < ende) { double[] u = v.clone(); int k = 1 + z.nextInt(2); for (int i = 0; i < k; i++) { int q = z.nextInt(u.length); double g = z.nextGaussian(); if (q < 2) u[q] *= Math.exp(.15 * g); else if (q == 8) u[q] *= Math.exp(.12 * g); else if (q == 10) u[q] = Math.max(0, Math.min(.95, u[q] + .15 * g)); else if (q == 11) u[q] = Math.max(0, u[q] + .7 * g); else if (q == 12) continue; else u[q] += .6 * g; } n++; double c = kosten(neu(P.von(u), f)); if (c < best) { best = c; v = u; System.out.printf("%d %.3f%n", n, c); } }
            StringBuilder b = new StringBuilder(); for (double q : v) b.append(q).append(' '); Files.writeString(Path.of("werte.txt"), b); System.out.println(b); neu(P.von(v), f).aus("neu"); alt(f).aus("heute"); return; }
        int von = Integer.parseInt(a[7]), bis = Integer.parseInt(a[8]); for (String st : a[9].split(",")) { var f = faelle(held.subList(von, bis), Double.parseDouble(st), 77); System.out.println("Finger " + st); Z h = alt(f), n = neu(std, f); h.aus("heute"); n.aus("neu"); String zeig = System.getProperty("zeig"); if (zeig != null) for (Z q : new Z[]{h, n}) { List<String> l = new ArrayList<>(q.liste.keySet()); l.removeIf(e -> !e.startsWith(zeig)); Collections.shuffle(l, new Random(1)); System.out.println("--- " + (q == h ? "heute" : "neu")); l.stream().limit(25).forEach(System.out::println); } } }
}
