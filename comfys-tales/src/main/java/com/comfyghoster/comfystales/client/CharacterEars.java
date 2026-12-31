package com.comfyghoster.comfystales.client;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// Las orejas del personaje creado (Appearance.EAR_STYLES): PLANAS, en 2D, como las de un personaje estilizado. Cada oreja es un solo plano
// (sin grosor) pegado al lateral de la cabeza por su borde de delante, a la altura de los ojos y algo detrás del centro, y abierto hacia
// fuera (gira sobre ese borde), así que la parte de atrás se separa de la cabeza. Se ve por las dos caras (RenderType sin descarte de caras).
// El dibujo es pixel art hecho a mano (las plantillas de abajo), pintado con el tono de piel del jugador y sus sombras: el borde más oscuro,
// un brillo en el reborde de arriba y el hueco de dentro más oscuro todavía, para que tengan volumen dibujado.
//
// Medidas en píxeles de la skin (como CharacterModels): Y hacia abajo, el personaje mira hacia -Z y su derecha está en -X. La cabeza va de
// (-4,-8,-4) a (4,0,4); los ojos de una skin están en la fila 4 de la cara (y = -4..-3). Cada plantilla es de 16x16 "pixelitos" de medio
// píxel de la skin (el doble de detalle, como la cabeza pintada de CharacterTextures): un plano de 8x8 píxeles
final class CharacterEars {
    private static final int GRID = 16;
    // Dónde está la bisagra de cada oreja (borde de delante): justo fuera de la cara de la cabeza, algo detrás del centro, y desde qué
    // altura empieza la plantilla (su fila 0)
    private static final float HINGE_X = 4.05f;
    private static final float HINGE_Z = -0.6f;
    private static final float TOP_Y = -8.0f;

    // Letras de las plantillas: '.' nada; 'O' contorno; 'D' sombra (y el borde que toca la cabeza); 'S' piel; 'H' brillo; 'I' hueco interior.
    // Columna 0 = el borde pegado a la cabeza (delante); hacia la derecha, hacia atrás. Fila 0 = arriba
    private static final String[][] SHAPES = {
            // none (no se usa)
            {},
            // round: la humana, redondeada, con su hélice clara arriba y el hueco del centro
            {
                    "", "", "",
                    "DOOOO",
                    "DHHHSO",
                    "DSHDDSO",
                    "DSIIDSO",
                    "DSIIIDSO",
                    "DSSIIDSO",
                    "DDSIDSSO",
                    "DSSDSSO",
                    "DOSSSO",
                    ".DOO" },
            // small: pequeña y pegada
            {
                    "", "", "", "", "",
                    "DOOO",
                    "DSHHO",
                    "DSDSO",
                    "DSIDO",
                    "DSDSO",
                    "DSSO",
                    "DOO" },
            // pointed: como la humana, pero con la punta hacia arriba y atrás
            {
                    "",
                    "......OO",
                    ".....OHO",
                    "DOOOOHSO",
                    "DHHHHSSO",
                    "DSHDDDSO",
                    "DSIIIDSO",
                    "DSIIIDSO",
                    "DSSIIDSO",
                    "DDSIDSSO",
                    "DSSDSSO",
                    "DSSSSO",
                    "DOSSO",
                    ".DOO" },
            // elf: larga y fina, de elfo, como una hoja que se va hacia atrás y arriba
            {
                    "..............OO",
                    "............OOHO",
                    "..........OOHHSO",
                    "........OOHHSSO",
                    "DOOOOOOOHHSSDO",
                    "DHHHHHHSSSDDO",
                    "DSHDDDDDDDSO",
                    "DSIIIIIIDSO",
                    "DSIIIIDDSO",
                    "DSDIDDSSO",
                    "DSSDSSOO",
                    "DSSSOO",
                    "DOOO" },
            // droopy: caída, cuelga hacia abajo y atrás
            {
                    "", "", "",
                    "DOOOO",
                    "DHHHSOO",
                    "DSSHHSSO",
                    "DSDDSSHSO",
                    "DSIDDSSHSO",
                    "DSIIDDSSSO",
                    ".DSIIDDSSO",
                    "..OSIIDSSO",
                    "...OSIDSSO",
                    "....OSDSO",
                    ".....OSSO",
                    "......OO" } };
    // Cuánto se abre cada estilo hacia fuera (grados, girando sobre el borde de delante)
    private static final float[] OPEN = { 0.0f, 30.0f, 22.0f, 32.0f, 38.0f, 42.0f };

