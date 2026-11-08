package com.comfyghoster.comfyscombat;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfyscombat-common.toml). También se editan dentro del juego: Mods > Comfy's Combat > Config.
// En multijugador, el daño y el radio los decide el servidor con su propio archivo
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue SPIN_CHARGE_SECONDS = BUILDER
            .comment("Seconds holding the attack button with a sword until the spin attack is ready (the sword sparkles and chimes)")
            .defineInRange("spinChargeSeconds", 1.0, 0.2, 10.0);

    public static final ModConfigSpec.DoubleValue SPIN_RADIUS = BUILDER
            .comment("Radius in blocks of the spin attack")
            .defineInRange("spinRadius", 3.0, 1.0, 10.0);

    public static final ModConfigSpec.DoubleValue SPIN_DAMAGE_MULTIPLIER = BUILDER
            .comment("Damage of the spin attack compared to a normal hit with the same sword (enchantments like Sharpness count)")
            .defineInRange("spinDamageMultiplier", 1.5, 0.1, 10.0);

    public static final ModConfigSpec.BooleanValue GREAT_SPIN = BUILDER
            .comment("Keep charging longer for the great spin: wider and stronger")
            .define("greatSpin", true);

    public static final ModConfigSpec.DoubleValue GREAT_SPIN_CHARGE_SECONDS = BUILDER
            .comment("Seconds of charging (counted from the start, like the normal spin) until the great spin is ready")
            .defineInRange("greatSpinChargeSeconds", 2.5, 0.5, 20.0);

    public static final ModConfigSpec.DoubleValue GREAT_SPIN_RADIUS = BUILDER
            .comment("Radius in blocks of the great spin")
            .defineInRange("greatSpinRadius", 5.0, 1.0, 16.0);

    public static final ModConfigSpec.DoubleValue GREAT_SPIN_DAMAGE_MULTIPLIER = BUILDER
            .comment("Damage of the great spin compared to a normal hit with the same sword")
            .defineInRange("greatSpinDamageMultiplier", 2.0, 0.1, 10.0);

    public static final ModConfigSpec.DoubleValue SPIN_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds after a spin before you can charge another one")
            .defineInRange("spinCooldownSeconds", 1.0, 0.0, 30.0);

    public static final ModConfigSpec.DoubleValue CHARGE_WALK_SPEED = BUILDER
            .comment("Walking speed while charging, compared to normal (0.35 = like drawing a bow). You cannot sprint while charging")
            .defineInRange("chargeWalkSpeed", 0.35, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue EVADE_CHARGE_LOSS = BUILDER
            .comment("You can dash or dodge (Comfy's Movements) while charging the spin / spinning kick without losing the charge, but",
                    "each dash or dodge costs you this fraction of the charge you had built up (0.3 = 30%). 0 = no cost")
            .defineInRange("evadeChargeLoss", 0.3, 0.0, 1.0);

    // ---- Combate a mano (con la mano principal vacía)

    public static final ModConfigSpec.BooleanValue FIST_COMBAT = BUILDER
            .comment("Hand to hand combat with the main hand empty: random punch combos (left click repeatedly) and a boxing guard "
                    + "(hold right click on the ground)")
            .define("fistCombat", true);

    public static final ModConfigSpec.DoubleValue FIST_DAMAGE = BUILDER
            .comment("Damage of a normal punch (a vanilla punch does 1). Strength and other attack bonuses are added")
            .defineInRange("fistDamage", 2.0, 0.5, 20.0);

    public static final ModConfigSpec.DoubleValue LEG_DAMAGE = BUILDER
            .comment("Agile fighting style (the elf from Comfy's Tales) has strong legs: the MAXIMUM base damage of its legs (spin "
                    + "sweep finisher, dropkick, spinning kick). Other hits do a fraction of it: front kick 78%, low sweep 67%, "
                    + "roundhouse 89%, backflip kick 78% per impact, air stomp 89%. Strength etc. is added afterwards. A stone "
                    + "sword does 5. Set it to 0.5 to disable (the normal damages apply)")
            .defineInRange("legDamage", 4.5, 0.5, 40.0);

    public static final ModConfigSpec.DoubleValue FINISHER_DAMAGE = BUILDER
            .comment("Damage of the last hit of a combo (hook, uppercut, double palm)")
            .defineInRange("finisherDamage", 4.0, 0.5, 40.0);

    public static final ModConfigSpec.DoubleValue KICK_DAMAGE = BUILDER
            .comment("Damage of the rising kick that ends the taijutsu combo")
            .defineInRange("kickDamage", 3.0, 0.5, 40.0);

    public static final ModConfigSpec.DoubleValue KICK_LAUNCH = BUILDER
            .comment("How strongly the rising kick throws enemies into the air (0.8 = about 3-4 blocks high)")
            .defineInRange("kickLaunch", 0.8, 0.0, 2.5);

    // Nombre nuevo de la opción (antes "fistReach", con 3 por defecto): así los archivos viejos toman el valor nuevo
    public static final ModConfigSpec.DoubleValue FIST_REACH = BUILDER
            .comment("Reach of punches and kicks, in blocks (a vanilla hit reaches 3)")
            .defineInRange("punchReach", 2.2, 1.0, 6.0);

    public static final ModConfigSpec.DoubleValue STUN_SECONDS = BUILDER
            .comment("Seconds a punch stuns the enemy (it cannot move or attack). Bosses are never stunned")
            .defineInRange("stunSeconds", 0.4, 0.0, 5.0);

    public static final ModConfigSpec.DoubleValue FINISHER_STUN_SECONDS = BUILDER
            .comment("Seconds the last hit of a combo (and a perfect guard) stuns the enemy")
            .defineInRange("finisherStunSeconds", 0.8, 0.0, 10.0);

    public static final ModConfigSpec.DoubleValue COMBO_WINDOW_SECONDS = BUILDER
            .comment("Seconds you have after a hit to click again and continue the combo")
            .defineInRange("comboWindowSeconds", 0.6, 0.1, 3.0);

    public static final ModConfigSpec.DoubleValue GUARD_DAMAGE_REDUCTION = BUILDER
            .comment("Damage blocked by the boxing guard from hits coming from the front (0.7 = 70% less damage)")
            .defineInRange("guardDamageReduction", 0.7, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue PERFECT_GUARD = BUILDER
            .comment("Perfect guard: raising the guard just before a hit blocks all of it and stuns the attacker")
            .define("perfectGuard", true);

    public static final ModConfigSpec.DoubleValue PERFECT_GUARD_SECONDS = BUILDER
            .comment("How soon after raising the guard a hit counts as a perfect guard, in seconds")
            .defineInRange("perfectGuardSeconds", 0.2, 0.05, 1.0);

    public static final ModConfigSpec.DoubleValue GUARD_WALK_SPEED = BUILDER
            .comment("Walking speed while guarding, compared to normal. You cannot sprint while guarding")
            .defineInRange("guardWalkSpeed", 0.4, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue AIR_SMASH = BUILDER
            .comment("Hitting in the air with your fists, after falling airSmashMinFall blocks or more, does a two-handed hammer "
                    + "smash. Landing it makes you bounce back up and saves you from fall damage until you touch the ground")
            .define("airSmash", true);

    public static final ModConfigSpec.DoubleValue AIR_SMASH_MIN_FALL = BUILDER
            .comment("Blocks you must have been falling for a hit in the air to be the air smash (the only hit that makes you "
                    + "bounce). Below that, a hit in the air is a normal combo hit (a punch) or, for the agile style (the elf), a "
                    + "spinning kick that only hits what is in front. This lets you keep chaining combos instead of bouncing")
            .defineInRange("airSmashMinFall", 5.0, 0.0, 100.0);

    public static final ModConfigSpec.BooleanValue DROPKICK_BOUNCES = BUILDER
            .comment("If true, landing the flying dropkick also makes you bounce (the old behaviour). By default only the air smash "
                    + "bounces. The height is dropkickBounce")
            .define("dropkickBounces", false);

    public static final ModConfigSpec.BooleanValue JUGGLE = BUILDER
            .comment("Air combos (Dragon Ball style): after a hit launches an enemy into the air (uppercut, rising kick, backflip "
                    + "kick, rising slash), every further hit you land on it while it is still airborne pops it up a little again "
                    + "and pushes it away much less, so you can jump after it and keep the combo going")
            .define("juggle", true);

    public static final ModConfigSpec.IntValue JUGGLE_MAX_HITS = BUILDER
            .comment("How many hits in a row can keep a launched enemy in the air. After that it just falls")
            .defineInRange("juggleMaxHits", 6, 1, 50);

    public static final ModConfigSpec.DoubleValue JUGGLE_LIFT = BUILDER
            .comment("Upward speed each air hit gives the enemy (0.3 = it hangs for about a second). It weakens a bit with every hit")
            .defineInRange("juggleLift", 0.3, 0.05, 1.0);

    public static final ModConfigSpec.DoubleValue JUGGLE_SECONDS = BUILDER
            .comment("Seconds after the launch during which the enemy still counts as launched")
            .defineInRange("juggleSeconds", 5.0, 1.0, 20.0);

    public static final ModConfigSpec.DoubleValue JUGGLE_KNOCKBACK = BUILDER
            .comment("Knockback of the hits on a launched enemy compared to normal (so it stays within reach)")
            .defineInRange("juggleKnockback", 0.3, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue JUGGLE_CHASE = BUILDER
            .comment("Hitting an airborne enemy while you are in the air holds you up while the hit lasts and pulls you gently "
                    + "toward it, so you can keep up with a launched enemy (you do not fall, and your fall distance resets)")
            .define("juggleChase", true);

    public static final ModConfigSpec.DoubleValue AIR_SMASH_DAMAGE = BUILDER
            .comment("Damage of the air smash before the height bonus")
            .defineInRange("airSmashDamage", 3.0, 0.5, 40.0);

    public static final ModConfigSpec.DoubleValue AIR_SMASH_HEIGHT_BONUS = BUILDER
            .comment("Extra damage of the air smash for each block you were falling")
            .defineInRange("airSmashHeightBonus", 0.5, 0.0, 5.0);

    public static final ModConfigSpec.DoubleValue AIR_SMASH_MAX_BONUS = BUILDER
            .comment("Maximum extra damage the height can add to the air smash")
            .defineInRange("airSmashMaxBonus", 10.0, 0.0, 100.0);

    public static final ModConfigSpec.DoubleValue AIR_SMASH_BOUNCE = BUILDER
            .comment("How high you bounce after landing an air smash (0.5 = about half a jump... a bit more than a block)")
            .defineInRange("airSmashBounce", 0.5, 0.0, 1.5);

    public static final ModConfigSpec.BooleanValue DROPKICK = BUILDER
            .comment("Hitting while sprinting does a flying dropkick with both feet. Landing it makes you bounce up, ready for an air smash")
            .define("dropkick", true);

    public static final ModConfigSpec.DoubleValue DROPKICK_SPRINT_SECONDS = BUILDER
            .comment("Seconds you must keep sprinting before a hit becomes a flying dropkick (a soft chime tells you it is ready). "
                    + "Before that, hitting while sprinting is a normal combo hit")
            .defineInRange("dropkickSprintSeconds", 5.0, 0.0, 60.0);

    public static final ModConfigSpec.DoubleValue DROPKICK_DAMAGE = BUILDER
            .comment("Damage of the flying dropkick")
            .defineInRange("dropkickDamage", 4.0, 0.5, 40.0);

    public static final ModConfigSpec.DoubleValue DROPKICK_BOUNCE = BUILDER
            .comment("How high you bounce after landing a dropkick")
            .defineInRange("dropkickBounce", 0.55, 0.0, 1.5);

    public static final ModConfigSpec.BooleanValue DOOR_KICK = BUILDER
            .comment("The dropkick bursts doors open (the ones that open by hand) and hits whoever stands next to them")
            .define("doorKick", true);

    // ---- Combos de espada

    public static final ModConfigSpec.BooleanValue SWORD_COMBAT = BUILDER
            .comment("Sword combos: with any sword, left click chains random combos (slashes, thrusts, a fencing flurry...). "
                    + "Holding the button still charges the spin attack. Other weapons keep the normal Minecraft attack")
            .define("swordCombat", true);

    public static final ModConfigSpec.DoubleValue SWORD_REACH = BUILDER
            .comment("Reach of sword combo hits, in blocks (a vanilla hit reaches 3). Thrusts reach a bit further")
            .defineInRange("swordReach", 3.0, 1.0, 8.0);

    public static final ModConfigSpec.BooleanValue KICK_SPIN = BUILDER
            .comment("Agile fighting style (the elf from Comfy's Tales): holding the LEFT mouse button with bare hands (or a "
                    + "non-weapon) charges a spinning kick, like the sword spin. It uses the spin's charge times, radius, "
                    + "damage and cooldown. Without Comfy's Tales, or for other races, it does nothing. The boxing guard "
                    + "(right button) still works")
            .define("kickSpin", true);

    public static final ModConfigSpec.DoubleValue SWORD_SWEEP_FORWARD_REACH = BUILDER
            .comment("Sweeping sword slashes (the side-to-side ones): how far they reach straight ahead, in blocks")
            .defineInRange("swordSweepForwardReach", 2.2, 1.0, 8.0);

    public static final ModConfigSpec.DoubleValue SWORD_SWEEP_SIDE_REACH = BUILDER
            .comment("Sweeping sword slashes: how far they reach to the sides, in blocks (the hit area is an ellipse)")
            .defineInRange("swordSweepSideReach", 3.8, 1.0, 8.0);

    public static final ModConfigSpec.DoubleValue SWORD_SWEEP_CONE = BUILDER
            .comment("Sweeping sword slashes: angle covered to each side of where you look, in degrees")
            .defineInRange("swordSweepCone", 125.0, 45.0, 180.0);

    public static final ModConfigSpec.BooleanValue JUMP_STAB = BUILDER
            .comment("Sword jump stab (like Link in Ocarina of Time): jump while sprinting with a sword and left click in the air:",
                    "you grab the sword with both hands and dive forward, almost lying flat, with the sword straight ahead. When",
                    "you land the sword hits the ground in a straight stab that reaches farther than a normal one and hits",
                    "everything in line, and you stay on the floor for a moment (jumpStabRecoverySeconds) from the weight of it")
            .define("jumpStab", true);

    public static final ModConfigSpec.DoubleValue JUMP_STAB_MULTIPLIER = BUILDER
            .comment("Damage of the landing stab, as a multiple of the damage of a full hit with that sword")
            .defineInRange("jumpStabMultiplier", 1.6, 0.1, 10.0);

    public static final ModConfigSpec.DoubleValue JUMP_STAB_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds before you can start another jump stab after landing one")
            .defineInRange("jumpStabCooldownSeconds", 1.2, 0.0, 30.0);

    // (Nombre nuevo, antes "jumpStabLeap" con 0,1: así los archivos viejos toman el valor nuevo)
    public static final ModConfigSpec.DoubleValue JUMP_STAB_IMPULSE = BUILDER
            .comment("Forward push when you throw the sword in the air, so you dive farther (blocks per tick)")
            .defineInRange("jumpStabImpulse", 0.3, 0.0, 0.8);

    public static final ModConfigSpec.DoubleValue JUMP_STAB_LUNGE = BUILDER
            .comment("Forward slide when you land the stab, so it reaches even farther (blocks per tick)")
            .defineInRange("jumpStabLunge", 0.3, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue JUMP_STAB_RECOVERY_SECONDS = BUILDER
            .comment("Seconds you stay on the floor after landing the stab, unable to move, before you can get up and keep running",
                    "(the weight of the blow)")
            .defineInRange("jumpStabRecoverySeconds", 0.6, 0.0, 5.0);

    public static final ModConfigSpec.DoubleValue SWORD_HIT_MULTIPLIER = BUILDER
            .comment("Damage of a normal combo hit compared to a full vanilla hit with the same sword (combo hits come much "
                    + "faster than vanilla ones, so each is weaker). Enchantments like Sharpness count")
            .defineInRange("swordHitMultiplier", 0.6, 0.1, 5.0);

    public static final ModConfigSpec.DoubleValue SWORD_FINISHER_MULTIPLIER = BUILDER
            .comment("Damage of the strong hits that end a combo, compared to a full vanilla hit")
            .defineInRange("swordFinisherMultiplier", 1.3, 0.1, 10.0);

    public static final ModConfigSpec.DoubleValue FENCING_STAB_MULTIPLIER = BUILDER
            .comment("Damage of each of the six stabs of the fencing flurry, compared to a full vanilla hit "
                    + "(the last one deals double)")
            .defineInRange("fencingStabMultiplier", 0.4, 0.05, 5.0);

    public static final ModConfigSpec.DoubleValue SWORD_FINISHER_STUN_SECONDS = BUILDER
            .comment("Seconds the strong hit that ends a sword combo stuns the enemy. Bosses are never stunned")
            .defineInRange("swordFinisherStunSeconds", 0.3, 0.0, 5.0);

    // ---- Escudo: aguanta unos golpes y, al agotarse, empuja a los enemigos

    public static final ModConfigSpec.BooleanValue SHIELD_LIMIT = BUILDER
            .comment("Shields only withstand a few hits: after the last one the character shoves enemies away with the shield "
                    + "(a shield bash) and the shield goes on cooldown")
            .define("shieldLimit", true);

    public static final ModConfigSpec.IntValue SHIELD_BLOCKS = BUILDER
            .comment("How many hits a shield can block before the bash and the cooldown")
            .defineInRange("shieldBlocks", 2, 1, 20);

    public static final ModConfigSpec.DoubleValue SHIELD_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds the shield cannot be raised after the bash")
            .defineInRange("shieldCooldownSeconds", 5.0, 0.5, 60.0);

    public static final ModConfigSpec.DoubleValue SHIELD_RESET_SECONDS = BUILDER
            .comment("Seconds without blocking after which the count of blocked hits starts again from zero")
            .defineInRange("shieldResetSeconds", 8.0, 1.0, 120.0);

    public static final ModConfigSpec.DoubleValue SHIELD_BASH_RADIUS = BUILDER
            .comment("How far in front of you the shield bash reaches, in blocks")
            .defineInRange("shieldBashRadius", 3.5, 1.0, 10.0);

    public static final ModConfigSpec.DoubleValue SHIELD_BASH_KNOCKBACK = BUILDER
            .comment("How strongly the shield bash pushes enemies away (a vanilla knockback enchantment I is about 0.5)")
            .defineInRange("shieldBashKnockback", 1.2, 0.0, 4.0);

    public static final ModConfigSpec.DoubleValue SHIELD_BASH_STUN_SECONDS = BUILDER
            .comment("Seconds the shield bash stuns the enemies it pushes. Bosses are never stunned")
            .defineInRange("shieldBashStunSeconds", 0.5, 0.0, 5.0);

    public static final ModConfigSpec.DoubleValue SHIELD_BASH_DAMAGE = BUILDER
            .comment("Damage of the shield bash (0 = it only pushes)")
            .defineInRange("shieldBashDamage", 0.0, 0.0, 40.0);

    // ---- Modo combate: postura de pelea con pasitos al andar y balanceo al estar quieto

    public static final ModConfigSpec.BooleanValue COMBAT_STANCE = BUILDER
            .comment("Combat mode: after you attack or guard, the character keeps a fighting stance (fists up) and, while "
                    + "it lasts, bounces on its feet when walking and rocks its hips when standing still. Animation only")
            .define("combatStance", true);

    public static final ModConfigSpec.DoubleValue COMBAT_MODE_SECONDS = BUILDER
            .comment("Seconds the combat mode lasts after your last attack or guard")
            .defineInRange("combatModeSeconds", 6.0, 1.0, 60.0);

    // ---- Fijar objetivo (solo una tecla: Tab por defecto)

    public static final ModConfigSpec.BooleanValue LOCK_ON = BUILDER
            .comment("Target lock like Ocarina of Time: one key (Tab by default) locks the nearest enemy and unlocks it. "
                    + "While locked, aiming at another enemy switches the target. Your hits go to the locked enemy")
            .define("lockOn", true);

    public static final ModConfigSpec.DoubleValue LOCK_RANGE = BUILDER
            .comment("How far away an enemy can be locked, in blocks")
            .defineInRange("lockRange", 20.0, 4.0, 64.0);

    public static final ModConfigSpec.BooleanValue LOCK_TURN = BUILDER
            .comment("When you strike with a locked target, the character turns towards it (up to a limit per tick) so the "
                    + "hit lands even if you were not looking exactly at it")
            .define("lockTurn", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    public static int toTicks(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 20.0));
    }

    public static int spinChargeTicks() {
        return toTicks(SPIN_CHARGE_SECONDS.get());
    }

    // El gran giro nunca antes que el normal
    public static int greatSpinChargeTicks() {
        return Math.max(spinChargeTicks() + 1, toTicks(GREAT_SPIN_CHARGE_SECONDS.get()));
    }
}
