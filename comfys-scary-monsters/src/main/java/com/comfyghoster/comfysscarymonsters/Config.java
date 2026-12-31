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

    public static final ModConfigSpec.BooleanValue HOUSE_CHASE = BUILDER
            .comment("Zombies that SEE you walk into a house (from outside to under a roof, through a wooden door) go to that door by",
                    "themselves, knock and then bash it, even if they were not chasing you. They remember the door for a while")
            .define("houseChase", true);

    public static final ModConfigSpec.DoubleValue HOUSE_CHASE_RADIUS = BUILDER
            .comment("Zombies that see you go in must be within this many blocks (and have line of sight) to follow you to the door")
            .defineInRange("houseChaseRadius", 24.0, 4.0, 64.0);

    public static final ModConfigSpec.IntValue HOUSE_CHASE_SECONDS = BUILDER
            .comment("Seconds a zombie remembers the door you went through (it gives up after that)")
            .defineInRange("houseChaseSeconds", 45, 5, 600);

    // ---- Creepers

    public static final ModConfigSpec.BooleanValue CREEPER_PERCENT_DAMAGE = BUILDER
            .comment("A creeper explosion takes a percentage of the health you have left instead of a fixed amount, so it never kills you")
            .define("creeperPercentDamage", true);

    public static final ModConfigSpec.DoubleValue CREEPER_DAMAGE_FRACTION = BUILDER
            .comment("Fraction of your current health a creeper explosion takes (0.5 = half: with 10 health it takes 5, with 5 it takes 2.5)")
            .defineInRange("creeperDamageFraction", 0.5, 0.0, 0.95);

    public static final ModConfigSpec.BooleanValue CREEPER_RUN = BUILDER
            .comment("Creepers run after you (a little faster than vanilla, but always slower than a sprinting player)")
            .define("creeperRun", true);

    public static final ModConfigSpec.DoubleValue CREEPER_RUN_SPEED = BUILDER
            .comment("Movement speed attribute of a creeper that is chasing you. Vanilla creeper = 0.25. A sprinting player is a bit",
                    "faster than 0.26 in these units, so keep it BELOW that (0.255 by default) so you can always outrun them")
            .defineInRange("creeperRunSpeed", 0.255, 0.1, 0.27);

    public static final ModConfigSpec.BooleanValue CREEPER_LUNGE = BUILDER
            .comment("Creepers sometimes light the fuse from far away and hurl themselves at you, timed to blow up right next to you.",
                    "Like the zombie lunge, it goes to the spot where you were: moving (or dodging with Comfy's Movements) avoids the blast")
            .define("creeperLunge", true);

    public static final ModConfigSpec.DoubleValue CREEPER_LUNGE_CHANCE = BUILDER
            .comment("Chance (0 to 1) that a creeper in range lunges (checked every 2 seconds)")
            .defineInRange("creeperLungeChance", 0.3, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue CREEPER_LUNGE_MIN_DISTANCE = BUILDER
            .comment("Closest distance (blocks) from which a creeper lunges (closer than this, the normal fuse is used)")
            .defineInRange("creeperLungeMinDistance", 4.0, 2.0, 16.0);

    public static final ModConfigSpec.DoubleValue CREEPER_LUNGE_MAX_DISTANCE = BUILDER
            .comment("Farthest distance (blocks) from which a creeper lunges (vanilla creepers light the fuse at 3 blocks)")
            .defineInRange("creeperLungeRange", 9.0, 3.0, 16.0);

    public static final ModConfigSpec.DoubleValue CREEPER_LUNGE_SPEED = BUILDER
            .comment("Flight speed of the creeper lunge in blocks per tick (0.55 = 11 blocks per second)")
            .defineInRange("creeperLungeSpeed", 0.55, 0.2, 2.0);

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

    public static final ModConfigSpec.DoubleValue GREAT_HORDE_CHANCE = BUILDER
            .comment("Chance (0 to 1) that a night horde is a GREAT horde instead: many more zombies (greatHordeMin-Max) in three waves",
                    "from different directions, stronger (more health, damage and speed), some with iron weapons or armor and a few big",
                    "brutes. 0 = never")
            .defineInRange("greatHordeChance", 0.25, 0.0, 1.0);

    public static final ModConfigSpec.IntValue GREAT_HORDE_MIN_NIGHTS = BUILDER
            .comment("Nights that must pass after a great horde before another one can come for the same player")
            .defineInRange("greatHordeMinNights", 5, 0, 1000);

    public static final ModConfigSpec.IntValue GREAT_HORDE_MIN = BUILDER
            .comment("Fewest zombies in a great horde (all three waves together)")
            .defineInRange("greatHordeMin", 24, 3, 150);

    public static final ModConfigSpec.IntValue GREAT_HORDE_MAX = BUILDER
            .comment("Most zombies in a great horde (all three waves together)")
            .defineInRange("greatHordeMax", 40, 3, 150);

    public static final ModConfigSpec.IntValue MAX_NEARBY_ZOMBIES = BUILDER
            .comment("Hordes and groups never add zombies if there are already this many within 64 blocks")
            .defineInRange("maxNearbyZombies", 30, 1, 300);

    // ---- Luna zombie (ver moon/ZombieMoon). Los eventos lunares que afectan al juego son de este mod; Comfy's Atmosphere solo los dibuja

    public static final ModConfigSpec.BooleanValue ZOMBIE_MOON = BUILDER
            .comment("Zombie moon: some random nights (from the very first one) a green moon rises in the Overworld and the night fills",
                    "with zombies: more spawns, small hordes coming for you, other monsters replaced by zombies, stronger zombies.",
                    "Decided with the world seed (the same for every player), never two nights in a row nor on a blood moon")
            .define("zombieMoon", true);

    public static final ModConfigSpec.DoubleValue ZOMBIE_MOON_CHANCE = BUILDER
            .comment("Base chance (0 to 1) of a zombie moon each night. With the 'never two in a row' and 'not on a blood moon' rules,",
                    "0.14 gives about one zombie moon every 9 nights")
            .defineInRange("zombieMoonChance", 0.14, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue ZOMBIE_MOON_SPAWN_MULTIPLIER = BUILDER
            .comment("On a zombie moon, every zombie that spawns naturally brings this many zombies in total (2 = one more on average)")
            .defineInRange("zombieMoonSpawnMultiplier", 2.0, 1.0, 6.0);

    public static final ModConfigSpec.DoubleValue ZOMBIE_MOON_REPLACE_CHANCE = BUILDER
            .comment("On a zombie moon, chance (0 to 1) that another night monster (skeleton, spider, creeper, witch...) spawns as a",
                    "zombie instead: a husk in hot biomes, a drowned in water, sometimes a zombie villager")
            .defineInRange("zombieMoonReplaceChance", 0.6, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue ZOMBIE_MOON_HORDES = BUILDER
            .comment("On a zombie moon, small hordes appear out of sight around each player every now and then and come for them")
            .define("zombieMoonHordes", true);

    public static final ModConfigSpec.IntValue ZOMBIE_MOON_HORDE_SECONDS = BUILDER
            .comment("Average seconds between two small hordes for the same player on a zombie moon")
            .defineInRange("zombieMoonHordeSeconds", 35, 5, 600);

    public static final ModConfigSpec.IntValue ZOMBIE_MOON_HORDE_MIN = BUILDER
            .comment("Fewest zombies in a zombie moon horde")
            .defineInRange("zombieMoonHordeMin", 3, 1, 30);

    public static final ModConfigSpec.IntValue ZOMBIE_MOON_HORDE_MAX = BUILDER
            .comment("Most zombies in a zombie moon horde")
            .defineInRange("zombieMoonHordeMax", 6, 1, 40);

    public static final ModConfigSpec.IntValue ZOMBIE_MOON_EXTRA_CAP = BUILDER
            .comment("On a zombie moon, the zombie moon may go this many mobs above the world's monster cap and above maxNearbyZombies")
            .defineInRange("zombieMoonExtraCap", 20, 0, 200);

    public static final ModConfigSpec.BooleanValue ZOMBIE_MOON_STRONGER = BUILDER
            .comment("Zombies spawned on a zombie moon are faster and tougher (back to normal at dawn)")
            .define("zombieMoonStronger", true);

    public static final ModConfigSpec.DoubleValue ZOMBIE_MOON_SPEED_BONUS = BUILDER
            .comment("Extra speed of zombie moon zombies (0.15 = 15% faster)")
            .defineInRange("zombieMoonSpeedBonus", 0.15, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue ZOMBIE_MOON_HEALTH_BONUS = BUILDER
            .comment("Extra health of zombie moon zombies (0.3 = 30% more)")
            .defineInRange("zombieMoonHealthBonus", 0.3, 0.0, 3.0);

    public static final ModConfigSpec.DoubleValue ZOMBIE_MOON_DOOR_DAMAGE = BUILDER
            .comment("On a zombie moon, each zombie hit on a wooden door counts this much (1.5 = doors break in 2/3 of the hits)",
                    "(door bashing works in any difficulty: see doorBreaking)")
            .defineInRange("zombieMoonDoorDamage", 1.5, 1.0, 10.0);

    public static final ModConfigSpec.BooleanValue ZOMBIE_MOON_SPARE_VILLAGES = BUILDER
            .comment("Zombie moon zombies do not appear inside villages (they can still walk in)")
            .define("zombieMoonSpareVillages", true);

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

    public static final ModConfigSpec.DoubleValue SKELETON_CHARGE_CHANCE = BUILDER
            .comment("Every second a skeleton that sees you (4 to 20 blocks away) has this chance to put the bow on its back and CHARGE at you to punch you for a while, then it takes the bow again. 0 = never. Needs skeletonMelee")
            .defineInRange("skeletonChargeChance", 0.06, 0.0, 1.0);

    public static final ModConfigSpec.IntValue SKELETON_CHARGE_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds a skeleton waits after a charge before it can charge again")
            .defineInRange("skeletonChargeCooldownSeconds", 25, 0, 600);

    public static final ModConfigSpec.DoubleValue SKELETON_FIRE_DELAY_SCALE = BUILDER
            .comment("Multiplier on the wait between arrows (1 = the old rate, 2 = half as many arrows)")
            .defineInRange("skeletonFireDelayScale", 1.9, 0.5, 10.0);

    public static final ModConfigSpec.DoubleValue SKELETON_SHOOTER_RATIO = BUILDER
            .comment("In a group of skeletons that go after the same target, this fraction keeps shooting (at least one) and the rest put the bow away and charge you to punch you. 0.4 = with 5 skeletons, 2 shoot and 3 punch. Needs skeletonMelee")
            .defineInRange("skeletonShooterRatio", 0.4, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue SKELETON_REPOSITION_CHANCE = BUILDER
            .comment("When you get close (about 7 blocks), a skeleton with a bow has this chance (checked about twice a second) to RUN to a new spot at a safe distance, with its bow in hand, and start shooting again from there. 0 = never (it just backs off like before)")
            .defineInRange("skeletonRepositionChance", 0.5, 0.0, 1.0);

    public static final ModConfigSpec.IntValue SKELETON_REPOSITION_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds a skeleton waits after repositioning before it can run to a new spot again")
            .defineInRange("skeletonRepositionCooldownSeconds", 4, 0, 120);

    public static final ModConfigSpec.BooleanValue SKELETON_LEAD_AIM = BUILDER
            .comment("Skeletons aim where you are going (not where you are) and are more accurate")
            .define("skeletonLeadAim", true);

    // ---- Sigilo (stealth.Stealth)

    public static final ModConfigSpec.BooleanValue STEALTH = BUILDER
            .comment("Stealth: hostile mobs see in a cone in front of them (not all around), so you can sneak behind them and hide in",
                    "leaves, tall grass and bushes. They notice you little by little, hear your noise, and when they lose you they search",
                    "for you (zombies knock and bash the door of the house you hid in). Hitting them reveals you at once")
            .define("stealth", true);

    public static final ModConfigSpec.DoubleValue STEALTH_VISION_ANGLE = BUILDER
            .comment("How wide the mobs' cone of vision is (degrees)")
            .defineInRange("stealthVisionAngle", 120.0, 30.0, 300.0);

    public static final ModConfigSpec.DoubleValue STEALTH_SIGHT_RANGE = BUILDER
            .comment("How far mobs can see you in the open, standing (blocks)")
            .defineInRange("stealthSightRange", 24.0, 4.0, 64.0);

    public static final ModConfigSpec.DoubleValue STEALTH_CROUCH_VISIBILITY = BUILDER
            .comment("How visible you are while crouching (1 = like standing, 0.5 = they must be twice as close to see you)")
            .defineInRange("stealthCrouchVisibility", 0.55, 0.05, 1.0);

    public static final ModConfigSpec.DoubleValue STEALTH_HIDING_VISIBILITY = BUILDER
            .comment("How visible you are fully hidden in leaves, tall grass or bushes (the tag comfysscarymonsters:hiding_spots)")
            .defineInRange("stealthHidingVisibility", 0.2, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue STEALTH_DARK_VISIBILITY = BUILDER
            .comment("How visible you are in the dark (light level below 7), unless you hold a torch or a lantern")
            .defineInRange("stealthDarkVisibility", 0.6, 0.05, 1.0);

    public static final ModConfigSpec.IntValue STEALTH_LOSE_SECONDS = BUILDER
            .comment("Seconds a mob chasing you can go without seeing you before it loses you and starts searching")
            .defineInRange("stealthLoseSeconds", 5, 1, 60);

    public static final ModConfigSpec.IntValue STEALTH_SEARCH_SECONDS = BUILDER
            .comment("Seconds a mob keeps searching for you after losing you, before it gives up")
            .defineInRange("stealthSearchSeconds", 15, 0, 120);

    public static final ModConfigSpec.BooleanValue STEALTH_HEARING = BUILDER
            .comment("Mobs hear your noise (steps, more when sprinting and almost none when crouching; hits, blocks, doors, shots) and go to look")
            .define("stealthHearing", true);

    // Cuánto ruido haces: multiplica hasta dónde se oye todo (correr, saltar, aterrizar, bloques, puertas, cofres, golpes)
    public static final ModConfigSpec.DoubleValue STEALTH_NOISE_RANGE = BUILDER
            .comment("How far your noise carries (1 = normal, 2 = twice as far). Sprinting and jumping are loud, walking a bit,",
                    "crouching almost silent. Walls muffle it, rain covers it, and wool or grass are quieter than stone or metal")
            .defineInRange("stealthNoiseRange", 1.0, 0.0, 4.0);

    // Agachado, tus pasos se oyen a esta fracción de lo normal (0 = nada)
    public static final ModConfigSpec.DoubleValue STEALTH_CROUCH_NOISE = BUILDER
            .comment("How loud your steps are while crouching (0 = silent, 1 = like walking)")
            .defineInRange("stealthCrouchNoise", 0.15, 0.0, 1.0);

    // Ataque por la espalda: más daño a un monstruo que no te ha descubierto, desde fuera de su cono de visión
    public static final ModConfigSpec.BooleanValue STEALTH_BACKSTAB = BUILDER
            .comment("Sneak attacks: hitting a mob from behind (outside its cone of vision) while it is not chasing you deals more damage")
            .define("stealthBackstab", true);

    public static final ModConfigSpec.DoubleValue STEALTH_BACKSTAB_MULTIPLIER = BUILDER
            .comment("Damage multiplier of a hit from behind on a mob that is not chasing you")
            .defineInRange("stealthBackstabMultiplier", 1.75, 1.0, 10.0);

    public static final ModConfigSpec.DoubleValue STEALTH_SNEAK_ATTACK_MULTIPLIER = BUILDER
            .comment("Damage multiplier of a hit from behind while crouching, or on a mob that suspected nothing")
            .defineInRange("stealthSneakAttackMultiplier", 2.5, 1.0, 10.0);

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
