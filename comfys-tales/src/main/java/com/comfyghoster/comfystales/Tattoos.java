package com.comfyghoster.comfystales;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

// LOS TATUAJES del personaje (pantalla de creación, pestaña "Tatuajes"): uno (o ninguno) por cada ZONA del cuerpo. Cada uno guarda su
// diseño, su color, si está desvaído y si va en espejo, todo junto en un número (así se guarda y se envía en muy poco). Se pintan sobre
// la piel del cuerpo de Tales (client/TattooPainter), debajo de la ropa. Se guarda en el jugador (ModAttachments.TATTOOS) y el servidor
// se lo cuenta a quien le ve (TattooPayloads.Sync)
public record Tattoos(List<Integer> packed) {
    // Las zonas (sus textos: screen.comfystales.creator.tattoo.zone.<nombre>)
    public static final String[] ZONES = { "right_arm", "left_arm", "right_forearm", "left_forearm", "chest", "back", "belly", "right_leg",
            "left_leg", "neck", "face" };
    public static final int RIGHT_ARM = 0;
    public static final int LEFT_ARM = 1;
    public static final int RIGHT_FOREARM = 2;
    public static final int LEFT_FOREARM = 3;
    public static final int CHEST = 4;
    public static final int BACK = 5;
    public static final int BELLY = 6;
    public static final int RIGHT_LEG = 7;
    public static final int LEFT_LEG = 8;
    public static final int NECK = 9;
    public static final int FACE = 10;

    // Los diseños (sus textos: screen.comfystales.creator.tattoo.design.<nombre>). El 0 es "ninguno". Sus dibujos: client/TattooPainter.
    // Algunos son GRANDES: dan la vuelta a la extremidad (bandas, manga) o cruzan varias caras (pecho y hombro), con el dibujo continuo
    public static final String[] DESIGNS = { "none",
            // Tribal
            "tribal_flame", "polynesian_band", "maori_spiral", "celtic_knot", "celtic_band", "tribal_sleeve", "tribal_chest_shoulder",
            "tribal_barbs",
            // Líneas y formas
            "parallel_lines", "band_thin", "band_thick", "zigzag", "diamonds", "triangles", "dots", "grid", "mandala", "arrow",
            "muscle_lines",
            // Símbolos
            "heart", "star", "skull", "anchor", "runes", "moon", "sun", "gem", "swallow",
            // Naturaleza
            "rose", "vine", "wave", "feather", "wolf", "dragon" };
    // La categoría de cada diseño (0 tribal, 1 líneas y formas, 2 símbolos, 3 naturaleza; el "ninguno", -1). Sus textos:
    // screen.comfystales.creator.tattoo.category.<nombre>
    public static final String[] CATEGORIES = { "tribal", "lines", "symbols", "nature" };
    public static final int[] CATEGORY = { -1, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 3, 3, 3,
            3, 3 };

    // Las tintas: negra azulada (la clásica), azul, roja, verde, morada, blanca y dorada
    public static final int[] INKS = { 0x1C2433, 0x24468E, 0x9A2626, 0x2C6A36, 0x5A2E7C, 0xE6E2D8, 0xC69B34 };

    public static final Tattoos NONE = new Tattoos(List.of());

    public static final Codec<Tattoos> CODEC = Codec.INT.listOf().xmap(list -> new Tattoos(list).sanitized(), Tattoos::packed);
    public static final StreamCodec<ByteBuf, Tattoos> STREAM_CODEC = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(ZONES.length + 1))
            .map(list -> new Tattoos(list).sanitized(), Tattoos::packed);

    // ---- Un tatuaje empaquetado: diseño (8 bits), tinta (4 bits), desvaído (1 bit), espejo (1 bit)
    public static int pack(int design, int ink, boolean faded, boolean mirror) {
        return (design & 0xFF) | (ink & 0xF) << 8 | (faded ? 1 << 12 : 0) | (mirror ? 1 << 13 : 0);
    }

    public static int design(int packed) {
        return Mth.clamp(packed & 0xFF, 0, DESIGNS.length - 1);
    }

    public static int ink(int packed) {
        return Mth.clamp(packed >> 8 & 0xF, 0, INKS.length - 1);
    }

    public static boolean faded(int packed) {
        return (packed & 1 << 12) != 0;
    }

    public static boolean mirror(int packed) {
        return (packed & 1 << 13) != 0;
    }

    // El tatuaje de una zona (0 = ninguno)
    public int at(int zone) {
        return zone >= 0 && zone < packed.size() ? packed.get(zone) : 0;
    }

    public boolean any() {
        for (int p : packed) {
            if (design(p) != 0) {
                return true;
            }
        }
        return false;
    }

    public Tattoos with(int zone, int value) {
        List<Integer> list = new ArrayList<>(packed);
        while (list.size() < ZONES.length) {
            list.add(0);
        }
        list.set(Mth.clamp(zone, 0, ZONES.length - 1), value);
        return new Tattoos(List.copyOf(list)).sanitized();
    }

    // Siempre una entrada por zona y cada una dentro de sus límites
    public Tattoos sanitized() {
        List<Integer> list = new ArrayList<>(ZONES.length);
        for (int i = 0; i < ZONES.length; i++) {
            int p = i < packed.size() && packed.get(i) != null ? packed.get(i) : 0;
            list.add(pack(design(p), ink(p), faded(p), mirror(p)));
        }
        return new Tattoos(List.copyOf(list));
    }

    // Una clave corta para la caché de la textura del cuerpo
    public String key() {
        StringBuilder sb = new StringBuilder();
        for (int p : packed) {
            sb.append(Integer.toHexString(p)).append('.');
        }
        return sb.toString();
    }
}
