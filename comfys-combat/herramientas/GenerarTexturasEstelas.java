import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Random;

import javax.imageio.ImageIO;

// Genera las texturas de las estelas HD y de los impactos de Comfy's Combat (blancas con transparencia: el color lo pone el
// juego). Se ejecuta desde la carpeta del mod, sin compilar nada:
//
//     java herramientas/GenerarTexturasEstelas.java
//
// Y escribe los PNG en src/main/resources/assets/comfyscombat/textures/fx/. Con un segundo argumento (una carpeta) guarda
// además una vista previa de cada textura sobre fondo oscuro, para poder verlas (blanco sobre transparente no se ve).
//
// Cómo se leen las estelas en el juego:
// - eje X (u): a lo largo de la estela. u = 0 es la punta que va con el arma; u = 1, el final de la cola
// - eje Y (v): a lo ancho. v = 0 es el lado del cuerpo (la empuñadura); v = 1, el borde de fuera (hasta donde llega el golpe)
public class GenerarTexturasEstelas {
    public static void main(String[] args) throws IOException {
        File out = new File("src/main/resources/assets/comfyscombat/textures/fx");
        File preview = args.length > 0 ? new File(args[0]) : null;
        out.mkdirs();
        if (preview != null) {
            preview.mkdirs();
        }
        // Tres variantes de la estela principal (cada golpe usa una al azar, así no se repite siempre el mismo dibujo)
        for (int i = 0; i < 3; i++) {
            save(estela(256, 128, 1234L + i * 7919L), out, preview, "estela_" + i);
        }
        save(hilo(128, 16, 42L), out, preview, "hilo");
        save(impacto(64, 777L), out, preview, "impacto");
        save(onda(64, 99L), out, preview, "onda");
    }

