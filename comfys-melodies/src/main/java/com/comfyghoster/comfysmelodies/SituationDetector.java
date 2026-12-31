package com.comfyghoster.comfysmelodies;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

// Mira qué está pasando y devuelve las situaciones activas ORDENADAS POR PRIORIDAD.
// El director toma la primera que tenga canciones; si ninguna tiene, deja sonar la música normal de Minecraft.
// Todo esto corre solo en el cliente y en su propio hilo (el error que hacía crashear Battle Music era justo ese)
@EventBusSubscriber(modid = ComfysMelodies.MODID, value = Dist.CLIENT)
public final class SituationDetector {
    // Último tick (del reloj del cliente) en el que hubo señales de combate
    private static long lastCombatSignal = Long.MIN_VALUE / 2;
    // ... y en el que aún quedaba algún enemigo cerca (al matar al último, la pelea acaba enseguida: ver inCombat)
    private static long lastThreat = Long.MIN_VALUE / 2;
    private static int lastHurtTime;
    private static long clientTicks;
    // ¿EN UNA CUEVA? Con HISTÉRESIS (2026-12-21): al entrar en una cueva su música empieza siempre, así que en la boca de la cueva
    // (donde la detección cambia a cada paso) no debe entrar y salir sin parar. Para "entrar" hay que estar bajo tierra medio segundo
    // seguido; para "salir", 4 segundos seguidos fuera
    private static boolean inCave;
    private static int caveTicks;
    private static int openTicks;
    @Nullable
    private static ClientLevel caveLevel;
    private static final int CAVE_ENTER_TICKS = 10;
    private static final int CAVE_EXIT_TICKS = 80;

    private SituationDetector() {
    }

