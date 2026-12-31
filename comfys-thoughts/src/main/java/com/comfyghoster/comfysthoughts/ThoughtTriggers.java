package com.comfyghoster.comfysthoughts;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

// Vigila al jugador cada tick y avisa al ThoughtManager cuando se da una situación.
// Casi todas son "de borde": solo disparan en el momento en que cambia algo (se hace de noche, bajas de 3 corazones...)
// y se "rearman" cuando la situación vuelve a la normalidad, para no repetirse mientras sigue igual.
public final class ThoughtTriggers {
    // A cuántos bloques de distancia "ves" una mena de diamante
    private static final double DIAMOND_SIGHT_BLOCKS = 10.0;
    // Los objetos con menos durabilidad total que esto (la caña de pescar, por ejemplo) no avisan de que se gastan
    private static final int MIN_TOOL_DURABILITY = 30;
    // Alcance (en bloques) para considerar que hay un ser vivo "delante" al golpear
    private static final double COMBAT_REACH = 4.5;

    // Primera lectura tras entrar al mundo o cambiar de jugador: solo se guarda el estado, sin disparar nada
    private static boolean baselineReady;

    // Último tick en que el jugador estaba en la cama (el amanecer que viene justo después es el de haber dormido)
    private static long lastSleepTick = -10_000L;
    private static boolean pendingJoin;
    private static boolean pendingRespawn;

    private static ResourceKey<Level> lastDimension;
    private static long lastDay;
    private static int lastTimeOfDay;
    private static boolean wasRaining;

    private static boolean lowHealthArmed = true;
    private static boolean hungryArmed = true;
    private static boolean deepCaveArmed = true;
    private static boolean wasInventoryFull;
    private static int darkTicks;

    private static float prevHealth;
    private static float prevFallDistance;
    private static float healthBeforeLanding;
    private static float landingFallDistance;
    private static long fallWatchUntil;

    private static int prevDiamonds;
    // Para notar los diamantes que sacas de un cofre: si había una pantalla abierta y cuántos diamantes llevabas al abrirla
    private static boolean screenWasOpen;
    private static int diamondsWhenScreenOpened;

    // Herramientas que ya han avisado de que les queda poca durabilidad
    private static final Set<String> lowToolsWarned = new HashSet<>();

    // Cuarta pared: hasta qué tick (de ThoughtManager) se espera una luz tras una frase "dark" (0 = no se espera),
    // y cuánta luz de bloque había cuando terminó de hablar
    private static long darkReliefUntil;
    private static int darkReliefBaseline;

    // Último tick en que se evaluó un ataque (varios avisos en el mismo tick cuentan como uno solo)
    private static long lastAttackTick = -1;

    private ThoughtTriggers() {
    }

    // Al entrar a un mundo: un pensamiento de bienvenida cuando el juego ya se ve
    public static void onLogin() {
        baselineReady = false;
        lastDimension = null;
        lowToolsWarned.clear();
        darkReliefUntil = 0;
        lastSleepTick = -10_000L;
        // Con Comfy's Cinematics, la frase de entrada la lanza la cinemática (ThoughtsApi.playJoinWorld)
        pendingJoin = !CinematicsCompat.playsJoin();
        pendingRespawn = false;
    }

    public static void cancelRespawn() {
        pendingRespawn = false;
    }

    public static void cancelJoin() {
        pendingJoin = false;
    }

    // El jugador ha reaparecido tras morir (o ha cambiado de dimensión: se distingue por si el anterior estaba muerto)
    public static void onPlayerReplaced(boolean oldPlayerWasDead, boolean deathScreen) {
        baselineReady = false;
        if (oldPlayerWasDead) {
            // Con Comfy's Cinematics, la frase de reaparecer la lanza su cinemática (ThoughtsApi.playRespawn)
            ClientLevel level = Minecraft.getInstance().level;
            pendingRespawn = !CinematicsCompat.playsRespawn(deathScreen, level != null && level.getLevelData().isHardcore());
        }
    }

