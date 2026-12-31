package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.Map;

import com.comfyghoster.comfyscombat.ClashSlide;
import com.comfyghoster.comfyscombat.ComfysCombat;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// EL DESLIZAMIENTO TRAS UN CHOQUE DE ESPADAS, en pantalla: los dos salen despedidos hacia atrás y RESBALAN sobre las suelas, agachados
// (una pierna delante frenando, la otra atrás), los brazos abiertos para no perder el equilibrio, y levantando polvo del suelo por donde
// pasan. Sin quitar el control: solo te aleja (al jugador lo desliza este ordenador; al zombi, el servidor con ClashSlide)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class ClashSkid {
    private static final int LENGTH = 16;

    // Quién está resbalando y cuántos ticks le quedan de polvo
    private static final Map<Entity, Integer> DUST = ByIdentity.map();
    // El deslizamiento del jugador local
    private static Vec3 dir;
    private static double speed;
    private static int left;

    private ClashSkid() {
    }

    // (al salir del mundo, reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        dir = null;
        left = 0;
        DUST.clear();
    }

    // Lo llama DuelClient al recibir el choque: el jugador local y su rival (el zombi) salen deslizándose
    static void start(LocalPlayer player, Entity rival, float power) {
        // Montado no se desliza agachado (la montura es la que se mueve): solo el rival, si va a pie
        if (player.isPassenger()) {
            if (rival instanceof Mob mob && !mob.isPassenger()) {
                MobAnimator.play(mob, skid(), 1);
                DUST.put(rival, ClashSlide.TICKS);
            }
            return;
        }
        Vec3 away = player.position().subtract(rival.position());
        away = new Vec3(away.x, 0.0, away.z);
        if (away.lengthSqr() > 1.0E-4) {
            dir = away.normalize();
            speed = ClashSlide.SPEED * power;
            left = ClashSlide.TICKS;
            player.setSprinting(false);
        }
        FistAnimator.playCustom(player, skid(), 1);
        DUST.put(player, ClashSlide.TICKS);
        if (rival instanceof Mob mob && !mob.isPassenger()) {
            MobAnimator.play(mob, skid(), 1);
            DUST.put(rival, ClashSlide.TICKS);
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        LocalPlayer player = mc.player;
        if (player != null && dir != null) {
            if (left-- <= 0 || player.isInWater() || player.horizontalCollision && left < ClashSlide.TICKS - 2) {
                dir = null;
            } else {
                Vec3 m = player.getDeltaMovement();
                player.setDeltaMovement(dir.x * speed, m.y, dir.z * speed);
                speed *= ClashSlide.DECAY;
            }
        }
        DUST.entrySet().removeIf(entry -> {
            Entity e = entry.getKey();
            int ticks = entry.getValue();
            if (e.isRemoved() || ticks <= 0) {
                return true;
            }
            entry.setValue(ticks - 1);
            dust(e, ticks / (float) ClashSlide.TICKS);
            return false;
        });
    }

    // Polvo del bloque que pisa, saliendo de los dos pies hacia atrás (más al principio, cuando va más rápido)
    private static void dust(Entity e, float strength) {
        if (!e.onGround()) {
            return;
        }
        BlockPos below = BlockPos.containing(e.getX(), e.getY() - 0.2, e.getZ());
        BlockState state = e.level().getBlockState(below);
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        Vec3 v = e.getDeltaMovement();
        float yaw = (e instanceof LivingEntity living ? living.yBodyRot : e.getYRot()) * Mth.DEG_TO_RAD;
        double sx = Mth.cos(yaw) * 0.18;
        double sz = Mth.sin(yaw) * 0.18;
        int count = 1 + Math.round(3.0f * strength);
        for (int i = 0; i < count; i++) {
            double side = (i & 1) == 0 ? 1.0 : -1.0;
            double x = e.getX() + sx * side + (e.getRandom().nextDouble() - 0.5) * 0.2;
            double z = e.getZ() + sz * side + (e.getRandom().nextDouble() - 0.5) * 0.2;
            e.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), x, e.getY() + 0.05, z, -v.x * 0.6,
                    0.08 + e.getRandom().nextDouble() * 0.1, -v.z * 0.6);
        }
        if (strength > 0.4f && e.getRandom().nextFloat() < 0.6f) {
            e.level().addParticle(ParticleTypes.POOF, e.getX(), e.getY() + 0.1, e.getZ(), -v.x * 0.15, 0.02, -v.z * 0.15);
        }
    }

    private static KeyframeAnimation skidAnim;

    // El golpe echa el cuerpo atrás con los brazos abiertos (con rebote), y enseguida se agacha a resbalar: pierna derecha delante
    // frenando (rodilla doblada), la izquierda atrás, el cuerpo inclinado hacia delante contra el empujón; al acabar, se incorpora
    private static KeyframeAnimation skid() {
        if (skidAnim == null) {
            skidAnim = build("clash_skid", LENGTH, false, a -> {
                key(a.body.pitch, 0, 0, Ease.LINEAR);
                key(a.body.pitch, 2, 14, Ease.OUTQUAD);
                key(a.body.pitch, 5, -14, Ease.OUTBACK);
                key(a.body.pitch, 11, -10, Ease.INOUTSINE);
                key(a.body.pitch, LENGTH, 0, Ease.OUTBACK);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 2, -0.04, Ease.OUTQUAD);
                key(a.body.y, 5, -0.24, Ease.OUTBACK);
                key(a.body.y, 11, -0.2, Ease.INOUTSINE);
                key(a.body.y, LENGTH, 0, Ease.OUTBACK);
                key(a.body.yaw, 0, 0, Ease.LINEAR);
                key(a.body.yaw, 5, -12, Ease.OUTBACK);
                key(a.body.yaw, LENGTH, 0, Ease.INOUTSINE);
                key(a.head.pitch, 0, 0, Ease.LINEAR);
                key(a.head.pitch, 2, -12, Ease.OUTQUAD);
                key(a.head.pitch, 5, 10, Ease.OUTBACK);
                key(a.head.pitch, LENGTH, 0, Ease.INOUTSINE);
                // Brazo de la espada: sale despedido hacia fuera y queda bajo, a un lado; el otro abierto para equilibrar
                key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
                key(a.rightArm.pitch, 2, -105, Ease.OUTQUAD);
                key(a.rightArm.pitch, 5, -40, Ease.OUTBACK);
                key(a.rightArm.pitch, 11, -35, Ease.INOUTSINE);
                key(a.rightArm.pitch, LENGTH, 0, Ease.OUTBACK);
                key(a.rightArm.roll, 0, 0, Ease.LINEAR);
                key(a.rightArm.roll, 2, 45, Ease.OUTQUAD);
                key(a.rightArm.roll, 5, 32, Ease.OUTBACK);
                key(a.rightArm.roll, LENGTH, 0, Ease.INOUTSINE);
                key(a.rightArm.bend, 0, 0, Ease.LINEAR);
                key(a.rightArm.bend, 5, -25, Ease.OUTBACK);
                key(a.rightArm.bend, LENGTH, 0, Ease.INOUTSINE);
                key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
                key(a.leftArm.pitch, 2, -70, Ease.OUTQUAD);
                key(a.leftArm.pitch, 5, -55, Ease.OUTBACK);
                key(a.leftArm.pitch, 11, -48, Ease.INOUTSINE);
                key(a.leftArm.pitch, LENGTH, 0, Ease.OUTBACK);
                key(a.leftArm.roll, 0, 0, Ease.LINEAR);
                key(a.leftArm.roll, 2, -60, Ease.OUTQUAD);
                key(a.leftArm.roll, 5, -50, Ease.OUTBACK);
                key(a.leftArm.roll, LENGTH, 0, Ease.INOUTSINE);
                key(a.leftArm.bend, 0, 0, Ease.LINEAR);
                key(a.leftArm.bend, 5, -18, Ease.OUTBACK);
                key(a.leftArm.bend, LENGTH, 0, Ease.INOUTSINE);
                // Piernas: delante la derecha frenando, atrás la izquierda; las dos rodillas dobladas (agachado)
                key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
                key(a.rightLeg.pitch, 2, -20, Ease.OUTQUAD);
                key(a.rightLeg.pitch, 5, -42, Ease.OUTBACK);
                key(a.rightLeg.pitch, 11, -38, Ease.INOUTSINE);
                key(a.rightLeg.pitch, LENGTH, 0, Ease.OUTBACK);
                key(a.rightLeg.bend, 0, 0, Ease.LINEAR);
                key(a.rightLeg.bend, 5, 48, Ease.OUTBACK);
                key(a.rightLeg.bend, 11, 42, Ease.INOUTSINE);
                key(a.rightLeg.bend, LENGTH, 0, Ease.OUTBACK);
                key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
                key(a.leftLeg.pitch, 2, 12, Ease.OUTQUAD);
                key(a.leftLeg.pitch, 5, 30, Ease.OUTBACK);
                key(a.leftLeg.pitch, 11, 26, Ease.INOUTSINE);
                key(a.leftLeg.pitch, LENGTH, 0, Ease.OUTBACK);
                key(a.leftLeg.bend, 0, 0, Ease.LINEAR);
                key(a.leftLeg.bend, 5, 62, Ease.OUTBACK);
                key(a.leftLeg.bend, 11, 55, Ease.INOUTSINE);
                key(a.leftLeg.bend, LENGTH, 0, Ease.OUTBACK);
            });
        }
        return skidAnim;
    }
}
