import android.os.SystemClock; import android.view.*; import java.io.*; import java.lang.reflect.Method; import java.util.*;
/** Läuft über app_process. Aufruf: Tippen plaetze.txt zeilen.txt von bis pause. Jede Zeile: Taste:dx:dy ... (Anteile von Breite und Höhe) */
public class Tippen {
    static Object im; static Method inj; static int weg;
    static void send(int a, float x, float y, long down) throws Exception { MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), a, x, y, 1f, 1f, 0, 1f, 1f, 0, 0); e.setSource(InputDevice.SOURCE_TOUCHSCREEN); if (!(Boolean) inj.invoke(im, e, 1)) weg++; e.recycle(); }
    public static void main(String[] a) throws Exception {
        Class<?> c; try { c = Class.forName("android.hardware.input.InputManagerGlobal"); } catch (ClassNotFoundException x) { c = Class.forName("android.hardware.input.InputManager"); }
        im = c.getMethod("getInstance").invoke(null); inj = c.getMethod("injectInputEvent", InputEvent.class, int.class);
        Map<String, float[]> p = new HashMap<>(); float bw = 0, bh = 0; try (BufferedReader r = new BufferedReader(new FileReader(a[0]))) { String l; while ((l = r.readLine()) != null) { String[] f = l.split(" "); if (f[0].equals("mass")) { bw = Float.parseFloat(f[1]); bh = Float.parseFloat(f[2]); } else p.put(f[0], new float[]{Float.parseFloat(f[1]), Float.parseFloat(f[2])}); } }
        int von = Integer.parseInt(a[2]), bis = Integer.parseInt(a[3]), pause = Integer.parseInt(a[4]), n = 0; 
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(a[1]), "UTF-8"))) { String l; for (int z = 0; (l = r.readLine()) != null && z < bis; z++) { if (z < von) continue;
            for (String t : l.split(" ")) { String[] f = t.split(":"); float[] q = p.get(f[0]); if (q == null) throw new IllegalStateException("Taste fehlt: " + f[0]); float x = q[0] + Float.parseFloat(f[1]) * bw, y = q[1] + Float.parseFloat(f[2]) * bh; long d = SystemClock.uptimeMillis(); send(0, x, y, d); SystemClock.sleep(Math.min(35, pause / 2)); send(1, x, y, d); long w = pause - (SystemClock.uptimeMillis() - d); if (w > 0) SystemClock.sleep(w); n++; } SystemClock.sleep(200); } }
        System.out.println("getippt " + n + ", verloren " + weg); System.exit(0);
    }
}
