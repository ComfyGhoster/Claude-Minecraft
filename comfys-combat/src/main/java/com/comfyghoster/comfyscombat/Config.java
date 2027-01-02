package com.comfyghoster.comfyscombat;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones del mod, en DOS archivos (también se editan dentro del juego: Mods > Comfy's Combat > Config, o los ajustes de Comfy's HUD):
// - config/comfyscombat-client.toml (CLIENT): lo que solo cambia lo que ves y oyes tú (efectos, cámara, animaciones, sangre...) y tu
//   estilo de combate preferido. Cada jugador tiene el suyo
// - config/comfyscombat-server.toml (SERVER): lo que cambia el juego (daños, alcances, tiempos de los combos, qué ataques hay...). Lo
//   decide el servidor y NeoForge se lo manda a cada jugador al entrar, así el cliente y el servidor usan siempre los mismos valores
//   (en un mundo de un jugador es el mismo archivo). Se puede poner uno distinto por mundo en <mundo>/serverconfig/
// Antes todas estaban en config/comfyscombat-common.toml: ConfigMigration copia los valores de ese archivo la primera vez (ver allí)
public class Config {
    private static final ModConfigSpec.Builder CLIENT = new ModConfigSpec.Builder();
    private static final ModConfigSpec.Builder SERVER = new ModConfigSpec.Builder();

    // ======================================================================================================================
    // CLIENTE (config/comfyscombat-client.toml)
    // ======================================================================================================================

    // El estilo de combate a mano que usas si ningún otro mod te asigna uno (Comfy's Tales lo decide según la raza: el elfo es
    // ágil). Tu ordenador se lo cuenta al servidor al entrar y cada vez que lo cambias (ver Styles)
    public static final ModConfigSpec.EnumValue<Strike.Style> FIGHTING_STYLE = CLIENT
            .comment("Your hand to hand fighting style: DEFAULT (punch combos) or AGILE (leg combos: kicks, sweeps and backflip kicks).",
                    "If another mod gives you a style (Comfy's Tales does it by race: elves are agile), that one is used instead")
            .defineEnum("fightingStyle", Strike.Style.DEFAULT);

    // ---- Animaciones del personaje
    public static final ModConfigSpec.BooleanValue STRIKE_FULL_BODY = CLIENT
            .comment("The whole body follows your strikes (hips, legs, head and lean). Off = only the striking arms (or the kicking leg) "
                    + "move, so other mods' walking and body animations keep playing underneath")
            .define("strikeFullBody", true);

    public static final ModConfigSpec.BooleanValue HIT_BOUNCE = CLIENT
            .comment("Bounce: when a hit lands, the body and arms recoil a little and settle back with a soft spring")
            .define("hitBounce", true);

    public static final ModConfigSpec.BooleanValue SHIELD_POSE = CLIENT
            .comment("Custom pose while blocking with a shield (wide stance, trembling arm). Off = Minecraft's (or another mod's) pose")
            .define("shieldPose", true);

    // Las herramientas a DOS MANOS al usarlas (picar, cavar, golpear): la otra mano agarra el mango durante todo el golpe (TwoHandGrip)
    public static final ModConfigSpec.BooleanValue TWO_HAND_GRIP = CLIENT
            .comment("Two-handed tools: while you swing an axe, pickaxe, shovel or hoe (mining or fighting) with the other hand empty, that "
                    + "hand follows the handle during the whole swing, in third and first person")
            .define("twoHandGrip", true);

    public static final ModConfigSpec.BooleanValue PARRY_CUE_SOUND = CLIENT
            .comment("The clink that sounds with the parry cue flash (parryCue)")
            .define("parryCueSound", true);

    public static final ModConfigSpec.BooleanValue MOB_DUEL_POSES = CLIENT
            .comment("Duelist zombies are drawn punching, guarding and dodging like a player. Off = they keep their normal (or Fresh "
                    + "Animations) look; the fighting itself does not change")
            .define("mobDuelPoses", true);

    public static final ModConfigSpec.BooleanValue PUNCHY_ATTACKS = CLIENT
            .comment("With Punchy Moves installed: your basic punches and sword slashes use Punchy Moves' attack animations (this mod keeps "
                    + "the trails, hits and hit pause, and still animates kicks and special moves, which Punchy does not have). The combat "
                    + "stance is skipped too, so Punchy's walking keeps playing. Off = this mod's own strike animations")
            .define("punchyAttacks", true);

    public static final ModConfigSpec.DoubleValue PUNCHY_ATTACK_PACE = CLIENT
            .comment("With punchyAttacks: how much of Punchy's attack animation plays before your next punch or slash of a combo can start "
                    + "(0.65 = the swing finishes and the next one starts during its return; 1 = the whole animation; lower = faster "
                    + "combos, but the animation gets cut)")
            .defineInRange("punchyAttackPace", 0.65, 0.3, 1.0);

    // ---- Fijar objetivo (solo una tecla: Tab por defecto)
    public static final ModConfigSpec.BooleanValue LOCK_ON = CLIENT
            .comment("Target lock: one key (Tab by default) locks the nearest enemy and unlocks it. "
                    + "While locked, aiming at another enemy switches the target. Your hits go to the locked enemy")
            .define("lockOn", true);

    public static final ModConfigSpec.DoubleValue LOCK_RANGE = CLIENT
            .comment("How far away an enemy can be locked, in blocks")
            .defineInRange("lockRange", 20.0, 4.0, 64.0);

    public static final ModConfigSpec.BooleanValue LOCK_TURN = CLIENT
            .comment("When you strike with a locked target, the character turns towards it (up to a limit per tick) so the "
                    + "hit lands even if you were not looking exactly at it")
            .define("lockTurn", true);

    // El modo Focus (LockOn): la cámara sigue al enemigo fijado, y un giro rápido de la cámara a un lado salta al siguiente de ese lado
    public static final ModConfigSpec.BooleanValue LOCK_CAMERA = CLIENT
            .comment("Focus mode: while a target is locked, the camera smoothly follows it. Flick the camera to a side to jump to the next "
                    + "enemy on that side, or look at another enemy to lock it")
            .define("lockCamera", true);

    public static final ModConfigSpec.DoubleValue LOCK_CAMERA_STRENGTH = CLIENT
            .comment("How strongly the camera follows the locked target (0 = it does not follow, 1 = normal, 2 = very strong)")
            .defineInRange("lockCameraStrength", 1.0, 0.0, 3.0);

    // ---- Sensación de golpe y ayudas para ver el alcance
    public static final ModConfigSpec.BooleanValue REACH_OUTLINE = CLIENT
            .comment("White outline on the enemies your next hit can reach (only you see it). While a spin attack is ready, on the "
                    + "enemies the spin would hit")
            .define("reachOutline", true);

    public static final ModConfigSpec.BooleanValue OUTLINE_ALL_CREATURES = CLIENT
            .comment("Outline every creature in reach, not only monsters, angry mobs, players you can hurt, your locked target and "
                    + "what you have just hit")
            .define("outlineAllCreatures", false);

