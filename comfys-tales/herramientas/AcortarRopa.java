import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

import com.comfyghoster.comfystales.GarmentShapes;
import com.comfyghoster.comfystales.GarmentShapes.Box;
import com.comfyghoster.comfystales.GarmentShapes.Part;

// ACORTA LAS MANGAS LARGAS Y LOS PANTALONES LARGOS de las texturas de las prendas (textures/entity/garment/<id>.png), para que se vean la
// mano y el pie: las mangas acaban en la muñeca (las 3 filas de abajo del brazo quedan transparentes) y los pantalones sobre el tobillo
// (las 2 filas de abajo de la pierna). La caja del modelo NO se acorta: la librería de dobleces (bendy-lib) dobla la caja por su centro, y
// si la caja fuese más corta el codo y la rodilla de la ropa ya no cuadrarían con los del cuerpo. Se hace como con las mangas cortas: la
// caja entera, con lo de abajo transparente.
// - Solo toca las cajas de brazo entero (12 de alto) y de pierna entera cuya última fila está pintada (mangas y perneras que llegan al
//   final). Las demás (mangas cortas, faldones, zapatos, botas...) se quedan como están. Por eso se puede pasar más de una vez
// - La última fila de antes (el dobladillo o el puño que se dibujó) sube al nuevo final, un poco más oscura, para que no quede un corte
//   raro; y la tapa de abajo de la caja se borra. En la capa de relieve, lo que había en las filas de abajo (puños) sube igual
// Pásalo DESPUÉS de los generadores de ropa (GenerarGuardarropa, GenerarRopaSkins, GenerarRopaCamino), que pintan las prendas enteras.
// Uso (desde la carpeta comfys-tales):
//   javac -d build/ropa-skins src/main/java/com/comfyghoster/comfystales/GarmentShapes.java herramientas/AcortarRopa.java
//   java -cp build/ropa-skins AcortarRopa src/main/resources/assets/comfystales
public class AcortarRopa {
    static final int ARM_CUT = 3;
    static final int LEG_CUT = 2;

    public static void main(String[] args) throws Exception {
        File dir = new File(args[0], "textures/entity/garment");
        for (String id : GarmentShapes.all().keySet()) {
            File file = new File(dir, id + ".png");
            if (!file.exists()) {
                continue;
            }
            BufferedImage image = ImageIO.read(file);
            boolean changed = false;
            for (Box b : GarmentShapes.of(id).boxes()) {
                boolean arm = (b.part() == Part.RIGHT_ARM || b.part() == Part.LEFT_ARM) && b.h() == 12;
                boolean leg = (b.part() == Part.RIGHT_LEG || b.part() == Part.LEFT_LEG) && b.h() == 12;
                if ((arm || leg) && reachesEnd(image, b)) {
                    shorten(image, b, arm ? ARM_CUT : LEG_CUT);
                    changed = true;
                    System.out.println(id + ": " + b.part() + " acortada " + (arm ? ARM_CUT : LEG_CUT));
                }
            }
            if (changed) {
                ImageIO.write(image, "png", file);
            }
        }
    }

    // ¿Está pintada la última fila de los lados de la caja? (la mayoría de sus píxeles)
    static boolean reachesEnd(BufferedImage image, Box b) {
        int y = b.v() + b.d() + b.h() - 1;
        int width = 2 * (b.w() + b.d());
        int painted = 0;
        for (int x = b.u(); x < b.u() + width; x++) {
            if (opaque(image, x, y)) {
                painted++;
            }
        }
        return painted >= width * 0.6;
    }

    static void shorten(BufferedImage image, Box b, int cut) {
        int width = 2 * (b.w() + b.d());
        int sideTop = b.v() + b.d();
        int oldLast = sideTop + b.h() - 1;
        int newLast = oldLast - cut;
        for (int x = b.u(); x < b.u() + width; x++) {
            // El dobladillo de antes sube al nuevo final, algo más oscuro
            int hem = image.getRGB(x, oldLast);
            if ((hem >>> 24) > 0) {
                image.setRGB(x, newLast, darker(hem, 0.82));
            }
            for (int y = newLast + 1; y <= oldLast; y++) {
                image.setRGB(x, y, 0);
            }
        }
        // La tapa de abajo (en la fila de arriba de la caja, a la derecha de la de arriba)
        for (int x = b.u() + b.d() + b.w(); x < b.u() + b.d() + 2 * b.w(); x++) {
            for (int y = b.v(); y < b.v() + b.d(); y++) {
                image.setRGB(x, y, 0);
            }
        }
        // El relieve: lo de las filas de abajo sube (los puños siguen en el borde), y abajo nada
        if (b.hasRelief()) {
            int rTop = b.rv() + b.d();
            int rOldLast = rTop + b.h() - 1;
            for (int x = b.ru(); x < b.ru() + width; x++) {
                for (int k = 0; k < cut; k++) {
                    int from = rOldLast - k;
                    int to = from - cut;
                    int rgb = image.getRGB(x, from);
                    if ((rgb >>> 24) > 0) {
                        image.setRGB(x, to, rgb);
                    }
                    image.setRGB(x, from, 0);
                }
            }
            for (int x = b.ru() + b.d() + b.w(); x < b.ru() + b.d() + 2 * b.w(); x++) {
                for (int y = b.rv(); y < b.rv() + b.d(); y++) {
                    image.setRGB(x, y, 0);
                }
            }
        }
    }

    static boolean opaque(BufferedImage image, int x, int y) {
        return x >= 0 && y >= 0 && x < image.getWidth() && y < image.getHeight() && (image.getRGB(x, y) >>> 24) > 0;
    }

    static int darker(int argb, double f) {
        int a = argb >>> 24;
        int r = (int) (((argb >> 16) & 0xFF) * f);
        int g = (int) (((argb >> 8) & 0xFF) * f);
        int bl = (int) ((argb & 0xFF) * f);
        return a << 24 | r << 16 | g << 8 | bl;
    }
}