    public static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null || mc.isPaused()) {
            return;
        }

        // Si el mod Cinematic Respawn está haciendo su animación, las frases de entrada y reaparición esperan a que acabe
        boolean cinematicRunning = CinematicRespawnCompat.tickBusy();
        if (player.isSleeping()) {
            lastSleepTick = ThoughtManager.ticks();
        }

        // --- Estado de este tick ---
        ResourceKey<Level> dimension = level.dimension();
        float health = player.getHealth();
        int food = player.getFoodData().getFoodLevel();
        boolean survival = !player.isCreative() && !player.isSpectator();
        int diamonds = countDiamonds(player);
        boolean inventoryFull = player.getInventory().getFreeSlot() == -1;

        if (!baselineReady) {
            // Primera lectura: guardamos cómo están las cosas para detectar cambios a partir de aquí
            baselineReady = true;
            // La dimensión anterior se conserva si ya la teníamos: al cruzar un portal Minecraft crea un jugador
            // nuevo, y si la olvidáramos aquí nunca notaríamos el cambio de dimensión
            if (lastDimension == null) {
                lastDimension = dimension;
            }
            lastDay = level.getDayTime() / 24000L;
            lastTimeOfDay = (int) (level.getDayTime() % 24000L);
            wasRaining = isRaining(level, dimension);
            lowHealthArmed = health > Config.LOW_HEALTH_POINTS.get();
            hungryArmed = food > Config.HUNGRY_FOOD_LEVEL.get();
            deepCaveArmed = !isDeepCave(player, level, dimension);
            wasInventoryFull = inventoryFull;
            prevHealth = health;
            prevFallDistance = player.fallDistance;
            fallWatchUntil = 0;
            prevDiamonds = diamonds;
            screenWasOpen = mc.screen != null;
            diamondsWhenScreenOpened = diamonds;
            darkTicks = 0;
            return;
        }

        // --- Bienvenida y reaparición: esperan a que el juego esté a la vista y sin pantallas encima ---
        if (pendingJoin && !cinematicRunning && mc.screen == null && player.tickCount >= 60) {
            pendingJoin = false;
            ThoughtManager.trigger(Thought.JOIN_WORLD, 0);
        }
        if (pendingRespawn && !cinematicRunning && mc.screen == null && player.tickCount >= 40 && health > 0) {
            pendingRespawn = false;
            ThoughtManager.trigger(Thought.RESPAWN, 0);
        }

        // --- Cambio de dimensión ---
        if (dimension != lastDimension) {
            lastDimension = dimension;
            lastDay = level.getDayTime() / 24000L;
            lastTimeOfDay = (int) (level.getDayTime() % 24000L);
            wasRaining = isRaining(level, dimension);
            darkTicks = 0;
            if (dimension == Level.NETHER) {
                ThoughtManager.trigger(Thought.NETHER, 40);
            } else if (dimension == Level.END) {
                ThoughtManager.trigger(Thought.END, 40);
            }
        }

        // --- Noche y amanecer (solo en dimensiones con ciclo de día) ---
        // (en una cinemática no se mira: al dormir, la noche pasa a toda velocidad. Al terminar ya es otro día, y se dice la del amanecer)
        if (!CinematicsCompat.running() && level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime()) {
            long dayTime = level.getDayTime();
            long day = dayTime / 24000L;
            int timeOfDay = (int) (dayTime % 24000L);
            if (day > lastDay) {
                // Cambia el número de día: amanece (también si has dormido y el tiempo ha saltado). Dentro de una cueva no se
                // dice nada: el jugador no puede saber que ya amaneció
                if (!isUnderground(level, BlockPos.containing(player.getEyePosition()))) {
                    ThoughtManager.trigger(Thought.DAWN, 0);
                }
            } else if (lastTimeOfDay < 13000 && timeOfDay >= 13000
                    && !isUnderground(level, BlockPos.containing(player.getEyePosition()))) {
                // Igual que el amanecer: dentro de una cueva no se dice, no puedes saber que anocheció
                ThoughtManager.trigger(Thought.NIGHT, 0);
            }
            lastDay = day;
            lastTimeOfDay = timeOfDay;
        }

        // --- Lluvia ---
        boolean raining = isRaining(level, dimension);
        if (raining && !wasRaining && rainsHere(player, level)) {
            ThoughtManager.trigger(Thought.RAIN, 0);
        }
        wasRaining = raining;

        if (survival) {
            // --- Sobrevivir a una caída fuerte (antes que "vida baja": si ambas coinciden, gana la caída) ---
            checkFall(player, health);

            // --- Vida baja: dispara al bajar del umbral y se rearma al recuperarte ---
            if (!lowHealthArmed && health >= player.getMaxHealth() * 0.7f && health > Config.LOW_HEALTH_POINTS.get()) {
                lowHealthArmed = true;
            }
            if (lowHealthArmed && health > 0 && health <= Config.LOW_HEALTH_POINTS.get()) {
                lowHealthArmed = false;
                ThoughtManager.trigger(Thought.LOW_HEALTH, 0);
            }

            // --- Hambre ---
            if (!hungryArmed && food >= Math.min(20, Config.HUNGRY_FOOD_LEVEL.get() + 4)) {
                hungryArmed = true;
            }
            if (hungryArmed && food <= Config.HUNGRY_FOOD_LEVEL.get()) {
                hungryArmed = false;
                ThoughtManager.trigger(Thought.HUNGRY, 0);
            }

            // --- Herramienta en la mano con poca durabilidad ---
            checkToolLow(player);

            // --- Inventario lleno (al llenarse el último hueco, sin una pantalla abierta) ---
            if (inventoryFull && !wasInventoryFull && mc.screen == null) {
                ThoughtManager.trigger(Thought.INVENTORY_FULL, 0);
            }
        }
        wasInventoryFull = inventoryFull;

        // --- Creeper cerca (se mira cada 5 ticks, buscar entidades no es gratis) ---
        if (player.tickCount % 5 == 0 && survival) {
            double distance = Config.CREEPER_DISTANCE.get();
            List<Creeper> creepers = level.getEntitiesOfClass(Creeper.class, player.getBoundingBox().inflate(distance), Creeper::isAlive);
            for (Creeper creeper : creepers) {
                if (creeper.distanceTo(player) <= distance) {
                    ThoughtManager.trigger(Thought.CREEPER, 0);
                    break;
                }
            }
        }

        // --- Cueva profunda: al bajar de Y = 0 (la capa de deepslate). Se rearma al subir a la superficie ---
        boolean deep = isDeepCave(player, level, dimension);
        if (deepCaveArmed && deep) {
            deepCaveArmed = false;
            ThoughtManager.trigger(Thought.DEEP_CAVE, 20);
        } else if (!deepCaveArmed && player.getY() > 12) {
            deepCaveArmed = true;
        }

        // --- Oscuridad: solo bajo tierra, con poca luz y durante 3 segundos seguidos ---
        if (dimension == Level.OVERWORLD && survival && isDarkCave(player, level)) {
            if (++darkTicks >= 60) {
                darkTicks = 0;
                ThoughtManager.trigger(Thought.DARK, 0);
            }
        } else {
            darkTicks = 0;
        }

        // --- Cuarta pared: ¿has puesto una luz tras decir la frase de oscuridad? ---
        if (darkReliefUntil > 0) {
            BlockPos eyes = BlockPos.containing(player.getEyePosition());
            if (ThoughtManager.ticks() > darkReliefUntil || dimension != Level.OVERWORLD) {
                darkReliefUntil = 0;
            } else if (isUnderground(level, eyes)
                    && level.getBrightness(LightLayer.BLOCK, eyes) >= Math.max(8, darkReliefBaseline + 5)) {
                // La luz de bloque (antorchas, linternas, lava...) subió de golpe: respuesta con un pequeño retraso
                darkReliefUntil = 0;
                ThoughtManager.trigger(Thought.DARK_RELIEF, 14);
            }
        }

        // --- Mantener pulsado el ataque también cuenta como atacar (cada 0,5 s) ---
        if (mc.options.keyAttack.isDown() && player.tickCount % 10 == 0) {
            onAttack();
        }

        // --- Diamantes: al coger uno, o al mirar una mena de diamante ---
        boolean screenOpen = mc.screen != null;
        if (screenOpen && !screenWasOpen) {
            // Se abre una pantalla (un cofre, el inventario...): se apuntan los diamantes que llevabas
            diamondsWhenScreenOpened = prevDiamonds;
        }
        if (survival) {
            if (!screenOpen) {
                if (screenWasOpen && diamonds > diamondsWhenScreenOpened) {
                    // Acabas de cerrar una pantalla y llevas más diamantes que al abrirla: los sacaste de un cofre
                    // (mover objetos con una pantalla abierta no es "recoger" del suelo, así que no se veía antes)
                    tryDiamond(mc);
                } else if (diamonds > prevDiamonds) {
                    tryDiamond(mc);
                } else if (player.tickCount % 4 == 0 && isLookingAtDiamondOre(player, level)) {
                    tryDiamond(mc);
                }
            }
        }
        screenWasOpen = screenOpen;
        prevDiamonds = diamonds;
        prevHealth = health;
        prevFallDistance = player.fallDistance;
    }

    // Avisa una sola vez por herramienta cuando le queda poca durabilidad. Cada herramienta se identifica por su hueco
    // de la barra y su tipo; se "olvida" cuando la reparas (o cambias por otra) y vuelve a tener durabilidad de sobra
    private static void checkToolLow(LocalPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (!held.isDamageableItem() || held.getMaxDamage() < MIN_TOOL_DURABILITY) {
            return;
        }
        String key = player.getInventory().selected + ":" + BuiltInRegistries.ITEM.getKey(held.getItem());
        int remaining = held.getMaxDamage() - held.getDamageValue();
        if (remaining > held.getMaxDamage() * Config.TOOL_LOW_PERCENT.get() / 100.0) {
            lowToolsWarned.remove(key);
        } else if (lowToolsWarned.add(key)) {
            ThoughtManager.trigger(Thought.TOOL_LOW, 0);
        }
    }

    // Aterrizar tras caer 5 bloques o más y perder al menos 1,5 corazones sin morir.
    // Si la caída fue muy alta (fallCriticalBlocks) y te deja con poca vida, es una "caída crítica" y suena otra frase.
    // El daño llega del servidor un instante después, así que se vigila durante 1,5 segundos tras el aterrizaje
    private static void checkFall(LocalPlayer player, float health) {
        long now = ThoughtManager.ticks();
        if (player.onGround() && prevFallDistance >= 5.0f) {
            healthBeforeLanding = prevHealth;
            landingFallDistance = prevFallDistance;
            fallWatchUntil = now + 30;
        }
        if (now < fallWatchUntil && health > 0 && health <= healthBeforeLanding - 3.0f) {
            fallWatchUntil = 0;
            boolean critical = landingFallDistance >= Config.FALL_CRITICAL_BLOCKS.get() && health <= Config.LOW_HEALTH_POINTS.get();
            // Con un pequeño retraso: así no se pisa con el quejido de dolor de Comfy's Voice
            ThoughtManager.trigger(critical ? Thought.FALL_CRITICAL : Thought.FALL_SURVIVED, 25);
        }
    }

    // El diamante tiene reglas propias: la primera vez en cada mundo suena siempre (diamondFirstChance) y las
    // siguientes con la probabilidad normal (30 %). Después de cada vez hay una pausa larga (diamondCooldownSeconds)
    // para que "mirar la mena" y "recoger el diamante" no suenen seguidos
    private static void tryDiamond(Minecraft mc) {
        boolean first = !ThoughtMemory.hasSeenDiamond(mc);
        double chance = first ? Config.DIAMOND_FIRST_CHANCE.get() : Config.chance(Thought.DIAMOND);
        if (ThoughtManager.trigger(Thought.DIAMOND, 0, chance) && first) {
            ThoughtMemory.markDiamondSeen(mc);
        }
    }

    // Lanza un "rayo" desde los ojos hacia donde miras y comprueba si el primer bloque que toca es una mena de diamante
    // (cualquiera con la etiqueta c:ores/diamond, también las de otros mods). Llega más lejos que el alcance del brazo
    private static boolean isLookingAtDiamondOre(LocalPlayer player, ClientLevel level) {
        HitResult hit = player.pick(DIAMOND_SIGHT_BLOCKS, 1.0f, false);
        return hit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK
                && level.getBlockState(block.getBlockPos()).is(Tags.Blocks.ORES_DIAMOND);
    }

    private static int countDiamonds(LocalPlayer player) {
        int total = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(Items.DIAMOND)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static boolean isRaining(ClientLevel level, ResourceKey<Level> dimension) {
        return dimension == Level.OVERWORLD && level.getRainLevel(1.0f) > 0.2f;
    }

    // Llueve en todo el mundo a la vez, pero en el desierto no cae nada, en la nieve nieva y dentro de una cueva no te enteras
    private static boolean rainsHere(LocalPlayer player, ClientLevel level) {
        BlockPos eyes = BlockPos.containing(player.getEyePosition());
        return level.getBiome(eyes).value().getPrecipitationAt(eyes) == Biome.Precipitation.RAIN && !isUnderground(level, eyes);
    }

    private static boolean isDeepCave(LocalPlayer player, ClientLevel level, ResourceKey<Level> dimension) {
        return dimension == Level.OVERWORLD && player.getY() < 0 && !level.canSeeSky(player.blockPosition());
    }

    // "Cueva" = sin cielo encima y a más de 5 bloques por debajo de la superficie (un sótano o un refugio
    // con techo no cuentan, y un bosque de noche tampoco: allí el diálogo no tendría sentido)
    private static boolean isUnderground(ClientLevel level, BlockPos eyes) {
        if (level.canSeeSky(eyes)) {
            return false;
        }
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, eyes.getX(), eyes.getZ());
        return eyes.getY() < surface - 5;
    }

    private static boolean isDarkCave(LocalPlayer player, ClientLevel level) {
        BlockPos eyes = BlockPos.containing(player.getEyePosition());
        return isUnderground(level, eyes) && level.getMaxLocalRawBrightness(eyes) <= Config.DARK_LIGHT_LEVEL.get();
    }

    // Lo llama el ThoughtManager al terminar una frase "dark": durante unos segundos se vigila si aparece una luz
    public static void onDarkSpoken() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        BlockPos eyes = BlockPos.containing(mc.player.getEyePosition());
        darkReliefBaseline = mc.level.getBrightness(LightLayer.BLOCK, eyes);
        darkReliefUntil = ThoughtManager.ticks() + Config.DARK_RELIEF_WINDOW_SECONDS.get() * 20L;
    }

    // El jugador ataca (clic o botón mantenido). Si hay un ser vivo delante, tira el dado del grito de combate.
    // Devuelve true si AHORA suena un grito de combate: Comfy's Voice lo consulta (ver ThoughtsApi) para no poner
    // encima su gruñido de ataque
    public static boolean onAttack() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null || mc.screen != null || player.isSpectator()) {
            return false;
        }
        long now = ThoughtManager.ticks();
        if (now != lastAttackTick) {
            lastAttackTick = now;
            if (canAttackWithMainHand(player) && hasCombatTarget(mc, player, level)) {
                ThoughtManager.trigger(Thought.COMBAT, 0);
            }
        }
        return ThoughtManager.isSpeaking(Thought.COMBAT);
    }

    // Mano vacía o un objeto con el atributo "daño de ataque" (espadas, hachas, picos... y armas de otros mods)
    private static boolean canAttackWithMainHand(LocalPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            return true;
        }
        for (ItemAttributeModifiers.Entry entry : stack.getAttributeModifiers().modifiers()) {
            if (entry.attribute().value() == Attributes.ATTACK_DAMAGE.value() && entry.slot().test(EquipmentSlot.MAINHAND)) {
                return true;
            }
        }
        return false;
    }

    // Hay un objetivo si el cursor apunta a un ser vivo. Si apunta a un bloque es que estás picando, no peleando.
    // Si no apunta a nada (como pasa con los golpes en arco de Better Combat), vale un ser vivo cercano y de frente
    private static boolean hasCombatTarget(Minecraft mc, LocalPlayer player, ClientLevel level) {
        HitResult hit = mc.hitResult;
        if (hit == null || hit.getType() == HitResult.Type.BLOCK) {
            return false;
        }
        if (hit instanceof EntityHitResult entityHit) {
            return isCombatTarget(entityHit.getEntity(), player);
        }
        Vec3 eyes = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(COMBAT_REACH),
                other -> isCombatTarget(other, player))) {
            Vec3 toEntity = entity.position().add(0, entity.getBbHeight() / 2, 0).subtract(eyes);
            if (toEntity.length() <= COMBAT_REACH && toEntity.normalize().dot(look) > 0.3) {
                return true;
            }
        }
        return false;
    }

    // Solo criaturas hostiles (zombis, esqueletos, arañas, slimes, ghasts... y las de otros mods que usen la interfaz
    // Enemy de Minecraft). Cerdos, vacas, aldeanos o lobos no provocan el grito de batalla
    private static boolean isCombatTarget(Entity entity, LocalPlayer player) {
        return entity instanceof Enemy && entity instanceof LivingEntity living && living.isAlive() && living != player
                && !(living instanceof ArmorStand);
    }

    // ¿Se acaba de levantar de la cama? (20 s: la escena de dormir de Cinematics dura unos 8)
    static boolean justSlept() {
        return ThoughtManager.ticks() - lastSleepTick < 400;
    }

    public static void reset() {
        baselineReady = false;
        pendingJoin = false;
        pendingRespawn = false;
        darkReliefUntil = 0;
        lastSleepTick = -10_000L;
        lastAttackTick = -1;
    }
}