    public static final ModConfigSpec.DoubleValue CAMERA_SHAKE = CLIENT
            .comment("How much the camera shakes when your hits land (0 = never)")
            .defineInRange("cameraShake", 0.8, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue TUMBLE_CAMERA = CLIENT
            .comment("When you are knocked down the camera falls with you: it drops to the ground and looks up at the sky until you get up")
            .define("tumbleCamera", true);

    public static final ModConfigSpec.BooleanValue IMPACT_FLASH = CLIENT
            .comment("A small flash of light where your hits land")
            .define("impactFlash", true);

    // (Las opciones de primera persona, firstPersonAnimations y firstPersonYieldToPunchy, están ahora en Comfy's Core:
    // config/comfyscore-client.toml. Core copió los valores que había aquí la primera vez que arrancó)
    public static final ModConfigSpec.DoubleValue HIT_IMPACT_FRAME = CLIENT
            .comment("Impact frame on every hit you land: impact lines, a white flash and, on strong or critical hits, a split-second "
                    + "negative frame. 1 = normal, 2 = stronger, 0 = off")
            .defineInRange("hitImpactFrame", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue SPIN_IMPACT_FRAME = CLIENT
            .comment("Spin attack: on each enemy it hits, a white flash and impact lines on your screen (a dramatic impact frame)")
            .define("spinImpactFrame", true);

    public static final ModConfigSpec.BooleanValue SPIN_WIND = CLIENT
            .comment("Spin attack: wind streaks swirling with the weapon, air rings on the ground, low mist and tiny round sparks "
                    + "flying off the weapon's circle (blue-white on the spin, golden on the great spin)")
            .define("spinWind", true);

    public static final ModConfigSpec.DoubleValue SWORD_FOV = CLIENT
            .comment("How much wider your field of view gets while holding a sword (0.06 = 6% wider, 0 = off). It eases in and out "
                    + "like the sprint FOV and follows Minecraft's 'FOV Effects' accessibility setting")
            .defineInRange("swordFov", 0.06, 0.0, 0.3);

    public static final ModConfigSpec.BooleanValue SPIN_CAMERA = CLIENT
            .comment("In first person, the camera turns all the way around with your spin attacks, at the same speed as the spin, and leans with your body")
            .define("spinCamera", true);

    public static final ModConfigSpec.BooleanValue CHARGE_AURA = CLIENT
            .comment("While charging the spin attack, an aura of wind trails swirls around the character: pale "
                    + "while charging, blue when the spin is ready and golden when the great spin is ready")
            .define("chargeAura", true);

    public static final ModConfigSpec.BooleanValue CHARGE_SOUND = CLIENT
            .comment("A rising charge-up sound while charging the spin attack and while drawing a bow (the 'ready' chime is separate)")
            .define("chargeSound", true);

    public static final ModConfigSpec.BooleanValue BLOOD = CLIENT
            .comment("Blood: hitting creatures makes small pixelated squares of blood (like the block particles of Minecraft). The colour depends on the creature: red for most, grey for skeletons, green for spiders, purple for endermen... Client side")
            .define("blood", true);

    public static final ModConfigSpec.BooleanValue GORE = CLIENT
            .comment("Gore: creatures burst into a cloud of blood when they die (and their body disappears in it). Players do not burst. Needs blood")
            .define("gore", true);

    public static final ModConfigSpec.BooleanValue BLEEDING = CLIENT
            .comment("Badly wounded creatures (under 35% health) drip blood. Needs blood")
            .define("bleeding", true);

    public static final ModConfigSpec.DoubleValue BLOOD_AMOUNT = CLIENT
            .comment("How much blood: 1.0 = normal, lower = fewer particles (for weak computers), higher = a lot")
            .defineInRange("bloodAmount", 1.0, 0.1, 3.0);

    public static final ModConfigSpec.BooleanValue SWORD_MINING_SWING = CLIENT
            .comment("Breaking blocks with a sword (quick cuts, or poking with the tip at blocks a sword is not for) or with bare hands (punches) plays its own animation (third person, other players and first person)")
            .define("swordMiningSwing", true);

    public static final ModConfigSpec.BooleanValue PICKAXE_SWING = CLIENT
            .comment("Mining with a pickaxe, axe, shovel, hoe or any other item plays its own swing, two-handed or one-handed if the other hand holds something, in time with the block breaking (third person, other players and first person)")
            .define("pickaxeSwing", true);

    public static final ModConfigSpec.BooleanValue TOOL_MISUSE_SWING = CLIENT
            .comment("Using a tool on a block it is not made for (a pickaxe on dirt, a shovel or axe on stone...) plays a clumsy variant: it gets stuck, bounces or shakes")
            .define("toolMisuseSwing", true);

    public static final ModConfigSpec.BooleanValue TOOL_USE_SWING = CLIENT
            .comment("Tilling with a hoe, making a path with a shovel and stripping a log with an axe play their own motion")
            .define("toolUseSwing", true);

    public static final ModConfigSpec.BooleanValue BLOCK_PLACE_SWING = CLIENT
            .comment("Placing a block plays its own motion: the arm reaches out and presses it into place (third person, other players and first person)")
            .define("blockPlaceSwing", true);

    public static final ModConfigSpec.DoubleValue TRAIL_OPACITY = CLIENT
            .comment("How visible the attack trails are (they show how far each attack reaches). 0 = hidden")
            .defineInRange("trailOpacity", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue TRAIL_LIGHTING = CLIENT
            .comment("The attack trails take the light around the fighter: darker at night, in caves and in the shade (trees, roofs, clouds)")
            .define("trailLighting", true);

    public static final ModConfigSpec.BooleanValue BLOCKED_TEXT = CLIENT
            .comment("Show a floating 'Blocked!' in the air when someone stops a bladed weapon with their fists (a little damage gets through)")
            .define("blockedText", true);

    public static final ModConfigSpec.BooleanValue FLOWING_FISTS = CLIENT
            .comment("Bare-handed fighting without the guard uses the flowing style: palms, full-body spins and high kicks. Boxing stays for the guard "
                    + "(right mouse button). Off = boxing also without the guard, as before")
            .define("flowingFists", true);

    public static final ModConfigSpec.BooleanValue CROSSBOW_STANCE = CLIENT
            .comment("Holding a crossbow (loaded or not) the character takes a shooter stance: both arms holding it, torso turned, knees bent,",
                    "and the torso and feet move when walking")
            .define("crossbowStance", true);

    public static final ModConfigSpec.BooleanValue SWORD_STANCE = CLIENT
            .comment("Holding a sword: standing still, the character holds it with both hands pointing forward; moving (or with something in the",
                    "other hand), with one hand pointing to the side. Seen in third person, by other players and in first person")
            .define("swordStance", true);

    public static final ModConfigSpec.BooleanValue BOW_STANCE = CLIENT
            .comment("Holding a bow without drawing it: standing still, the bow low and upright beside the leg, the other hand near the hip and a",
                    "relaxed archer guard; walking, only the bow arm. Seen in third person, by other players and in first person")
            .define("bowStance", true);

    // Con AfterSwing (otro mod, de estelas) instalado: quién dibuja la estela de las espadas
    public enum AfterSwingTrails {
        // Las de AfterSwing siguen a la espada animada; las nuestras de espada se apagan (las de puños, piernas y viento siguen)
        AUTO,
        // Solo las nuestras (AfterSwing no se entera de nuestros golpes)
        OURS,
        // Las dos a la vez
        BOTH
    }

    public static final ModConfigSpec.EnumValue<AfterSwingTrails> AFTERSWING_TRAILS = CLIENT
            .comment("With the AfterSwing mod installed: AUTO = its trails follow our animated sword (and our sword trails are hidden), OURS = only",
                    "our trails (AfterSwing is not told about our attacks), BOTH = both trails. Without AfterSwing it does nothing")
            .defineEnum("afterSwingTrails", AfterSwingTrails.AUTO);

    public static final ModConfigSpec.BooleanValue AIR_BOW_IMPACT_FRAME = CLIENT
            .comment("Shooting in the air shows an anime-like impact frame: the screen flashes in negative with speed lines, then white")
            .define("airBowImpactFrame", true);

    // ---- Esgrima (2026-12-25): la cámara de perfil del forcejeo 1 contra 1 y el indicador de la guardia del rival
    public static final ModConfigSpec.BooleanValue BLADE_LOCK_SIDE_CAMERA = CLIENT
            .comment("During a 1 vs 1 blade struggle the camera moves to a side view (both fighters in profile, with thin cinematic bars), "
                    + "also from first person; it goes back to your camera when it ends. Off = your normal camera")
            .define("bladeLockSideCamera", true);

    public static final ModConfigSpec.BooleanValue FENCING_GUARD_INDICATOR = CLIENT
            .comment("A small grey shield above the crosshair shows how much guard an armed rival has left while your blows clash with its blade "
                    + "(it cracks as it wears down, pulses when it is about to break and splits with a red blink when it breaks)")
            .define("fencingGuardIndicator", true);

    public static final ModConfigSpec.BooleanValue PARRY_CHARGES_HUD = CLIENT
            .comment("Shows your parry charges under the crosshair: a small grey shield that fills up from the bottom, like the dash cooldown (only while "
                    + "they recharge; it fades away when they are full)")
            .define("parryChargesHud", true);

    // ---- Mazo (2026-12-26): el rastro de luz del mazo lanzado (para encontrarlo)
    public static final ModConfigSpec.BooleanValue MACE_TRAIL = CLIENT
            .comment("A thrown mace leaves a trail of light while it flies and bounces, a soft beacon of light over it while it waits on the "
                    + "ground, and a faint path of glowing motes from where you threw it, so you can find it (also at night). Other players' "
                    + "maces show it very faintly")
            .define("maceTrail", true);

    public static final ModConfigSpec.DoubleValue MACE_TRAIL_INTENSITY = CLIENT
            .comment("How bright the thrown mace's trail, beacon and light are (0 = hidden)")
            .defineInRange("maceTrailIntensity", 1.0, 0.0, 2.0);

    static final ModConfigSpec CLIENT_SPEC = CLIENT.build();

    // ======================================================================================================================
    // SERVIDOR (config/comfyscombat-server.toml): se sincroniza con los jugadores
    // ======================================================================================================================

    public static final ServerValue<Double> SPIN_CHARGE_SECONDS = server(SERVER
            .comment("Seconds holding the attack button with a sword until the spin attack is ready (the sword sparkles and chimes)")
            .defineInRange("spinChargeSeconds", 1.0, 0.2, 10.0));

    public static final ServerValue<Double> SPIN_RADIUS = server(SERVER
            .comment("Radius in blocks of the spin attack")
            .defineInRange("spinRadius", 3.0, 1.0, 10.0));

    public static final ServerValue<Double> SPIN_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of the spin attack compared to a normal hit with the same sword (enchantments like Sharpness count)")
            .defineInRange("spinDamageMultiplier", 1.5, 0.1, 10.0));

    public static final ServerValue<Boolean> GREAT_SPIN = server(SERVER
            .comment("Keep charging longer for the great spin: wider and stronger")
            .define("greatSpin", true));

    public static final ServerValue<Double> GREAT_SPIN_CHARGE_SECONDS = server(SERVER
            .comment("Seconds of charging (counted from the start, like the normal spin) until the great spin is ready")
            .defineInRange("greatSpinChargeSeconds", 2.5, 0.5, 20.0));

    public static final ServerValue<Double> GREAT_SPIN_RADIUS = server(SERVER
            .comment("Radius in blocks of the great spin")
            .defineInRange("greatSpinRadius", 5.0, 1.0, 16.0));

    public static final ServerValue<Double> GREAT_SPIN_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of the great spin compared to a normal hit with the same sword")
            .defineInRange("greatSpinDamageMultiplier", 2.0, 0.1, 10.0));

    public static final ServerValue<Double> SPIN_COOLDOWN_SECONDS = server(SERVER
            .comment("Seconds after a spin before you can charge another one")
            .defineInRange("spinCooldownSeconds", 1.0, 0.0, 30.0));

    public static final ServerValue<Double> CHARGE_WALK_SPEED = server(SERVER
            .comment("Walking speed while charging, compared to normal (0.35 = like drawing a bow). It does not slow down running "
                    + "(see chargeRun)")
            .defineInRange("chargeWalkSpeed", 0.35, 0.0, 1.0));

    public static final ServerValue<Boolean> CHARGE_RUN = server(SERVER
            .comment("You can sprint while charging the spin or great spin (at normal running speed). Off: charging always makes you walk slowly")
            .define("chargeRun", true));

    // Pelear con hambre (ver Hunger y client.HungerHand)
    public static final ServerValue<Boolean> HUNGRY_ATTACKS = server(SERVER
            .comment("With 3 drumsticks of food or less, melee attacks deal less damage and are done with a single arm: the other hand stays on "
                    + "the belly")
            .define("hungryAttacks", true));

    public static final ServerValue<Double> HUNGRY_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Melee damage multiplier while hungry (0.65 = 35% less damage)")
            .defineInRange("hungryDamageMultiplier", 0.65, 0.05, 1.0));

    // El tajazo a la carrera: soltar el giro con espada mientras se corre (ver RunSlash)
    public static final ServerValue<Boolean> RUN_SLASH = server(SERVER
            .comment("Releasing the charged spin (or great spin) with a sword while sprinting unleashes one huge slash straight ahead instead "
                    + "of the spin. It hits everything in front of you once, further and harder than the spin. Looking up still does the rising "
                    + "flurry. Needs chargeRun")
            .define("runSlash", true));

