import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;

import javax.imageio.ImageIO;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

// Genera el aviso del parry perfecto, hecho por nosotros de cero: el "clink" (dos toques de metal fino, sintetizados sumando ondas) y los
// fotogramas del destello pixelado. Uso: java GenerarClink.java <carpeta del wav> <carpeta de las texturas>
// Después, a ogg mono: ffmpeg -i clink.wav -ac 1 -c:a libvorbis -q:a 5 clink.ogg
public class GenerarClink {
    static final int RATE = 44100;

    public static void main(String[] args) throws Exception {
        sound(new File(args[0], "clink.wav"));
        // 0 nace, 1 y 2 a tope, 3 se rompe, 4 quedan motas
        for (int f = 0; f < 5; f++) {
            ImageIO.write(frame(f), "png", new File(args[1], "clink_" + f + ".png"));
        }
    }

    static void sound(File out) throws Exception {
        int n = (int) (RATE * 0.42);
        double[] s = new double[n];
        // El metal pequeño suena a tonos que NO son múltiplos exactos entre sí; los agudos se apagan antes
        hit(s, 0.0, 2350.0, 0.8);
        hit(s, 0.045, 3140.0, 1.0);
        double max = 0.0;
        for (double v : s) max = Math.max(max, Math.abs(v));
        byte[] pcm = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            double fade = Math.min(1.0, (n - i) / (RATE * 0.04));
            int v = (int) (s[i] / max * fade * 0.85 * 32767.0);
            pcm[i * 2] = (byte) v;
            pcm[i * 2 + 1] = (byte) (v >> 8);
        }
        AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(pcm), new AudioFormat(RATE, 16, 1, true, false), n),
                AudioFileFormat.Type.WAVE, out);
    }

    static void hit(double[] s, double at, double base, double power) {
        double[] ratio = { 1.0, 1.51, 2.14, 2.93, 3.87 };
        double[] level = { 1.0, 0.6, 0.45, 0.28, 0.16 };
        java.util.Random random = new java.util.Random(7);
        for (int i = (int) (at * RATE); i < s.length; i++) {
            double t = (double) i / RATE - at;
            double v = 0.0;
            for (int k = 0; k < ratio.length; k++) {
                v += level[k] * Math.sin(2.0 * Math.PI * base * ratio[k] * t) * Math.exp(-t * (13.0 + 11.0 * k));
            }
            // el toque seco del principio
            v += 0.5 * (random.nextDouble() * 2.0 - 1.0) * Math.exp(-t * 900.0);
            s[i] += v * power * Math.min(1.0, t * 4000.0);
        }
    }

    static BufferedImage frame(int f) {
        BufferedImage img = new BufferedImage(17, 17, BufferedImage.TYPE_INT_ARGB);
        int[] arm = { 3, 8, 7, 6, 0 };
        int[] diagonal = { 0, 3, 4, 0, 0 };
        for (int y = 0; y < 17; y++) {
            for (int x = 0; x < 17; x++) {
                int dx = Math.abs(x - 8);
                int dy = Math.abs(y - 8);
                int far = Math.max(dx, dy);
                boolean cross = Math.min(dx, dy) == 0 && far <= arm[f] && !(f == 3 && far < 3);
                boolean thick = f > 0 && f < 3 && dx + dy <= 3;
                boolean corner = dx == dy && far <= diagonal[f] && far > 0;
                boolean speck = f == 4 && (dx == 0 && dy == 7 || dy == 0 && dx == 7 || dx == 4 && dy == 4);
                if (cross || thick || corner || speck) {
                    img.setRGB(x, y, dx + dy <= 2 && f < 3 ? 0xFFFFFFFF : far <= 5 && f < 3 ? 0xFFFFF0B0 : 0xFFFFC74A);
                }
            }
        }
        return img;
    }
}
