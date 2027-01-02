package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistTargets;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// El contorno blanco en los enemigos que tu próximo golpe puede alcanzar (el mismo contorno del efecto "Brillo" de Minecraft,
// pero solo en tu pantalla: lo activa MinecraftMixin). Se calcula en cada tick con las MISMAS reglas que usa el servidor para
// decidir a quién le das (FistTargets): delante del cuerpo y al alcance de lo que llevas en la mano.
// - a puñetazos o con espada: su alcance; con el enemigo fijado (Tab), él también si el golpe le llegaría
// - con el giro cargado y listo: los que alcanzaría el giro (o el gran giro)
// - con cualquier otra arma (golpe normal de Minecraft): el que tienes en la mira
// Solo monstruos, mobs enfadados contigo, jugadores a los que puedes hacer daño, tu objetivo fijado y lo que acabas de golpear
// (o cualquier criatura, con outlineAllCreatures). Nunca algo invisible.
// Para que no parpadee en el límite: una vez marcado, se quita un poco más lejos de donde se puso
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class ReachHighlight {
    // Cono a cada lado de donde miras (el de los golpes a un enemigo) y margen para quitar la marca
    private static final double CONE_DEGREES = 62.0;
    private static final double KEEP_EXTRA_REACH = 0.3;
    private static final double KEEP_EXTRA_DEGREES = 10.0;
    // Ticks que cuenta como "lo acabas de golpear" (aunque sea un animal o un aldeano)
    private static final int RECENT_TICKS = 100;

    private static Set<Integer> highlighted = new HashSet<>();
    private static final Map<Integer, Long> RECENT = new HashMap<>();
    private static long ticks;

    private ReachHighlight() {
    }

    // Lo pregunta MinecraftMixin en cada fotograma por cada entidad
    public static boolean isHighlighted(Entity entity) {
        return !highlighted.isEmpty() && highlighted.contains(entity.getId());
    }

    // ¿Se ha dibujado en este fotograma algo con el efecto Brillo de verdad? (OutlineOcclusion: entonces no atenúa el contorno)
    private static boolean realGlow;

    public static void markRealGlow() {
        realGlow = true;
    }

    static boolean takeRealGlow() {
        boolean was = realGlow;
        realGlow = false;
        return was;
    }

    // ¿Hay algún enemigo marcado? (LevelRendererOutlineMixin: solo entonces el contorno respeta la profundidad)
    public static boolean anyHighlighted() {
        return !highlighted.isEmpty();
    }

    static Set<Integer> highlightedIds() {
        return highlighted;
    }

    // Tus golpes acertaron a estos: cuentan como enemigos un rato
    static void markHit(List<Integer> ids) {
        for (int id : ids) {
            RECENT.put(id, ticks + RECENT_TICKS);
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !Config.REACH_OUTLINE.get() || !player.isAlive() || player.isSpectator()) {
            highlighted = new HashSet<>();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        RECENT.values().removeIf(until -> until < ticks);
        LivingEntity locked = LockOn.target();
        Set<Integer> next = new HashSet<>();
        for (LivingEntity target : reachable(mc, player, false)) {
            if (shows(player, target, locked)) {
                next.add(target.getId());
            }
        }
        // Los que ya estaban marcados siguen mientras no se pasen del margen
        if (!highlighted.isEmpty()) {
            for (LivingEntity target : reachable(mc, player, true)) {
                if (highlighted.contains(target.getId()) && shows(player, target, locked)) {
                    next.add(target.getId());
                }
            }
        }
        highlighted = next;
    }

    // A quién alcanzaría ahora tu golpe ("keep" = con el margen para no quitar la marca justo en el límite)
    private static List<LivingEntity> reachable(Minecraft mc, LocalPlayer player, boolean keep) {
        double extraReach = keep ? KEEP_EXTRA_REACH : 0.0;
        double cone = CONE_DEGREES + (keep ? KEEP_EXTRA_DEGREES : 0.0);
        // Giro cargado: los de alrededor dentro de su radio
        if (SpinController.isCharging() && SpinController.chargedTicks(0.0f) >= Config.spinChargeTicks()) {
            boolean great = Config.GREAT_SPIN.get() && SpinController.chargedTicks(0.0f) >= Config.greatSpinChargeTicks();
            double radius = (great ? Config.GREAT_SPIN_RADIUS.get() : Config.SPIN_RADIUS.get()) + extraReach;
            AABB area = player.getBoundingBox().inflate(radius, 1.0, radius);
            return player.level().getEntitiesOfClass(LivingEntity.class, area, target -> FistTargets.canHit(player, target)
                    && target.distanceToSqr(player.getX(), target.getY(), player.getZ()) <= radius * radius);
        }
        Strike.Kind kind = Fists.kindOf(player.getMainHandItem());
        if (kind == null) {
            // Otra arma: Minecraft golpea a lo que está en la mira (si está a su alcance)
            if (mc.crosshairPickEntity instanceof LivingEntity target && FistTargets.canHit(player, target)) {
                return List.of(target);
            }
            return List.of();
        }
        double reach = (kind == Strike.Kind.SWORD ? Config.SWORD_REACH.get() : Config.FIST_REACH.get()) + extraReach;
        List<LivingEntity> found = new java.util.ArrayList<>(FistTargets.find(player, cone, reach, 0.0, true));
        // El enemigo fijado: el golpe va a él aunque esté algo más lejos o a un lado (las mismas reglas que el servidor)
        LivingEntity locked = LockOn.target();
        if (locked != null && !found.contains(locked)
                && FistTargets.findWithHint(player, locked.getId(), cone, reach, 0.0, false).contains(locked)) {
            found.add(locked);
        }
        return found;
    }

    private static boolean shows(Player player, LivingEntity target, LivingEntity locked) {
        if (target.isInvisibleTo(player)) {
            return false;
        }
        if (Config.OUTLINE_ALL_CREATURES.get() || target == locked || RECENT.containsKey(target.getId())) {
            return true;
        }
        return target instanceof Enemy || target instanceof Player || (target instanceof Mob mob && mob.isAggressive());
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        highlighted = new HashSet<>();
        RECENT.clear();
    }
}