    public static final ServerValue<Double> RUN_SLASH_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of the running slash compared to the spin (or great spin) it replaces")
            .defineInRange("runSlashDamageMultiplier", 1.3, 0.05, 5.0));

    public static final ServerValue<Double> EVADE_CHARGE_LOSS = server(SERVER
            .comment("You can dash or dodge (Comfy's Movements) while charging the spin / spinning kick without losing the charge, but",
                    "each dash or dodge costs you this fraction of the charge you had built up (0.3 = 30%). 0 = no cost")
            .defineInRange("evadeChargeLoss", 0.3, 0.0, 1.0));

    public static final ServerValue<Boolean> WEAPON_WEIGHT = server(SERVER
            .comment("Heavier weapons spin slower: the spin (animation, trail, camera and the moment each enemy is hit) takes longer",
                    "the slower the weapon attacks. A normal sword is the reference; heavy modded swords spin up to twice as slow")
            .define("weaponWeight", true));

    // ---- Combate a mano (con la mano principal vacía)
    public static final ServerValue<Boolean> FIST_COMBAT = server(SERVER
            .comment("Hand to hand combat with the main hand empty: random punch combos (left click repeatedly) and a boxing guard "
                    + "(hold right click on the ground)")
            .define("fistCombat", true));

    public static final ServerValue<Double> FIST_DAMAGE = server(SERVER
            .comment("Damage of a normal punch (a vanilla punch does 1). Strength and other attack bonuses are added")
            .defineInRange("fistDamage", 2.0, 0.5, 20.0));

    public static final ServerValue<Double> LEG_DAMAGE = server(SERVER
            .comment("Agile fighting style (the elf from Comfy's Tales) has strong legs: the MAXIMUM base damage of its legs (spin "
                    + "sweep finisher, dropkick, spinning kick). Other hits do a fraction of it: front kick 78%, low sweep 67%, "
                    + "roundhouse 89%, backflip kick 78% per impact, air stomp 89%. Strength etc. is added afterwards. A stone "
                    + "sword does 5. Set it to 0.5 to disable (the normal damages apply)")
            .defineInRange("legDamage", 4.5, 0.5, 40.0));

    public static final ServerValue<Double> FINISHER_DAMAGE = server(SERVER
            .comment("Damage of the last hit of a combo (hook, uppercut, double palm)")
            .defineInRange("finisherDamage", 4.0, 0.5, 40.0));

    public static final ServerValue<Double> KICK_DAMAGE = server(SERVER
            .comment("Damage of the rising kick that ends the taijutsu combo")
            .defineInRange("kickDamage", 3.0, 0.5, 40.0));

    public static final ServerValue<Double> KICK_LAUNCH = server(SERVER
            .comment("How strongly the rising kick throws enemies into the air (0.8 = about 3-4 blocks high)")
            .defineInRange("kickLaunch", 0.8, 0.0, 2.5));

    // Nombre nuevo de la opción (antes "fistReach", con 3 por defecto): así los archivos viejos toman el valor nuevo
    public static final ServerValue<Double> FIST_REACH = server(SERVER
            .comment("Reach of punches and kicks, in blocks (a vanilla hit reaches 3)")
            .defineInRange("punchReach", 2.2, 1.0, 6.0));

    public static final ServerValue<Double> COMBO_WINDOW_SECONDS = server(SERVER
            .comment("Seconds you have after a hit to click again and continue the combo")
            .defineInRange("comboWindowSeconds", 0.6, 0.1, 3.0));

    public static final ServerValue<Integer> GUARD_BLOCKS = server(SERVER
            .comment("Hits the guard with the fists blocks completely (like a shield). The next one breaks it: you take guardBreakDamage of it "
                    + "and push nearby enemies away")
            .defineInRange("guardBlocks", 1, 1, 20));

    public static final ServerValue<Integer> SWORD_GUARD_BLOCKS = server(SERVER
            .comment("The same when guarding with a sword: hits it blocks completely before the one that breaks it")
            .defineInRange("swordGuardBlocks", 1, 1, 20));

    public static final ServerValue<Double> GUARD_BREAK_DAMAGE = server(SERVER
            .comment("Fraction of the damage you take when the arm guard gives way (0.7 = 70%)")
            .defineInRange("guardBreakDamage", 0.7, 0.0, 1.0));

    public static final ServerValue<Double> FIST_GUARD_BLADE_DAMAGE = server(SERVER
            .comment("Guarding a bladed weapon (sword, axe, pickaxe, hoe) with your bare fists: fraction of the damage that still gets through (0 = none)")
            .defineInRange("fistGuardBladeDamage", 0.25, 0.0, 1.0));

    public static final ServerValue<Double> FIST_PARRY_BLADE_DAMAGE = server(SERVER
            .comment("The same when you PARRY the bladed weapon with your fists (good or perfect parry)")
            .defineInRange("fistParryBladeDamage", 0.1, 0.0, 1.0));

    public static final ServerValue<Double> HEAVY_MOVE_DAMAGE_REDUCTION = server(SERVER
            .comment("Damage you do not take while doing a heavy move that leaves you open (slide kick, dropkick, dive kick, dash slash, plunge): 0.6 = 60% less")
            .defineInRange("heavyMoveDamageReduction", 0.6, 0.0, 1.0));

    public static final ServerValue<Boolean> PERFECT_GUARD = server(SERVER
            .comment("Perfect guard: raising the guard just before a hit blocks all of it and stuns the attacker")
            .define("perfectGuard", true));

    public static final ServerValue<Double> PERFECT_GUARD_SECONDS = server(SERVER
            .comment("The whole parry window: how soon after raising the guard a hit counts as a parry (no damage, the attacker is "
                    + "staggered), in seconds. Its first perfectParryTicks are a PERFECT parry; the rest, a GOOD parry")
            .defineInRange("perfectGuardWindow", 0.4, 0.05, 1.0));

    public static final ServerValue<Double> GUARD_WALK_SPEED = server(SERVER
            .comment("Walking speed while guarding, compared to normal. You cannot sprint while guarding")
            .defineInRange("guardWalkSpeed", 0.4, 0.0, 1.0));

    public static final ServerValue<Boolean> AIR_SMASH = server(SERVER
            .comment("Hitting in the air with your fists, after falling airSmashMinFall blocks or more, does a two-handed hammer "
                    + "smash. Landing it makes you bounce back up and saves you from fall damage until you touch the ground")
            .define("airSmash", true));

    public static final ServerValue<Double> AIR_SMASH_MIN_FALL = server(SERVER
            .comment("Blocks you must have been falling for a hit in the air to be the air smash (the only hit that makes you "
                    + "bounce). Below that, a hit in the air is a normal combo hit (a punch) or, for the agile style (the elf), a "
                    + "spinning kick that only hits what is in front. This lets you keep chaining combos instead of bouncing")
            .defineInRange("airSmashMinFall", 5.0, 0.0, 100.0));

    public static final ServerValue<Boolean> DROPKICK_BOUNCES = server(SERVER
            .comment("If true, landing the flying dropkick also makes you bounce (the old behaviour). By default only the air smash "
                    + "bounces. The height is dropkickBounce")
            .define("dropkickBounces", false));

    public static final ServerValue<Boolean> JUGGLE = server(SERVER
            .comment("Air combos: after a hit launches an enemy into the air (uppercut, rising kick, backflip "
                    + "kick, rising slash), every further hit you land on it while it is still airborne pops it up a little again "
                    + "and pushes it away much less, so you can jump after it and keep the combo going")
            .define("juggle", true));

    public static final ServerValue<Integer> JUGGLE_MAX_HITS = server(SERVER
            .comment("How many hits in a row can keep a launched enemy in the air. After that it just falls")
            .defineInRange("juggleMaxHits", 6, 1, 50));

    public static final ServerValue<Double> JUGGLE_LIFT = server(SERVER
            .comment("Upward speed each air hit gives the enemy (0.3 = it hangs for about a second). It weakens a bit with every hit")
            .defineInRange("juggleLift", 0.3, 0.05, 1.0));

    public static final ServerValue<Double> JUGGLE_SECONDS = server(SERVER
            .comment("Seconds after the launch during which the enemy still counts as launched")
            .defineInRange("juggleSeconds", 5.0, 1.0, 20.0));

    public static final ServerValue<Double> JUGGLE_KNOCKBACK = server(SERVER
            .comment("Knockback of the hits on a launched enemy compared to normal (so it stays within reach)")
            .defineInRange("juggleKnockback", 0.3, 0.0, 1.0));

    public static final ServerValue<Boolean> JUGGLE_CHASE = server(SERVER
            .comment("Hitting an airborne enemy while you are in the air holds you up while the hit lasts and pulls you gently "
                    + "toward it, so you can keep up with a launched enemy (you do not fall, and your fall distance resets)")
            .define("juggleChase", true));

    public static final ServerValue<Boolean> AIR_COMBOS = server(SERVER
            .comment("The last hit of a combo depends on where you look: up sends the enemy high into the air (click again to leap after it and "
                    + "fight it up there, both of you floating); in the air, up sends it even higher and down smashes it into the ground")
            .define("airCombos", true));

    public static final ServerValue<Double> AIR_LAUNCH_SPEED = server(SERVER
            .comment("How fast the finisher of looking up sends the enemy up (0.85 = about 4 blocks high)")
            .defineInRange("airLaunchSpeed", 0.85, 0.3, 2.0));

    public static final ServerValue<Integer> AIR_COMBO_MAX_LAUNCHES = server(SERVER
            .comment("How many times in a row the same enemy can be sent up before it touches the ground")
            .defineInRange("airComboMaxLaunches", 4, 1, 50));

    public static final ServerValue<Double> AIR_SLAM_DAMAGE = server(SERVER
            .comment("Extra damage when an enemy smashed down from the air hits the ground")
            .defineInRange("airSlamDamage", 4.0, 0.0, 40.0));

    public static final ServerValue<Double> AIR_SMASH_DAMAGE = server(SERVER
            .comment("Damage of the air smash before the height bonus")
            .defineInRange("airSmashDamage", 3.0, 0.5, 40.0));

    public static final ServerValue<Double> AIR_SMASH_HEIGHT_BONUS = server(SERVER
            .comment("Extra damage of the air smash for each block you were falling")
            .defineInRange("airSmashHeightBonus", 0.5, 0.0, 5.0));

    public static final ServerValue<Double> AIR_SMASH_MAX_BONUS = server(SERVER
            .comment("Maximum extra damage the height can add to the air smash")
            .defineInRange("airSmashMaxBonus", 10.0, 0.0, 100.0));

    public static final ServerValue<Double> AIR_SMASH_BOUNCE = server(SERVER
            .comment("How high you bounce after landing an air smash (0.5 = about half a jump... a bit more than a block)")
            .defineInRange("airSmashBounce", 0.3, 0.0, 1.5));

    public static final ServerValue<Boolean> DROPKICK = server(SERVER
            .comment("Hitting while sprinting does a flying dropkick with both feet. Landing it makes you bounce up, ready for an air smash")
            .define("dropkick", true));

    // Las tres acciones tras correr un rato (patada voladora a mano; barrido con dash y estocada del salto con espada) usan el
    // MISMO tiempo y el mismo aviso (antes cada una tenía el suyo: dropkickSprintSeconds, dashSlashSprintSeconds y
    // jumpStabSprintSeconds, opciones que ya no existen)
    public static final ServerValue<Double> SPRINT_ATTACK_SECONDS = server(SERVER
            .comment("Seconds you must keep sprinting before the running attacks are ready: the flying dropkick (fists), the dash "
                    + "slash and the jump stab (sword). The same soft chime tells you they are ready. Before that, hitting while "
                    + "sprinting is a normal hit")
            .defineInRange("sprintAttackSeconds", 3.0, 0.0, 60.0));

    public static final ServerValue<Double> DROPKICK_DAMAGE = server(SERVER
            .comment("Damage of the flying dropkick")
            .defineInRange("dropkickDamage", 4.0, 0.5, 40.0));

    public static final ServerValue<Double> HAMMER_BOUNCE = server(SERVER
            .comment("Hammer attacks (hammer kick, hammer fist in the air): how much of the normal bounce you get after landing them "
                    + "(0.45 = less than half; 1 = the old bounce, 0 = no bounce)")
            .defineInRange("hammerBounce", 0.45, 0.0, 1.0));

    public static final ServerValue<Double> DROPKICK_BOUNCE = server(SERVER
            .comment("How high you bounce after landing a dropkick")
            .defineInRange("dropkickBounce", 0.55, 0.0, 1.5));

    public static final ServerValue<Boolean> DOOR_KICK = server(SERVER
            .comment("The dropkick bursts doors open (the ones that open by hand) and hits whoever stands next to them")
            .define("doorKick", true));

    // ---- Combos de espada
    public static final ServerValue<Boolean> SWORD_COMBAT = server(SERVER
            .comment("Sword combos: with any sword, left click chains random combos (slashes, thrusts, a fencing flurry...). "
                    + "Holding the button still charges the spin attack. Other weapons keep the normal Minecraft attack")
            .define("swordCombat", true));

    // El combate con HACHA: combos propios, más lentos y más fuertes que los de espada (Strike: AXE_*)
    public static final ServerValue<Boolean> AXE_COMBAT = server(SERVER
            .comment("Axe combos: with any axe, left click chains its own combos, slower and stronger than the sword ones (heavy swings, "
                    + "overhead chops, a whirlwind, a ground smash...). Some axe hits break the enemy guard")
            .define("axeCombat", true));

    public static final ServerValue<Double> AXE_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Extra damage of the axe combo hits, on top of the sword combo damage (axes already hit harder than swords)")
            .defineInRange("axeDamageMultiplier", 1.1, 0.1, 10.0));

    // El combate con PICO, PALA y AZADA: combos propios (Strike: PICK_*, SHOVEL_*, HOE_*). Siguen picando, cavando y arando como siempre: el
    // combo solo sale al golpear a un ser vivo o al aire (igual que el hacha)
    public static final ServerValue<Boolean> TOOL_COMBAT = server(SERVER
            .comment("Pickaxe, shovel and hoe combos: left click on an enemy (or the air) chains each tool's own combos (pickaxe pecks and an "
                    + "impale, shovel slaps and a dirt-throwing scoop, scythe-like hoe cuts that hook enemies in). Mining, digging and tilling "
                    + "work as always")
            .define("toolCombat", true));

    public static final ServerValue<Double> TOOL_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of the pickaxe, shovel and hoe combo hits, as a fraction of a sword combo hit with the same attack damage "
                    + "(tools already hit softer than swords and axes)")
            .defineInRange("toolDamageMultiplier", 0.9, 0.1, 5.0));

    // Golpear con el LIBRO del Atlas (Comfy's Atlas)
    public static final ServerValue<Boolean> BOOK_COMBAT = server(SERVER
            .comment("Hit with the Atlas (Comfy's Atlas) in hand: it snaps shut, hits with its edge and covers, and opens again. Once in a while the last hit throws it")
            .define("bookCombat", true));

    public static final ServerValue<Double> BOOK_THROW_CHANCE = server(SERVER
            .comment("How often a book combo ends throwing the book at the enemy; it stays on the ground until you pick it up (0 = never)")
            .defineInRange("bookThrowChance", 0.06, 0.0, 1.0));

    // Golpear con el ESCUDO EN LA MANO PRINCIPAL: empujón de canto, revés y el remate de "la puerta" (Strike: SHIELD_EDGE...SHIELD_DOOR)
    public static final ServerValue<Boolean> SHIELD_BASH_COMBOS = server(SERVER
            .comment("Shield bash combos: with a shield in the MAIN hand, left click chains an edge shove, a backhand with the rim and the "
                    + "\"door\" finisher (you lift the shield over your head with both hands and smash it on the enemy's head: it splinters, "
                    + "slows and dizzies them). Blocking with right click works as always")
            .define("shieldBashCombos", true));

    public static final ServerValue<Double> SHIELD_HAND_DAMAGE = server(SERVER
            .comment("Base damage of the hits of the shield bash combos (shield in the main hand; the door finisher does double)")
            .defineInRange("shieldHandDamage", 3.0, 0.0, 20.0));

    public static final ServerValue<Integer> SHIELD_DOOR_DURABILITY = server(SERVER
            .comment("Durability the shield loses when the door finisher lands (the shield is not destroyed)")
            .defineInRange("shieldDoorDurability", 12, 0, 200));

    public static final ServerValue<Double> SHIELD_DOOR_COOLDOWN_SECONDS = server(SERVER
            .comment("Seconds the shield cannot block (nor do the door finisher again) after the door finisher lands, like when an axe "
                    + "disables it")
            .defineInRange("shieldDoorCooldownSeconds", 4.0, 0.0, 30.0));

    public static final ServerValue<Double> SWORD_REACH = server(SERVER
            .comment("Reach of sword combo hits, in blocks (a vanilla hit reaches 3). Thrusts reach a bit further")
            .defineInRange("swordReach", 3.0, 1.0, 8.0));

    public static final ServerValue<Boolean> KICK_SPIN = server(SERVER
            .comment("Agile fighting style (the elf from Comfy's Tales): holding the LEFT mouse button with bare hands (or a "
                    + "non-weapon) charges a spinning kick, like the sword spin. It uses the spin's charge times, radius, "
                    + "damage and cooldown. Without Comfy's Tales, or for other races, it does nothing. The boxing guard "
                    + "(right button) still works")
            .define("kickSpin", true));

    // La ráfaga ascendente: soltar el giro con espada mirando hacia arriba (ver UpFlurry)
    public static final ServerValue<Boolean> UP_FLURRY = server(SERVER
            .comment("Releasing the charged spin (or great spin) with a sword while looking up (upAttackDegrees) unleashes the rising "
                    + "flurry instead: three quick slashes upward, over your head (right to left, left to right and a last vertical one "
                    + "with a small jump). It hits enemies above you and in front-above (anti-air), and the first slashes catch them so "
                    + "the three connect. The great spin version reaches further, hits harder and its last slash launches enemies into "
                    + "the air. Axes, the mace and the agile spinning kick keep their own upward attacks")
            .define("upFlurry", true));

    public static final ServerValue<Double> UP_FLURRY_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of EACH slash of the rising flurry compared to a normal hit with the same sword (the last slash does 50% "
                    + "more, and the great flurry scales like the great spin over the spin)")
            .defineInRange("upFlurryDamageMultiplier", 0.6, 0.05, 5.0));

    public static final ServerValue<Double> UP_FLURRY_LAUNCH = server(SERVER
            .comment("How hard the last slash of the GREAT rising flurry launches enemies into the air (1 = about 7 blocks above the ground, "
                    + "0 = no launch: it only knocks them back like the normal flurry)")
            .defineInRange("upFlurryLaunch", 1.0, 0.0, 3.0));

    // (Nombres nuevos, antes "swordSweep..." con 2,2 / 3,8 / 125°: así los archivos viejos toman los valores nuevos, más
    // pequeños: el área de los tajos era demasiado grande)
    public static final ServerValue<Double> SWORD_SWEEP_FORWARD_REACH = server(SERVER
            .comment("Sweeping sword slashes (the side-to-side ones): how far they reach straight ahead, in blocks")
            .defineInRange("slashForwardReach", 2.0, 1.0, 8.0));

    public static final ServerValue<Double> SWORD_SWEEP_SIDE_REACH = server(SERVER
            .comment("Sweeping sword slashes: how far they reach to the sides, in blocks (the hit area is an ellipse)")
            .defineInRange("slashSideReach", 2.6, 1.0, 8.0));

    public static final ServerValue<Double> SWORD_SWEEP_CONE = server(SERVER
            .comment("Sweeping sword slashes: angle covered to each side of where you look, in degrees")
            .defineInRange("slashCone", 100.0, 45.0, 180.0));

    public static final ServerValue<Boolean> JUMP_STAB = server(SERVER
            .comment("Sword jump stab: jump while sprinting with a sword and left click in the air:",
                    "you grab the sword with both hands and dive forward, almost lying flat, with the sword straight ahead. When",
                    "you land the sword hits the ground in a straight stab that reaches farther than a normal one and hits",
                    "everything in line, and you stay on the floor for a moment (jumpStabRecoverySeconds) from the weight of it")
            .define("jumpStab", true));

    public static final ServerValue<Double> JUMP_STAB_MULTIPLIER = server(SERVER
            .comment("Damage of the landing stab, as a multiple of the damage of a full hit with that sword")
            .defineInRange("jumpStabMultiplier", 1.6, 0.1, 10.0));

    public static final ServerValue<Double> JUMP_STAB_COOLDOWN_SECONDS = server(SERVER
            .comment("Seconds before you can start another jump stab after landing one")
            .defineInRange("jumpStabCooldownSeconds", 1.2, 0.0, 30.0));

    // (Nombre nuevo, antes "jumpStabLeap" con 0,1: así los archivos viejos toman el valor nuevo)
    public static final ServerValue<Double> JUMP_STAB_IMPULSE = server(SERVER
            .comment("Forward push when you throw the sword in the air, so you dive farther (blocks per tick)")
            .defineInRange("jumpStabImpulse", 0.3, 0.0, 0.8));

    public static final ServerValue<Double> JUMP_STAB_LUNGE = server(SERVER
            .comment("Forward slide when you land the stab, so it reaches even farther (blocks per tick)")
            .defineInRange("jumpStabLunge", 0.3, 0.0, 1.0));

    public static final ServerValue<Double> JUMP_STAB_RECOVERY_SECONDS = server(SERVER
            .comment("Seconds you stay on the floor after landing the stab, unable to move, before you can get up and keep running",
                    "(the weight of the blow)")
            .defineInRange("jumpStabRecoverySeconds", 0.6, 0.0, 5.0));

    public static final ServerValue<Boolean> DASH_SLASH = server(SERVER
            .comment("Dash slash: after sprinting for a while with a sword, your next attack on the ground is a horizontal sweep "
                    + "(left to right) with a short dash forward that shoves the enemies in front out of your way. It hits at mid "
                    + "height, so it barely reaches small mobs or enemies lying on the ground")
            .define("dashSlash", true));

    public static final ServerValue<Double> DASH_SLASH_DISTANCE = server(SERVER
            .comment("How far (blocks) the dash slash carries you forward. It stops before running into the enemy you aim at")
            .defineInRange("dashSlashDistance", 2.5, 0.0, 6.0));

    // ---- Ataques según hacia dónde se mira
    public static final ServerValue<Boolean> DIRECTIONAL_ATTACKS = server(SERVER
            .comment("Clicking while looking up or down does the combo of that direction, just by looking (no knocked down enemy needed). "
                    + "Up: it ends with the weapon's launcher. Down: weapon hits mixed with stomps and kicks (groundCombos)")
            .define("directionalAttacks", true));

    public static final ServerValue<Double> UP_ATTACK_DEGREES = server(SERVER
            .comment("How many degrees you have to look up for the upward attack")
            .defineInRange("upAttackDegrees", 35.0, 10.0, 85.0));

    public static final ServerValue<Double> DOWN_ATTACK_DEGREES = server(SERVER
            .comment("How many degrees you have to look down for the downward attack")
            .defineInRange("downAttackDegrees", 40.0, 10.0, 85.0));

    public static final ServerValue<Double> SMALL_TARGET_BONUS = server(SERVER
            .comment("Damage multiplier of the downward attacks (and the low sweep and the plunge) against small enemies: spiders, "
                    + "slimes, silverfish, babies... (1 = no bonus)")
            .defineInRange("smallTargetBonus", 1.5, 1.0, 4.0));

    public static final ServerValue<Boolean> AIR_SLASH = server(SERVER
            .comment("With a sword, a click in the air is a diagonal slash instead of the combo")
            .define("airSlash", true));

    public static final ServerValue<Boolean> PLUNGE = server(SERVER
            .comment("With a sword, clicking in the air while looking down dives down stabbing the sword into whatever is below "
                    + "(bounces back up if it hits). No fall damage from the dive")
            .define("plunge", true));

    public static final ServerValue<Double> PLUNGE_DEGREES = server(SERVER
            .comment("How many degrees you have to look down in the air for the plunge")
            .defineInRange("plungeAngle", 30.0, 15.0, 90.0));

    public static final ServerValue<Double> PLUNGE_MULTIPLIER = server(SERVER
            .comment("Damage of the plunge, as a multiplier of the sword's damage")
            .defineInRange("plungeMultiplier", 1.6, 0.1, 10.0));

    // (antes "plungeBounce", 0,6: se cambió de nombre para que el valor nuevo, más alto, llegue también a quien ya tenía el
    // archivo de configuración)
    public static final ServerValue<Double> PLUNGE_BOUNCE = server(SERVER
            .comment("How high you bounce UP after the plunge hits something (you can keep bouncing on",
                    "enemies; right after a bounce any click in the air is another plunge)")
            .defineInRange("plungeBounceHeight", 0.5, 0.0, 1.5));

    // El barrido al cielo en el aire (el reverso de la estocada en picado): ver client.AirRisingController
    public static final ServerValue<Boolean> AIR_RISING = server(SERVER
            .comment("With a sword or an axe, clicking in the air after a jump while looking up is an upward sweep: it reaches high "
                    + "(flying mobs, enemies mid-jump), launches them up and gives you a small hop. Once per jump")
            .define("airRising", true));

    public static final ServerValue<Double> AIR_RISING_DEGREES = server(SERVER
            .comment("How many degrees you have to look up in the air for the upward sweep")
            .defineInRange("airRisingAngle", 35.0, 15.0, 90.0));

    public static final ServerValue<Boolean> JUMP_STAB_INVULNERABLE = server(SERVER
            .comment("While doing the jump stab (in the air, when it lands and while getting up) the player takes no damage")
            .define("jumpStabInvulnerable", true));

    public static final ServerValue<Double> SWORD_HIT_MULTIPLIER = server(SERVER
            .comment("Damage of a normal combo hit compared to a full vanilla hit with the same sword (combo hits come much "
                    + "faster than vanilla ones, so each is weaker). Enchantments like Sharpness count")
            .defineInRange("swordHitMultiplier", 0.6, 0.1, 5.0));

    public static final ServerValue<Double> SWORD_FINISHER_MULTIPLIER = server(SERVER
            .comment("Damage of the strong hits that end a combo, compared to a full vanilla hit")
            .defineInRange("swordFinisherMultiplier", 1.3, 0.1, 10.0));

    public static final ServerValue<Double> FENCING_STAB_MULTIPLIER = server(SERVER
            .comment("Damage of each of the six stabs of the fencing flurry, compared to a full vanilla hit "
                    + "(the last one deals double)")
            .defineInRange("fencingStabMultiplier", 0.4, 0.05, 5.0));

    // ---- Escudo: aguanta unos golpes y, al agotarse, empuja a los enemigos
    public static final ServerValue<Boolean> SHIELD_LIMIT = server(SERVER
            .comment("Shields only withstand a few hits: after the last one the character shoves enemies away with the shield "
                    + "(a shield bash) and the shield goes on cooldown")
            .define("shieldLimit", true));

    public static final ServerValue<Integer> SHIELD_BLOCKS = server(SERVER
            .comment("How many hits a shield blocks before the one that breaks it (that one brings the bash and the cooldown)")
            .defineInRange("shieldBlocks", 3, 1, 20));

    public static final ServerValue<Double> SHIELD_COOLDOWN_SECONDS = server(SERVER
            .comment("Seconds the shield cannot be raised after the bash")
            .defineInRange("shieldCooldownSeconds", 5.0, 0.5, 60.0));

    public static final ServerValue<Double> SHIELD_RESET_SECONDS = server(SERVER
            .comment("Seconds without blocking after which the count of blocked hits starts again from zero")
            .defineInRange("shieldResetSeconds", 8.0, 1.0, 120.0));

    public static final ServerValue<Double> SHIELD_BASH_RADIUS = server(SERVER
            .comment("How far in front of you the shield bash reaches, in blocks")
            .defineInRange("shieldBashRadius", 3.5, 1.0, 10.0));

    public static final ServerValue<Double> SHIELD_BASH_KNOCKBACK = server(SERVER
            .comment("How strongly the shield bash pushes enemies away (a vanilla knockback enchantment I is about 0.5)")
            .defineInRange("shieldBashKnockback", 1.2, 0.0, 4.0));

    public static final ServerValue<Double> SHIELD_BASH_DAMAGE = server(SERVER
            .comment("Damage of the shield bash (0 = it only pushes)")
            .defineInRange("shieldBashDamage", 0.0, 0.0, 40.0));

    public static final ServerValue<Double> HIT_STOP = server(SERVER
            .comment("Hit stop (impact frames): when a hit lands, your animation and trail freeze for an instant and the enemy is "
                    + "held in place before flying back, so hits feel heavy. 1 = normal, 2 = double, 0 = off. In multiplayer the "
                    + "server's value is used")
            .defineInRange("hitStop", 1.4, 0.0, 3.0));

    public static final ServerValue<Double> STRIKE_STEP = server(SERVER
            .comment("How far your character steps forward with the hits that include a step (slashes, thrusts, crosses...). It "
                    + "steps towards your target and never into it. Some hits are done in place. 1 = normal, 0 = never steps")
            .defineInRange("strikeStep", 1.0, 0.0, 2.0));

    public static final ServerValue<Boolean> MOB_DUEL = server(SERVER
            .comment("Zombies fight like the player: combos of punches/kicks (or sword), guard, parry, dodge and counterattack. Needs the zombie to be a 'duelist' (see mobDuelPercent)")
            .define("mobDuel", true));

    public static final ServerValue<Integer> MOB_DUEL_PERCENT = server(SERVER
            .comment("Percent of zombies (adults, not zombified piglins) that fight like duelists")
            .defineInRange("mobDuelPercent", 70, 0, 100));

