package com.comfyghoster.comfysanimations;

import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

// Las opciones de Comfy's Animations (config/comfysanimations-client.toml)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue HEAD_LOOK = BUILDER
            .comment("The character turns its head to look at the nearest creature (now and then it looks away or switches target).",
                    "While mining, attacking or busy it stops looking to focus on what it is doing")
            .define("headLook", true);

    public static final ModConfigSpec.DoubleValue LOOK_RANGE = BUILDER
            .comment("How far (blocks) a creature can be for the character to look at it")
            .defineInRange("lookRange", 8.0, 2.0, 24.0);

    public static final ModConfigSpec.BooleanValue IDLE_ANIMATIONS = BUILDER
            .comment("After standing still for a while, the character plays varied idle gestures (stretching, looking around,",
                    "scratching its head, shifting weight, cracking its neck, looking at its hand). Any movement or action cancels them")
            .define("idleAnimations", true);

    // Postura heroica al estar quieto (HeroicStance)
    public static final ModConfigSpec.BooleanValue HEROIC_STANCE = BUILDER
            .comment("Standing still with empty hands (or items without their own pose), the character takes a heroic stance: the right",
                    "foot, shoulder and arm slightly back, the chest open and breathing. Mirrored for left-handed players")
            .define("heroicStance", true);

    // La respiración (Breathing): una capa que se suma a todas las animaciones
    public static final ModConfigSpec.BooleanValue BREATHING = BUILDER
            .comment("The character breathes: chest and arms rise and fall on top of every animation, faster and deeper after effort")
            .define("breathing", true);

    public static final ModConfigSpec.DoubleValue BREATHING_INTENSITY = BUILDER
            .comment("How visible the breathing is (1 = normal)")
            .defineInRange("breathingIntensity", 1.0, 0.0, 2.0);

    // Tensar el arco con las dos manos (client/BowDraw)
    public static final ModConfigSpec.BooleanValue BOW_DRAW = BUILDER
            .comment("Drawing a bow with both hands: one arm holds the bow toward where you look and the other hand pulls the string to the cheek,",
                    "following the real draw. Third and first person. Purely visual: damage and timing do not change")
            .define("bowDraw", true);

    // La cintura (Waist): el tronco doblado un poco en dos partes
    public static final ModConfigSpec.DoubleValue WAIST = BUILDER
            .comment("How much the torso bends in two parts, so the chest and the waist can be told apart (0 = the straight block)")
            .defineInRange("waist", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.IntValue IDLE_DELAY = BUILDER
            .comment("Seconds standing still before the idle gestures start")
            .defineInRange("idleDelay", 8, 2, 120);

    public static final ModConfigSpec.BooleanValue REACTIONS = BUILDER
            .comment("The character reacts to what happens nearby: astonished (or a startled hop while running) at explosions,",
                    "cringes at nearby thunder, shakes itself off after a hard fall, flinches when a monster suddenly appears close")
            .define("reactions", true);

    public static final ModConfigSpec.BooleanValue MOB_REACTIONS = BUILDER
            .comment("Animals and villagers look livelier (visual only, their AI does not change): they shake off water, flinch at",
                    "explosions and thunder and look toward the noise, and hunch a little in the rain")
            .define("mobReactions", true);

    public static final ModConfigSpec.BooleanValue MOB_LOOK_AT_PLAYER = BUILDER
            .comment("Animals and villagers now and then turn their head to look at you when you are close (needs mobReactions)")
            .define("mobLookAtPlayer", true);

    public static final ModConfigSpec.BooleanValue FOLIAGE_SWEEP = BUILDER
            .comment("The character pushes tall grass, flowers, bushes, crops and leaves away from its face with the nearest hand",
                    "(alternating both hands when walking through dense vegetation). First and third person; works with items in hand")
            .define("foliageSweep", true);

    public static final ModConfigSpec.DoubleValue FOLIAGE_SWEEP_INTENSITY = BUILDER
            .comment("How strong and wide the push-aside gesture is (0.1 = subtle, 1 = full)")
            .defineInRange("foliageSweepIntensity", 1.0, 0.1, 1.0);

    // ---- El MUELLE de todas las animaciones (client/SpringLayer)
    public static final ModConfigSpec.BooleanValue SPRING_MOTION = BUILDER
            .comment("Living motion: every part of the body follows its pose with a soft spring, so ALL animations (of every Comfy's mod and",
                    "vanilla) blend into each other without snapping and settle with a small bounce")
            .define("springMotion", true);

    public static final ModConfigSpec.DoubleValue SPRING_BOUNCE = BUILDER
            .comment("How much the body bounces past each pose before settling (0 = smooth with no bounce, 1 = lively, 2 = cartoon)")
            .defineInRange("springBounce", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue SECONDARY_MOTION = BUILDER
            .comment("Weight and inertia: the body leans when you speed up, brake or turn, sinks and bounces when you land and jolts when hit")
            .define("secondaryMotion", true);

    // ---- La postura de jinete (client/RideLayer)
    public static final ModConfigSpec.BooleanValue RIDE_ANIMATIONS = BUILDER
            .comment("Riding animations: on a horse (or camel, pig, strider, boat...) the rider sits for real, legs hugging the mount and both",
                    "hands on the reins; the body follows the walk, trot and gallop, leans back when braking and rises on jumps, and attacks",
                    "are swung from the saddle with one hand (the other stays on the reins). Also for zombies and skeletons that ride")
            .define("rideAnimations", true);

    // ---- EL CUERPO VIVO (venía de Comfy's Movements: la primera vez se copian los valores que había allí; ver client/BodyConfigMigration)
    // Los PASOS PROCEDURALES (2026-11-20, StepAnimator): al andar, cada pie busca dónde pisa y la pierna se dobla para llegar (IK)
    public static final ModConfigSpec.BooleanValue PROCEDURAL_WALK = BUILDER
            .comment("Procedural walking: each foot finds where it steps (stairs, slabs, edges) and the legs bend to reach it, with the feet",
                    "lifting in an arc. Replaces the walking animation (also Punchy Moves' one while you walk). Off = the usual walk")
            .define("proceduralWalk", true);

    // El ESTILO AL CORRER (StepAnimator). Antes era un interruptor (cartoonRun): BodyConfigMigration conserva lo que tenía el jugador
    public enum RunStyle implements TranslatableEnum {
        CARTOON, REALISTIC;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("comfysanimations.configuration.runStyle." + name().toLowerCase(Locale.ROOT));
        }
    }

    public static final ModConfigSpec.EnumValue<RunStyle> RUN_STYLE = BUILDER
            .comment("Running style. CARTOON = the arms swing out diagonally, the shoulders twist, the body bounces and the heels kick up.",
                    "REALISTIC = the arms pump forward and back next to the body. Needs proceduralWalk. The fast sprint of Comfy's Movements",
                    "follows the same style")
            .defineEnum("runStyle", RunStyle.CARTOON);

    public static boolean cartoonRun() {
        return RUN_STYLE.get() == RunStyle.CARTOON;
    }

    // Que la cadera baje al andar (piernas abiertas, escalones hacia abajo). Apagado = el cuerpo nunca se hunde al caminar
    public static final ModConfigSpec.BooleanValue WALK_BODY_DROP = BUILDER
            .comment("Procedural walking: the hips dip a little with each stride and when stepping down. Off = the body never sinks while walking")
            .define("walkBodyDrop", true);

    // Las manos tocan lo que hay cerca (HandReach): se apoyan en las paredes y van a los botones, puertas, palancas, cofres...
    public static final ModConfigSpec.BooleanValue HAND_REACH = BUILDER
            .comment("Hands that touch things: the free hand rests on walls you walk next to, and reaches to buttons, levers, doors and chests you use")
            .define("handReach", true);

    // Más reacciones de las manos (HandReach): agarrar cofres, palancas, botones y puertas al mirarlos de cerca, y la visera al mirar al sol
    public static final ModConfigSpec.BooleanValue CONTAINER_HANDS = BUILDER
            .comment("Chests, barrels and shulker boxes: both hands hold the lid of the one you look at up close, lift it and close it")
            .define("containerHands", true);

    public static final ModConfigSpec.BooleanValue LOOK_REACH = BUILDER
            .comment("Buttons, levers, doors and trapdoors: a hand holds the one you look at up close")
            .define("lookReach", true);

    public static final ModConfigSpec.BooleanValue SUN_SHADE = BUILDER
            .comment("Looking close to the sun in daylight, the character shades the eyes with the forearm")
            .define("sunShade", true);

    // Equilibrio sobre vallas y muros y en el borde de los bloques (EdgeBalance)
    public static final ModConfigSpec.BooleanValue EDGE_BALANCE = BUILDER
            .comment("Balancing: on top of fences and walls, or at the edge of a block, the arms open and the body wobbles")
            .define("edgeBalance", true);

    // Con hambre: anda cojo con una mano en la tripa (HungerLimp)
    public static final ModConfigSpec.BooleanValue HUNGER_LIMP = BUILDER
            .comment("When hungry (6 food points = 3 drumsticks, or less) the character limps with a hand on the stomach")
            .define("hungerLimp", true);

    // Trepando, el cuerpo de cara a la escalera o la enredadera (LadderBodyLock)
    public static final ModConfigSpec.BooleanValue LADDER_BODY_LOCK = BUILDER
            .comment("While climbing a ladder or vines the body faces it, wherever the camera looks")
            .define("ladderBodyLock", true);

    // Agachado en sigilo (StealthCrouch): solo la pose
    public static final ModConfigSpec.BooleanValue STEALTH_CROUCH = BUILDER
            .comment("Stealth crouch: a tactical crouching pose (deep knees, leaning torso, alert arms) with careful short steps. Only the pose")
            .define("stealthCrouch", true);

    public static final ModConfigSpec.BooleanValue EAT_ANIMATION = BUILDER
            .comment("Eating and drinking animation: the hand brings the food to the mouth (elbow bent) and chews, the head nods with each bite;",
                    "drinking, the head tilts back. You can eat while walking")
            .define("eatAnimation", true);

    public static final ModConfigSpec.BooleanValue LADDER_ANIMATION = BUILDER
            .comment("Ladder climbing animation (also vines and scaffolding): hand over hand and foot over foot, in time with the climb; holding",
                    "on with both hands while still")
            .define("ladderAnimation", true);

    // ---- ALUMBRAR CON LA ANTORCHA (client/TorchLight, 2026-12-22): con una antorcha o un farol en cualquier mano, el brazo alzado delante
    public static final ModConfigSpec.BooleanValue TORCH_LIGHT = BUILDER
            .comment("Lighting the way: with a torch (or a lantern) in either hand, the character holds it up in front at chest height, elbow",
                    "slightly bent, as if lighting the path. It sways with the steps and follows where you look; it lowers while swimming,",
                    "crawling, sleeping, riding, climbing or using a bow. Also in first person (with Comfy's First Person) and on other players")
            .define("torchLight", true);

    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> TORCH_LIGHT_ITEMS = BUILDER
            .comment("Items held up by torchLight. Each entry: an item id (minecraft:torch), an item tag (#modid:tag), \"*_end\" for any item",
                    "whose id ends with that text (*_torch catches the torches of other mods), or \"!\" before an entry to exclude it")
            .defineListAllowEmpty("torchLightItems", java.util.List.of("minecraft:torch", "minecraft:soul_torch", "minecraft:lantern",
                    "minecraft:soul_lantern", "*_torch", "*_lantern", "!minecraft:redstone_torch"), () -> "", o -> o instanceof String);

    // ---- SACAR EL OBJETO DEL BOLSILLO (client/EquipDraw, 2026-12-22): al cambiar de objeto, la mano baja al bolsillo y sube con él
    public static final ModConfigSpec.BooleanValue EQUIP_DRAW = BUILDER
            .comment("Drawing items from the pocket: when the item in the main hand changes, that hand goes down along the side of the leg",
                    "(as if reaching into a pocket) and comes back up with the new item, which appears as it rises. Scrolling quickly keeps",
                    "the hand in the pocket until you pick. Also in first person (with Comfy's First Person) and on other players")
            .define("equipDraw", true);

    public static final ModConfigSpec.DoubleValue EQUIP_DRAW_SPEED = BUILDER
            .comment("Speed of equipDraw (1 = half a second; 2 = twice as fast)")
            .defineInRange("equipDrawSpeed", 1.0, 0.5, 3.0);

    // ---- EN EL AIRE (client/FlightPose, 2026-12-25): volar como Superman en creativo, flotar quieto y equilibrarse en caídas largas
    public static final ModConfigSpec.BooleanValue FLIGHT_ANIMATION = BUILDER
            .comment("Creative flight like a superhero: flying forward the body stretches out horizontally (more the faster you go), one fist",
                    "forward and the legs together behind; it pitches when climbing or diving and banks into turns. Flying sideways or",
                    "backwards it only leans. Visual only (the hitbox does not change). Also in first person")
            .define("flightAnimation", true);

    public static final ModConfigSpec.DoubleValue FLIGHT_LEAN = BUILDER
            .comment("How horizontal the body gets when flying forward (1 = fully stretched out, 0.5 = half way)")
            .defineInRange("flightLean", 1.0, 0.2, 1.0);

    public static final ModConfigSpec.BooleanValue AIR_IDLE = BUILDER
            .comment("Hovering still in creative flight: a heroic levitating pose (knees bent, one leg ahead, arms relaxed) gently bobbing.",
                    "Falling from high up (without the fall animations of Comfy's Movements) the arms open for balance and the legs pedal")
            .define("airIdle", true);

    // ---- EN EL AGUA: andar por agua poco profunda (en los pasos, StepAnimator) y nadar como una tortuga (client/TurtleSwim)
    public static final ModConfigSpec.BooleanValue WADE_ANIMATION = BUILDER
            .comment("Walking through shallow water (up to the waist): higher, heavier steps with the knees rising, the arms open for balance",
                    "and the torso leaning forward. Needs proceduralWalk")
            .define("wadeAnimation", true);

    public static final ModConfigSpec.DoubleValue WADE_INTENSITY = BUILDER
            .comment("How strong the wading is (how high the knees rise and how much the arms open; 1 = normal)")
            .defineInRange("wadeIntensity", 1.0, 0.2, 1.5);

    public static final ModConfigSpec.BooleanValue WADE_SPLASHES = BUILDER
            .comment("Small water splashes at each footstep while wading")
            .define("wadeSplashes", true);

    public static final ModConfigSpec.BooleanValue BACK_FLOAT = BUILDER
            .comment("Floating still at the surface for a few seconds, you lie on your back with your arms open, adrift")
            .define("backFloat", true);

    public static final ModConfigSpec.BooleanValue TURTLE_SWIM = BUILDER
            .comment("Swimming like a turtle instead of the front crawl: the arms sweep out and back like flippers (elbows folding on the",
                    "way back) and the legs kick in turns, with a glide between strokes. Still in deep water it treads water. Also in first",
                    "person (the hands come in from the sides of the screen)")
            .define("turtleSwim", true);

    public static final ModConfigSpec.DoubleValue TURTLE_SWIM_PACE = BUILDER
            .comment("Speed of the swimming strokes (1 = normal, lower = calmer)")
            .defineInRange("turtleSwimPace", 1.0, 0.5, 1.5);


    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
