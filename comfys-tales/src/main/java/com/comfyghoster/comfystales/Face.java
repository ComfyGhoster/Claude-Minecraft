package com.comfyghoster.comfystales;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

// LA CARA del personaje (pantalla de creación, pestaña "Cara"). De dónde sale:
//  - custom = false: la cara de su SKIN. Solo se le superponen los párpados al parpadear y la boca al hablar (con el color de su piel)
//  - custom = true: una CARA PROPIA pintada encima de la de la skin, con los ojos, cejas, pestañas y boca elegidos aquí. Con ella se
//    ven también las expresiones (alegría, enfado, miedo, dolor...)
//  - preset > 0 (y custom = false): la cabeza de uno de los personajes de MINECRAFT (la 1 es la primera de la lista MINECRAFT). Se comporta como
//    la de la skin (FaceSkins le cambia la cabeza a su skin)
// expressions: si la cara cambia sola de expresión según lo que le pasa (con la cara de la skin solo hay parpadeo y boca)
// Como Appearance, son números (posiciones en las listas) para guardarlos y enviarlos en muy poco
public record Face(boolean custom, int eyeStyle, int eyeColor, boolean lashes, int brows, int mouthStyle, int lipColor, boolean expressions,
        int preset) {

    // Los personajes de Minecraft, por el nombre de su textura. Se guarda el número: los nuevos, siempre al final
    public static final String[] MINECRAFT = { "steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri" };

    public static final String[] EYE_STYLES = { "classic", "big", "small", "round", "almond" };
    // Ojos: marrón, marrón oscuro, avellana, verde, azul, celeste, gris, violeta, ámbar y rojo (fantasía)
    public static final int[] EYE_COLORS = { 0x6A4428, 0x3B2416, 0x8F6E30, 0x3F7D46, 0x3C6EBD, 0x7DB4E3, 0x7D8892, 0x7B4AB4, 0xC98A1E,
            0xA3242E };
    public static final String[] BROW_STYLES = { "none", "thin", "thick", "arched" };
    public static final String[] MOUTH_STYLES = { "line", "smile", "small", "lips" };
    // Labios: natural (algo más oscuro que la piel), rosado, coral, oscuro y malva
    public static final int[] LIP_COLORS = { -1, 0xB86A6A, 0xC9786A, 0x6E3A3A, 0x9A5470 };

    public static final Face DEFAULT = new Face(false, 0, 0, true, 1, 0, 0, true);

    // Sin cara de Minecraft
    public Face(boolean custom, int eyeStyle, int eyeColor, boolean lashes, int brows, int mouthStyle, int lipColor, boolean expressions) {
        this(custom, eyeStyle, eyeColor, lashes, brows, mouthStyle, lipColor, expressions, 0);
    }

    private static final Codec<Face> RAW_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("custom", false).forGetter(Face::custom),
            Codec.INT.optionalFieldOf("eye_style", 0).forGetter(Face::eyeStyle),
            Codec.INT.optionalFieldOf("eye_color", 0).forGetter(Face::eyeColor),
            Codec.BOOL.optionalFieldOf("lashes", true).forGetter(Face::lashes),
            Codec.INT.optionalFieldOf("brows", 1).forGetter(Face::brows),
            Codec.INT.optionalFieldOf("mouth", 0).forGetter(Face::mouthStyle),
            Codec.INT.optionalFieldOf("lips", 0).forGetter(Face::lipColor),
            Codec.BOOL.optionalFieldOf("expressions", true).forGetter(Face::expressions),
            // (los personajes de antes no lo tienen: 0, la de su skin)
            Codec.INT.optionalFieldOf("minecraft", 0).forGetter(Face::preset))
            .apply(instance, Face::new));
    public static final Codec<Face> CODEC = RAW_CODEC.xmap(Face::sanitized, face -> face);

    public static final StreamCodec<ByteBuf, Face> STREAM_CODEC = StreamCodec.of((buf, f) -> {
        buf.writeBoolean(f.custom());
        buf.writeByte(f.eyeStyle());
        buf.writeByte(f.eyeColor());
        buf.writeBoolean(f.lashes());
        buf.writeByte(f.brows());
        buf.writeByte(f.mouthStyle());
        buf.writeByte(f.lipColor());
        buf.writeBoolean(f.expressions());
        buf.writeByte(f.preset());
    }, buf -> new Face(buf.readBoolean(), buf.readByte(), buf.readByte(), buf.readBoolean(), buf.readByte(), buf.readByte(), buf.readByte(),
            buf.readBoolean(), buf.readByte()).sanitized());

    // Una al azar (botón "Aleatorio" de la creación): la de su skin, una de Minecraft o una propia, todas igual de probables. Los gestos
    // (parpadear y hablar) se quedan como estén: son un ajuste, no un rasgo. Los ojos rojos (el último color, de fantasía) no salen
    public static Face random(net.minecraft.util.RandomSource random, boolean expressions) {
        int pick = random.nextInt(MINECRAFT.length + 2);
        return new Face(pick > MINECRAFT.length, random.nextInt(EYE_STYLES.length), random.nextInt(EYE_COLORS.length - 1), random.nextBoolean(),
                random.nextInt(BROW_STYLES.length), random.nextInt(MOUTH_STYLES.length), random.nextInt(LIP_COLORS.length), expressions,
                pick).sanitized();
    }

    public Face sanitized() {
        return new Face(custom, Mth.clamp(eyeStyle, 0, EYE_STYLES.length - 1), Mth.clamp(eyeColor, 0, EYE_COLORS.length - 1), lashes,
                Mth.clamp(brows, 0, BROW_STYLES.length - 1), Mth.clamp(mouthStyle, 0, MOUTH_STYLES.length - 1),
                Mth.clamp(lipColor, 0, LIP_COLORS.length - 1), expressions,
                // (una que no se conoce, o con la cara propia: ninguna)
                custom || preset < 0 || preset > MINECRAFT.length ? 0 : preset);
    }

    public int eyeRgb() {
        return EYE_COLORS[Mth.clamp(eyeColor, 0, EYE_COLORS.length - 1)];
    }

    // ---- Para cambiar una cosa y dejar el resto igual (la pantalla de creación)
    public Face withCustom(boolean v) {
        return new Face(v, eyeStyle, eyeColor, lashes, brows, mouthStyle, lipColor, expressions, preset).sanitized();
    }

    // Una de Minecraft (0 = la de su skin)
    public Face withPreset(int v) {
        return new Face(false, eyeStyle, eyeColor, lashes, brows, mouthStyle, lipColor, expressions, v).sanitized();
    }

    public Face withEyeStyle(int v) {
        return new Face(custom, v, eyeColor, lashes, brows, mouthStyle, lipColor, expressions, preset).sanitized();
    }

    public Face withEyeColor(int v) {
        return new Face(custom, eyeStyle, v, lashes, brows, mouthStyle, lipColor, expressions, preset).sanitized();
    }

    public Face withLashes(boolean v) {
        return new Face(custom, eyeStyle, eyeColor, v, brows, mouthStyle, lipColor, expressions, preset);
    }

    public Face withBrows(int v) {
        return new Face(custom, eyeStyle, eyeColor, lashes, v, mouthStyle, lipColor, expressions, preset).sanitized();
    }

    public Face withMouthStyle(int v) {
        return new Face(custom, eyeStyle, eyeColor, lashes, brows, v, lipColor, expressions, preset).sanitized();
    }

    public Face withLipColor(int v) {
        return new Face(custom, eyeStyle, eyeColor, lashes, brows, mouthStyle, v, expressions, preset).sanitized();
    }

    public Face withExpressions(boolean v) {
        return new Face(custom, eyeStyle, eyeColor, lashes, brows, mouthStyle, lipColor, v, preset);
    }
}
