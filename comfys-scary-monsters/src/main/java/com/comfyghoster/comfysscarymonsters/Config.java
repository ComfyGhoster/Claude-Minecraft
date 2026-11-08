package com.comfyghoster.comfysscarymonsters;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfysscarymonsters-common.toml). También se editan dentro del juego: menú Mods > Comfy's Scary Monsters
// > Config. Es "común": en multijugador manda el archivo del servidor, porque ahí se decide qué hacen los zombis
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<List<? extends String>> ZOMBIES = BUILDER
            .comment("Entity ids of the zombies that get this mod's behaviours (crawling, roars...). They must use a humanoid",
                    "model, like vanilla zombies")
            .defineListAllowEmpty("zombies",
                    List.of("minecraft:zombie", "minecraft:husk", "minecraft:zombie_villager"),
                    () -> "minecraft:zombie", o -> o instanceof String);

    public static final ModConfigSpec.BooleanValue ZOMBIES_SUN_IMMUNE = BUILDER
            .comment("Zombies of the list above do not burn in daylight, so they roam freely all day (more apocalyptic).",
                    "Set it to false for the vanilla behaviour")
            .define("zombiesSunImmune", true);

    public static final ModConfigSpec.DoubleValue ZOMBIES_DAY_SPAWN_CHANCE = BUILDER
            .comment("Chance that a natural zombie spawn attempt is allowed in daylight / in the light (as if it were dark).",
                    "0 = vanilla (only in the dark), 1 = zombies spawn by day as often as by night.",
                    "Only for the zombies of the list above, and only if they are sun immune (zombiesSunImmune)")
            .defineInRange("zombiesDaySpawnChance", 0.5, 0.0, 1.0);

    // ---- Gatear

    public static final ModConfigSpec.BooleanValue CRAWL_ENABLED = BUILDER
            .comment("Crawling zombies: badly hurt zombies may fall and keep crawling after you, and zombies crawl through gaps")
            .define("crawlEnabled", true);

    public static final ModConfigSpec.IntValue LEGLESS_HEALTH_PERCENT = BUILDER
            .comment("When a zombie is hurt down to this percentage of its health (or less), it may fall and crawl from then on")
            .defineInRange("leglessHealthPercent", 25, 1, 100);

    public static final ModConfigSpec.DoubleValue LEGLESS_CHANCE = BUILDER
            .comment("Chance (0 to 1) that a badly hurt zombie falls and crawls. It is checked only once per zombie")
            .defineInRange("leglessChance", 0.4, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue SPAWN_CRAWLER_CHANCE = BUILDER
            .comment("Chance (0 to 1) that a new zombie already appears crawling. Set it to 1 to test the animation")
            .defineInRange("spawnCrawlerChance", 0.05, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue TUNNEL_CRAWL = BUILDER
            .comment("Zombies that cannot reach you walking get down and crawl through one block high gaps, then stand up again")
            .define("tunnelCrawl", true);

    public static final ModConfigSpec.DoubleValue LEGLESS_SPEED = BUILDER
            .comment("Speed of a fallen (badly hurt) crawling zombie compared to walking (0.5 = half)")
            .defineInRange("leglessSpeed", 0.5, 0.05, 1.0);

    public static final ModConfigSpec.DoubleValue TUNNEL_SPEED = BUILDER
            .comment("Speed of a zombie crawling through a gap compared to walking")
            .defineInRange("tunnelSpeed", 0.65, 0.05, 1.0);

    // ---- Rugido y llamada

    public static final ModConfigSpec.BooleanValue ROAR_ENABLED = BUILDER
            .comment("Roars: when a zombie spots you it stops, throws its head back and roars, calling the zombies around")
            .define("roarEnabled", true);

    public static final ModConfigSpec.DoubleValue ROAR_CHANCE = BUILDER
            .comment("Chance (0 to 1) that a zombie roars when it spots you (if not, it just comes for you)")
            .defineInRange("roarChance", 0.8, 0.0, 1.0);

    public static final ModConfigSpec.IntValue ROAR_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds before the same zombie can roar again")
            .defineInRange("roarCooldownSeconds", 40, 5, 3600);

    public static final ModConfigSpec.IntValue CALL_RADIUS = BUILDER
            .comment("Zombies within this many blocks of a roar come to where you were. 0 = roars call nobody")
            .defineInRange("callRadius", 24, 0, 64);

    public static final ModConfigSpec.IntValue CALL_SECONDS = BUILDER
            .comment("Seconds a called zombie keeps walking towards the roar before giving up")
            .defineInRange("callSeconds", 20, 3, 120);

    public static final ModConfigSpec.BooleanValue CHASE_GROWLS = BUILDER
            .comment("Zombies growl now and then while they chase you")
            .define("chaseGrowls", true);

    // ---- Abalanzarse y agarrar

    public static final ModConfigSpec.BooleanValue LUNGE_ENABLED = BUILDER
            .comment("Lunges: a zombie that you are not looking at (or that just appeared around a corner) crouches, screeches",
                    "and launches itself at you, very fast. The dodge of Comfy's Movements (E) avoids it")
            .define("lungeEnabled", true);

    public static final ModConfigSpec.DoubleValue LUNGE_MIN_DISTANCE = BUILDER
            .comment("Closest distance (blocks) from which a zombie lunges")
            .defineInRange("lungeMinDistance", 3.0, 1.5, 16.0);

    // (Nombre nuevo, antes "lungeMaxDistance" con 8: saltaban demasiado lejos; así los archivos viejos toman el valor nuevo)
    public static final ModConfigSpec.DoubleValue LUNGE_MAX_DISTANCE = BUILDER
            .comment("Farthest distance (blocks) from which a zombie lunges (the lunge never goes much farther than this)")
            .defineInRange("lungeRange", 5.0, 2.0, 32.0);

    // (Antes era fijo en 1,5: se pasaban de largo del punto al que se lanzaban)
    public static final ModConfigSpec.DoubleValue LUNGE_OVERSHOOT = BUILDER
            .comment("How many blocks past the spot it lunged at a zombie can still travel before it drops to the ground (it does",
                    "not follow you: if you moved, it misses). Lower = shorter lunges")
            .defineInRange("lungeOvershoot", 0.5, 0.0, 4.0);

    public static final ModConfigSpec.DoubleValue LUNGE_SPEED = BUILDER
            .comment("Flight speed of the lunge in blocks per tick (1.4 = 28 blocks per second; sprinting is about 0.28)")
            .defineInRange("lungeSpeed", 1.4, 0.3, 3.0);

    public static final ModConfigSpec.DoubleValue LUNGE_CHANCE = BUILDER
            .comment("Chance (0 to 1) that a zombie lunges when it has the chance")
            .defineInRange("lungeChance", 0.7, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue LUNGE_HORDE_CHANCE = BUILDER
            .comment("Lowest chance (0 to 1) that a zombie lunges, however big the horde is. Being grabbed with a whole horde",
                    "around is deadly: the chance drops with every extra zombie (see lungeHordeDecay) until it reaches this")
            .defineInRange("lungeHordeChance", 0.04, 0.0, 1.0);

    public static final ModConfigSpec.IntValue LUNGE_HORDE_SIZE = BUILDER
            .comment("From this many zombies near you (counting the one that would lunge) the lunge chance starts to drop.",
                    "With 3, one or two zombies lunge normally and three or more lunge less and less")
            .defineInRange("lungeHordeSize", 3, 2, 40);

    public static final ModConfigSpec.DoubleValue LUNGE_HORDE_DECAY = BUILDER
            .comment("The lunge chance is multiplied by this for every zombie beyond the horde size minus one (0.55: with 3",
                    "zombies about x0.55, with 4 x0.30, with 5 x0.17...). Lower = hordes lunge even less")
            .defineInRange("lungeHordeDecay", 0.55, 0.05, 1.0);

    public static final ModConfigSpec.DoubleValue LUNGE_HORDE_RADIUS = BUILDER
            .comment("Radius in blocks around you in which zombies count towards a horde")
            .defineInRange("lungeHordeRadius", 14.0, 4.0, 64.0);

    public static final ModConfigSpec.IntValue LUNGE_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds before the same zombie can lunge again")
            .defineInRange("lungeCooldownSeconds", 8, 1, 600);

    public static final ModConfigSpec.BooleanValue GRAB_ENABLED = BUILDER
            .comment("Grabs: a zombie that lands its lunge clings to you; you cannot move until you break free by pressing",
                    "the jump key quickly. Other zombies can hit you meanwhile. If false, the lunge just hits")
            .define("grabEnabled", true);

    public static final ModConfigSpec.IntValue GRAB_ESCAPE_PRESSES = BUILDER
            .comment("Jump key presses needed to break free. Press fast: if you stop for a moment the bar empties quickly")
            .defineInRange("grabEscapePresses", 8, 1, 100);

    public static final ModConfigSpec.DoubleValue GRAB_DAMAGE = BUILDER
            .comment("Damage of each bite while grabbed (2 = one heart)")
            .defineInRange("grabDamage", 2.0, 0.0, 40.0);

    public static final ModConfigSpec.DoubleValue GRAB_DAMAGE_REDUCTION = BUILDER
            .comment("While a zombie is clinging to you, the damage you take from ANY entity (including the zombie's own bites) is",
                    "reduced by this fraction (0.4 = 40% less). Damage from the environment (falling, fire, lava...) is not reduced")
            .defineInRange("grabDamageReduction", 0.4, 0.0, 0.95);

    public static final ModConfigSpec.DoubleValue GRAB_BITE_SECONDS = BUILDER
            .comment("Seconds between bites while grabbed")
            .defineInRange("grabBiteSeconds", 1.5, 0.25, 30.0);

    public static final ModConfigSpec.BooleanValue GRAB_STRUGGLE = BUILDER
            .comment("While grabbed you are pushed quickly from side to side as you struggle (it avoids big drops and lava)")
            .define("grabStruggle", true);

    public static final ModConfigSpec.BooleanValue SHIELD_BLOCKS_GRAB = BUILDER
            .comment("Raising a shield towards the zombie stops its lunge: it bounces off and staggers")
            .define("shieldBlocksGrab", true);

    // ---- Puertas

    public static final ModConfigSpec.BooleanValue DOOR_BREAKING = BUILDER
            .comment("Zombies chasing someone bash the wooden doors in their way until they break them (any difficulty; needs the",
                    "mobGriefing rule). Several zombies break a door faster. Replaces the vanilla door breaking of these zombies")
            .define("doorBreaking", true);

    public static final ModConfigSpec.IntValue DOOR_HEALTH = BUILDER
            .comment("Zombie hits a wooden door takes before breaking (one zombie hits about once per second)")
            .defineInRange("doorHealth", 20, 1, 500);

    public static final ModConfigSpec.BooleanValue DOOR_DROPS = BUILDER
            .comment("A door broken by zombies drops as an item (vanilla: it does not)")
            .define("doorDrops", false);

    public static final ModConfigSpec.BooleanValue DOOR_KNOCKING = BUILDER
            .comment("At night, if you are indoors near a wooden door, a zombie may come and knock on it... and then go away")
            .define("doorKnocking", true);

    public static final ModConfigSpec.DoubleValue KNOCK_COOLDOWN_NIGHTS = BUILDER
            .comment("At least this many nights (on average) between knocks for the same player")
            .defineInRange("knockCooldownNights", 2.0, 0.0, 100.0);

    public static final ModConfigSpec.BooleanValue PHANTOM_KNOCKS = BUILDER
            .comment("If no zombie is around to knock, sometimes you hear the knocks anyway... and nobody is there")
            .define("phantomKnocks", true);

    // ---- Grupos y hordas (solo donde podría aparecer un zombi normal: a oscuras, sin Pacífico, con doMobSpawning)

    public static final ModConfigSpec.DoubleValue GROUP_CHANCE = BUILDER
            .comment("Chance (0 to 1) that a zombie spawning naturally brings a group with it")
            .defineInRange("zombieGroupChance", 0.15, 0.0, 1.0);

    public static final ModConfigSpec.IntValue GROUP_MIN = BUILDER
            .comment("Fewest extra zombies in a group")
            .defineInRange("zombieGroupMin", 2, 1, 20);

    public static final ModConfigSpec.IntValue GROUP_MAX = BUILDER
            .comment("Most extra zombies in a group")
            .defineInRange("zombieGroupMax", 5, 1, 30);

    public static final ModConfigSpec.DoubleValue ROAR_HORDE_CHANCE = BUILDER
            .comment("Chance (0 to 1) that a roar summons a horde: new zombies appear out of sight around the player and come for them")
            .defineInRange("roarHordeChance", 0.25, 0.0, 1.0);

    public static final ModConfigSpec.IntValue ROAR_HORDE_MIN = BUILDER
            .comment("Fewest zombies in a roar horde")
            .defineInRange("roarHordeMin", 3, 1, 30);

    public static final ModConfigSpec.IntValue ROAR_HORDE_MAX = BUILDER
            .comment("Most zombies in a roar horde")
            .defineInRange("roarHordeMax", 6, 1, 40);

    public static final ModConfigSpec.IntValue ROAR_HORDE_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds before roars can summon another horde around the same player")
            .defineInRange("roarHordeCooldownSeconds", 90, 0, 3600);

    public static final ModConfigSpec.DoubleValue NIGHT_HORDE_CHANCE = BUILDER
            .comment("Chance (0 to 1) each night that a big horde appears far from the player (announced by a distant roar) and",
                    "hunts them for a few minutes")
            .defineInRange("nightHordeChance", 0.3, 0.0, 1.0);

    public static final ModConfigSpec.IntValue NIGHT_HORDE_MIN = BUILDER
            .comment("Fewest zombies in a night horde")
            .defineInRange("nightHordeMin", 8, 1, 50);

    public static final ModConfigSpec.IntValue NIGHT_HORDE_MAX = BUILDER
            .comment("Most zombies in a night horde")
            .defineInRange("nightHordeMax", 15, 1, 80);

    public static final ModConfigSpec.IntValue MAX_NEARBY_ZOMBIES = BUILDER
            .comment("Hordes and groups never add zombies if there are already this many within 64 blocks")
            .defineInRange("maxNearbyZombies", 30, 1, 300);

    // ---- Esqueletos

    public static final ModConfigSpec.ConfigValue<List<? extends String>> SKELETONS = BUILDER
            .comment("Entity ids of the skeletons with the new combat (they must shoot with a bow, like vanilla skeletons)")
            .defineListAllowEmpty("skeletons",
                    List.of("minecraft:skeleton", "minecraft:stray", "minecraft:bogged"),
                    () -> "minecraft:skeleton", o -> o instanceof String);

    public static final ModConfigSpec.BooleanValue SKELETON_COMBAT = BUILDER
            .comment("New skeleton combat: they keep their distance and back away shooting, shoot faster the closer you are,",
                    "aim where you are going, never strafe awkwardly, and if you get too close they put the bow on their back",
                    "and punch you (they take the bow again when you step away)")
            .define("skeletonCombat", true);

    public static final ModConfigSpec.DoubleValue SKELETON_KEEP_MIN = BUILDER
            .comment("Skeletons with a bow back away if you are closer than this (blocks)")
            .defineInRange("skeletonKeepMin", 8.0, 2.0, 30.0);

    public static final ModConfigSpec.DoubleValue SKELETON_KEEP_MAX = BUILDER
            .comment("Skeletons with a bow come closer if you are farther than this (blocks)")
            .defineInRange("skeletonKeepMax", 14.0, 3.0, 40.0);

    public static final ModConfigSpec.BooleanValue SKELETON_MELEE = BUILDER
            .comment("Skeletons put the bow on their back and punch when you are right next to them (or they are cornered)")
            .define("skeletonMelee", true);

    public static final ModConfigSpec.BooleanValue SKELETON_LEAD_AIM = BUILDER
            .comment("Skeletons aim where you are going (not where you are) and are more accurate")
            .define("skeletonLeadAim", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }

    // Una lista de texto de la config convertida a tipos de mob. Se rehace solo si la lista cambia (al editar la config)
    private record TypeCache(List<? extends String> source, Set<EntityType<?>> types) {
    }

    private static volatile TypeCache zombieCache;
    private static volatile TypeCache skeletonCache;

    private static TypeCache refresh(TypeCache cache, List<? extends String> list) {
        if (cache != null && cache.source() == list) {
            return cache;
        }
        Set<EntityType<?>> types = new HashSet<>();
        for (String id : list) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key != null) {
                BuiltInRegistries.ENTITY_TYPE.getOptional(key).ifPresent(types::add);
            }
        }
        return new TypeCache(list, types);
    }

    // ¿Este tipo de mob está en la lista de zombis del mod? (se llama cada tick por cada mob: tiene que ser rápido)
    public static boolean isScaryZombie(EntityType<?> type) {
        TypeCache cache = refresh(zombieCache, ZOMBIES.get());
        zombieCache = cache;
        return cache.types().contains(type);
    }

    // ¿Y en la de esqueletos?
    public static boolean isScarySkeleton(EntityType<?> type) {
        TypeCache cache = refresh(skeletonCache, SKELETONS.get());
        skeletonCache = cache;
        return cache.types().contains(type);
    }
}
