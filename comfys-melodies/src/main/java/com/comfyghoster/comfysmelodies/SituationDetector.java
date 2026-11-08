package com.comfyghoster.comfysmelodies;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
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
    private static int lastHurtTime;
    private static long clientTicks;

    private SituationDetector() {
    }

    // Golpear a un monstruo también cuenta como combate (este evento salta en el cliente al atacar)
    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        if (event.getEntity().level().isClientSide() && event.getTarget() instanceof Enemy) {
            lastCombatSignal = clientTicks;
        }
    }

    // Se llama una vez por tick desde el director
    static void tick(Minecraft mc) {
        clientTicks++;
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            lastCombatSignal = Long.MIN_VALUE / 2;
            return;
        }
        if (!canFight(player, mc.level)) {
            return;
        }
        // Recibir daño de un monstruo (también flechas de esqueleto, bolas de ghast...: getEntity() es quien disparó)
        if (player.hurtTime > lastHurtTime && player.hurtTime == player.hurtDuration) {
            DamageSource source = player.getLastDamageSource();
            if (source != null && source.getEntity() instanceof Enemy) {
                lastCombatSignal = clientTicks;
            }
        }
        lastHurtTime = player.hurtTime;
        // Monstruos cerca "en modo ataque" (el servidor avisa al cliente con la marca "agresivo": es la que hace que
        // los zombis levanten los brazos). Si están detrás de una pared solo cuentan si están muy cerca
        if (clientTicks % 5 == 0) {
            double radius = Config.COMBAT_RADIUS.get();
            AABB box = player.getBoundingBox().inflate(radius);
            for (Mob mob : mc.level.getEntitiesOfClass(Mob.class, box, m -> m instanceof Enemy && m.isAlive() && m.isAggressive())) {
                double distSq = mob.distanceToSqr(player);
                if (distSq <= radius * radius && (distSq <= 64.0 || mob.hasLineOfSight(player))) {
                    lastCombatSignal = clientTicks;
                    break;
                }
            }
        }
    }

    private static boolean canFight(LocalPlayer player, ClientLevel level) {
        return !player.isCreative() && !player.isSpectator() && level.getDifficulty() != Difficulty.PEACEFUL;
    }

    public static boolean inCombat() {
        return clientTicks - lastCombatSignal <= Config.COMBAT_HOLD_SECONDS.get() * 20L;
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
        if (boss) {
            list.add(Situation.BOSS);
        }
        if (raid) {
            list.add(Situation.RAID);
        }
        // 3. Combate. Si no hay música de jefe o de asalto, se usa la de combate
        if (boss || raid || inCombat()) {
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
            if (isUnderground(level, BlockPos.containing(player.getEyePosition()))) {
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

    // "Cueva" = sin cielo encima y a más de 8 bloques bajo la superficie (un sótano o una casa con techo no cuentan)
    private static boolean isUnderground(ClientLevel level, BlockPos eyes) {
        if (level.canSeeSky(eyes)) {
            return false;
        }
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, eyes.getX(), eyes.getZ());
        return eyes.getY() < surface - 8;
    }

    // Para /melodies info
    public static String describeCombat() {
        long ago = (clientTicks - lastCombatSignal) / 20L;
        return inCombat() ? "yes (last signal " + ago + "s ago)" : "no";
    }
}
