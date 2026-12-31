package com.comfyghoster.comfystales;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

// Cómo es el personaje que cada jugador se crea al empezar el mundo (pantalla de creación de personaje): género, brazos, altura,
// músculo, tono de piel, color de ojos, peinado (con su color) y barba. Se guarda en el jugador (ModAttachments.APPEARANCE) y el
// servidor se lo cuenta a todos los que le ven (RacePayloads.AppearanceSync). custom = false: aún no se ha creado (o es un jugador de
// antes de existir esta pantalla) y se ve como siempre, con la cabeza de su skin.
// - female: contextura más delgada y con pecho; sin voz (de momento no hay voz de mujer en Comfy's Voice ni en Thoughts)
// - slimArms: brazos finos (los de Alex) o normales (los de Steve), sea cual sea el género
// - height: tamaño REAL (el atributo "scale" de Minecraft: cambia también lo que ocupa y lo que alcanza), de 0,9 a 1,1
// - muscle: de 0 (delgado) a 1 (musculoso): brazos, piernas y torso más gruesos (solo se ve)
// Los colores y estilos son números (posiciones en las listas de abajo): así se guardan y se envían en muy poco
public record Appearance(boolean custom, boolean female, boolean slimArms, float height, float muscle, int skinTone, int eyeColor,
        int hairStyle, int hairColor, int beardStyle, int earStyle) {

    public static final float MIN_HEIGHT = 0.9f;
    public static final float MAX_HEIGHT = 1.1f;

    // Tonos de piel, de más claro a más oscuro. skinTone = -1 (lo de siempre): el de la cara de su skin
    public static final int SKIN_FROM_SKIN = -1;
    public static final int[] SKIN_TONES = { 0xF6D7C4, 0xEDC3A2, 0xDDA880, 0xC98F64, 0xAD744B, 0x8C5836, 0x6B4027, 0x4B2C1B };
    // (ya no se elige: la cara es la de su skin; se guarda por compatibilidad) Ojos: marrón, marrón oscuro, avellana, verde, azul, celeste, gris y violeta
    public static final int[] EYE_COLORS = { 0x6A4428, 0x3B2416, 0x8F6E30, 0x3F7D46, 0x3C6EBD, 0x7DB4E3, 0x7D8892, 0x7B4AB4 };
    // Pelo (y barba): negro, castaño oscuro, castaño, castaño claro, rubio oscuro, rubio, platino, pelirrojo, caoba, gris, blanco,
    // y los de fantasía: azul, verde, rosa y morado
    public static final int[] HAIR_COLORS = { 0x1D1917, 0x3A281C, 0x5E3F27, 0x8A6240, 0xB08A50, 0xDABE74, 0xEDE3C6, 0xB4562D,
            0x7E2F1E, 0x8E8E8E, 0xE6E6E6, 0x3B5BAA, 0x3D7A3A, 0xD47AA6, 0x6B44A0 };
    // Los nombres internos de los peinados y las barbas (sus textos: screen.comfystales.creator.hair.<nombre>). La CARA es siempre la
    // de su skin: "skin" no le añade nada (su pelo, el de su skin); "bald" le pinta la cabeza rapada encima; los demás llevan pelo con
    // volumen (client/HairStyles). Con cualquiera que no sea "skin", la segunda capa de la cabeza de su skin no se dibuja (taparía el peinado).
    // SE GUARDAN Y SE ENVÍAN POR SU NÚMERO: los nuevos, SIEMPRE AL FINAL, y ninguno se quita ni cambia de sitio (los "painted_" eran planos,
    // pintados; conservan su nombre interno para no cambiar los personajes ya creados)
    public static final String[] HAIR_STYLES = { "skin", "bald", "painted_short", "painted_fringe", "painted_long", "short", "messy", "bob",
            "long", "ponytail", "bun", "mohawk", "braids", "curly", "spiky",
            // (2026-12-31)
            "slicked", "quiff", "undercut", "side_part", "pixie", "curtains", "emo", "wolf", "mullet", "afro", "dreads", "wavy", "hime",
            "high_ponytail", "twintails", "half_up", "back_braid", "norse" };
    // En qué orden se enseñan en la pantalla de creación: de más cortos a más largos y, al final, los recogidos
    public static final String[] HAIR_ORDER = { "skin", "bald", "painted_short", "short", "slicked", "side_part", "quiff", "undercut", "pixie",
            "messy", "spiky", "mohawk", "painted_fringe", "curtains", "emo", "bob", "wolf", "mullet", "curly", "afro", "dreads", "long",
            "painted_long", "wavy", "hime", "half_up", "ponytail", "high_ponytail", "twintails", "bun", "braids", "back_braid", "norse" };
    // Desde qué número los peinados tienen volumen
    public static final int FIRST_3D_HAIR = 2;
    public static final String[] BEARD_STYLES = { "none", "stubble", "mustache", "goatee", "short", "full", "long" };
    // Orejas planas (2D, pixel art pintado a mano: CharacterEars) a los lados de la cabeza. "none" (sin orejas, lo de siempre) es el valor
    // por defecto: así no cambia nadie que ya tuviera su personaje creado
    public static final String[] EAR_STYLES = { "none", "round", "small", "pointed", "elf", "droopy" };

    public static final Appearance DEFAULT = new Appearance(false, false, false, 1.0f, 0.4f, SKIN_FROM_SKIN, 0, 0, 2, 0, 0);

    // (el de siempre, sin orejas: para quien lo crea sin decir cuáles)
    public Appearance(boolean custom, boolean female, boolean slimArms, float height, float muscle, int skinTone, int eyeColor,
            int hairStyle, int hairColor, int beardStyle) {
        this(custom, female, slimArms, height, muscle, skinTone, eyeColor, hairStyle, hairColor, beardStyle, 0);
    }

    private static final Codec<Appearance> RAW_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("custom", false).forGetter(Appearance::custom),
            Codec.BOOL.optionalFieldOf("female", false).forGetter(Appearance::female),
            Codec.BOOL.optionalFieldOf("slim_arms", false).forGetter(Appearance::slimArms),
            Codec.FLOAT.optionalFieldOf("height", 1.0f).forGetter(Appearance::height),
            Codec.FLOAT.optionalFieldOf("muscle", 0.4f).forGetter(Appearance::muscle),
            Codec.INT.optionalFieldOf("skin", SKIN_FROM_SKIN).forGetter(Appearance::skinTone),
            Codec.INT.optionalFieldOf("eyes", 0).forGetter(Appearance::eyeColor),
            Codec.INT.optionalFieldOf("hair", 0).forGetter(Appearance::hairStyle),
            Codec.INT.optionalFieldOf("hair_color", 2).forGetter(Appearance::hairColor),
            Codec.INT.optionalFieldOf("beard", 0).forGetter(Appearance::beardStyle),
            // (si falta, como en los personajes guardados antes de existir las orejas: sin orejas)
            Codec.INT.optionalFieldOf("ears", 0).forGetter(Appearance::earStyle))
            .apply(instance, Appearance::new));
    public static final Codec<Appearance> CODEC = RAW_CODEC.xmap(Appearance::sanitized, appearance -> appearance);

    public static final StreamCodec<ByteBuf, Appearance> STREAM_CODEC = StreamCodec.of((buf, a) -> {
        buf.writeBoolean(a.custom());
        buf.writeBoolean(a.female());
        buf.writeBoolean(a.slimArms());
        buf.writeFloat(a.height());
        buf.writeFloat(a.muscle());
        buf.writeByte(a.skinTone());
        buf.writeByte(a.eyeColor());
        buf.writeByte(a.hairStyle());
        buf.writeByte(a.hairColor());
        buf.writeByte(a.beardStyle());
        buf.writeByte(a.earStyle());
    }, buf -> new Appearance(buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readByte(),
            buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte()).sanitized());

    // Todo dentro de sus límites (lo que llega de un cliente o de un archivo viejo nunca se usa sin pasar por aquí)
    public Appearance sanitized() {
        float h = Float.isFinite(height) ? Mth.clamp(height, MIN_HEIGHT, MAX_HEIGHT) : 1.0f;
        float m = Float.isFinite(muscle) ? Mth.clamp(muscle, 0.0f, 1.0f) : 0.4f;
        return new Appearance(custom, female, slimArms, h, m, Mth.clamp(skinTone, SKIN_FROM_SKIN, SKIN_TONES.length - 1),
                Mth.clamp(eyeColor, 0, EYE_COLORS.length - 1), Mth.clamp(hairStyle, 0, HAIR_STYLES.length - 1),
                Mth.clamp(hairColor, 0, HAIR_COLORS.length - 1), Mth.clamp(beardStyle, 0, BEARD_STYLES.length - 1),
                Mth.clamp(earStyle, 0, EAR_STYLES.length - 1));
    }

    // El tono elegido, o -1 si es el de su skin (lo averigua el cliente mirando su skin)
    public int skinRgb() {
        return skinTone < 0 ? -1 : SKIN_TONES[Mth.clamp(skinTone, 0, SKIN_TONES.length - 1)];
    }

    public int eyeRgb() {
        return EYE_COLORS[Mth.clamp(eyeColor, 0, EYE_COLORS.length - 1)];
    }

    public int hairRgb() {
        return HAIR_COLORS[Mth.clamp(hairColor, 0, HAIR_COLORS.length - 1)];
    }

    // ¿Se le cambia el pelo de su skin? (cualquier peinado menos "el de tu skin")
    public boolean ownHair() {
        return hairStyle == 0;
    }

    public boolean bald() {
        return hairStyle == 1;
    }

    // ¿Lleva pelo con volumen encima de la cabeza? (si no, es el de su skin o va rapado)
    public boolean hair3d() {
        return hairStyle >= FIRST_3D_HAIR;
    }

    // Una apariencia al azar (el botón "Aleatorio" de la pantalla): mujeres sin barba y con brazos finos casi siempre
    public static Appearance random(RandomSource random) {
        boolean female = random.nextBoolean();
        boolean slim = female ? random.nextFloat() < 0.85f : random.nextFloat() < 0.1f;
        float height = MIN_HEIGHT + random.nextFloat() * (MAX_HEIGHT - MIN_HEIGHT);
        int hair = female ? 2 + random.nextInt(HAIR_STYLES.length - 2) : random.nextInt(HAIR_STYLES.length);
        // (los colores de fantasía, pocas veces)
        int hairColor = random.nextFloat() < 0.85f ? random.nextInt(11) : 11 + random.nextInt(HAIR_COLORS.length - 11);
        int beard = female ? 0 : random.nextInt(BEARD_STYLES.length);
        // (la mitad de las veces, sin orejas)
        int ears = random.nextBoolean() ? 0 : 1 + random.nextInt(EAR_STYLES.length - 1);
        return new Appearance(true, female, slim, Math.round(height * 100.0f) / 100.0f, random.nextFloat(), SKIN_FROM_SKIN,
                random.nextInt(EYE_COLORS.length), hair, hairColor, beard, ears);
    }

    // ---- Para cambiar una cosa y dejar el resto igual (la pantalla de creación)
    public Appearance withCustom(boolean v) {
        return new Appearance(v, female, slimArms, height, muscle, skinTone, eyeColor, hairStyle, hairColor, beardStyle, earStyle);
    }

    public Appearance withFemale(boolean v) {
        // (al cambiar de género, los brazos van a los de ese género; luego se pueden cambiar a mano)
        return new Appearance(custom, v, v, height, muscle, skinTone, eyeColor, hairStyle, hairColor, v ? 0 : beardStyle, earStyle);
    }

    public Appearance withSlimArms(boolean v) {
        return new Appearance(custom, female, v, height, muscle, skinTone, eyeColor, hairStyle, hairColor, beardStyle, earStyle);
    }

    public Appearance withHeight(float v) {
        return new Appearance(custom, female, slimArms, v, muscle, skinTone, eyeColor, hairStyle, hairColor, beardStyle, earStyle).sanitized();
    }

    public Appearance withMuscle(float v) {
        return new Appearance(custom, female, slimArms, height, v, skinTone, eyeColor, hairStyle, hairColor, beardStyle, earStyle).sanitized();
    }

    public Appearance withSkinTone(int v) {
        return new Appearance(custom, female, slimArms, height, muscle, v, eyeColor, hairStyle, hairColor, beardStyle, earStyle).sanitized();
    }

    public Appearance withEyeColor(int v) {
        return new Appearance(custom, female, slimArms, height, muscle, skinTone, v, hairStyle, hairColor, beardStyle, earStyle).sanitized();
    }

    public Appearance withHairStyle(int v) {
        return new Appearance(custom, female, slimArms, height, muscle, skinTone, eyeColor, v, hairColor, beardStyle, earStyle).sanitized();
    }

    public Appearance withHairColor(int v) {
        return new Appearance(custom, female, slimArms, height, muscle, skinTone, eyeColor, hairStyle, v, beardStyle, earStyle).sanitized();
    }

    public Appearance withBeardStyle(int v) {
        return new Appearance(custom, female, slimArms, height, muscle, skinTone, eyeColor, hairStyle, hairColor, v, earStyle).sanitized();
    }

    public Appearance withEarStyle(int v) {
        return new Appearance(custom, female, slimArms, height, muscle, skinTone, eyeColor, hairStyle, hairColor, beardStyle, v).sanitized();
    }

    // ¿Lleva orejas? (cualquier estilo menos "ninguna")
    public boolean hasEars() {
        return earStyle > 0;
    }

    // Una clave corta con todo lo que cambia su textura pintada (cara y pecho): para guardarla en caché
    public String textureKey() {
        return (female ? "f" : "m") + skinTone + "-" + eyeColor + "-" + hairStyle + "-" + hairColor + "-" + beardStyle;
    }
}
