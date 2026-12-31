package com.comfyghoster.comfystales.client;

import java.util.HashMap;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// El cuerpo "en ropa interior" de cada jugador: una textura pintada al vuelo con el tono de piel de SU cara (se mira la parte
// de abajo de la cara de su skin y se coge el color más repetido) y unos calzoncillos (bóxer azul marino con la cinturilla
// clara). Se pinta en las zonas de la "segunda capa" de la skin (chaqueta, mangas y perneras), que van algo más grandes que el
// cuerpo: así tapan la ropa que traiga pintada la skin. La cabeza (y la cara) siguen siendo las suyas.
//
// Para que parezca un cuerpo de verdad (y no algo plano):
// - sus píxeles son del mismo tamaño que los de la cara (el pecho, 8x12, como en una skin normal), con las sombras en escalones de
//   color, como el pixel art de Minecraft. La textura es de 128x128 solo para que los tatuajes puedan tener más detalle
// - cada cara del cuerpo se describe como un RELIEVE (pectorales, abdominales, clavículas, columna, omóplatos, deltoides,
//   bíceps, tríceps, codos, rótulas, gemelos, nudillos, dedos de manos y pies...) y se calcula cómo le da la luz desde arriba
//   y de frente, como en un render 3D: así las sombras salen suaves y con forma
// - los bordes de cada cara se oscurecen un poco (brazos, piernas y torso son redondeados), las axilas y el lado de dentro de
//   brazos y piernas quedan en sombra, y manos, codos, rodillas y pies tiran a rosado
// - las sombras de la piel tiran a cálido (rojizo) y las luces a claro, como la piel real
// Una textura por skin (y por tipo de brazos: anchos o finos). Si su skin aún no se ha descargado, se usa un tono medio y se
// vuelve a mirar un poco después
public final class NakedSkins {
    // Píxeles de esta textura por cada píxel de una skin normal. El cuerpo se pinta en bloques de SxS, todos del mismo color: con más
    // detalle que la cara no pegaba con ella. Los tatuajes sí usan los píxeles pequeños
    private static final int S = 2;
    // Las sombras van en escalones (como en el pixel art), no en degradado continuo
    private static final double SHADE_STEP = 0.055;
    // Tono si no se puede leer la skin, y cada cuántos milisegundos se reintenta
    private static final int DEFAULT_TONE = 0xD8A27E;
    private static final long RETRY_MS = 2000L;
    // Los calzoncillos: tela azul marino, cinturilla clara con su raya
    private static final int UNDERWEAR = 0x2F3F66;
    private static final int WAISTBAND = 0xE8E4DA;
    private static final int WAISTBAND_STRIPE = 0x8E9CBC;
    // Hacia dónde tiran las zonas "cálidas" (nudillos, codos, rodillas, talones): un rosado
    private static final int WARM = 0xD25A50;
    // La luz: de arriba, algo de frente y un poco desde la izquierda (en el espacio de cada cara: x a la derecha, y hacia abajo,
    // z hacia fuera de la cara)
    private static final double[] LIGHT = normalize(-0.25, -0.62, 0.74);

    private static final class Entry {
        final ResourceLocation location;
        final DynamicTexture texture;
        boolean sampled;
        long retryAt;

        Entry(ResourceLocation location, DynamicTexture texture) {
            this.location = location;
            this.texture = texture;
        }
    }

    private static final Map<String, Entry> CACHE = new HashMap<>();
    private static int counter;

    private NakedSkins() {
    }