    private static final Map<Integer, ResourceLocation> TEXTURES = new HashMap<>();
    private static int counter;

    private CharacterEars() {
    }

    // La textura de las orejas con este tono de piel: todos los estilos uno al lado del otro (16 pixelitos de ancho cada uno). Solo desde el
    // hilo de dibujo
    static ResourceLocation texture(int tone) {
        return TEXTURES.computeIfAbsent(tone, t -> {
            int styles = SHAPES.length;
            NativeImage image = new NativeImage(GRID * styles, GRID, true);
            image.fillRect(0, 0, GRID * styles, GRID, 0);
            int outline = CharacterTextures.shade(t, 0.64);
            int shadow = CharacterTextures.shade(t, 0.8);
            int light = CharacterTextures.shade(t, 1.14);
            int hollow = CharacterTextures.mix(CharacterTextures.shade(t, 0.56), 0x5A2A2A, 0.22);
            for (int s = 1; s < styles; s++) {
                String[] rows = SHAPES[s];
                for (int r = 0; r < rows.length && r < GRID; r++) {
                    for (int c = 0; c < rows[r].length() && c < GRID; c++) {
                        int rgb = switch (rows[r].charAt(c)) {
                            case 'O' -> outline;
                            case 'D' -> shadow;
                            case 'S' -> t;
                            case 'H' -> light;
                            case 'I' -> hollow;
                            default -> -1;
                        };
                        if (rgb >= 0) {
                            image.setPixelRGBA(s * GRID + c, r, abgr(rgb));
                        }
                    }
                }
            }
            ResourceLocation location = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "character/ears_" + (counter++));
            Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
            return location;
        });
    }

    // Con la pose ya puesta en la cabeza (head.translateAndRotate). consumer: con texture(tono), sin descarte de caras
    static void render(PoseStack pose, VertexConsumer consumer, int light, int overlay, int style) {
        if (style <= 0 || style >= SHAPES.length) {
            return;
        }
        float open = OPEN[style] * Mth.DEG_TO_RAD;
        float u0 = style / (float) SHAPES.length;
        float u1 = (style + 1) / (float) SHAPES.length;
        for (int side = -1; side <= 1; side += 2) {
            ear(pose, consumer, light, overlay, side, open, u0, u1);
        }
    }

    // side: -1 la derecha (-X), 1 la izquierda (+X)
    private static void ear(PoseStack pose, VertexConsumer consumer, int light, int overlay, int side, float open, float u0, float u1) {
        float length = GRID * 0.5f;
        float sin = Mth.sin(open);
        float cos = Mth.cos(open);
        // El borde de delante (pegado a la cabeza) y el de atrás (abierto hacia fuera)
        float xf = side * HINGE_X;
        float zf = HINGE_Z;
        float xb = side * (HINGE_X + length * sin);
        float zb = HINGE_Z + length * cos;
        float top = TOP_Y;
        float bottom = TOP_Y + length;
        PoseStack.Pose last = pose.last();
        // Hacia fuera y algo hacia delante (perpendicular al plano)
        float nx = side * cos;
        float nz = -sin;
        vertex(consumer, last, xf, top, zf, u0, 0.0f, light, overlay, nx, nz);
        vertex(consumer, last, xb, top, zb, u1, 0.0f, light, overlay, nx, nz);
        vertex(consumer, last, xb, bottom, zb, u1, 1.0f, light, overlay, nx, nz);
        vertex(consumer, last, xf, bottom, zf, u0, 1.0f, light, overlay, nx, nz);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose last, float x, float y, float z, float u, float v, int light,
            int overlay, float nx, float nz) {
        consumer.addVertex(last, x / 16.0f, y / 16.0f, z / 16.0f).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light)
                .setNormal(last, nx, 0.0f, nz);
    }

    private static int abgr(int rgb) {
        return 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16) & 0xFF;
    }
}
