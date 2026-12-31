package com.comfyghoster.comfysfirstperson;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones (config/comfysfirstperson-client.toml; también en el menú de ajustes de Comfy's HUD, tecla J)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Comfy's first-person view: your real arms (the left one comes in when it is needed) and the Comfy's attacks and moves seen",
                    "from your eyes")
            .define("enabled", true);

    public static final ModConfigSpec.DoubleValue HAND_HEIGHT = BUILDER
            .comment("How high the hands are held (-1 = very low, 0 = low, 1 = normal, 2 = high)")
            .defineInRange("handHeight", 0.0, -1.0, 2.0);

    public static final ModConfigSpec.DoubleValue HAND_SPREAD = BUILDER
            .comment("How far apart the hands are (0 = close, 1 = normal, 2 = wide, 4 = very wide)")
            .defineInRange("handSpread", 2.0, 0.0, 4.0);

    // Separación EXTRA de los brazos hacia los lados en reposo (sobre todo lo que no es un ataque: la mano en la tripa, la antorcha, las
    // reacciones, agachado...), para que no tapen el centro de la vista. Píxeles del modelo hacia fuera (y un poco de giro hacia fuera)
    public static final ModConfigSpec.DoubleValue ARM_SEPARATION = BUILDER
            .comment("Extra separation of the arms from the centre of the screen at rest, so they do not block the view (0 = none; attacks can",
                    "still cross the centre)")
            .defineInRange("armSeparation", 1.5, 0.0, 4.0);

    // El tamaño de lo que se lleva en la mano en primera persona: 1 = el mismo tamaño en pantalla que en Minecraft sin mods
    public static final ModConfigSpec.DoubleValue ITEM_SIZE = BUILDER
            .comment("How big held items look in first person (1 = the same size on screen as in vanilla Minecraft)")
            .defineInRange("itemSize", 1.0, 0.5, 1.5);

    public static final ModConfigSpec.DoubleValue HAND_SIZE = BUILDER
            .comment("How big the arms look on screen (1 = real size of the model)")
            .defineInRange("handSize", 0.757, 0.5, 1.2);

    public static final ModConfigSpec.DoubleValue HAND_DISTANCE = BUILDER
            .comment("How far back the hands are held (0 = forward, towards the centre of the screen; 1 = normal; 2 = further back, near the bottom edges; "
                    + "4 = as far as possible)")
            .defineInRange("handDistance", 2.0, 0.0, 4.0);

    public static final ModConfigSpec.BooleanValue SHOW_LEFT_HAND_ALWAYS = BUILDER
            .comment("Show the left hand all the time (off = only the right hand at rest and walking; the left one comes in when sprinting, "
                    + "during moves and attacks that use it, or when it holds something)")
            .define("showLeftHandAlways", false);

    // Ajuste fino (el editor en vivo): desplazamiento de las manos en píxeles del modelo. X = a un lado, Y = abajo, Z = hacia delante (negativo)
    public static final ModConfigSpec.DoubleValue HAND_X = BUILDER.comment("Hands offset sideways (live editor)")
            .defineInRange("handX", 0.0, -8.0, 8.0);
    public static final ModConfigSpec.DoubleValue HAND_Y = BUILDER.comment("Hands offset down (live editor)")
            .defineInRange("handY", 0.0, -8.0, 8.0);
    public static final ModConfigSpec.DoubleValue HAND_Z = BUILDER.comment("Hands offset back (live editor; negative = forward)")
            .defineInRange("handZ", 0.0, -8.0, 8.0);
    public static final ModConfigSpec.BooleanValue SEPARATE_HANDS = BUILDER
            .comment("Adjust the left hand separately in the live editor")
            .define("separateHands", false);
    public static final ModConfigSpec.DoubleValue LEFT_X = BUILDER.comment("Left hand offset sideways (when separate)")
            .defineInRange("leftX", 0.0, -8.0, 8.0);
    public static final ModConfigSpec.DoubleValue LEFT_Y = BUILDER.comment("Left hand offset down (when separate)")
            .defineInRange("leftY", 0.0, -8.0, 8.0);
    public static final ModConfigSpec.DoubleValue LEFT_Z = BUILDER.comment("Left hand offset back (when separate)")
            .defineInRange("leftZ", 0.0, -8.0, 8.0);

    static boolean left(boolean right) {
        return !right && SEPARATE_HANDS.get();
    }

    public static float offX(boolean right) {
        return -(left(right) ? LEFT_X : HAND_X).get().floatValue();
    }

    public static float offY(boolean right) {
        return (left(right) ? LEFT_Y : HAND_Y).get().floatValue();
    }

    public static float offZ(boolean right) {
        return (left(right) ? LEFT_Z : HAND_Z).get().floatValue();
    }

    public static final ModConfigSpec.DoubleValue SWAY = BUILDER
            .comment("How much the hands sway: breathing, walking, camera inertia, jumps and landings (0 = still)")
            .defineInRange("sway", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue KICK_LEGS = BUILDER
            .comment("Show your legs in first person during kicks")
            .define("kickLegs", true);

    // CUERPO ENTERO: al mirar abajo se ven el pecho, las piernas y los pies. Los "trucos" de primera persona (el cuerpo un poco hacia atrás
    // para no tapar la vista, las piernas que se estiran y salen de su sitio en las patadas) solo los ves tú: los demás jugadores ven
    // siempre las animaciones normales de tercera persona
    public static final ModConfigSpec.BooleanValue FULL_BODY = BUILDER
            .comment("Show your whole body in first person: look down to see your chest, legs and feet. The first-person tricks (body pushed "
                    + "back a little, legs that stretch during kicks) are only seen by you: other players always see the normal animations")
            .define("fullBody", true);

    public static final ModConfigSpec.BooleanValue RIDING_REINS = BUILDER
            .comment("On a horse, mule, donkey or camel: hands hold the reins in front and bob with the trot and the gallop")
            .define("ridingReins", true);

    public static final ModConfigSpec.DoubleValue IMPACT_SHAKE = BUILDER
            .comment("How much the hands shake and recoil when your hits land (0 = never)")
            .defineInRange("impactShake", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue OVER_PUNCHY = BUILDER
            .comment("If Punchy is installed: use Comfy's first person anyway (off = Punchy keeps the first person)")
            .define("overPunchy", false);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