public static final ServerValue<Boolean> MOB_VARIETY = server(SERVER
        .comment("Zombies are different from each other: some RUN (about the speed of the player sprinting, arms forward), some attack faster and others slower and heavier (slower wind-up and slower animation, more damage)")
        .define("mobVariety", true));

    // Los zombis heridos quieren vivir (duel/ZombieFeedGoal)
    public static final ServerValue<Boolean> MOB_SURVIVAL = server(SERVER
            .comment("Badly wounded zombies want to live: they dodge and guard more, eat the food they carry (backing off or running away) and may leave the",
                    "fight to hunt an animal and eat its meat. Then they come back")
            .define("mobSurvival", true));

    public static final ServerValue<Double> MOB_WOUNDED_HEALTH = server(SERVER
            .comment("A zombie counts as badly wounded below this part of its health (0.4 = 40 %)")
            .defineInRange("mobWoundedHealth", 0.45, 0.05, 1.0));

    public static final ServerValue<Double> MOB_FOOD_CHANCE = server(SERVER
            .comment("Chance that a zombie spawns carrying food (1 or 2 pieces). It drops what is left when it dies")
            .defineInRange("mobFoodChance", 0.3, 0.0, 1.0));

    public static final ServerValue<Double> MOB_HUNT_CHANCE = server(SERVER
            .comment("Chance, about every 2 seconds, that a badly wounded zombie without food leaves the fight to hunt a nearby animal. Never pets, leashed or named ones")
            .defineInRange("mobHuntChance", 0.3, 0.0, 1.0));