    // La textura del cuerpo en ropa interior de este jugador (solo desde el hilo de dibujo)
    public static ResourceLocation textureFor(AbstractClientPlayer player) {
        PlayerSkin skin = player.getSkin();
        // Con personaje creado (pantalla de creación): sus brazos, el torso de mujer o de hombre y el tono elegido (o, si no eligió, el de
        // su skin). Si no, todo sale de su skin (el torso de mujer, con los brazos finos)
        com.comfyghoster.comfystales.Appearance look = ClientAppearance.of(player);
        boolean slim = look != null ? look.slimArms() : skin.model() == PlayerSkin.Model.SLIM;
        boolean femaleTorso = look != null ? look.female() : slim;
        boolean chosenTone = look != null && look.skinRgb() >= 0;
        // El elfo va sin bóxer (lleva su taparrabos de cuero, ElfDeer): su torso no lleva la cinturilla ni la tela de abajo
        boolean elf = com.comfyghoster.comfystales.PlayerRaces.is(player, com.comfyghoster.comfystales.Races.ELF);
        String key = (chosenTone ? "tone#" + Integer.toHexString(look.skinRgb()) : skin.texture().toString()) + (slim ? "#slim" : "#wide")
                + (femaleTorso ? "#f" : "#m") + (elf ? "#elf" : "");
        // (con sus tatuajes: van pintados en la misma textura)
        com.comfyghoster.comfystales.Tattoos tattoos = ClientTattoos.of(player);
        if (tattoos.any()) {
            key += "#t" + tattoos.key();
        }
        Entry entry = CACHE.get(key);
        long now = System.currentTimeMillis();
        if (entry != null && (entry.sampled || now < entry.retryAt)) {
            return entry.location;
        }
        Integer tone = chosenTone ? Integer.valueOf(look.skinRgb()) : sampleTone(skin.texture());
        paintingElf = elf;
        NativeImage image;
        try {
            image = paint(tone != null ? tone : DEFAULT_TONE, slim, femaleTorso);
            TattooPainter.paint(image, tattoos, slim ? 3 : 4, tone != null ? tone : DEFAULT_TONE);
        } finally {
            paintingElf = false;
        }
        if (entry == null) {
            DynamicTexture texture = new DynamicTexture(image);
            ResourceLocation location = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "naked_body/" + (counter++));
            Minecraft.getInstance().getTextureManager().register(location, texture);
            entry = new Entry(location, texture);
            CACHE.put(key, entry);
        } else {
            entry.texture.setPixels(image);
            entry.texture.upload();
        }
        entry.sampled = tone != null;
        entry.retryAt = now + RETRY_MS;
        return entry.location;
    }

    private static final Map<ResourceLocation, Integer> TONES = new HashMap<>();

    // Suelta todas las pintadas (al salir de un mundo o cerrar la creación de personaje): si no, cada jugador visto y cada combinación
    // probada se quedaba en la memoria de vídeo hasta cerrar el juego. Las que hagan falta se vuelven a pintar solas
    static void clear() {
        for (Entry entry : CACHE.values()) {
            Minecraft.getInstance().getTextureManager().release(entry.location);
        }
        CACHE.clear();
        TONES.clear();
        HAIR_EDGES.clear();
        BESIDE_EDGES.clear();
    }

    // Qué píxeles de la última pintada son tela (bóxer y cinturilla): los tatuajes no los pisan
    private static final boolean[] CLOTH_PIXELS = new boolean[64 * S * 64 * S];

    static boolean isCloth(int x, int y) {
        return CLOTH_PIXELS[y * 64 * S + x];
    }

    // El tono de piel de este jugador: el que eligió al crear su personaje o, si no, el de la cara de su skin (un tono medio mientras
    // su skin no se ha descargado). Lo usa también la pantalla de creación (el pecho, la cabeza rapada, la muestra "de tu skin")
    public static int toneOf(AbstractClientPlayer player) {
        com.comfyghoster.comfystales.Appearance look = ClientAppearance.of(player);
        if (look != null && look.skinRgb() >= 0) {
            return look.skinRgb();
        }
        return skinToneOf(player.getSkin().texture());
    }

    public static int skinToneOf(ResourceLocation skinTexture) {
        Integer cached = TONES.get(skinTexture);
        if (cached != null) {
            return cached;
        }
        Integer tone = sampleTone(skinTexture);
        if (tone == null) {
            return DEFAULT_TONE;
        }
        TONES.put(skinTexture, tone);
        return tone;
    }

    // El PELO DE LA SKIN que enmarca su cara: qué píxeles de la primera y la última columna de la cara son del color de su pelo (el de lo alto
    // de la cabeza) y no de su piel. Un bit por píxel (fila * 8 + columna). El personaje creado lleva otro peinado, así que ahí se pinta piel
    // (CharacterTextures). En las caras de Minecraft, también los mechones que entran en la cara desde esas columnas o desde la frente (el
    // flequillo de Alex o de Sunny); en las demás no, que podrían ser las cejas o los ojos. 0 mientras la skin no está cargada
    private static final Map<ResourceLocation, Long> HAIR_EDGES = new HashMap<>();

    // Y la cara tal cual (abgr, 16x16 medios píxeles): lo que toca a esos píxeles se copia en la capa pintada, para que de lado no asome entre las
    // dos una raya del pelo de la skin
    private static final Map<ResourceLocation, int[]> BESIDE_EDGES = new HashMap<>();

    static int[] besideEdges(ResourceLocation skinTexture) {
        return BESIDE_EDGES.get(skinTexture);
    }

    static long hairEdges(ResourceLocation skinTexture) {
        Long cached = HAIR_EDGES.get(skinTexture);
        if (cached != null) {
            return cached;
        }
        Integer tone = sampleTone(skinTexture);
        Long edges = tone == null ? null : sampleEdges(skinTexture, tone);
        if (edges == null) {
            return 0;
        }
        HAIR_EDGES.put(skinTexture, edges);
        return edges;
    }

    private static Long sampleEdges(ResourceLocation skinTexture, int tone) {
        try {
            RenderSystem.bindTexture(Minecraft.getInstance().getTextureManager().getTexture(skinTexture).getId());
            int width = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int height = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            try (NativeImage image = new NativeImage(width, height, false)) {
                image.downloadTexture(0, false);
                int scale = width / 64;
                int half = scale / 2;
                int skinTone = (tone & 0xFF) << 16 | tone & 0xFF00 | tone >> 16 & 0xFF;
                long hair = 0L;
                for (int p = 0; p < 64; p++) {
                    int pixel = image.getPixelRGBA((8 + p % 8) * scale + half, (8 + p / 8) * scale + half);
                    if (far(pixel, skinTone, 40)) {
                        for (int i = 0; i < 64; i++) {
                            if (!far(pixel, image.getPixelRGBA((8 + i % 8) * scale + half, i / 8 * scale + half), 34)) {
                                hair |= 1L << p;
                                break;
                            }
                        }
                    }
                }
                // Las dos columnas de los lados (0x81 en cada fila)
                long edges = hair & 0x8181818181818181L;
                if (FaceSkins.isMinecraft(skinTexture)) {
                    // Y lo que llega hasta ellas o hasta la frente (las 3 filas de arriba). Nunca la fila de los ojos ni el centro de la cara de ahí
                    // para abajo (la barba de Steve se queda)
                    long reach = hair & 0xC3C3C300FFFFFFFFL;
                    edges |= hair & 0xFFFFFFL;
                    for (int i = 0; i < 8; i++) {
                        edges |= reach & (edges << 8 | edges >>> 8 | (edges & 0x7F7F7F7F7F7F7F7FL) << 1 | (edges & 0xFEFEFEFEFEFEFEFEL) >>> 1);
                    }
                }
                int[] beside = new int[256];
                for (int i = 0; i < 256; i++) {
                    beside[i] = image.getPixelRGBA(8 * scale + i % 16 * scale / 2, 8 * scale + i / 16 * scale / 2) | 0xFF000000;
                }
                BESIDE_EDGES.put(skinTexture, beside);
                return edges;
            }
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean far(int a, int b, int limit) {
        return Math.abs((a & 0xFF) - (b & 0xFF)) + Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) + Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) > limit;
    }

    // El color de piel de la skin: el más repetido en la parte de abajo de la cara (de la nariz a la barbilla, sin el pelo de
    // arriba). null si la skin aún no está cargada
    private static Integer sampleTone(ResourceLocation skinTexture) {
        try {
            AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(skinTexture);
            RenderSystem.bindTexture(texture.getId());
            int width = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int height = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (width < 64 || height < 32) {
                return null;
            }
            try (NativeImage image = new NativeImage(width, height, false)) {
                image.downloadTexture(0, false);
                return toneIn(image);
            }
        } catch (RuntimeException e) {
            return null;
        }
    }

    // Lo mismo, con la imagen de la skin ya leída
    static Integer toneIn(NativeImage image) {
        int[] counts = new int[4096];
        long[][] sums = new long[4096][3];
        int scale = image.getWidth() / 64;
        for (int y = 11 * scale; y < 16 * scale; y++) {
            for (int x = 9 * scale; x < 15 * scale; x++) {
                int abgr = image.getPixelRGBA(x, y);
                if ((abgr >>> 24) < 200) {
                    continue;
                }
                int r = abgr & 0xFF;
                int g = (abgr >> 8) & 0xFF;
                int b = (abgr >> 16) & 0xFF;
                int bucket = (r >> 4) << 8 | (g >> 4) << 4 | (b >> 4);
                counts[bucket]++;
                sums[bucket][0] += r;
                sums[bucket][1] += g;
                sums[bucket][2] += b;
            }
        }
        int best = -1;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] > 0 && (best < 0 || counts[i] > counts[best])) {
                best = i;
            }
        }
        if (best < 0) {
            return null;
        }
        int n = counts[best];
        return (int) (sums[best][0] / n) << 16 | (int) (sums[best][1] / n) << 8 | (int) (sums[best][2] / n);
    }

    // ================================================================ el relieve de cada cara
    private static final int SKIN = 0;
    private static final int CLOTH = 1;
    private static final int BAND = 2;
    private static final int STRIPE = 3;

    // Lo que hay en un punto de una cara: altura del relieve, de qué es (piel, tela del bóxer, cinturilla o su raya), cuánto tira
    // a rosado y cuánta luz le llega (1 = toda; menos en axilas y en el lado de dentro de brazos y piernas)
    private static final class Point {
        double height;
        int material;
        double warm;
        double occlusion;

        void reset() {
            height = 0.0;
            material = SKIN;
            warm = 0.0;
            occlusion = 1.0;
        }
    }

    // El relieve de una cara: x de 0 a w (a lo ancho) e y de 0 a h (de arriba abajo), en píxeles de una skin normal. Los de
    // brazos y piernas están pensados para el lado DERECHO del cuerpo (los del izquierdo se pintan en espejo)
    private interface Relief {
        void at(double x, double y, double w, double h, Point p);
    }

    // Un bulto suave (campana) centrado en (cx, cy) con ese ancho y alto
    private static double bump(double x, double y, double cx, double cy, double sx, double sy) {
        double dx = (x - cx) / sx;
        double dy = (y - cy) / sy;
        return Math.exp(-(dx * dx + dy * dy));
    }

    // ---- Torso
    // La cinturilla del bóxer (las 2 filas de abajo del torso): algo abultada, con su raya, y debajo ya la tela
    // (pintando el cuerpo de un elfo: sin bóxer, solo piel)
    private static boolean paintingElf;

    private static void waistband(double y, Point p) {
        if (paintingElf) {
            return;
        }
        if (y >= 11.45) {
            p.material = CLOTH;
        } else if (y >= 10.0) {
            p.material = y >= 10.95 ? STRIPE : BAND;
            p.height += 0.25;
        }
    }

    // ---- Torso con brazos finos (casi siempre un personaje femenino): pecho más suave con un top deportivo de la misma tela
    // que el bóxer, y los abdominales apenas marcados
    private static final Relief TORSO_FRONT_SLIM = (x, y, w, h, p) -> {
        p.height += 0.2 * (bump(x, y, 2.1, 0.95, 1.3, 0.28) + bump(x, y, 5.9, 0.95, 1.3, 0.28));
        p.height -= 0.25 * bump(x, y, 4.0, 0.35, 0.6, 0.5);
        p.height += 0.95 * (bump(x, y, 2.35, 3.5, 1.35, 1.2) + bump(x, y, 5.65, 3.5, 1.35, 1.2));
        p.height -= 0.35 * bump(x, y, 4.0, 3.4, 0.3, 1.0);
        if (y >= 1.8 && y < 5.0) {
            // El top: tela, con la goma de abajo algo abultada
            p.material = CLOTH;
            if (y >= 4.55) {
                p.height += 0.25;
            }
        }
        for (double row : new double[] { 6.2, 7.6 }) {
            p.height += 0.16 * (bump(x, y, 3.1, row, 0.8, 0.7) + bump(x, y, 4.9, row, 0.8, 0.7));
        }
        p.height -= 0.15 * bump(x, y, 4.0, 7.0, 0.3, 1.8);
        p.height -= 0.6 * bump(x, y, 4.0, 9.0, 0.28, 0.32);
        waistband(y, p);
    };

    private static final Relief TORSO_BACK_SLIM = (x, y, w, h, p) -> {
        p.height += 0.35 * (bump(x, y, 2.0, 0.8, 1.7, 0.8) + bump(x, y, 6.0, 0.8, 1.7, 0.8));
        p.height += 0.45 * (bump(x, y, 2.4, 3.0, 1.25, 1.6) + bump(x, y, 5.6, 3.0, 1.25, 1.6));
        p.height -= 0.35 * bump(x, y, 4.0, 5.0, 0.36, 5.5);
        p.height -= 0.2 * (bump(x, y, 3.2, 9.6, 0.3, 0.3) + bump(x, y, 4.8, 9.6, 0.3, 0.3));
        // La banda del top por detrás y sus dos tirantes
        boolean band = y >= 3.3 && y < 4.7;
        boolean strap = y < 3.3 && (Math.abs(x - 2.0) < 0.45 || Math.abs(x - 6.0) < 0.45);
        if (band || strap) {
            p.material = CLOTH;
            p.height += 0.2;
        }
        waistband(y, p);
    };

    private static final Relief TORSO_SIDE_SLIM = (x, y, w, h, p) -> {
        p.height -= 0.7 * bump(x, y, 2.0, 0.6, 1.8, 0.9);
        p.occlusion = 0.8 + 0.2 * Math.min(1.0, y / 2.5);
        p.height += 0.2 * bump(x, y, 2.6, 8.6, 1.2, 1.0);
        if (y >= 3.3 && y < 4.9) {
            p.material = CLOTH;
            p.height += 0.2;
        }
        waistband(y, p);
    };

    private static final Relief TORSO_FRONT = (x, y, w, h, p) -> {
        // Clavículas y el hueco del cuello
        p.height += 0.3 * (bump(x, y, 2.1, 0.95, 1.3, 0.28) + bump(x, y, 5.9, 0.95, 1.3, 0.28));
        p.height -= 0.35 * bump(x, y, 4.0, 0.35, 0.6, 0.5);
        // Pectorales, con su sombra por debajo, y el esternón entre ellos
        p.height += 0.9 * (bump(x, y, 2.2, 3.0, 1.6, 1.25) + bump(x, y, 5.8, 3.0, 1.6, 1.25));
        p.height -= 0.5 * (bump(x, y, 2.3, 4.35, 1.5, 0.32) + bump(x, y, 5.7, 4.35, 1.5, 0.32));
        p.height -= 0.3 * bump(x, y, 4.0, 3.0, 0.35, 1.8);
        // Abdominales (tres filas de dos), la línea del centro, el ombligo y las líneas de la cadera
        for (double row : new double[] { 5.7, 7.1, 8.5 }) {
            p.height += 0.42 * (bump(x, y, 3.05, row, 0.72, 0.55) + bump(x, y, 4.95, row, 0.72, 0.55));
        }
        p.height -= 0.28 * bump(x, y, 4.0, 7.2, 0.28, 2.4);
        p.height -= 0.7 * bump(x, y, 4.0, 9.3, 0.28, 0.32);
        p.height -= 0.25 * (bump(x, y, 1.9, 9.2, 0.35, 0.9) + bump(x, y, 6.1, 9.2, 0.35, 0.9));
        waistband(y, p);
    };

    private static final Relief TORSO_BACK = (x, y, w, h, p) -> {
        // Trapecios, omóplatos (con su borde de abajo), la columna, los dorsales, los lumbares y los hoyuelos de la cadera
        p.height += 0.45 * (bump(x, y, 2.0, 0.8, 1.7, 0.8) + bump(x, y, 6.0, 0.8, 1.7, 0.8));
        p.height += 0.65 * (bump(x, y, 2.4, 3.0, 1.25, 1.6) + bump(x, y, 5.6, 3.0, 1.25, 1.6));
        p.height -= 0.35 * (bump(x, y, 2.7, 4.9, 1.1, 0.35) + bump(x, y, 5.3, 4.9, 1.1, 0.35));
        p.height -= 0.45 * bump(x, y, 4.0, 5.0, 0.38, 5.5);
        p.height += 0.35 * (bump(x, y, 1.4, 6.6, 0.9, 2.2) + bump(x, y, 6.6, 6.6, 0.9, 2.2));
        p.height += 0.3 * (bump(x, y, 3.25, 8.4, 0.42, 1.6) + bump(x, y, 4.75, 8.4, 0.42, 1.6));
        p.height -= 0.25 * (bump(x, y, 3.2, 9.6, 0.3, 0.3) + bump(x, y, 4.8, 9.6, 0.3, 0.3));
        waistband(y, p);
    };

    // Costado derecho (x = 4 toca el pecho): la axila (en sombra), las costillas y el oblicuo
    private static final Relief TORSO_SIDE = (x, y, w, h, p) -> {
        p.height -= 0.7 * bump(x, y, 2.0, 0.6, 1.8, 0.9);
        p.occlusion = 0.8 + 0.2 * Math.min(1.0, y / 2.5);
        for (double rib : new double[] { 3.4, 4.6, 5.8, 7.0 }) {
            p.height += 0.16 * bump(x, y, 2.4, rib, 1.6, 0.28);
        }
        p.height += 0.3 * bump(x, y, 2.6, 8.6, 1.2, 1.0);
        waistband(y, p);
    };

    // Arriba (y = 0 la espalda, y = 4 el pecho): los hombros
    private static final Relief TORSO_TOP = (x, y, w, h, p) -> {
        p.height += 0.45 * (bump(x, y, 1.5, 2.0, 1.4, 1.6) + bump(x, y, 6.5, 2.0, 1.4, 1.6));
        p.occlusion = 0.92;
    };

    private static final Relief TORSO_BOTTOM = (x, y, w, h, p) -> {
        if (!paintingElf) {
            p.material = CLOTH;
        }
    };

    // ---- Brazo derecho (w = 4, o 3 en los brazos finos)
    // La mano (de y = 9,7 abajo): rosada, con los nudillos y la separación de los dedos
    private static void hand(double x, double y, double w, Point p, boolean knuckles) {
        if (y < 9.7) {
            return;
        }
        p.warm = Math.max(p.warm, 0.6);
        if (knuckles) {
            for (int k = 0; k < 4; k++) {
                p.height += 0.25 * bump(x, y, (k + 0.5) * w / 4.0, 10.3, 0.35, 0.35);
            }
        }
        for (int g = 1; g < 4; g++) {
            p.height -= 0.4 * bump(x, y, g * w / 4.0, 11.5, 0.3, 0.6);
        }
    }

    // Delante (x = 0 fuera): deltoides, bíceps, el pliegue del codo, el antebrazo y la muñeca
    private static final Relief ARM_FRONT = (x, y, w, h, p) -> {
        double c = w * 0.5;
        p.height += 0.6 * bump(x, y, c, 1.0, w * 0.45, 1.2);
        p.height += 0.6 * bump(x, y, c * 1.05, 3.6, w * 0.3, 1.5);
        p.height -= 0.35 * bump(x, y, c, 5.6, w * 0.5, 0.35);
        p.height += 0.4 * bump(x, y, c * 0.8, 7.2, w * 0.32, 1.5);
        p.height -= 0.2 * bump(x, y, c, 9.4, w * 0.5, 0.3);
        hand(x, y, w, p, true);
    };

    // Detrás (x = 0 dentro): tríceps, el codo (rosado) y el dorso de la mano
    private static final Relief ARM_BACK = (x, y, w, h, p) -> {
        double c = w * 0.5;
        p.height += 0.5 * bump(x, y, c, 1.0, w * 0.45, 1.2);
        p.height += 0.55 * bump(x, y, c * 1.1, 3.2, w * 0.32, 1.6);
        double elbow = bump(x, y, c, 5.8, 0.7, 0.65);
        p.height += 0.55 * elbow;
        p.warm = 0.6 * elbow;
        p.height += 0.35 * bump(x, y, c, 7.4, w * 0.32, 1.4);
        p.height -= 0.2 * bump(x, y, c, 9.4, w * 0.5, 0.3);
        hand(x, y, w, p, true);
    };

    // Fuera (x = w toca la cara de delante): el deltoides redondo, el codo por detrás y el antebrazo
    private static final Relief ARM_OUTER = (x, y, w, h, p) -> {
        double c = w * 0.5;
        p.height += 0.75 * bump(x, y, c, 1.3, w * 0.5, 1.6);
        p.height += 0.3 * bump(x, y, c, 3.8, w * 0.35, 1.4);
        double elbow = bump(x, y, 0.6, 5.8, 0.6, 0.6);
        p.height += 0.45 * elbow;
        p.warm = 0.5 * elbow;
        p.height += 0.35 * bump(x, y, c, 7.3, w * 0.35, 1.5);
        hand(x, y, w, p, false);
    };

    // Dentro, contra el cuerpo (x = 0 toca la cara de delante): la axila y la palma, en sombra
    private static final Relief ARM_INNER = (x, y, w, h, p) -> {
        double c = w * 0.5;
        p.occlusion = 0.86 * (0.72 + 0.28 * Math.min(1.0, y / 2.2));
        p.height += 0.25 * bump(x, y, c, 3.6, w * 0.4, 1.6);
        p.height += 0.2 * bump(x, y, c, 7.4, w * 0.4, 1.6);
        hand(x, y, w, p, false);
    };

    private static final Relief ARM_TOP = (x, y, w, h, p) -> p.height += 0.5 * bump(x, y, w * 0.5, 2.0, w * 0.5, 1.6);

    private static final Relief ARM_BOTTOM = (x, y, w, h, p) -> {
        p.warm = 0.7;
        p.occlusion = 0.85;
    };

    // ---- Pierna derecha (w = 4). El bóxer (de y = 4 arriba): tela con arrugas y el bajo doblado
    private static boolean shorts(double x, double y, double w, Point p, boolean seamInside) {
        if (y >= 4.0) {
            return false;
        }
        p.material = CLOTH;
        p.height += 0.08 * Math.sin(x * 2.6 + y * 1.7) + 0.06 * Math.sin(x * 4.1 - y * 2.3);
        if (y >= 3.45) {
            p.height += 0.3;
        }
        if (seamInside) {
            // La costura por dentro de la pernera
            p.height -= 0.3 * bump(x, y, w - 0.35, 1.8, 0.3, 2.0);
        }
        return true;
    }

    // Delante (x = 0 fuera, x = w dentro): muslo, rótula, espinilla, tobillo y los dedos de los pies
    private static final Relief LEG_FRONT = (x, y, w, h, p) -> {
        if (shorts(x, y, w, p, true)) {
            return;
        }
        double c = w * 0.5;
        p.height += 0.5 * bump(x, y, c * 0.9, 5.6, w * 0.4, 1.8);
        double knee = bump(x, y, c, 7.6, 0.75, 0.6);
        p.height += 0.6 * knee;
        p.warm = 0.35 * knee;
        p.height -= 0.2 * bump(x, y, c, 8.4, w * 0.5, 0.3);
        p.height += 0.3 * bump(x, y, c * 1.1, 9.6, 0.45, 1.4);
        p.height -= 0.15 * bump(x, y, c, 10.9, w * 0.5, 0.3);
        if (y >= 11.2) {
            p.warm = Math.max(p.warm, 0.5);
            for (int g = 1; g < 4; g++) {
                p.height -= 0.4 * bump(x, y, g * w / 4.0, 11.8, 0.3, 0.4);
            }
        }
    };

    // Detrás (x = 0 dentro): isquios, el hueco de la rodilla, el gemelo, el tendón y el talón
    private static final Relief LEG_BACK = (x, y, w, h, p) -> {
        if (shorts(x, y, w, p, false)) {
            return;
        }
        double c = w * 0.5;
        p.height += 0.45 * bump(x, y, c, 5.4, w * 0.4, 1.6);
        p.height -= 0.55 * bump(x, y, c, 6.9, w * 0.45, 0.35);
        p.height += 0.8 * bump(x, y, c, 8.5, w * 0.38, 1.3);
        p.height += 0.2 * bump(x, y, c, 10.5, 0.3, 0.8);
        double heel = bump(x, y, c, 11.6, w * 0.4, 0.5);
        p.height += 0.3 * heel;
        p.warm = 0.6 * heel;
    };

    // Fuera (x = w toca la cara de delante): muslo, el lado de la rodilla, el gemelo (hacia atrás) y el hueso del tobillo
    private static final Relief LEG_OUTER = (x, y, w, h, p) -> {
        if (shorts(x, y, w, p, false)) {
            return;
        }
        double c = w * 0.5;
        p.height += 0.45 * bump(x, y, c, 5.6, w * 0.45, 1.8);
        double knee = bump(x, y, c * 1.2, 7.6, 0.6, 0.6);
        p.height += 0.35 * knee;
        p.warm = 0.3 * knee;
        p.height += 0.5 * bump(x, y, 1.0, 8.6, 0.9, 1.3);
        p.height += 0.35 * bump(x, y, c, 11.0, 0.35, 0.3);
        if (y >= 11.2) {
            p.warm = Math.max(p.warm, 0.45);
        }
    };

    // Dentro, contra la otra pierna (x = 0 toca la cara de delante): en sombra
    private static final Relief LEG_INNER = (x, y, w, h, p) -> {
        p.occlusion = 0.84;
        if (shorts(x, y, w, p, false)) {
            return;
        }
        double c = w * 0.5;
        p.height += 0.3 * bump(x, y, c, 5.4, w * 0.45, 1.6);
        p.height += 0.3 * bump(x, y, c * 0.8, 8.6, w * 0.4, 1.3);
        if (y >= 11.2) {
            p.warm = 0.45;
        }
    };

    private static final Relief LEG_TOP = (x, y, w, h, p) -> p.material = CLOTH;

    private static final Relief LEG_BOTTOM = (x, y, w, h, p) -> {
        p.warm = 0.7;
        p.occlusion = 0.8;
    };

    // Solo para las pruebas (DevWardrobeTest): guarda las dos versiones (brazos anchos y finos) con un tono claro y uno oscuro
    static void devDump(java.io.File dir) {
        dir.mkdirs();
        int[] tones = { 0xE8BC9A, 0x8A5A3C };
        for (int i = 0; i < tones.length; i++) {
            for (boolean slim : new boolean[] { false, true }) {
                try (NativeImage image = paint(tones[i], slim, slim)) {
                    image.writeToFile(new java.io.File(dir, "cuerpo-" + (slim ? "fino" : "ancho") + "-" + i + ".png"));
                } catch (java.io.IOException e) {
                    ComfysTales.LOGGER.warn("No se pudo guardar la prueba del cuerpo", e);
                }
            }
        }
    }

    // ================================================================ la textura (128x128: una skin al doble de su tamaño)
    // femaleTorso = el torso de mujer, con el top (va aparte de los brazos: una mujer puede llevar brazos normales)
    private static NativeImage paint(int tone, boolean slim, boolean femaleTorso) {
        NativeImage image = new NativeImage(64 * S, 64 * S, true);
        image.fillRect(0, 0, 64 * S, 64 * S, 0);
        java.util.Arrays.fill(CLOTH_PIXELS, false);
        int arm = slim ? 3 : 4;
        // Chaqueta (el torso), mangas y perneras de la segunda capa. En los del lado izquierdo, las caras de dentro y de fuera
        // van cambiadas de sitio y todo en espejo; el costado izquierdo del torso es el derecho en espejo
        Relief side = femaleTorso ? TORSO_SIDE_SLIM : TORSO_SIDE;
        box(image, 16, 32, 8, 12, 4, tone, TORSO_TOP, TORSO_BOTTOM, side, femaleTorso ? TORSO_FRONT_SLIM : TORSO_FRONT, side,
                femaleTorso ? TORSO_BACK_SLIM : TORSO_BACK, false, true);
        box(image, 40, 32, arm, 12, 4, tone, ARM_TOP, ARM_BOTTOM, ARM_OUTER, ARM_FRONT, ARM_INNER, ARM_BACK, false, false);
        box(image, 48, 48, arm, 12, 4, tone, ARM_TOP, ARM_BOTTOM, ARM_INNER, ARM_FRONT, ARM_OUTER, ARM_BACK, true, false);
        box(image, 0, 32, 4, 12, 4, tone, LEG_TOP, LEG_BOTTOM, LEG_OUTER, LEG_FRONT, LEG_INNER, LEG_BACK, false, false);
        box(image, 0, 48, 4, 12, 4, tone, LEG_TOP, LEG_BOTTOM, LEG_INNER, LEG_FRONT, LEG_OUTER, LEG_BACK, true, false);
        return image;
    }

    // Las seis caras de una caja de la skin (como las coloca Minecraft: arriba y abajo en la primera fila; derecha, delante,
    // izquierda y detrás debajo). "mirror" = es del lado izquierdo del cuerpo; "torso" = el costado izquierdo es el derecho en
    // espejo. Cuánta luz recibe cada cara de por sí: arriba y delante toda, los lados algo menos, detrás menos y abajo poca
    private static void box(NativeImage image, int u, int v, int w, int h, int d, int tone, Relief top, Relief bottom,
            Relief right, Relief front, Relief left, Relief back, boolean mirror, boolean torso) {
        face(image, u + d, v, w, d, tone, top, 0.92, mirror, false);
        face(image, u + d + w, v, w, d, tone, bottom, 0.72, mirror, false);
        face(image, u, v + d, d, h, tone, right, 0.93, mirror, true);
        face(image, u + d, v + d, w, h, tone, front, 1.0, mirror, true);
        face(image, u + d + w, v + d, d, h, tone, left, 0.93, mirror || torso, true);
        face(image, u + d + w + d, v + d, w, h, tone, back, 0.9, mirror, true);
    }

    // Pinta una cara: calcula el relieve en cada píxel, su inclinación y cuánta luz le da; "round" = oscurece un poco los bordes
    // de los lados (el cuerpo es redondeado)
    private static void face(NativeImage image, int u, int v, int w, int h, int tone, Relief relief, double light, boolean mirror,
            boolean round) {
        int width = w;
        int height = h;
        double[][] heights = new double[height][width];
        Point[][] points = new Point[height][width];
        for (int py = 0; py < height; py++) {
            for (int px = 0; px < width; px++) {
                double x = px + 0.5;
                double y = py + 0.5;
                Point p = new Point();
                p.reset();
                relief.at(mirror ? w - x : x, y, w, h, p);
                heights[py][px] = p.height;
                points[py][px] = p;
            }
        }
        double flat = LIGHT[2];
        for (int py = 0; py < height; py++) {
            for (int px = 0; px < width; px++) {
                // La inclinación del relieve (en píxeles de skin) y la luz que recibe
                double dx = (heights[py][Math.min(width - 1, px + 1)] - heights[py][Math.max(0, px - 1)])
                        / (double) (Math.min(width - 1, px + 1) - Math.max(0, px - 1));
                double dy = (heights[Math.min(height - 1, py + 1)][px] - heights[Math.max(0, py - 1)][px])
                        / (double) (Math.min(height - 1, py + 1) - Math.max(0, py - 1));
                double[] normal = normalize(-dx, -dy, 1.0);
                double diffuse = Math.max(0.0, normal[0] * LIGHT[0] + normal[1] * LIGHT[1] + normal[2] * LIGHT[2]);
                double shade = (0.42 + 0.58 * diffuse / flat);
                if (round) {
                    double edge = Math.abs(2.0 * (px + 0.5) / width - 1.0);
                    shade *= 1.0 - 0.17 * Math.pow(edge, 2.4);
                }
                Point p = points[py][px];
                shade *= p.occlusion * light;
                shade = Math.round(shade / SHADE_STEP) * SHADE_STEP;
                int color = abgr(colorize(p, tone, shade));
                for (int i = 0; i < S * S; i++) {
                    int tx = (u + px) * S + i % S;
                    int ty = (v + py) * S + i / S;
                    image.setPixelRGBA(tx, ty, color);
                    CLOTH_PIXELS[ty * 64 * S + tx] = p.material != SKIN;
                }
            }
        }
    }

    // El color final: la piel con sus sombras cálidas y sus luces claras, o la tela
    private static int colorize(Point p, int tone, double shade) {
        return switch (p.material) {
            case CLOTH -> lit(UNDERWEAR, shade, scaleRgb(UNDERWEAR, 0.42, 0.42, 0.48), mix(UNDERWEAR, 0xC8D4F0, 0.3));
            case BAND -> lit(WAISTBAND, shade, scaleRgb(WAISTBAND, 0.6, 0.58, 0.56), 0xFFFFFF);
            case STRIPE -> lit(WAISTBAND_STRIPE, shade, scaleRgb(WAISTBAND_STRIPE, 0.55, 0.55, 0.6), mix(WAISTBAND_STRIPE, 0xFFFFFF, 0.4));
            default -> {
                int base = p.warm > 0.0 ? mix(tone, WARM, 0.2 * p.warm) : tone;
                yield lit(base, shade, scaleRgb(base, 0.56, 0.44, 0.42), mix(base, 0xFFF2E6, 0.45));
            }
        };
    }

    // Entre la sombra (shade 0,5), el color (1) y la luz (1,35 o más)
    private static int lit(int base, double shade, int dark, int light) {
        if (shade < 1.0) {
            return mix(dark, base, Mth.clamp((shade - 0.5) / 0.5, 0.0, 1.0));
        }
        return mix(base, light, Mth.clamp((shade - 1.0) / 0.35, 0.0, 1.0) * 0.6);
    }

    private static double[] normalize(double x, double y, double z) {
        double length = Math.sqrt(x * x + y * y + z * z);
        return new double[] { x / length, y / length, z / length };
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return r << 16 | g << 8 | bl;
    }

    private static int scaleRgb(int rgb, double fr, double fg, double fb) {
        int r = Mth.clamp((int) (((rgb >> 16) & 0xFF) * fr), 0, 255);
        int g = Mth.clamp((int) (((rgb >> 8) & 0xFF) * fg), 0, 255);
        int b = Mth.clamp((int) ((rgb & 0xFF) * fb), 0, 255);
        return r << 16 | g << 8 | b;
    }

    // NativeImage guarda los colores al revés (alfa, azul, verde, rojo)
    private static int abgr(int rgb) {
        return 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16) & 0xFF;
    }
}