    // Golpear a un monstruo también cuenta como combate (este evento salta en el cliente al atacar)
    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        if (event.getEntity().level().isClientSide() && event.getTarget() instanceof Enemy) {
            lastCombatSignal = clientTicks;
            lastThreat = clientTicks;
        }
    }

    // Se llama una vez por tick desde el director
    static void tick(Minecraft mc) {
        clientTicks++;
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            lastCombatSignal = Long.MIN_VALUE / 2;
            lastThreat = Long.MIN_VALUE / 2;
            lastHurtTime = 0;
            inCave = false;
            caveLevel = null;
            return;
        }
        updateCave(mc.level, player);
        if (!canFight(player, mc.level)) {
            return;
        }
        // Recibir daño de un monstruo (también flechas de esqueleto, bolas de ghast...: getEntity() es quien disparó)
        if (player.hurtTime > lastHurtTime && player.hurtTime == player.hurtDuration) {
            DamageSource source = player.getLastDamageSource();
            if (source != null && source.getEntity() instanceof Enemy) {
                lastCombatSignal = clientTicks;
                // (aunque te disparen desde lejos, fuera del radio: mientras te den, la pelea sigue)
                lastThreat = clientTicks;
            }
        }
        lastHurtTime = player.hurtTime;
        // Monstruos cerca "en modo ataque" (el servidor avisa al cliente con la marca "agresivo": es la que hace que
        // los zombis levanten los brazos). Si están detrás de una pared solo cuentan si están muy cerca.
        // De paso se mira si QUEDA alguna amenaza cerca: uno en modo ataque, un creeper a punto de explotar o cualquier monstruo
        // pegado a ti (a menos de 6 bloques). Cuando ya no queda ninguna, la música de pelea se va enseguida (ver inCombat)
        if (clientTicks % 5 == 0) {
            double radius = Config.COMBAT_RADIUS.get();
            AABB box = player.getBoundingBox().inflate(radius);
            for (Mob mob : mc.level.getEntitiesOfClass(Mob.class, box, m -> m instanceof Enemy && m.isAlive())) {
                double distSq = mob.distanceToSqr(player);
                if (distSq > radius * radius) {
                    continue;
                }
                // (la visión, que es lo caro, solo se mira en los que atacan)
                boolean attacking = mob.isAggressive() && (distSq <= 64.0 || mob.hasLineOfSight(player));
                boolean fusing = mob instanceof Creeper creeper && creeper.getSwelling(1.0f) > 0.0f;
                if (attacking) {
                    lastCombatSignal = clientTicks;
                }
                if (attacking || fusing || distSq <= 36.0) {
                    lastThreat = clientTicks;
                }
            }
        }
    }

    // Una vez por tick: actualiza el estado "en cueva" con su histéresis (ver inCave). Al cambiar de mundo o de dimensión se toma
    // el valor de golpe, sin esperas
    private static void updateCave(ClientLevel level, LocalPlayer player) {
        BlockPos eyes = BlockPos.containing(player.getEyePosition());
        boolean raw = level.dimension() == Level.OVERWORLD && (isUnderground(level, eyes) || isCaveBiome(level, eyes));
        if (level != caveLevel) {
            caveLevel = level;
            inCave = raw;
            caveTicks = 0;
            openTicks = 0;
            return;
        }
        if (raw) {
            caveTicks++;
            openTicks = 0;
        } else {
            openTicks++;
            caveTicks = 0;
        }
        if (!inCave && caveTicks >= CAVE_ENTER_TICKS) {
            inCave = true;
        } else if (inCave && openTicks >= CAVE_EXIT_TICKS) {
            inCave = false;
        }
    }

    private static boolean canFight(LocalPlayer player, ClientLevel level) {
        return !player.isCreative() && !player.isSpectator() && level.getDifficulty() != Difficulty.PEACEFUL;
    }

    // En pelea: hubo señales de combate hace poco (como mucho combatHoldSeconds) Y aún queda algún enemigo cerca (o lo había hace menos
    // de combatEndSeconds: al matar al último, o si huyen todos, la música de pelea se va casi enseguida)
    public static boolean inCombat() {
        return clientTicks - lastCombatSignal <= Config.COMBAT_HOLD_SECONDS.get() * 20L
                && clientTicks - lastThreat <= Config.COMBAT_END_SECONDS.get() * 20L;
    }

    // Para /melodies info
    public static long ticksSinceThreat() {
        return clientTicks - lastThreat;
    }

    // Lista de situaciones activas, de mayor a menor prioridad
    public static List<Situation> detect(Minecraft mc) {
        List<Situation> list = new ArrayList<>(4);
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            list.add(Situation.MENU);
            return list;
        }

        // 1-2. Barras de jefe en pantalla. La del asalto illager es una barra más, se distingue por su texto
        boolean boss = false;
        boolean raid = false;
        for (LerpingBossEvent bar : mc.gui.getBossOverlay().events.values()) {
            if (isRaidBar(bar)) {
                raid = true;
            } else if (!isFinishedRaidBar(bar)) {
                boss = true;
            }
        }
        // Opciones para escuchar la música sin cortes: sin música de jefes/asaltos, las barras se ignoran
        if (!Config.BOSS_MUSIC.get()) {
            boss = false;
            raid = false;
        }
        if (boss) {
            list.add(Situation.BOSS);
        }
        if (raid) {
            list.add(Situation.RAID);
        }
        // 2b. LUNA ZOMBIE (la decide Comfy's Scary Monsters, opcional): de noche en el Overworld su tema manda sobre todo menos jefes y
        // asaltos, también durante las peleas (es un tema de acción: las peleas de esa noche son parte del evento). En una cueva no:
        // allí siguen la música de la cueva y la de combate de siempre
        if (Config.ZOMBIE_MOON_MUSIC.get() && level.dimension() == Level.OVERWORLD && !inCave && isNight(level)
                && ScaryMonstersCompat.isZombieMoon(level)) {
            list.add(Situation.ZOMBIE_MOON);
        }
        // 3. Combate. Si no hay música de jefe o de asalto, se usa la de combate. EN UNA CUEVA (Overworld) la pelea normal NO cambia la
        // música: manda la ambiental de la cueva (para poder apreciarla). Los jefes y los asaltos sí la cambian
        boolean caveCalm = level.dimension() == Level.OVERWORLD && Config.CAVE_KEEPS_MUSIC.get() && !player.isUnderWater() && inCave;
        if (boss || raid || (Config.COMBAT_MUSIC.get() && inCombat() && !caveCalm)) {
            list.add(Situation.COMBAT);
        }

        // 4-5. Lugar y momento del día
        if (level.dimension() == Level.NETHER) {
            list.add(Situation.NETHER);
        } else if (level.dimension() == Level.END) {
            list.add(Situation.END);
        } else {
            if (player.isUnderWater()) {
                list.add(Situation.UNDERWATER);
            }
            // (con histéresis: ver updateCave)
            if (inCave) {
                list.add(Situation.CAVE);
            }
            list.add(isNight(level) ? Situation.NIGHT : Situation.DAY);
        }
        return list;
    }

    private static boolean isRaidBar(LerpingBossEvent bar) {
        return "event.minecraft.raid".equals(translationKey(bar));
    }

    // Victoria o derrota del asalto: la barra sigue un rato en pantalla, pero ya no hay pelea
    private static boolean isFinishedRaidBar(LerpingBossEvent bar) {
        String key = translationKey(bar);
        return key != null && key.startsWith("event.minecraft.raid");
    }

    @Nullable
    private static String translationKey(LerpingBossEvent bar) {
        return bar.getName().getContents() instanceof TranslatableContents t ? t.getKey() : null;
    }

    // Noche = de 13000 a 23000 (cuando salen los monstruos). En dimensiones sin ciclo de día siempre es "día"
    private static boolean isNight(ClientLevel level) {
        if (level.dimensionType().hasFixedTime()) {
            return false;
        }
        long time = level.getDayTime() % 24000L;
        return time >= 13000L && time < 23000L;
    }

    // ¿Es un BIOMA DE CUEVA (de Minecraft o de cualquier mod: Terralith, Biomes O' Plenty, Regions Unexplored, Deeper Darker...)?
    // Por la etiqueta común c:is_cave o, si el mod no la pone, por el nombre (cave, cavern, grotto, deep_dark, underground...). En un
    // bioma de cueva suena la música de cuevas aunque se vea un poco de cielo por una entrada
    private static boolean isCaveBiome(ClientLevel level, BlockPos pos) {
        net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome = level.getBiome(pos);
        if (biome.is(net.neoforged.neoforge.common.Tags.Biomes.IS_CAVE)) {
            return true;
        }
        String id = biome.unwrapKey().map(k -> k.location().getPath()).orElse("");
        return id.contains("cave") || id.contains("cavern") || id.contains("grotto") || id.contains("deep_dark") || id.contains("underground")
                || id.contains("depths");
    }

    // "Cueva" = sin cielo encima y a más de 8 bloques bajo la superficie, o a más de 3 casi sin luz del cielo (una casa con techo no cuenta)
    private static boolean isUnderground(ClientLevel level, BlockPos eyes) {
        if (level.canSeeSky(eyes)) {
            return false;
        }
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, eyes.getX(), eyes.getZ());
        // (o más somero pero casi sin luz del cielo: una cueva poco profunda, no una casa con ventanas)
        return eyes.getY() < surface - 8 || (eyes.getY() < surface - 3 && level.getBrightness(net.minecraft.world.level.LightLayer.SKY, eyes) <= 2);
    }

    // Para /melodies info
    public static Component describeCombat() {
        return Component.translatable("comfysmelodies.info.combat", Component.translatable(inCombat() ? "gui.yes" : "gui.no"),
                secondsSince(lastCombatSignal), secondsSince(lastThreat));
    }

    private static String secondsSince(long tick) {
        return tick < 0 ? "-" : (clientTicks - tick) / 20L + " s";
    }
}
