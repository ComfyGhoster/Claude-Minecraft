package com.comfyghoster.comfyscompanions;

import java.lang.reflect.Method;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

// Compatibilidad opcional con la "Life Bottle" (poción de vida arrojadiza) del mod Cardiac, para que también cure a Asha.
// No dependemos de Cardiac al compilar: se reconocen sus entidades por su nombre y se lee su "vida" por reflexión.
//
// Cómo funciona la botella: al romperse suelta entre 5 y 14 "orbes de vida" que vuelan hacia el jugador más cercano y lo curan.
// - Si la botella le da DIRECTAMENTE a Asha, ella se queda con el 100 % de la curación.
// - Si cae al suelo con Asha y con el jugador cerca (4 bloques), la curación se reparte entre los dos con un porcentaje
//   al azar (Asha se queda entre el 30 % y el 70 %). Las orbes de Asha no vuelan: le curan al instante, con corazones.
// - Si solo Asha está cerca, se lo lleva todo; si solo el jugador, no cambia nada.
@EventBusSubscriber(modid = ComfysCompanions.MODID)
public class CardiacCompat {
    private static final ResourceLocation BOTTLE = ResourceLocation.fromNamespaceAndPath("cardiac", "thrown_life_bottle");
    private static final ResourceLocation ORB = ResourceLocation.fromNamespaceAndPath("cardiac", "life_orb");
    // Radio (bloques) alrededor del impacto en el que Asha y el jugador "están juntos" para repartirse la curación
    private static final double SHARE_RADIUS = 4.0;

    // El reparto de la botella que acaba de romperse (las orbes aparecen en ese mismo tick)
    private static final class Split {
        final ServerLevel level;
        final long tick;
        final Vec3 pos;
        final CompanionEntity asha;
        final float ashaShare;
        float totalLife;
        float ashaLife;

        Split(ServerLevel level, long tick, Vec3 pos, CompanionEntity asha, float ashaShare) {
            this.level = level;
            this.tick = tick;
            this.pos = pos;
            this.asha = asha;
            this.ashaShare = ashaShare;
        }
    }

    @Nullable
    private static Split current;
    private static boolean lifeMethodResolved;
    @Nullable
    private static Method getLife;

    private CardiacCompat() {
    }

    // La botella se rompe: decide si Asha se lleva parte o toda la curación
    @SubscribeEvent
    static void onBottleImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile().level() instanceof ServerLevel level) || !isType(event.getProjectile(), BOTTLE)) {
            return;
        }
        Vec3 pos = event.getRayTraceResult().getLocation();
        CompanionEntity asha = null;
        boolean direct = false;
        // La botella que se lanza ella misma a los pies para curarse: toda la curación es suya
        if (event.getProjectile().getOwner() instanceof CompanionEntity thrower && thrower.isAlive()
                && thrower.position().distanceToSqr(pos) <= SHARE_RADIUS * SHARE_RADIUS) {
            current = new Split(level, level.getGameTime(), pos, thrower, 1.0f);
            return;
        }
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof CompanionEntity target) {
            asha = target;
            direct = true;
        } else {
            asha = nearestAsha(level, pos);
        }
        if (asha == null) {
            current = null;
            return;
        }
        float share;
        if (direct || !playerNear(level, pos)) {
            share = 1.0f;
        } else {
            share = 0.3f + level.getRandom().nextFloat() * 0.4f;
        }
        current = new Split(level, level.getGameTime(), pos, asha, share);
    }

    // Aparece una orbe de vida: si le toca a Asha, se cancela y se le cura directamente
    @SubscribeEvent
    static void onOrbJoin(EntityJoinLevelEvent event) {
        Split split = current;
        if (split == null || event.getLevel() != split.level || !isType(event.getEntity(), ORB)) {
            return;
        }
        if (split.level.getGameTime() != split.tick || event.getEntity().position().distanceToSqr(split.pos) > 9.0) {
            return;
        }
        float life = lifeOf(event.getEntity());
        if (life <= 0.0f) {
            return;
        }
        split.totalLife += life;
        // Reparto "goloso": cada orbe va a Asha mientras su parte acumulada esté por debajo de su porcentaje
        if (split.ashaLife < split.ashaShare * split.totalLife && split.asha.isAlive()) {
            split.ashaLife += life;
            split.asha.receiveHealing(life);
            event.setCanceled(true);
        }
    }

    private static boolean isType(Entity entity, ResourceLocation id) {
        return id.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    @Nullable
    private static CompanionEntity nearestAsha(ServerLevel level, Vec3 pos) {
        List<CompanionEntity> list = level.getEntitiesOfClass(CompanionEntity.class,
                new net.minecraft.world.phys.AABB(pos, pos).inflate(SHARE_RADIUS), CompanionEntity::isAlive);
        CompanionEntity best = null;
        for (CompanionEntity candidate : list) {
            if (best == null || candidate.position().distanceToSqr(pos) < best.position().distanceToSqr(pos)) {
                best = candidate;
            }
        }
        return best;
    }

    private static boolean playerNear(ServerLevel level, Vec3 pos) {
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && player.position().distanceToSqr(pos) <= SHARE_RADIUS * SHARE_RADIUS) {
                return true;
            }
        }
        return false;
    }

    // Lee la vida de la orbe (su método getLife) por reflexión
    private static float lifeOf(Entity orb) {
        if (!lifeMethodResolved) {
            lifeMethodResolved = true;
            try {
                getLife = orb.getClass().getMethod("getLife");
            } catch (ReflectiveOperationException e) {
                ComfysCompanions.LOGGER.warn("Cardiac's life orb has no getLife(); Asha will not share the Life Bottle healing", e);
            }
        }
        if (getLife == null) {
            return 0.0f;
        }
        try {
            return ((Number) getLife.invoke(orb)).floatValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            getLife = null;
            return 0.0f;
        }
    }
}
