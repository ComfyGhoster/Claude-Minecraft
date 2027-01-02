package com.comfyghoster.comfysmodmenu.client;

import java.util.EnumMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

// LOS ICONOS DE LAS SECCIONES DE LA TIENDA: pixel art de 12x12, escrito aquí mismo (cada letra, un color de su paleta; el punto, transparente). De cada uno
// sale también el fondo difuminado de su encabezado (Backdrop)
enum ShopIcons {
    // Recomendado: una estrella
    STAR("k8A5310 yFFCB3D wFFF3B8 oF0A020",
            ".....kk.....", "....kyyk....", "....kwyk....", "kkkkwyyokkkk", "kywwwyyyyyok", ".kywyyyyyok.",
            "..kyyyyyok..", "..kyyyyyok..", ".kyyyooyyok.", ".kyyokkoyok.", "kyokk..kkyok", "kkk......kkk"),
    // Joyas ocultas: una esmeralda tallada
    GEM("k0B4A2A wD6FFE4 l7BEBA5 g35C574 d1C9A55 s11703D",
            "............", "..kkkkkkkk..", ".kwlllgggdk.", "kwllggggdddk", "kkkkkkkkkkkk", "klwlggggddsk",
            ".klwlgggdsk.", "..klwlgdsk..", "...klggsk...", "....kgsk....", ".....kk.....", "............"),
    // Tu estilo: una camiseta con una estrella
    SHIRT("k1B2A52 b3E6FD0 l7FA8F0 d2C50A0 yFFD95A",
            "............", "..kk....kk..", ".kblkkkklbk.", "kbllbbbblbbk", "kbbbbyybbbdk", ".kkbyyyybkk.",
            "..kbbyybbk..", "..klbbbbdk..", "..klbbbbdk..", "..klbbbbdk..", "..kkkkkkkk..", "............"),
    // Nuevos que despegan: un cohete
    ROCKET("k2B2230 rE2493B dA82E26 wF2F0EA sB9BCC8 cBFE8FF b4AA3E0 oFF8A1F yFFD34A",
            ".....kk.....", "....krrk....", "...krrrdk...", "...kwwwsk...", "...kwcbsk...", "...kwbbsk...",
            "...kwwwsk...", "..krwwwsrk..", ".krrwwwsrdk.", ".kkkoyyokkk.", "....oyyo....", ".....oo....."),
    // Algo distinto: un dado
    DICE("k2E1A4A l9B6BE0 p7A4BC4 d5C34A0 wFFFFFF",
            "............", ".kkkkkkkkkk.", ".klllllllpk.", ".klwwllwwpk.", ".klwwllwwpk.", ".klllwwllpk.",
            ".klllwwllpk.", ".klwwllwwpk.", ".klwwllwwpk.", ".kpppppppdk.", ".kkkkkkkkkk.", "............"),
    // Paquetes de recursos: una paleta de pintor
    PALETTE("k4A2A14 tD9A468 hF0C48C rE2493B g3FBF5F b3E8FE0 yFFD34A",
            "............", "...kkkkkk...", ".kkhhhtttkk.", "khrrthggtttk", "khrrttggtttk", "khttttttyytk",
            "kbbtttttyytk", "kbbtttkktttk", "ktttttkkttk.", ".kttttttkk..", "..kkkkkk....", "............"),
    // Shaders: el sol saliendo del mar, con su reflejo
    SUNSET("oFF9A2A yFFD34A wFFF6C8 k1B4E8A cBFE8FF l7FC8F5 b3E8FE0 d2460A8",
            ".....oo.....", ".o........o.", "..o.yyyy.o..", "...yywwyy...", "o.yywwwwyy.o", "..yywwwwyy..",
            "kkkkkkkkkkkk", "clbbyyyybblb", "bbblyyyylbbb", "lbbbbyybbblb", "bbllbyybllbb", "dddddddddddd"),
    // Paquetes de datos: un pergamino escrito
    SCROLL("k5A3A1C pF3E2B8 sD2B37C g3FBF5F rE2493B b3E8FE0",
            "............", ".kkkkkkkkk..", "kssppppppsk.", "kskppppppsk.", ".kkpggggpsk.", "..kppppppsk.",
            "..kprrrppsk.", "..kppppppsk.", "..kpbbbbpskk", "..kppppkkssk", "..kppppkssk.", "...kkkkkkk.."),
    // Apoya al creador: una taza de café con un corazón
    CUP("k3B2314 wF7F1E6 sD8C9B0 c8A5228 lB9783F rE2493B vAEBFCB",
            "....v..v....", "...v..v.....", "....v..v....", "............", ".kkkkkkkk...", ".kclcclckkk.",
            ".kwwwwwskwsk", ".kwrrrwsk.wk", ".kwwrwwskwk.", ".kwwwwwskk..", "..ksssssk...", "kkkkkkkkkkk.");

    static final int SIZE = 12;
    // La textura, ampliada sin suavizar: para el difuminado, así quedan manchas de color y no un borrón
    private static final int ZOOM = 4;
    private static final Map<ShopIcons, RemoteImages.Image> IMAGES = new EnumMap<>(ShopIcons.class);

    private final String palette;
    private final String[] art;

    ShopIcons(String palette, String... art) {
        this.palette = palette;
        this.art = art;
    }

    static ShopIcons of(Explore.Id id) {
        return switch (id) {
            case GEMS -> GEM;
            case STYLE -> SHIRT;
            case RISING -> ROCKET;
            case THEME -> DICE;
            case RESOURCEPACK -> PALETTE;
            case SHADER -> SUNSET;
            case DATAPACK -> SCROLL;
        };
    }

    // Siempre desde el hilo de dibujo
    RemoteImages.Image image() {
        return IMAGES.computeIfAbsent(this, icon -> bake("shop_icon/" + icon.name().toLowerCase(java.util.Locale.ROOT), icon.palette, icon.art));
    }

    // Convierte un dibujo escrito con letras en una textura (también los iconos de CreatorLinks)
    static RemoteImages.Image bake(String path, String palette, String[] art) {
        int[] colors = new int[128];
        for (String color : palette.split(" ")) {
            int rgb = Integer.parseInt(color.substring(1), 16);
            // (Minecraft guarda el color al revés: opacidad, azul, verde, rojo)
            colors[color.charAt(0)] = 0xFF000000 | (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF;
        }
        int side = SIZE * ZOOM;
        NativeImage pixels = new NativeImage(side, side, true);
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                pixels.setPixelRGBA(x, y, colors[art[y / ZOOM].charAt(x / ZOOM)]);
            }
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("comfysmodmenu", path);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(pixels));
        return new RemoteImages.Image(id, side, side);
    }

    void draw(GuiGraphics g, int x, int y) {
        RemoteImages.Image image = image();
        g.blit(image.texture(), x, y, SIZE, SIZE, 0.0f, 0.0f, image.width(), image.height(), image.width(), image.height());
    }
}
