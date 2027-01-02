import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

import com.comfyghoster.comfysatlas.client.screen.AtlasArt;

// VER EL DIBUJO DEL ATLAS sin abrir el juego (src/main/java/.../screen/AtlasArt.java). Desde la carpeta comfys-atlas:
//   javac -encoding UTF-8 -d build/ver src/main/java/com/comfyghoster/comfysatlas/client/screen/AtlasArt.java herramientas/VerAtlas.java
//   java -cp build/ver VerAtlas salida.png [ancho alto]
public class VerAtlas {
    public static void main(String[] args) throws Exception {
        int bw = args.length > 2 ? Integer.parseInt(args[1]) : 404;
        int bh = args.length > 2 ? Integer.parseInt(args[2]) : 250;
        int m = AtlasArt.MARGIN;
        int k = 3;
        BufferedImage out = new BufferedImage((bw + 2 * m + 70) * k, (bh + 2 * m + 64) * k, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                out.setRGB(x, y, 0x3A4650);
            }
        }
        long start = System.nanoTime();
        int[] colors = { 0xA8322A, 0x4E7A3A, 0x4F6FA8 };
        for (int i = 0; i < 3; i++) {
            put(out, AtlasArt.ribbon(i == 0 ? 72 : 66, colors[i], i == 0 ? 0.08f : -0.06f), m + bw - 6, m + 41 + i * 22, k);
        }
        put(out, AtlasArt.book(bw, bh, 9, 7, bh - 21), 0, 0, k);
        put(out, AtlasArt.foliage(bw, bh), 0, 0, k);
        put(out, AtlasArt.sketch(bw / 2 - 9, bh - 21, true), m + 9, m + 7, k);
        put(out, AtlasArt.sketch(bw / 2 - 9, bh - 21, false), m + bw / 2, m + 7, k);
        put(out, AtlasArt.toast(160, 32), 130, bh + 2 * m + 26, k);
        System.out.println((System.nanoTime() - start) / 1000000 + " ms");
        int y = bh + 2 * m + 2;
        put(out, AtlasArt.seal(), 10, y, k);
        put(out, AtlasArt.frame(), 50, y, k);
        put(out, AtlasArt.quill(), 90, y, k);
        put(out, AtlasArt.flourish(110), 130, y + 8, k);
        put(out, AtlasArt.note(90, 50), 260, y, k);
        put(out, AtlasArt.hudFrame(132, 74, 5), 352, y - 30, k);
        ImageIO.write(out, "png", new File(args[0]));
    }

    private static void put(BufferedImage out, AtlasArt.Canvas c, int ox, int oy, int k) {
        for (int y = 0; y < c.h * k; y++) {
            for (int x = 0; x < c.w * k; x++) {
                int p = c.px[y / k * c.w + x / k];
                int a = p >>> 24;
                int px = ox * k + x;
                int py = oy * k + y;
                if (a == 0 || px >= out.getWidth() || py >= out.getHeight()) {
                    continue;
                }
                int u = out.getRGB(px, py);
                int rgb = 0;
                for (int s = 0; s <= 16; s += 8) {
                    rgb |= ((p >> s & 255) * a + (u >> s & 255) * (255 - a)) / 255 << s;
                }
                out.setRGB(px, py, rgb);
            }
        }
    }
}
