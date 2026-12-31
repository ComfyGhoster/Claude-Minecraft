package com.comfyghoster.comfyshud.client.settings;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

// La pestaña "Animaciones": las opciones de animación de todos los mods Comfy's juntas, con nombre y explicación propios (en los idiomas de
// Comfy's HUD). Sirven para apagar las que prefieras cambiar por las de otros mods (Punchy Moves, Emotecraft, Fresh Animations...).
// Cada una apunta a una opción del archivo de su mod (mod + ruta): si ese mod no está instalado, o es una versión sin esa opción, no sale.
// Para añadir una: una línea aquí y sus textos "comfyshud.settings.anim.<clave>" y "...<clave>.desc" en los idiomas de este mod
final class AnimationCatalog {
    private record Def(String modId, String path, String key) {
    }

    private static final List<Def> DEFS = List.of(
            // Para todos: los dobleces de codos y rodillas (la opción está en Comfy's Core y vale para todos los mods Comfy's)
            new Def("comfyscore", "limbBends", "limb_bends"),
            // Movimientos
            new Def("comfysmovements", "jumpAnimations", "jumps"),
            new Def("comfysmovements", "jumpFlipChance", "jump_flip"),
            new Def("comfysmovements", "jumpPunchyVariant", "jump_punchy"),
            new Def("comfysmovements", "fallAnimations", "falls"),
            new Def("comfysmovements", "dashAnimations", "dash"),
            new Def("comfysmovements", "dashWind", "dash_wind"),
            new Def("comfysmovements", "dashAfterimages", "dash_ghosts"),
            new Def("comfysmovements", "dodgeAnimations", "dodge"),
            new Def("comfysmovements", "wallAnimations", "walls"),
            new Def("comfysmovements", "slideAnimation", "slide"),
            new Def("comfysmovements", "swimAnimations", "swim"),
            new Def("comfysmovements", "crawlAllFours", "crawl"),
            // (estas tres son del cuerpo vivo: antes estaban en Movements, ahora en Comfy's Animations)
            new Def("comfysanimations", "proceduralWalk", "procedural_walk"),
            new Def("comfysanimations", "heroicStance", "heroic_stance"),
            new Def("comfysanimations", "breathing", "breathing"),
            new Def("comfysanimations", "eatAnimation", "eat"),
            new Def("comfysanimations", "ladderAnimation", "ladder"),
            new Def("comfysanimations", "flightAnimation", "flight"),
            new Def("comfysanimations", "airIdle", "air_idle"),
            new Def("comfysanimations", "wadeAnimation", "wade"),
            new Def("comfysanimations", "turtleSwim", "turtle_swim"),
            new Def("comfysanimations", "bowDraw", "bow_draw"),
            new Def("comfysmovements", "diveRollCamera", "roll_camera"),
            // Combate
            new Def("comfyscombat", "punchyAttacks", "punchy_attacks"),
            new Def("comfyscombat", "punchyAttackPace", "punchy_pace"),
            new Def("comfyscombat", "strikeFullBody", "full_body"),
            new Def("comfyscombat", "shieldPose", "shield"),
            new Def("comfyscombat", "twoHandGrip", "two_hand_grip"),
            new Def("comfyscombat", "bowStance", "bow_stance"),
            new Def("comfyscombat", "swordMiningSwing", "mining"),
            new Def("comfyscombat", "blockPlaceSwing", "block_place"),
            new Def("comfyscombat", "weaponWeight", "weapon_weight"),
            new Def("comfyscombat", "spinCamera", "spin_camera"),
            new Def("comfyscombat", "spinWind", "spin_wind"),
            new Def("comfyscombat", "spinImpactFrame", "spin_impact"),
            new Def("comfyscombat", "mobDuelPoses", "duel_poses"),
            new Def("comfyscombat", "bladeLockSideCamera", "blade_lock_camera"),
            // Cuentos
            new Def("comfystales", "deerStepAnimation", "deer_step"),
            new Def("comfystales", "abilityAnimation", "ability"),
            // Compañera
            new Def("comfyscompanions", "gestureAnimations", "gestures"),
            new Def("comfyscompanions", "gestureUsePal", "gestures_pal"),
            new Def("comfyscompanions", "ashaSitsToRest", "asha_sits"),
            // Monstruos
            new Def("comfysscarymonsters", "zombieShamble", "zombie_shamble"),
            new Def("comfysscarymonsters", "hitReactions", "hit_reactions"),
            new Def("comfysscarymonsters", "deathAnimations", "death_animations"),
            new Def("comfysscarymonsters", "reactionStrength", "reaction_strength"),
            new Def("comfysscarymonsters", "freshAnimationsMode", "fresh_animations"));

    private AnimationCatalog() {
    }

    static List<SettingsScreen.Row> rows() {
        List<SettingsScreen.Row> rows = new ArrayList<>();
        rows.add(new SettingsScreen.Note(Component.translatable("comfyshud.settings.animations_intro")));
        String lastMod = null;
        for (Def def : DEFS) {
            ConfigAccess.Entry entry = ConfigAccess.find(def.modId(), def.path());
            if (entry == null) {
                continue;
            }
            if (!def.modId().equals(lastMod)) {
                lastMod = def.modId();
                rows.add(new SettingsScreen.Header(Component.literal(ConfigAccess.displayName(def.modId()))));
            }
            String labelKey = "comfyshud.settings.anim." + def.key();
            Component label = I18n.exists(labelKey) ? Component.translatable(labelKey) : ConfigAccess.label(entry);
            String description = I18n.exists(labelKey + ".desc") ? I18n.get(labelKey + ".desc") : ConfigAccess.description(entry);
            rows.add(new SettingsScreen.Option(entry, label, description));
        }
        return rows;
    }
}