    // ---- La estela: muchas hebras finas de "viento" de distinta longitud, más brillantes hacia el borde de fuera, sobre una
    // neblina muy suave. Sin ningún borde duro: todo entra y sale con degradados
    static BufferedImage estela(int w, int h, long seed) {
        Random random = new Random(seed);
        int strands = 22;
        double[] base = new double[strands];
        double[] drift = new double[strands];
        double[] width = new double[strands];
        double[] amp = new double[strands];
        double[] start = new double[strands];
        double[] length = new double[strands];
        double[] phase = new double[strands];
        double[] freq = new double[strands];
        double[] dashFreq = new double[strands];
        double[] dashOffset = new double[strands];
        for (int k = 0; k < strands; k++) {
            // Más hebras cerca del borde de fuera (es lo que enseña el alcance)
            base[k] = 0.18 + 0.72 * Math.pow(random.nextDouble(), 0.5);
            drift[k] = (random.nextDouble() - 0.5) * 0.1;
            // Hebras finas: entre medio píxel y píxel y medio de grosor (la textura mide 128 de alto)
            width[k] = 0.004 + 0.009 * random.nextDouble();
            amp[k] = 0.25 + 0.75 * random.nextDouble();
            // No todas empiezan en la punta ni acaban a la vez
            start[k] = 0.12 * random.nextDouble();
            length[k] = 0.3 + 0.7 * Math.pow(random.nextDouble(), 0.7);
            phase[k] = random.nextDouble();
            freq[k] = 0.6 + 1.8 * random.nextDouble();
            dashFreq[k] = 2.5 + 6.0 * random.nextDouble();
            dashOffset[k] = 100.0 * random.nextDouble();
        }
        // La hebra principal, junto al borde de fuera: la más larga y brillante, entera (marca el alcance)
        base[0] = 0.86;
        drift[0] = -0.02;
        width[0] = 0.016;
        amp[0] = 1.0;
        start[0] = 0.0;
        length[0] = 1.0;
        dashFreq[0] = 0.0;

        double[] alpha = new double[w * h];
        double max = 0.0;
        for (int y = 0; y < h; y++) {
            double v = (y + 0.5) / h;
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w;
                // Un velo muy tenue debajo de las hebras, más hacia fuera
                double veil = Math.pow(v, 2.0) * (1.0 - smooth(0.88, 1.0, v)) * (0.6 + 0.4 * fbm(u * 5.0, v * 2.0, seed));
                double strandsSum = 0.0;
                for (int k = 0; k < strands; k++) {
                    double t = (u - start[k]) / (length[k] - start[k]);
                    if (t <= 0.0 || t >= 1.0) {
                        continue;
                    }
                    // La hebra ondula un poco y se ensancha hacia la cola (el aire la dispersa)
                    double center = base[k] + drift[k] * u + 0.012 * Math.sin(2.0 * Math.PI * (freq[k] * u + phase[k]));
                    double sigma = width[k] * (1.0 + 1.8 * u);
                    double d = (v - center) / sigma;
                    // Entra rápido, se va apagando a lo largo y se corta a trozos (rachas de viento)
                    double along = smooth(0.0, 0.08, t) * Math.pow(1.0 - t, 0.9);
                    double dash = dashFreq[k] <= 0.0 ? 1.0
                            : smooth(0.35, 0.6, fbm(u * dashFreq[k] + dashOffset[k], k * 3.7, seed + 11L));
                    // Las más gruesas brillan algo menos (así no hay "barras")
                    double brightness = amp[k] * (0.012 / (width[k] + 0.006));
                    strandsSum += brightness * Math.exp(-0.5 * d * d) * along * dash;
                }
                double a = 0.22 * veil + 0.9 * Math.min(1.4, strandsSum) * (0.35 + 0.65 * smooth(0.1, 0.7, v));
                // A lo largo: entra suave en la punta y se apaga hacia el final de la cola
                a *= smooth(0.0, 0.05, u) * (1.0 - smooth(0.8, 1.0, u));
                // Y a lo ancho, ni un píxel duro en los bordes
                a *= smooth(0.0, 0.08, v) * (1.0 - smooth(0.93, 1.0, v));
                alpha[y * w + x] = a;
                max = Math.max(max, a);
            }
        }
        return toImage(w, h, alpha, max, 0.65);
    }

    // ---- Una hebra suelta (los "hilos" de aire que acompañan a la estela y se van dispersando)
    static BufferedImage hilo(int w, int h, long seed) {
        double[] alpha = new double[w * h];
        double max = 0.0;
        for (int y = 0; y < h; y++) {
            double v = (y + 0.5) / h;
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w;
                double d = (v - 0.5) / (0.11 + 0.08 * u);
                double a = Math.exp(-0.5 * d * d);
                a *= smooth(0.0, 0.12, u) * Math.pow(1.0 - u, 1.3);
                a *= 0.55 + 0.45 * fbm(u * 9.0, 0.5, seed);
                a *= smooth(0.0, 0.2, v) * (1.0 - smooth(0.8, 1.0, v));
                alpha[y * w + x] = a;
                max = Math.max(max, a);
            }
        }
        return toImage(w, h, alpha, max, 1.0);
    }

    // ---- El destello del impacto: un núcleo suave y unos rayos finos y desiguales (no una estrella perfecta)
    static BufferedImage impacto(int size, long seed) {
        Random random = new Random(seed);
        int spikes = 9;
        double[] angle = new double[spikes];
        double[] length = new double[spikes];
        double[] strength = new double[spikes];
        for (int k = 0; k < spikes; k++) {
            angle[k] = 2.0 * Math.PI * (k + 0.35 * (random.nextDouble() - 0.5)) / spikes;
            length[k] = 0.45 + 0.5 * random.nextDouble();
            strength[k] = 0.5 + 0.5 * random.nextDouble();
        }
        double[] alpha = new double[size * size];
        double max = 0.0;
        double half = size / 2.0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = (x + 0.5 - half) / half;
                double dy = (y + 0.5 - half) / half;
                double r = Math.sqrt(dx * dx + dy * dy);
                double theta = Math.atan2(dy, dx);
                double core = Math.exp(-(r / 0.16) * (r / 0.16));
                double rays = 0.0;
                for (int k = 0; k < spikes; k++) {
                    double diff = Math.abs(Math.atan2(Math.sin(theta - angle[k]), Math.cos(theta - angle[k])));
                    // Rayos más finos hacia fuera
                    double sigma = 0.035 + 0.11 * Math.max(0.0, 1.0 - r / length[k]);
                    double ray = Math.exp(-(diff / sigma) * (diff / sigma));
                    rays += strength[k] * ray * (1.0 - smooth(0.25 * length[k], length[k], r));
                }
                double halo = 0.25 * Math.exp(-(r / 0.45) * (r / 0.45));
                double a = core + 0.85 * Math.min(1.0, rays) + halo;
                a *= 1.0 - smooth(0.85, 1.0, r);
                alpha[y * size + x] = a;
                max = Math.max(max, a);
            }
        }
        return toImage(size, size, alpha, max, 1.0);
    }

    // ---- La onda de aire en la punta de las estocadas y los puñetazos: un anillo suave y roto a trozos
    static BufferedImage onda(int size, long seed) {
        double[] alpha = new double[size * size];
        double max = 0.0;
        double half = size / 2.0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = (x + 0.5 - half) / half;
                double dy = (y + 0.5 - half) / half;
                double r = Math.sqrt(dx * dx + dy * dy);
                double theta = Math.atan2(dy, dx);
                // El anillo no es redondo del todo: su radio y su grosor cambian alrededor
                double wobble = fbm(Math.cos(theta) * 1.5 + 7.0, Math.sin(theta) * 1.5 + 7.0, seed + 3L) - 0.5;
                double d = (r - 0.7 - 0.1 * wobble) / (0.05 + 0.04 * fbm(Math.cos(theta) * 2.0, Math.sin(theta) * 2.0, seed + 9L));
                double ring = Math.exp(-0.5 * d * d);
                // Más fuerte en unos sitios que en otros, con huecos (como un soplo de aire, no un círculo perfecto)
                double broken = smooth(0.3, 0.75, fbm(Math.cos(theta) * 2.6 + 3.0, Math.sin(theta) * 2.6 + 3.0, seed));
                double inner = 0.1 * Math.exp(-(r / 0.5) * (r / 0.5));
                double a = ring * (0.15 + 0.85 * broken) + inner;
                a *= 1.0 - smooth(0.9, 1.0, r);
                alpha[y * size + x] = a;
                max = Math.max(max, a);
            }
        }
        return toImage(size, size, alpha, max, 1.0);
    }

    // ---- Utilidades

    // Blanco con la opacidad calculada (normalizada al máximo y con una curva "gamma" para dar más cuerpo a lo tenue)
    static BufferedImage toImage(int w, int h, double[] alpha, double max, double gamma) {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double a = max > 0.0 ? Math.pow(Math.max(0.0, alpha[y * w + x] / max), gamma) : 0.0;
                int byteAlpha = (int) Math.round(Math.min(1.0, a) * 255.0);
                image.setRGB(x, y, (byteAlpha << 24) | 0xFFFFFF);
            }
        }
        return image;
    }

    static void save(BufferedImage image, File out, File preview, String name) throws IOException {
        ImageIO.write(image, "png", new File(out, name + ".png"));
        if (preview == null) {
            return;
        }
        // Vista previa: la textura sobre gris oscuro, ampliada para que se vea bien
        int scale = image.getWidth() >= 128 ? 2 : 4;
        BufferedImage big = new BufferedImage(image.getWidth() * scale, image.getHeight() * scale, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = big.createGraphics();
        // Ampliada con suavizado, como la dibuja el juego (filtro lineal)
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setColor(new Color(40, 44, 52));
        g.fillRect(0, 0, big.getWidth(), big.getHeight());
        g.drawImage(image, 0, 0, big.getWidth(), big.getHeight(), null);
        g.dispose();
        ImageIO.write(big, "png", new File(preview, name + "_preview.png"));
    }

    static double smooth(double edge0, double edge1, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - edge0) / (edge1 - edge0)));
        return t * t * (3.0 - 2.0 * t);
    }

    // Ruido suave (value noise en varias escalas), entre 0 y 1
    static double fbm(double x, double y, long seed) {
        double sum = 0.0;
        double amplitude = 0.5;
        double total = 0.0;
        for (int octave = 0; octave < 4; octave++) {
            sum += amplitude * valueNoise(x, y, seed + octave * 1013L);
            total += amplitude;
            x *= 2.0;
            y *= 2.0;
            amplitude *= 0.5;
        }
        return sum / total;
    }

    static double valueNoise(double x, double y, long seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        double sx = fx * fx * (3.0 - 2.0 * fx);
        double sy = fy * fy * (3.0 - 2.0 * fy);
        double a = hash(x0, y0, seed);
        double b = hash(x0 + 1, y0, seed);
        double c = hash(x0, y0 + 1, seed);
        double d = hash(x0 + 1, y0 + 1, seed);
        return (a + (b - a) * sx) + ((c + (d - c) * sx) - (a + (b - a) * sx)) * sy;
    }

    static double hash(int x, int y, long seed) {
        long h = seed ^ (x * 0x27D4EB2DL) ^ (y * 0x165667B1L);
        h = (h ^ (h >>> 15)) * 0x85EBCA6BL;
        h = (h ^ (h >>> 13)) * 0xC2B2AE35L;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }
}