public static final ServerValue<Double> MOB_SWORD_CHANCE = server(SERVER
            .comment("Chance that a zombie spawns with a sword (mostly stone, sometimes wood or iron) when it has nothing in hand")
            .defineInRange("mobSwordChance", 0.22, 0.0, 1.0));

    // ---- Jinetes: zombis y esqueletos a caballo (Riders, MountHorseGoal)
    public static final ServerValue<Double> MOUNTED_SPAWN_CHANCE = server(SERVER
            .comment("Chance that a zombie or skeleton spawning naturally (adults, overworld-like dimensions, under the open sky) comes riding a saddled horse.",
                    "With Icy's Better Horses the horse becomes one of its breeds. 0 = never")
            .defineInRange("mountedSpawnChance", 0.06, 0.0, 1.0));

    public static final ServerValue<Boolean> MOUNTED_MOB_ATTACK = server(SERVER
            .comment("Mounted zombies and skeletons holding a sword (or another melee weapon) attack from the saddle, with a bit more reach.",
                    "Off: they always get off the horse to fight on foot")
            .define("mountedMobAttack", true));

    public static final ServerValue<Boolean> NO_BARE_HANDS_MOUNTED = server(SERVER
            .comment("Nobody can hit bare-handed while riding a living mount (horse, donkey, pig, camel, strider...): neither the player nor mobs.",
                    "Unarmed mounted zombies and skeletons ride up to you and get off to fight. Boats and minecarts do not count")
            .define("noBareHandsMounted", true));

    // Tensar el arco a caballo suelta las riendas: el caballo no se dirige (mixin/HorseBowSteerMixin)
    public static final ServerValue<Boolean> BOW_LOCKS_HORSE = server(SERVER
            .comment("Drawing a bow (or loading a crossbow) on a horse takes both hands: you cannot steer it while drawing, it keeps going straight")
            .define("bowLocksHorse", true));

    public static final ServerValue<Boolean> CROSSBOW_FREE_MOVE = server(SERVER
            .comment("Loading a crossbow does not slow you down (in vanilla you walk at 20% speed while loading)")
            .define("crossbowFreeMove", true));

    public static final ServerValue<Boolean> MOBS_MOUNT_FREE_HORSES = server(SERVER
            .comment("A zombie or skeleton chasing a far-away player (more than 8 blocks) climbs onto a free saddled horse nearby (up to 10 blocks) to chase them.",
                    "Only one rider per horse; those who got off to fight can get back on if you run away")
            .define("mobsMountFreeHorses", true));

    public static final ServerValue<Boolean> MOBS_STEAL_TAMED_HORSES = server(SERVER
            .comment("Mobs may also climb onto horses tamed or owned by a player (also Icy's Better Horses owners). Off by default: they only take wild horses")
            .define("mobsStealTamedHorses", false));

    public static final ServerValue<Double> MOB_TANGLE_CHANCE = server(SERVER
            .comment("When you and a duelist zombie land hits on each other, chance that a 'flurry' starts: a rapid exchange of blows where you must spam the click to win. 0 = never")
            .defineInRange("mobTangleChance", 0.4, 0.0, 1.0));

    public static final ServerValue<Double> MOB_TANGLE_CROWD_FACTOR = server(SERVER
            .comment("When more than 3 hostile creatures (counting the zombie) are within 7 blocks of you, the chance of a flurry is multiplied by this (0.5 = half as likely). 1 = no change")
            .defineInRange("mobTangleCrowdFactor", 0.5, 0.5, 1.0));

    public static final ServerValue<Integer> MOB_TANGLE_SECONDS = server(SERVER
            .comment("Maximum seconds a flurry lasts (short and fast: if nobody wins, both are pushed apart). Meanwhile the other enemies wait around you in a circle (or go for another nearby player)")
            .defineInRange("mobTangleSeconds", 2, 1, 30));

    // Equilibrio de los duelos (2026-11-26): choques, guardias y forcejeo
    public static final ServerValue<Double> MOB_TANGLE_STRENGTH = server(SERVER
            .comment("How hard the zombie pushes in a flurry (1 = old, higher = less reaction time, the zombie wins more often)")
            .defineInRange("mobTangleStrength", 1.6, 0.5, 4.0));

    public static final ServerValue<Integer> MOB_TANGLE_COOLDOWN = server(SERVER
            .comment("Seconds before the same zombie can start another flurry")
            .defineInRange("mobTangleCooldown", 15, 1, 120));

    public static final ServerValue<Integer> CLASH_WINDOW_TICKS = server(SERVER
            .comment("Ticks of margin for two simultaneous hits to clash (bigger = more clashes)")
            .defineInRange("clashWindowTicks", 8, 0, 20));

    public static final ServerValue<Double> SWORD_CLASH_CHANCE = server(SERVER
            .comment("Chance that two simultaneous sword hits clash (blades meet: both guards break and both are pushed apart)")
            .defineInRange("swordClashChance", 1.0, 0.0, 1.0));

    public static final ServerValue<Double> GUARD_CLASH_CHANCE = server(SERVER
            .comment("Chance that hitting a guarding duelist zombie turns into a clash instead of a plain block")
            .defineInRange("guardClashChance", 0.35, 0.0, 1.0));

    public static final ServerValue<Double> MOB_GUARD_SCALE = server(SERVER
            .comment("Multiplier on how often duelist zombies raise their guard against your hits (1 = old)")
            .defineInRange("mobGuardScale", 1.8, 0.0, 5.0));

    public static final ServerValue<Double> MOB_GUARD_POISE = server(SERVER
            .comment("How much a zombie guard holds before breaking (old value 6; lower = breaks sooner)")
            .defineInRange("mobGuardPoise", 3.5, 0.5, 20.0));

    public static final ServerValue<Double> MOB_BREAKFREE_CHANCE = server(SERVER
            .comment("When you land 3+ hits in a row on a duelist zombie, chance on each further hit that it breaks free: it shoves you away with both palms. 0 = never")
            .defineInRange("mobBreakFreeChance", 0.18, 0.0, 1.0));

    public static final ServerValue<Boolean> BOXING = server(SERVER
            .comment("Boxing: while guarding with the right mouse button (bare hands), the left click throws boxing combos (any race). The guard stays up")
            .define("boxing", true));

    // Combos desde la guardia con espada (cubierto con la espada + clic izquierdo) y el contraataque tras bloquear
    public static final ServerValue<Boolean> SWORD_GUARD_COMBOS = server(SERVER
            .comment("Sword guard combos: while guarding with a sword (right mouse button held), the left click throws guard combos (quick thrust, "
                    + "guard breaker, pommel strike, low cut). Right after blocking a hit, it is a riposte (counter-attack) that deals extra damage")
            .define("swordGuardCombos", true));

    // Espada en DOS ESTILOS: el clic izquierdo normal según la postura (quieto a dos manos, andando a una mano, corriendo el tajo al pasar) y
    // la esgrima de siempre (vueltas, estocadas...) desde la guardia. Apagado: como antes (la esgrima con el clic normal)
    public static final ServerValue<Boolean> SWORD_STANCE_STYLE = server(SERVER
            .comment("Two sword styles: the normal left click attacks depend on the stance (standing still: wide two-handed cuts; moving or with "
                    + "something in the other hand: quick one-handed cuts from the side; sprinting: a passing cut). The fencing combos (spins, thrusts) "
                    + "are thrown from the guard (right mouse button held + left click), and the guard stays up. Off = the fencing combos with the "
                    + "normal click, as before")
            .define("swordStanceStyle", true));

    public static final ServerValue<Double> RIPOSTE_WINDOW_SECONDS = server(SERVER
            .comment("Seconds after blocking a hit (guard or shield) during which the next attack is a riposte")
            .defineInRange("riposteWindowSeconds", 0.9, 0.1, 3.0));

    // (2026-12-25: un bloqueo NORMAL da un contraataque corto y modesto; el castigo fuerte es la apertura del parry, y no se suman. La
    // opción tiene nombre nuevo para que los mundos con el 1,6 de antes pasen al 1,2)
    public static final ServerValue<Double> RIPOSTE_MULTIPLIER = server(SERVER
            .comment("Damage multiplier of a riposte that arrives in time after a NORMAL block. It does not stack "
                    + "with the opening of a parry: if the enemy is open from a parry, the parry bonus is used instead")
            .defineInRange("blockRiposteMultiplier", 1.2, 1.0, 4.0));

    // Combos de espada y escudo
    public static final ServerValue<Boolean> SHIELD_COMBOS = server(SERVER
            .comment("Sword and shield combos: with a sword in the main hand and a shield in the other, combos mix sword cuts and shield bashes; "
                    + "attacking while sprinting is a shield charge, and attacking with the shield raised is a shield combo. Shield hits push a lot "
                    + "and break the enemy guard")
            .define("shieldCombos", true));

    public static final ServerValue<Double> SHIELD_STRIKE_DAMAGE = server(SERVER
            .comment("Damage of shield hits, as a fraction of a full hit with the sword")
            .defineInRange("shieldStrikeDamage", 0.45, 0.0, 2.0));

    public static final ServerValue<Double> SHIELD_KNOCKBACK = server(SERVER
            .comment("Push of shield hits (multiplies their base knockback, already bigger than the sword one)")
            .defineInRange("shieldKnockback", 1.0, 0.0, 3.0));

    public static final ServerValue<Double> GUARD_BREAK_SECONDS = server(SERVER
            .comment("Seconds an enemy cannot guard or use their shield after a guard breaker or a shield hit")
            .defineInRange("guardBreakSeconds", 2.5, 0.0, 10.0));

    public static final ServerValue<Boolean> COMBO_BREAK_ON_MISS = server(SERVER
            .comment("If a hit of a combo hits nobody, the combo stops there (the next click starts a new combo) instead of going through all its steps")
            .define("comboBreakOnMiss", true));

    public static final ServerValue<Boolean> MOB_TACTICS = server(SERVER
            .comment("Zombies in a group think for themselves: each one decides on its own when to dodge, back off and reposition; only 2-3 attack at a time while the rest circle around you (sometimes the whole group rushes in) and the circling ones may jump on you")
            .define("mobTactics", true));

    public static final ServerValue<Double> MOB_POUNCE_SCALE = server(SERVER
            .comment("Multiplier on how often circling zombies jump on you (0 = never, 1 = default, 2 = twice as often)")
            .defineInRange("mobPounceScale", 1.0, 0.0, 5.0));

    public static final ServerValue<Double> KNOCKBACK_SCALE = server(SERVER
            .comment("Scales the knockback of every hit (1.0 = the old strong push). Lower = easier to chain combos")
            .defineInRange("knockbackScale", 0.45, 0.0, 2.0));

    public static final ServerValue<Double> PLAYER_REPEL = server(SERVER
            .comment("When a mob hits YOU in melee you are not stunned: you are pushed back with a small hop. How strong that push is "
                    + "(strong hits push 45% more)")
            .defineInRange("playerRepel", 0.75, 0.0, 3.0));

    public static final ServerValue<Double> PLAYER_RECOVER_SECONDS = server(SERVER
            .comment("After landing from that push you get a short speed boost to jump back into the fight, in seconds (0 = none)")
            .defineInRange("playerRecoverSeconds", 0.8, 0.0, 5.0));

    public static final ServerValue<Double> LIFT_SCALE = server(SERVER
            .comment("Scales how high launching hits (rising kick, uppercut, rising slash, air juggle) send the enemy up (1.0 = the old height)")
            .defineInRange("liftScale", 0.55, 0.0, 2.0));

    public static final ServerValue<Boolean> WATER_COMBAT = server(SERVER
            .comment("Attacking while swimming uses their own combos (punches, kicks or sword) with arm-only animations, so the body keeps the swim pose")
            .define("waterCombat", true));

    public static final ServerValue<Boolean> WATER_LATCH = server(SERVER
            .comment("Underwater: the first hit after a swim dash grabs the enemy: you hold on to it and can combo it without pushing it away")
            .define("waterLatch", true));

    // ---- Derribado y reanimación (solo multijugador)
    public static final ServerValue<Boolean> DOWNED = server(SERVER
            .comment("In multiplayer, a player who would die is knocked down instead: they crawl on the ground (space = a shove "
                    + "forward) and slowly bleed out while a teammate revives them by holding right click on them. Only when another "
                    + "player who can help is in the same dimension. Monsters ignore downed players; other players can finish them")
            .define("downed", true));

    public static final ServerValue<Double> DOWNED_SECONDS = server(SERVER
            .comment("Seconds a downed player lasts before bleeding out (it pauses while someone revives them)")
            .defineInRange("downedSeconds", 60.0, 5.0, 600.0));

    // ---- DERRIBO por un golpe fuerte (Tumble): sales despedido, caes al suelo y te levantas (o te levantas de un salto con Espacio)
    public static final ServerValue<Boolean> KNOCKDOWN = server(SERVER
            .comment("Strong hits (a big part of your health, explosions, golems, ravagers, wardens...) launch you through the air: you land",
                    "lying on the ground for a moment and get up. Press jump while lying to get up quickly")
            .define("knockdown", true));

    public static final ServerValue<Double> KNOCKDOWN_HEALTH_FRACTION = server(SERVER
            .comment("A hit knocks you down when it takes at least this part of your maximum health (0.3 = 30 %)")
            .defineInRange("knockdownHealthFraction", 0.3, 0.05, 1.0));

    public static final ServerValue<Double> KNOCKDOWN_POWER = server(SERVER
            .comment("How far a knockdown launches you (1 = normal)")
            .defineInRange("knockdownPower", 1.0, 0.2, 3.0));

    // (antes "knockdownLyingSeconds", 1,4 s: con el nombre nuevo, el derribo rápido llega también a los mundos que ya tenían su config)
    public static final ServerValue<Double> KNOCKDOWN_LYING_SECONDS = server(SERVER
            .comment("Seconds lying on the ground before getting up by yourself (the combat is frantic: short)")
            .defineInRange("knockdownLyingTime", 0.75, 0.2, 5.0));

    public static final ServerValue<Double> KNOCKDOWN_RISE_SECONDS = server(SERVER
            .comment("Seconds it takes to get up by yourself after lying on the ground")
            .defineInRange("knockdownRiseSeconds", 0.5, 0.25, 2.0));

    public static final ServerValue<Double> KNOCKDOWN_FLIGHT_GRAVITY = server(SERVER
            .comment("Extra gravity while flying knocked down (blocks per tick, per tick): a shorter, faster flight. 0 = normal gravity")
            .defineInRange("knockdownFlightGravity", 0.03, 0.0, 0.2));

    // ---- La recuperación al caer (como en Smash Bros): pulsar ESQUIVAR justo antes de tocar el suelo
    public static final ServerValue<Boolean> KNOCKDOWN_TECH = server(SERVER
            .comment("Knocked down or launched, press DODGE just before touching the ground to land and get up at once (roll forward/back",
                    "with the movement keys, or stay in place). Pressing too early locks it for a moment (no mashing)")
            .define("knockdownTech", true));

    public static final ServerValue<Integer> KNOCKDOWN_TECH_WINDOW_TICKS = server(SERVER
            .comment("How many ticks before landing the dodge press still counts (20 ticks = 1 second)")
            .defineInRange("knockdownTechWindowTicks", 8, 2, 30));

    public static final ServerValue<Integer> KNOCKDOWN_TECH_LOCKOUT_TICKS = server(SERVER
            .comment("After a press, ticks in which another press is ignored (so pressing too early fails the recovery)")
            .defineInRange("knockdownTechLockoutTicks", 20, 0, 80));

    // ---- La PATADA DESLIZANTE derriba (y se esquiva agachado)
    public static final ServerValue<Boolean> SLIDE_KICK_KNOCKDOWN = server(SERVER
            .comment("The sliding kick (attack while sliding) sweeps the legs: players fall on their back (short knockdown) and normal-sized",
                    "mobs fall down for a moment (no moving, no attacking). Bosses and very big mobs only stagger")
            .define("slideKickKnockdown", true));

    public static final ServerValue<Boolean> SLIDE_KICK_CROUCH_DODGE = server(SERVER
            .comment("A player CROUCHING when the sliding kick reaches them covers it: no knockdown, no damage, the kick stops and the",
                    "attacker is left open for a moment (counterattack). Mobs raising a shield also cover it")
            .define("slideKickCrouchDodge", true));

    public static final ServerValue<Double> SLIDE_KICK_COVER_OPEN_SECONDS = server(SERVER
            .comment("Seconds the attacker stays open after their sliding kick is covered (the next hit they take does more damage)")
            .defineInRange("slideKickCoverOpenSeconds", 0.8, 0.0, 3.0));

    public static final ServerValue<Double> SLIDE_KICK_COVER_BONUS = server(SERVER
            .comment("Damage multiplier of the first hit against an attacker whose sliding kick was covered")
            .defineInRange("slideKickCoverBonus", 1.3, 1.0, 3.0));

    public static final ServerValue<Double> SWEEP_LYING_SECONDS = server(SERVER
            .comment("Seconds a player swept by the sliding kick lies on the ground")
            .defineInRange("sweepLyingSeconds", 0.55, 0.1, 3.0));

    public static final ServerValue<Double> MOB_KNOCKDOWN_SECONDS = server(SERVER
            .comment("Seconds a mob swept by the sliding kick lies on the ground")
            .defineInRange("mobKnockdownSeconds", 1.25, 0.3, 5.0));

    public static final ServerValue<Double> KNOCKDOWN_IMMUNE_SECONDS = server(SERVER
            .comment("After getting up from a sweep, seconds in which the sliding kick cannot knock the same one down again")
            .defineInRange("knockdownImmuneSeconds", 1.5, 0.0, 10.0));

    // ---- Combos de mirar ABAJO (remates al suelo) y ARRIBA (lanzadores)
    public static final ServerValue<Boolean> GROUND_COMBOS = server(SERVER
            .comment("Looking down, attacking does a combo towards the ground (weapon hits mixed with kicks and stomps); against a knocked",
                    "down enemy they are finishers with more damage. With fists, axes and tools and no enemy in front, it still mines")
            .define("groundCombos", true));

    public static final ServerValue<Double> GROUND_COMBO_DEGREES = server(SERVER
            .comment("How many degrees you have to look down for the ground finisher combos")
            .defineInRange("groundComboDegrees", 45.0, 15.0, 85.0));

    public static final ServerValue<Double> GROUND_FINISHER_MULTIPLIER = server(SERVER
            .comment("Damage multiplier of the ground finishers against a knocked down or lying enemy")
            .defineInRange("groundFinisherMultiplier", 1.5, 1.0, 4.0));

    public static final ServerValue<Double> GROUND_LOW_SLOW_SECONDS = server(SERVER
            .comment("A ground finisher that hits a STANDING enemy hits their legs: Slowness for these seconds (0 = none)")
            .defineInRange("groundLowSlowSeconds", 1.5, 0.0, 10.0));

    public static final ServerValue<Double> LAUNCHER_ANTI_AIR_MULTIPLIER = server(SERVER
            .comment("Damage multiplier of the upward launchers (looking up) against an enemy that is already in the air (jumping, launched)")
            .defineInRange("launcherAntiAirMultiplier", 1.3, 1.0, 3.0));

    public static final ServerValue<Double> DOWNED_HEALTH = server(SERVER
            .comment("Health a downed player has (2 = one heart). It does not drain by itself: other players can hit it to "
                    + "finish them")
            .defineInRange("downedHealth", 10.0, 1.0, 40.0));

    public static final ServerValue<Double> REVIVE_SECONDS = server(SERVER
            .comment("Seconds holding right click on a downed player to revive them (the reviver kneels and cannot move)")
            .defineInRange("reviveSeconds", 4.0, 0.5, 30.0));

    public static final ServerValue<Double> REVIVE_HEALTH = server(SERVER
            .comment("Health a revived player gets back (2 = one heart)")
            .defineInRange("reviveHealth", 6.0, 1.0, 40.0));

    public static final ServerValue<Double> REVIVE_RANGE = server(SERVER
            .comment("How close (blocks) the reviver has to stay; moving further away stops the revive")
            .defineInRange("reviveRange", 2.5, 1.0, 6.0));

    public static final ServerValue<Double> SHOVE_COOLDOWN_SECONDS = server(SERVER
            .comment("Seconds between the shoves a downed player can do with the jump key")
            .defineInRange("shoveCooldownSeconds", 1.0, 0.2, 10.0));

    public static final ServerValue<Double> SHOVE_POWER = server(SERVER
            .comment("Speed of the forward roll a downed player does with the jump key (0.5 = about three blocks)")
            .defineInRange("shovePower", 0.5, 0.1, 1.5));

    // El ARCO EN EL AIRE (2026-11-20): saltar y disparar flotando un momento, con retroceso al soltar la flecha
    public static final ServerValue<Boolean> AIR_BOW = server(SERVER
            .comment("Drawing a bow in the air keeps you floating for a moment; shooting pushes you back (and a little up)")
            .define("airBow", true));

    public static final ServerValue<Double> AIR_BOW_HANG_SECONDS = server(SERVER
            .comment("How long you can float while drawing the bow, per jump")
            .defineInRange("airBowHangSeconds", 0.5, 0.0, 3.0));

    public static final ServerValue<Double> AIR_BOW_RECOIL_BACK = server(SERVER
            .comment("How hard a full-power shot in the air pushes you backwards")
            .defineInRange("airBowRecoilBack", 0.45, 0.0, 2.0));

    public static final ServerValue<Double> AIR_BOW_RECOIL_UP = server(SERVER
            .comment("How hard a full-power shot in the air pushes you upwards (less than backwards)")
            .defineInRange("airBowRecoilUp", 0.25, 0.0, 1.0));

    public static final ServerValue<Double> AIR_BOW_DRAW_SPEED = server(SERVER
            .comment("How many times faster the bow is drawn while in the air (1 = normal)")
            .defineInRange("airBowDrawSpeed", 3.0, 1.0, 6.0));

    public static final ServerValue<Boolean> AIR_BOW_FLIP = server(SERVER
            .comment("Shooting in the air makes you do a backflip with the recoil, landing on your feet")
            .define("airBowFlip", true));

    // ---- Esgrima continua, hojas trabadas, forcejeo 1 contra 1 y parry mejorado (2026-12-25; ver Fencing, BladeLock, Parry, Openings)
    public static final ServerValue<Boolean> FENCING = server(SERVER
            .comment("Continuous fencing: a blow at someone holding a sword (or axe) who is facing you usually CLASHES with their blade "
                    + "(sparks, a clang, nobody is pushed). Wear their guard down, parry, hit from the side or back, or catch them attacking")
            .define("fencing", true));

    public static final ServerValue<Double> FENCING_MOB_BLOCK_CHANCE = server(SERVER
            .comment("Base chance that an armed mob blocks a blow with its blade (scaled by its kind and the difficulty, at most 0.92)")
            .defineInRange("fencingMobBlockChance", 0.6, 0.0, 1.0));

    public static final ServerValue<Double> FENCING_PLAYER_BLOCK_CHANCE = server(SERVER
            .comment("Chance that YOUR blade blocks the blow of an armed enemy when you face it and are not attacking")
            .defineInRange("fencingPlayerBlockChance", 0.7, 0.0, 1.0));

    public static final ServerValue<Double> FENCING_GUARD_POISE = server(SERVER
            .comment("Guard endurance: how many normal blows a blade guard takes before it breaks (heavy blows and guard breakers count more)")
            .defineInRange("fencingGuardPoise", 4.0, 1.0, 20.0));

    // UN SOLO ÁNGULO para todo lo que para de frente: la guardia, el parry (golpes y proyectiles) y la hoja de la esgrima
    public static final ServerValue<Integer> GUARD_ARC_DEGREES = server(SERVER
            .comment("Degrees to each side of where a fighter looks that the guard covers: the raised guard, the parry (blows and "
                    + "projectiles) and the fencing blade. Blows from further aside or from behind always land")
            .defineInRange("guardArcDegrees", 80, 20, 180));

    // Golpes bajos: de pie la guardia no cubre las piernas (LowBlows)
    public static final ServerValue<Boolean> LOW_BLOWS = server(SERVER
            .comment("Standing, the guard, the parry, the shield and the fencing blade only cover from the hip up: crawling zombies, baby zombies "
                    + "and other small creatures hit the legs. Crouch (or crawl) to cover them")
            .define("lowBlows", true));

    public static final ServerValue<Double> FENCING_OPEN_SECONDS = server(SERVER
            .comment("Seconds a fighter stays open (staggered, its blows land) after its blade guard breaks")
            .defineInRange("fencingOpenSeconds", 1.2, 0.2, 5.0));

    public static final ServerValue<Boolean> BLADE_LOCK = server(SERVER
            .comment("Blade lock: when two fighters attack each other at the same time face to face, the blades can lock and both push "
                    + "(the one who keeps attacking with more rhythm wins and leaves the other open). Nobody is pushed away")
            .define("bladeLock", true));

    public static final ServerValue<Double> BLADE_LOCK_CHANCE = server(SERVER
            .comment("Chance that two simultaneous blows lock the blades (otherwise they just clash)")
            .defineInRange("bladeLockChance", 0.45, 0.0, 1.0));

    public static final ServerValue<Boolean> BLADE_LOCK_EVENT = server(SERVER
            .comment("1 vs 1 struggle: instead of a normal blade lock, a cinematic event may start (side camera, a struggle bar, alternate A and D fast)")
            .define("bladeLockEvent", true));

    public static final ServerValue<Double> BLADE_LOCK_EVENT_CHANCE = server(SERVER
            .comment("Chance that locking blades starts the 1 vs 1 struggle instead of the normal lock (x1.5 against players, x2 against "
                    + "bosses). One never turns into the other")
            .defineInRange("bladeLockEventChance", 0.3, 0.0, 1.0));

    public static final ServerValue<Integer> BLADE_LOCK_EVENT_SECONDS = server(SERVER
            .comment("Maximum seconds of the 1 vs 1 struggle: if nobody wins by then, the clear leader wins or both step apart")
            .defineInRange("bladeLockEventSeconds", 5, 3, 10));

    public static final ServerValue<Double> BLADE_LOCK_MOB_STRENGTH = server(SERVER
            .comment("How hard mobs push in a blade lock (on top of their kind, health and the difficulty). Higher = you must alternate faster")
            .defineInRange("bladeLockMobStrength", 1.0, 0.3, 3.0));

    public static final ServerValue<Double> BLADE_LOCK_EVENT_DAMAGE = server(SERVER
            .comment("Damage of the winner's final slash in the 1 vs 1 struggle, as a multiple of the winner's attack damage")
            .defineInRange("bladeLockEventDamage", 1.5, 0.0, 5.0));

    public static final ServerValue<Double> PARRY_OPEN_SECONDS = server(SERVER
            .comment("Seconds the attacker stays open (staggered, unable to strike) after you parry it perfectly")
            .defineInRange("parryOpenSeconds", 1.2, 0.2, 5.0));

    public static final ServerValue<Double> PARRY_COUNTER_MULTIPLIER = server(SERVER
            .comment("Damage of your first blow on an enemy you just parried perfectly (1.6 = 60% more)")
            .defineInRange("parryCounterMultiplier", 1.6, 1.0, 5.0));

    public static final ServerValue<Boolean> PARRY_CUE = server(SERVER
            .comment("Parry cue: a pixel flash with a clink next to the attacking enemy (or on the arrow) marks the moment to raise your guard for a PERFECT parry. Mobs that were "
                    + "going to strike the instant they reach you wait that short moment first")
            .define("parryCue", true));

    public static final ServerValue<Boolean> PARRY_PROJECTILES = server(SERVER
            .comment("Parrying projectiles with a blade: a PERFECT parry sends arrows, tridents and fireballs back at whoever shot them; "
                    + "a GOOD parry knocks them aside towards the ground")
            .define("parryProjectiles", true));

    public static final ServerValue<Integer> PARRY_HIT_STOP_TICKS = server(SERVER
            .comment("Ticks the scene freezes on a perfect parry (both fighters), for weight")
            .defineInRange("parryHitStopTicks", 5, 0, 12));

    // ---- Dos niveles de parry (2026-12-25; ver ServerGuard.parryNow y Parry): PERFECTO al principio de la ventana y BUENO el resto
    public static final ServerValue<Integer> PERFECT_PARRY_TICKS = server(SERVER
            .comment("Ticks at the start of the parry window that count as a PERFECT parry (full reward). The rest of the window "
                    + "(perfectGuardWindow) is a GOOD parry: no damage, a short opening, no bonus damage. 20 ticks = 1 second")
            .defineInRange("perfectParryTicks", 4, 1, 20));

    public static final ServerValue<Double> GOOD_PARRY_OPEN_SECONDS = server(SERVER
            .comment("Seconds the attacker stays open (staggered) after a GOOD parry (no bonus damage)")
            .defineInRange("goodParryOpenSeconds", 0.4, 0.0, 3.0));

    public static final ServerValue<Double> PERFECT_PARRY_POISE_DAMAGE = server(SERVER
            .comment("Guard endurance a PERFECT parry takes from the attacker (a normal blow on a blade costs 1). When it runs out, "
                    + "its guard breaks")
            .defineInRange("perfectParryPoiseDamage", 1.5, 0.0, 10.0));

    public static final ServerValue<Double> GOOD_PARRY_POISE_DAMAGE = server(SERVER
            .comment("Guard endurance a GOOD parry takes from the attacker")
            .defineInRange("goodParryPoiseDamage", 0.5, 0.0, 10.0));

    public static final ServerValue<Double> PARRY_BREAK_OPEN_SECONDS = server(SERVER
            .comment("Seconds the attacker stays open when a parry breaks its guard (longer than a normal parry opening)")
            .defineInRange("parryBreakOpenSeconds", 2.0, 0.2, 6.0));

    public static final ServerValue<Double> PARRY_BREAK_MULTIPLIER = server(SERVER
            .comment("Damage of your first blow on an enemy whose guard you broke with a parry (the heavy finishing blow)")
            .defineInRange("parryBreakMultiplier", 2.0, 1.0, 5.0));

    // ---- Cargas de parry (2026-12-25; ver ParryCharges): un recurso SOLO de la guardia con la hoja, para que no se pueda spamear
    public static final ServerValue<Boolean> PARRY_CHARGES = server(SERVER
            .comment("Parry charges (the durability of your blade guard): raising the guard costs nothing and a parry (perfect or good) "
                    + "costs nothing either. Only blows you block normally with the blade (outside the parry window) wear the charges "
                    + "down. With no charges left you can still raise the guard, but only a parry stops a blow: anything else gets "
                    + "through whole. Only the blade guard uses them (it is not a general stamina)")
            .define("parryCharges", true));

    public static final ServerValue<Integer> PARRY_CHARGES_COUNT = server(SERVER
            .comment("How many parry charges you have")
            .defineInRange("parryChargesCount", 3, 1, 6));

    public static final ServerValue<Double> PARRY_CHARGE_SECONDS = server(SERVER
            .comment("Seconds each parry charge takes to recharge")
            .defineInRange("parryChargeSeconds", 2.5, 0.5, 15.0));

    public static final ServerValue<Double> PARRY_CHARGE_DELAY_SECONDS = server(SERVER
            .comment("Seconds without raising the guard or blocking before the charges start to recharge")
            .defineInRange("parryChargeDelay", 0.8, 0.0, 5.0));

    public static final ServerValue<Double> PARRY_CHARGE_BLOCK_WEAR = server(SERVER
            .comment("How much of a charge each blow blocked with your blade wears down (0.25 = about 4 normal blows per charge; heavy blows "
                    + "wear more)")
            .defineInRange("parryChargeBlockWear", 0.25, 0.0, 1.0));

    // ---- LA EMBESTIDA CARGADA (ver Rush): corriendo rápido con espada, hacha, escudo o pala, mantener el clic izquierdo
    public static final ServerValue<Boolean> RUSH = server(SERVER
            .comment("Charged rush: while fast sprinting (Comfy's Movements: hold the sprint key) with a sword, axe, shield or shovel, HOLD the",
                    "attack button to charge a rush; release it to lunge forward and strike. Enemies slammed into a wall are stunned.",
                    "A short click is still the normal attack")
            .define("rush", true));

    public static final ServerValue<Double> RUSH_CHARGE_SECONDS = server(SERVER
            .comment("Seconds of holding until the rush is fully charged (it can be released from 30% of this)")
            .defineInRange("rushChargeSeconds", 1.0, 0.2, 5.0));

    public static final ServerValue<Double> RUSH_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of a fully charged rush compared to a normal hit with the same weapon (half charge = about 3/4 of it). The axe",
                    "hits harder, the shovel softer and the shield barely hurts (it pushes a lot instead)")
            .defineInRange("rushDamageMultiplier", 1.6, 0.0, 10.0));

    public static final ServerValue<Double> RUSH_SPEED = server(SERVER
            .comment("Push forward of a fully charged rush, in blocks per tick (about 5-6 blocks with the default; a minimal charge, a bit more than half)")
            .defineInRange("rushSpeed", 1.15, 0.2, 3.0));

    public static final ServerValue<Double> RUSH_KNOCKBACK = server(SERVER
            .comment("How strongly the rush pushes enemies (fully charged; the shield pushes twice as much)")
            .defineInRange("rushKnockback", 1.0, 0.0, 4.0));

    public static final ServerValue<Double> RUSH_STUN_SECONDS = server(SERVER
            .comment("Seconds an enemy stays stunned when the rush slams it into a wall (0 = no stun). Bosses are never stunned")
            .defineInRange("rushWallStunSeconds", 1.5, 0.0, 10.0));

    public static final ServerValue<Double> RUSH_COOLDOWN_SECONDS = server(SERVER
            .comment("Seconds after a rush before you can charge another one")
            .defineInRange("rushCooldownSeconds", 2.5, 0.0, 30.0));

    public static final ServerValue<Double> RUSH_EXHAUSTION = server(SERVER
            .comment("Hunger (exhaustion) each rush costs (sprinting costs 0.1 per block; 4 = one hunger point)")
            .defineInRange("rushExhaustion", 1.2, 0.0, 10.0));

    // ---- ESTOCADAS DIRIGIDAS (2027-01-01)
    public static final ServerValue<Boolean> DIRECTED_STABS = server(SERVER
            .comment("Stabs (sword, trident, shovel...) go straight at an enemy in front: the hit, the arm, the weapon and the trail. Flurries share their",
                    "stabs among the enemies in front, one each, taking turns. Off = they go straight ahead")
            .define("directedStabs", true));

    // ---- TRIDENTE, el estilo Marea (2027-01-01)
    public static final ServerValue<Boolean> TRIDENT_COMBAT = server(SERVER
            .comment("The trident fights with its own flowing style, TIDE: single thrusts, finished with a sweep or a spin of the shaft. Every hit raises the tide (twice as fast when wet)",
                    "and the finisher releases it in a wave. Off = vanilla trident")
            .define("tridentCombat", true));

    public static final ServerValue<Double> TRIDENT_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of the trident combo hits, relative to its normal attack (the trident already hits harder than a sword)")
            .defineInRange("tridentDamageMultiplier", 0.8, 0.1, 5.0));

    public static final ServerValue<Double> TRIDENT_SHAFT_DAMAGE = server(SERVER
            .comment("The blades of the trident are at its tips: sweeps and spins hit with the shaft and deal this part of the damage (0.6 = 60 %)")
            .defineInRange("tridentShaftDamage", 0.6, 0.1, 2.0));

    public static final ServerValue<Double> TIDE_DAMAGE_PER_LEVEL = server(SERVER
            .comment("Extra damage for each of the 5 levels of the tide (0.06 = 6 %)")
            .defineInRange("tideDamagePerLevel", 0.06, 0.0, 1.0));

    public static final ServerValue<Boolean> TIDE_WAVE = server(SERVER
            .comment("The trident finisher and its charged spin release a wave that sweeps enemies away. Only visual water: no blocks change")
            .define("tideWave", true));

    public static final ServerValue<Double> TIDE_WAVE_DAMAGE = server(SERVER
            .comment("Damage of the wave, relative to the trident's attack (it grows with the tide). 0 = it only pushes")
            .defineInRange("tideWaveDamage", 0.6, 0.0, 5.0));

    // ---- MAZO (2026-12-26): combos propios a dos manos, azote al suelo cargado, remate bumerán y lanzamiento libre
    public static final ServerValue<Boolean> MACE_COMBAT = server(SERVER
            .comment("The Minecraft mace fights with its own heavy two-handed combos (strong hits knock enemies down, some launch them and finish "
                    + "with the mace thrown like a boomerang). Falling with it still does the Minecraft smash attack. Off = vanilla mace")
            .define("maceCombat", true));

    public static final ServerValue<Double> MACE_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of the mace combo hits, relative to its normal attack")
            .defineInRange("maceDamageMultiplier", 1.0, 0.1, 5.0));

    public static final ServerValue<Boolean> MACE_KNOCKDOWN = server(SERVER
            .comment("The strongest mace hits (overhead, slam and ground smash) knock enemies down. Bosses and huge mobs are only staggered")
            .define("maceKnockdown", true));

    public static final ServerValue<Boolean> MACE_SLAM = server(SERVER
            .comment("Holding attack with the mace charges a slam: it hits the floor so hard that blocks (only visually) and mobs around jump up")
            .define("maceSlam", true));

    public static final ServerValue<Double> MACE_SLAM_RADIUS = server(SERVER
            .comment("Radius of the charged slam, in blocks (a fully charged one; a short charge reaches about two thirds)")
            .defineInRange("maceSlamRadius", 6.0, 2.0, 16.0));

    public static final ServerValue<Boolean> CREATIVE_LANDING = server(SERVER
            .comment("Just for fun, creative mode only: if you stop flying in mid-air and fall, or fly down to the ground, the blocks around jump like with the mace slam",
                    "(only drawn: nothing breaks) and the mobs around are hurt and thrown. The higher the fall, the bigger the wave")
            .define("creativeLanding", true));

    public static final ServerValue<Double> CREATIVE_LANDING_DAMAGE = server(SERVER
            .comment("Damage of that landing at the highest fall (80 blocks) and right at the center; lower falls and the edge of the wave hurt less. 0 = none")
            .defineInRange("creativeLandingDamage", 40.0, 0.0, 500.0));

    public static final ServerValue<Double> MACE_SLAM_LIFT = server(SERVER
            .comment("How high the charged slam throws mobs (upward speed; 1.0 = about 4-5 blocks). Bosses are only pushed")
            .defineInRange("maceSlamLift", 0.95, 0.0, 3.0));

    public static final ServerValue<Double> MACE_SLAM_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of the charged slam, relative to the mace's normal attack (less far from the center)")
            .defineInRange("maceSlamDamageMultiplier", 1.4, 0.0, 5.0));

    public static final ServerValue<Boolean> MACE_SLAM_BLOCKS = server(SERVER
            .comment("The charged slam shows the blocks around jumping up in a wave (only a visual effect: no block is ever moved or broken)")
            .define("maceSlamBlocks", true));

    public static final ServerValue<Boolean> MACE_DIVE = server(SERVER
            .comment("Clicking in the air with the mace while looking down raises it: it smashes whatever you fall on (the Minecraft smash attack) "
                    + "and you bounce back up, without any enchantment. With nobody below, you fall until the mace hits the ground")
            .define("maceDive", true));

    public static final ServerValue<Boolean> MACE_DIVE_CUSHION = server(SERVER
            .comment("Diving with the mace from high up, you turn head down with the mace pointing at the ground. If you finish turning before you "
                    + "land (about 11 blocks), the mace absorbs the whole fall: no fall damage, a wave of blocks (bigger the higher you fell), a "
                    + "moment stunned and some durability spent")
            .define("maceDiveCushion", true));

    public static final ServerValue<Double> MACE_DIVE_BOUNCE = server(SERVER
            .comment("How many blocks up you bounce after that smash (0 = no bounce). With Wind Burst the enchantment bounces you instead")
            .defineInRange("maceDiveBounce", 3.5, 0.0, 10.0));

    public static final ServerValue<Integer> MACE_DIVE_MAX_BOUNCES = server(SERVER
            .comment("How many times in a row you can bounce with the mace before touching the ground (after the last one you blink and cannot "
                    + "attack until you land)")
            .defineInRange("maceDiveMaxBounces", 3, 1, 100));

    public static final ServerValue<Boolean> MACE_BOOMERANG = server(SERVER
            .comment("Some mace combos finish by throwing the mace spinning at an enemy in the air; it comes back to your hands (the item never "
                    + "leaves your inventory)")
            .define("maceBoomerang", true));

    public static final ServerValue<Double> MACE_BOOMERANG_DAMAGE = server(SERVER
            .comment("Damage of the boomerang finisher, relative to the mace's normal attack")
            .defineInRange("maceBoomerangDamage", 1.5, 0.0, 5.0));

    public static final ServerValue<Boolean> MACE_THROW = server(SERVER
            .comment("Holding use (right click) with the mace raises it to throw; attack (left click) throws it where you look. It bounces off "
                    + "what it hits and you have to go and pick it up")
            .define("maceThrow", true));

    public static final ServerValue<Double> MACE_THROW_SPEED = server(SERVER
            .comment("Speed of the thrown mace, in blocks per tick")
            .defineInRange("maceThrowSpeed", 1.6, 0.5, 4.0));

    public static final ServerValue<Double> MACE_THROW_DAMAGE_MULTIPLIER = server(SERVER
            .comment("Damage of the thrown mace, relative to its normal attack")
            .defineInRange("maceThrowDamageMultiplier", 1.3, 0.0, 5.0));

    public static final ServerValue<Double> MACE_THROW_BOUNCE = server(SERVER
            .comment("How much speed the thrown mace keeps when it bounces (0 = it drops dead, 1 = it keeps it all). It always bounces a bit at random")
            .defineInRange("maceThrowBounce", 0.45, 0.0, 1.0));

    public static final ServerValue<Integer> MACE_THROW_DURABILITY = server(SERVER
            .comment("Durability each throw costs the mace (in survival). A mace that would break is not thrown")
            .defineInRange("maceThrowDurability", 1, 0, 64));

    public static final ServerValue<Integer> MACE_PUBLIC_PICKUP_SECONDS = server(SERVER
            .comment("Seconds a thrown mace on the ground waits for its owner before anyone can pick it up")
            .defineInRange("macePublicPickupSeconds", 300, 0, 86400));

    public static final ServerValue<Integer> TRIDENT_STUCK_SECONDS = server(SERVER
            .comment("Seconds a thrown trident stays stuck in a ceiling or a wall before it works loose and falls (0 = it stays there). A thrown mace "
                    + "that hits it knocks it down right away")
            .defineInRange("tridentStuckSeconds", 15, 0, 3600));

    static final ModConfigSpec SERVER_SPEC = SERVER.build();

    // Una opción del servidor. Igual que una de NeoForge, pero si todavía no hay ningún mundo cargado (en el menú principal no hay
    // config de servidor) da su valor de serie en vez de fallar: así ningún efecto o animación que pregunte antes de entrar rompe el juego
    public static final class ServerValue<T> {
        private final ModConfigSpec.ConfigValue<T> value;

        private ServerValue(ModConfigSpec.ConfigValue<T> value) {
            this.value = value;
        }

        public T get() {
            return SERVER_SPEC.isLoaded() ? value.get() : value.getDefault();
        }

        // (solo para las pruebas de desarrollo y los ajustes dentro del juego)
        public void set(T newValue) {
            value.set(newValue);
        }
    }

    private static <T> ServerValue<T> server(ModConfigSpec.ConfigValue<T> value) {
        return new ServerValue<>(value);
    }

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
