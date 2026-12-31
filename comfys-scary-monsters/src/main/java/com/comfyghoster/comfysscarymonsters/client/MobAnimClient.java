package com.comfyghoster.comfysscarymonsters.client;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.comfyghoster.comfysscarymonsters.MobAnimPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

// Animaciones de los mobs que manda el servidor (rugir, abalanzarse, agarrar, tambalearse): aquí se guarda cuál hace cada
// mob y desde cuándo, y se reparte a RoarClient / AttackPoses para colocar el cuerpo y las piezas
public final class MobAnimClient {
    // Por mob: [animación, tick del mob al empezar, duración]
    private static final Map<LivingEntity, int[]> ANIMS = new WeakHashMap<>();

    private MobAnimClient() {
    }

    public static void onAnim(MobAnimPayload payload) {
        if (Minecraft.getInstance().level == null) {
            return;
        }
        Entity entity = Minecraft.getInstance().level.getEntity(payload.entityId());
        if (entity instanceof LivingEntity living) {
            if (payload.anim() == MobAnim.NONE || payload.durationTicks() <= 0) {
                ANIMS.remove(living);
            } else {
                // (quitar antes de poner: el mapa compara por número de entidad y, si no, se quedaría con el cuerpo viejo de quien reaparece)
                ANIMS.remove(living);
                ANIMS.put(living, new int[] { payload.anim(), living.tickCount, payload.durationTicks() });
            }
        }
    }

    public static void tick() {
        Iterator<Map.Entry<LivingEntity, int[]>> it = ANIMS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, int[]> entry = it.next();
            LivingEntity entity = entry.getKey();
            int[] anim = entry.getValue();
            if (entity == null || entity.isRemoved() || !entity.isAlive() || entity.tickCount - anim[1] > anim[2]) {
                it.remove();
            }
        }
    }

    public static void clear() {
        ANIMS.clear();
    }

    // Qué animación hace (MobAnim.NONE si ninguna)
    public static int anim(LivingEntity entity) {
        int[] anim = ANIMS.get(entity);
        return anim == null ? MobAnim.NONE : anim[0];
    }

    // Ticks desde que empezó (con decimales), o -1 si no hace ninguna
    public static float elapsed(LivingEntity entity, float partialTick) {
        int[] anim = ANIMS.get(entity);
        if (anim == null) {
            return -1.0F;
        }
        float t = entity.tickCount + partialTick - anim[1];
        return t >= 0.0F && t < anim[2] ? t : -1.0F;
    }

    // Para EMF: ¿tiene alguna animación nuestra en curso?
    public static boolean isAnimating(Object entity) {
        return entity instanceof LivingEntity living && ANIMS.containsKey(living);
    }

    // Postura de los creepers (su modelo no es humanoide)
    public static void poseCreeper(net.minecraft.client.model.CreeperModel<?> model, int anim, float t) {
        if (anim == MobAnim.CREEPER_RUN) {
            CreeperPoses.run(model, t);
        }
    }

    // Inclina el cuerpo entero según la animación (crawling = está tumbado: entonces no)
    public static void leanBody(LivingEntity entity, PoseStack poseStack, float partialTick, int anim, float t, boolean crawling) {
        if (crawling) {
            return;
        }
        float degrees = switch (anim) {
            case MobAnim.ROAR -> RoarClient.lean(t);
            case MobAnim.LUNGE -> AttackPoses.lungeLean(t);
            case MobAnim.GRAB -> AttackPoses.grabLean(t);
            case MobAnim.STAGGER -> AttackPoses.staggerLean(t);
            case MobAnim.GRABBED -> AttackPoses.grabbedLean(t);
            case MobAnim.DOOR_BASH -> DoorPoses.bashLean(t);
            case MobAnim.THROW_OFF -> AttackPoses.throwLean(t);
            default -> 0.0F;
        };
        // Montado encima de alguien (el agarre), se inclina sobre las caderas (a 0,75 de sus pies), no sobre los pies
        float pivot = anim == MobAnim.GRAB && entity.isPassenger() ? 0.75F : 0.0F;
        tilt(entity, poseStack, partialTick, degrees, pivot);
    }

    // Coloca las piezas según la animación
    public static void poseModel(HumanoidModel<?> model, LivingEntity entity, float partialTick, int anim, float t, boolean crawling) {
        switch (anim) {
            case MobAnim.ROAR -> RoarClient.pose(model, entity, partialTick, t, crawling);
            case MobAnim.LUNGE -> {
                if (!crawling) {
                    AttackPoses.lunge(model, entity, partialTick, t);
                }
            }
            case MobAnim.GRAB -> {
                if (!crawling) {
                    AttackPoses.grab(model, entity, partialTick, t);
                }
            }
            case MobAnim.STAGGER -> {
                if (!crawling) {
                    AttackPoses.stagger(model, entity, partialTick, t);
                }
            }
            case MobAnim.GRABBED -> AttackPoses.grabbed(model, entity, partialTick, t);
            case MobAnim.DOOR_BASH -> {
                if (!crawling) {
                    DoorPoses.bash(model, entity, partialTick, t);
                }
            }
            case MobAnim.KNOCK -> DoorPoses.knock(model, entity, partialTick, t);
            case MobAnim.THROW_OFF -> AttackPoses.throwOff(model, entity, partialTick, t);
            case MobAnim.SWAP_WEAPON -> SkeletonPoses.swap(model, entity, partialTick, t);
            default -> {
            }
        }
        model.hat.copyFrom(model.head);
        // El modelo del jugador tiene una segunda capa (mangas, chaqueta, pantalón) que tiene que seguir a las piezas
        if (model instanceof PlayerModel<?> player) {
            player.leftSleeve.copyFrom(player.leftArm);
            player.rightSleeve.copyFrom(player.rightArm);
            player.leftPants.copyFrom(player.leftLeg);
            player.rightPants.copyFrom(player.rightLeg);
            player.jacket.copyFrom(player.body);
        }
    }

    // Inclina el cuerpo entero girando sobre los pies. Grados positivos = hacia atrás, negativos = hacia delante.
    // Mismo truco que al tumbarse (ver CrawlClient.tiltBody): girar hacia donde mira, inclinar y deshacer el giro
    // pivotHeight = altura (en bloques sobre los pies) del punto sobre el que gira
    static void tilt(LivingEntity entity, PoseStack poseStack, float partialTick, float degreesBack, float pivotHeight) {
        if (degreesBack == 0.0F) {
            return;
        }
        float facing = 180.0F - renderBodyYaw(entity, partialTick);
        poseStack.mulPose(Axis.YP.rotationDegrees(facing));
        poseStack.translate(0.0F, pivotHeight, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(degreesBack));
        poseStack.translate(0.0F, -pivotHeight, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing));
    }

    // Hacia dónde dibuja Minecraft el cuerpo: el suyo, o el de su montura si va sentado encima de alguien
    static float renderBodyYaw(LivingEntity entity, float partialTick) {
        if (entity.isPassenger() && entity.getVehicle() instanceof LivingEntity vehicle && entity.getVehicle().shouldRiderSit()) {
            return Mth.rotLerp(partialTick, vehicle.yBodyRotO, vehicle.yBodyRot);
        }
        return Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
    }

    // Curva suave de 0 a 1 (empieza y acaba despacio)
    static float smooth(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
