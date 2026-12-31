package com.comfyghoster.comfysfauna.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.comfyghoster.comfysfauna.BouncePayload;
import com.comfyghoster.comfysfauna.ComfysFauna;
import com.comfyghoster.comfysfauna.Config;
import com.comfyghoster.comfysfauna.LandPayload;
import com.comfyghoster.comfysfauna.Standable;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EN EL CLIENTE:
//  - Tu personaje: al CAER encima de un animal pisable rebotas un poco hacia arriba (más si caes de más alto; manteniendo SALTAR, como
//    en una cama elástica) y se avisa al servidor (que hace sonar al animal y avisa a todos). Mientras estás de pie encima, el animal te
//    lleva al andar
//  - Todos los animales pisables: el BOTE al pisarlos (se aplastan y se ensanchan, y rebotan con una oscilación que se apaga) y un leve
//    balanceo mientras alguien está encima
@EventBusSubscriber(modid = ComfysFauna.MODID, value = Dist.CLIENT)
public final class ClientFauna {
    // Bote en curso de cada animal: cuándo empezó (tiempo de juego) y su fuerza
    private record Squash(long start, float strength) {
    }

    private static final Map<Integer, Squash> SQUASHES = new HashMap<>();
    // Animales con alguien encima ahora mismo (para el balanceo)
    private static final Set<Integer> RIDDEN = new HashSet<>();
    // Los que se están dibujando con nuestra escala (para deshacerla al acabar)
    private static final Set<LivingEntity> SCALED = new HashSet<>();

    // Tu velocidad vertical y si estabas en el suelo al empezar el tick
    private static double fallSpeed;
    private static boolean wasOnGround = true;

    private ClientFauna() {
    }

    @SubscribeEvent
    static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        if (event.getEntity() instanceof LocalPlayer player) {
            fallSpeed = player.getDeltaMovement().y;
            wasOnGround = player.onGround();
        }
    }

    @SubscribeEvent
    static void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) {
            return;
        }
        // Quién está encima de qué (todos los jugadores que se ven): para el balanceo
        if (player.tickCount % 2 == 0) {
            RIDDEN.clear();
            for (Player p : player.level().players()) {
                Entity under = Standable.below(p);
                if (under != null && p.onGround()) {
                    RIDDEN.add(under.getId());
                }
            }
        }
        if (!Config.standable || player.isSpectator() || player.isPassenger()) {
            return;
        }
        Entity animal = Standable.below(player);
        if (animal == null) {
            return;
        }
        // ATERRIZAJE: venía cayendo y ahora está de pie sobre el animal
        if (!wasOnGround && player.onGround() && fallSpeed < -0.2) {
            float speed = (float) -fallSpeed;
            boolean baby = animal instanceof LivingEntity living && living.isBaby();
            double strength = Config.BOUNCE_STRENGTH.get();
            boolean jump = Minecraft.getInstance().options.keyJump.isDown();
            // El rebote: devuelve algo más de la mitad de la velocidad con la que caía (así cada bote es más bajo y enseguida te quedas de
            // pie); una caída corta (subirse de un salto) no rebota. Manteniendo saltar, como una cama elástica suave
            if (strength > 0.0 && (speed > 0.42 || jump)) {
                double up = Math.min(0.8, speed * 0.55) * strength * (baby ? 1.15 : 1.0);
                if (jump) {
                    up += 0.3 * strength;
                }
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x, up, v.z);
                player.setOnGround(false);
            }
            player.resetFallDistance();
            PacketDistributor.sendToServer(new LandPayload(animal.getId(), speed));
            return;
        }
        // DE PIE ENCIMA: el animal te lleva al andar (lo que se ha movido él este tick)
        if (player.onGround()) {
            double dx = animal.getX() - animal.xo;
            double dy = animal.getY() - animal.yo;
            double dz = animal.getZ() - animal.zo;
            if (dx * dx + dy * dy + dz * dz > 1.0e-6 && dx * dx + dz * dz < 1.0) {
                player.move(MoverType.SELF, new Vec3(dx, Math.max(0.0, dy), dz));
            }
        }
    }

    // El aviso del servidor: este animal ha recibido un pisotón
    public static void onBounce(BouncePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity animal = mc.level.getEntity(payload.animalId());
        if (animal == null) {
            return;
        }
        SQUASHES.put(animal.getId(), new Squash(mc.level.getGameTime(), payload.strength()));
        // Unas nubecitas saliendo de debajo de los pies
        int count = 3 + Math.round(payload.strength() * 6);
        double top = animal.getBoundingBox().maxY;
        for (int i = 0; i < count; i++) {
            double angle = mc.level.random.nextDouble() * Math.PI * 2.0;
            double r = animal.getBbWidth() * 0.5;
            mc.level.addParticle(ParticleTypes.POOF, animal.getX() + Math.cos(angle) * r, top - 0.1, animal.getZ() + Math.sin(angle) * r,
                    Math.cos(angle) * 0.06, 0.02, Math.sin(angle) * 0.06);
        }
        DevFaunaTest.bounced(payload.strength());
    }

    // EL BOTE al dibujarlo: escala alrededor de sus pies (aplastado y ancho, luego estirado, y así hasta quedarse quieto)
    @SubscribeEvent
    static void onRenderPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        Squash squash = SQUASHES.get(entity.getId());
        boolean ridden = RIDDEN.contains(entity.getId());
        if (squash == null && !ridden) {
            return;
        }
        float partial = event.getPartialTick();
        float s = 0.0f;
        if (squash != null) {
            float t = (entity.level().getGameTime() - squash.start) + partial;
            if (t > 40.0f) {
                SQUASHES.remove(entity.getId());
            } else {
                // Una oscilación amortiguada: primero se aplasta (s > 0), luego se estira (s < 0)... Las crías, más rápido y agudo
                float freq = entity.isBaby() ? 1.25f : 0.85f;
                s = squash.strength * (float) Math.exp(-t / 6.0) * Mth.cos(t * freq);
            }
        }
        if (ridden) {
            // Con alguien encima: algo aplastado por el peso y con un leve vaivén
            float time = entity.tickCount + partial;
            s += 0.06f + 0.025f * Mth.sin(time * 0.35f);
        }
        if (Math.abs(s) < 0.001f) {
            return;
        }
        float sy = 1.0f - 0.38f * s;
        float sxz = 1.0f + 0.22f * s;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.scale(sxz, sy, sxz);
        SCALED.add(entity);
    }

    @SubscribeEvent
    static void onRenderPost(RenderLivingEvent.Post<?, ?> event) {
        if (SCALED.remove(event.getEntity())) {
            event.getPoseStack().popPose();
        }
    }
}
