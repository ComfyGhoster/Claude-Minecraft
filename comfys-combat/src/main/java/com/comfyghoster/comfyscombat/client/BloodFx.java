package com.comfyghoster.comfyscombat.client;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

// Sangre y gore, solo visual y en cada pantalla (no hace falta red: cada cliente ve cómo golpean a lo que tiene cerca):
// - al herir a algo salen cuadraditos pixelados de "sangre" (partículas de bloque, como las de Minecraft al romper un bloque)
// - el color depende de la criatura: roja la mayoría, gris el esqueleto, verde la araña, morada el enderman...
// - los heridos de gravedad van goteando
// - al morir, el cuerpo explota en una nube de sangre y desaparece (los jugadores no)
// Todo se apaga en los ajustes (blood / gore / bleeding)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class BloodFx {
    // Lo último que se vio de cada criatura: vida, tiempo de herida y si ya explotó
    private static final class Seen {
        float health = Float.NaN;
        int hurtTime;
        boolean burst;
    }

    private static final Map<LivingEntity, Seen> SEEN = ByIdentity.map();
    // Hasta dónde se hace sangre (bloques desde tu cámara)
    private static final double RANGE = 48.0;

    // Si está instalado Comfy's Gore, la sangre la hace él (más completa: gotas que caen, manchas, sangre en pantalla) y aquí no se
    // dibuja nada, para que no salga doble
    private static final boolean GORE_INSTALLED = ModList.get().isLoaded("comfysgore");

    private BloodFx() {
    }

    // Las partículas de sangre de cada tipo de criatura (se buscan una sola vez: antes, para cada ser vivo en cada tick)
    private static final Map<net.minecraft.world.entity.EntityType<?>, BlockParticleOption> BLOOD_BY_TYPE = new java.util.IdentityHashMap<>();

    private static BlockParticleOption bloodParticle(LivingEntity e) {
        return BLOOD_BY_TYPE.computeIfAbsent(e.getType(), type -> new BlockParticleOption(ParticleTypes.BLOCK, bloodOf(e).defaultBlockState()));
    }

    // El bloque cuyas partículas hacen de sangre de esta criatura (por su tipo, y por su nombre si es de otro mod)
    private static Block bloodOf(LivingEntity e) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
        if (has(id, "wither")) {
            return Blocks.BLACK_CONCRETE;
        }
        if (has(id, "skeleton", "stray", "bogged", "silverfish")) {
            return Blocks.LIGHT_GRAY_CONCRETE;
        }
        if (has(id, "slime")) {
            return Blocks.LIME_CONCRETE;
        }
        if (has(id, "spider", "creeper")) {
            return Blocks.GREEN_CONCRETE;
        }
        if (has(id, "ender", "shulker", "witch", "vex")) {
            return Blocks.PURPLE_CONCRETE;
        }
        if (has(id, "piglin", "hoglin", "zoglin")) {
            return Blocks.PINK_CONCRETE;
        }
        if (has(id, "zombie", "husk", "drowned")) {
            return Blocks.GREEN_CONCRETE;
        }
        if (has(id, "magma_cube", "blaze")) {
            return Blocks.ORANGE_CONCRETE;
        }
        if (has(id, "ghast", "snow_golem")) {
            return Blocks.WHITE_CONCRETE;
        }
        if (has(id, "iron_golem")) {
            return Blocks.LIGHT_GRAY_CONCRETE;
        }
        if (has(id, "glow_squid", "warden", "allay")) {
            return Blocks.CYAN_CONCRETE;
        }
        if (has(id, "squid", "phantom", "guardian")) {
            return Blocks.BLUE_CONCRETE;
        }
        if (has(id, "bee")) {
            return Blocks.YELLOW_CONCRETE;
        }
        return Blocks.RED_CONCRETE;
    }

    private static boolean has(String id, String... parts) {
        for (String part : parts) {
            if (id.contains(part)) {
                return true;
            }
        }
        return false;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void spawn(ClientLevel level, BlockParticleOption option, Vec3 at, double spread, double speed, double up, int count) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            double dx = random.nextGaussian();
            double dy = random.nextGaussian() * 0.6;
            double dz = random.nextGaussian();
            double length = Math.max(0.2, Math.sqrt(dx * dx + dy * dy + dz * dz));
            level.addParticle(option, at.x + dx / length * spread * random.nextDouble(), at.y + dy / length * spread * 0.5,
                    at.z + dz / length * spread * random.nextDouble(), dx / length * speed, dy / length * speed + up, dz / length * speed);
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (GORE_INSTALLED || level == null || mc.player == null || mc.isPaused() || !Config.BLOOD.get()) {
            return;
        }
        double amount = Config.BLOOD_AMOUNT.get();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity instanceof ArmorStand || living.distanceToSqr(mc.player) > RANGE * RANGE) {
                continue;
            }
            Seen seen = SEEN.computeIfAbsent(living, k -> new Seen());
            Vec3 center = living.position().add(0.0, living.getBbHeight() * 0.65, 0.0);
            float health = living.getHealth();
            BlockParticleOption option = bloodParticle(living);
            // Herida nueva: sale sangre (más cuanto más daño)
            if (living.hurtTime > seen.hurtTime && !living.isDeadOrDying()) {
                float damage = Float.isNaN(seen.health) ? 2.0f : Math.max(1.0f, seen.health - health);
                int count = (int) Math.round(clamp(4 + damage * 1.3, 4, 26) * amount);
                spawn(level, option, center, 0.15 + living.getBbWidth() * 0.2, 0.16, 0.12, count);
                if (damage >= 3.0f) {
                    level.playLocalSound(center.x, center.y, center.z, SoundEvents.SLIME_SQUISH_SMALL, SoundSource.NEUTRAL, 0.35f,
                            0.7f + level.random.nextFloat() * 0.3f, false);
                }
            }
            // Muy herido: va goteando
            if (Config.BLEEDING.get() && !living.isDeadOrDying() && living.getMaxHealth() > 0.0f
                    && health / living.getMaxHealth() < 0.35f && living.tickCount % 7 == 0) {
                level.addParticle(option, center.x + (level.random.nextDouble() - 0.5) * living.getBbWidth() * 0.6,
                        center.y - living.getBbHeight() * 0.2, center.z + (level.random.nextDouble() - 0.5) * living.getBbWidth() * 0.6,
                        0.0, -0.02, 0.0);
            }
            // Al morir: explota en sangre (una sola vez por muerte)
            if (!living.isDeadOrDying()) {
                seen.burst = false;
            }
            if (!seen.burst && living.isDeadOrDying() && !(living instanceof Player) && Config.GORE.get()) {
                seen.burst = true;
                double size = Math.max(0.6, living.getBbWidth() * living.getBbHeight());
                int count = (int) Math.round((26 + size * 34) * amount);
                spawn(level, option, center, living.getBbWidth() * 0.6, 0.32, 0.18, count);
                // Chorros hacia arriba y trozos que caen más despacio
                spawn(level, option, center.add(0.0, living.getBbHeight() * 0.2, 0.0), 0.2, 0.1, 0.35, (int) Math.round(10 * amount));
                level.playLocalSound(center.x, center.y, center.z, SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 0.8f,
                        0.55f + level.random.nextFloat() * 0.2f, false);
            }
            seen.health = health;
            seen.hurtTime = living.hurtTime;
        }
    }

    // Lo que explotó en sangre ya no se dibuja: desaparece entre la nube (el servidor lo quita al poco)
    @SubscribeEvent
    static void onRender(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (!GORE_INSTALLED && !(entity instanceof Player) && !(entity instanceof ArmorStand) && Config.BLOOD.get() && Config.GORE.get()) {
            Seen seen = SEEN.get(entity);
            // (si revive, por un comando u otro mod, se vuelve a ver)
            if (seen != null && seen.burst && entity.isDeadOrDying()) {
                event.setCanceled(true);
            }
        }
    }
}
