package com.comfyghoster.comfysscarymonsters;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones solo visuales (archivo config/comfysscarymonsters-client.toml): cada jugador elige las suyas
public class ClientConfig {
    // Qué hacer con Entity Model Features (Fresh Animations) mientras un zombi está en una animación de este mod
    public enum FreshAnimationsMode {
        // Pausar sus animaciones en ese zombi: se sigue viendo su modelo, pero con nuestras posturas
        PAUSE,
        // Dibujar ese zombi con el modelo vanilla mientras dura la animación (por si el modelo del pack se ve roto)
        VANILLA_MODEL,
        // No tocar EMF (lo más probable es que entonces nuestras animaciones no se vean)
        OFF
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.EnumValue<FreshAnimationsMode> FRESH_ANIMATIONS_MODE = BUILDER
            .comment("What to do with resource pack animations (Entity Model Features, e.g. Fresh Animations) while a zombie",
                    "is in one of this mod's animations (crawling, roaring...): PAUSE them, draw that zombie with the",
                    "VANILLA_MODEL, or leave them alone (OFF)")
            .defineEnum("freshAnimationsMode", FreshAnimationsMode.PAUSE);

    public static final ModConfigSpec.BooleanValue HIT_REACTIONS = BUILDER
            .comment("Creatures react to hits like in a cartoon: they recoil away from the hit (back, forward, to a side), squash and",
                    "stretch, flail their arms and, with very strong hits, hop. Visual only, on your screen")
            .define("hitReactions", true);

    public static final ModConfigSpec.BooleanValue DEATH_ANIMATIONS = BUILDER
            .comment("Creatures die depending on the last hit instead of tipping over sideways: falling on their back, on their face, to",
                    "a side, collapsing to their knees, thrown back sliding on the ground or staggering before falling. Spiders end up legs in the air")
            .define("deathAnimations", true);

    public static final ModConfigSpec.BooleanValue FACE_EXPRESSIONS = BUILDER
            .comment("Faces of zombies, skeletons, piglins, villagers, illagers, witches and iron golems: eyes squeezed shut for a moment",
                    "after each hit and closed eyes when they die (painted on a copy of their own texture, so resource packs are respected)")
            .define("faceExpressions", true);

    public static final ModConfigSpec.DoubleValue REACTION_STRENGTH = BUILDER
            .comment("How strong the hit reactions are (1 = normal, 0.5 = subtle, 2 = very cartoony)")
            .defineInRange("reactionStrength", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue ZOMBIE_SHAMBLE = BUILDER
            .comment("Zombies walk like movie undead: limping on one leg (dragged), hunched, swaying, head hanging to one side, arms",
                    "reaching out unevenly when chasing you and hanging limp otherwise. Each zombie limps its own way. Off = Minecraft's",
                    "(or Fresh Animations') walk")
            .define("zombieShamble", true);

    public static final ModConfigSpec.BooleanValue PLAYER_ANIMATIONS = BUILDER
            .comment("Zombies and skeletons nearby move and strike with the same animations as the player (walking, running, strikes with fists",
                    "and weapons) from Comfy's Animations, Comfy's Combat and Comfy's Movements, if installed. Zombies still limp when they",
                    "are not chasing anyone. Visual only")
            .define("playerAnimations", true);

    public static final ModConfigSpec.BooleanValue GRAB_CAMERA_SHAKE = BUILDER
            .comment("While a zombie has you grabbed the camera shakes and sways as you struggle (with a jolt on each bite)")
            .define("grabCameraShake", true);

    public static final ModConfigSpec.BooleanValue GRAB_HEAD_JERKS = BUILDER
            .comment("While a zombie rides on your head it yanks it around: your view jerks now and then (you can fight it with the mouse)")
            .define("grabHeadJerks", true);

    public static final ModConfigSpec.BooleanValue DETECTION_INDICATOR = BUILDER
            .comment("Stealth: an eye over each monster that has noticed you (white to yellow while it gets suspicious, red with '!' when it",
                    "has found you, yellow '?' while it searches for you), and arrows at the edge of the screen for those you cannot see")
            .define("detectionIndicator", true);

    public static final ModConfigSpec.BooleanValue ZOMBIE_MOON_WARNING = BUILDER
            .comment("At dusk of a zombie moon, a discreet message on screen ('The Zombie Moon rises...') with a deep distant moan")
            .define("zombieMoonWarning", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {
    }
}
