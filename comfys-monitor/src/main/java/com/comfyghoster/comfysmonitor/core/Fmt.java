package com.comfyghoster.comfysmonitor.core;

// Pequeñas ayudas para escribir números ("12,5 ms", "34 %", "2,1 GB") sin String.format (que es lento y crea mucha basura).
// En español los decimales llevan coma; en inglés, punto
public final class Fmt {
    public static volatile boolean comma;

    private Fmt() {
    }

    public static String dec(double v, int decimals) {
        return dec(v, decimals, comma);
    }

    public static String dec(double v, int decimals, boolean useComma) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return "-";
        }
        boolean negative = v < 0;
        double a = Math.abs(v);
        long scale = decimals <= 0 ? 1 : decimals == 1 ? 10 : decimals == 2 ? 100 : 1000;
        long r = Math.round(a * scale);
        long whole = r / scale;
        long frac = r % scale;
        StringBuilder sb = new StringBuilder(12);
        if (negative && r != 0) {
            sb.append('-');
        }
        sb.append(whole);
        if (decimals > 0) {
            sb.append(useComma ? ',' : '.');
            String f = Long.toString(frac);
            for (int i = f.length(); i < decimals; i++) {
                sb.append('0');
            }
            sb.append(f);
        }
        return sb.toString();
    }

    // Con un decimal si es pequeño, sin decimales si es grande
    public static String smart(double v) {
        return dec(v, Math.abs(v) < 10 ? 1 : 0);
    }

    public static String smart(double v, boolean useComma) {
        return dec(v, Math.abs(v) < 10 ? 1 : 0, useComma);
    }

    public static String pct(double v) {
        return smart(v) + " %";
    }

    public static String ms(double v) {
        return smart(v) + " ms";
    }

    public static String gb(long bytes) {
        return dec(bytes / 1073741824.0, 1);
    }

    public static String mbs(double v) {
        return dec(v, v < 10 ? 1 : 0) + " MB/s";
    }
}
