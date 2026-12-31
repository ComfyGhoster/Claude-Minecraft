package com.comfyghoster.comfysscarymonsters.client;

import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

// EL DOBLE de un mob: un jugador invisible que hace exactamente lo que hace el mob (está donde él, anda como él, lleva lo mismo en la mano).
// NUNCA se añade al mundo: no se dibuja, no choca, no suena y nadie más lo ve. Sirve para una sola cosa: Player Animator y los mods de
// animación (Comfy's Animations, Combat, Movements...) le ponen sus animaciones de JUGADOR como a cualquier otro jugador, y MobDoubles copia
// la pose resultante al modelo del mob. Así los mobs llevan siempre las animaciones de ahora, no una copia que se quede vieja.
// Todo lo que las animaciones le preguntan al jugador, el doble se lo pregunta al mob
public final class MobDouble extends RemotePlayer {
    // Con prisa, pero más despacio que un jugador corriendo (ver stride)
    private static final double HURRY_FROM = 0.15;
    private static final double HURRY = 0.2;
    private static final double SPRINT = 0.28;
    // Lo que avanzan sus piernas por tick, a la escala de un jugador (corriendo hace 0,28; corriendo rápido, 0,38). Desde EASY, el ritmo sube
    // cada vez menos: un mob velocísimo da pasos rápidos, no un molinillo. Y nunca pasa de MAX_STEP: Comfy's Animations toma un paso de más de
    // 0,6 por un teletransporte y deja las piernas QUIETAS (los zombis más rápidos parecían deslizarse)
    private static final double EASY_STEP = 0.36;
    private static final double MAX_STEP = 0.46;
    // Más que esto en un tick (bloques) sí es un teletransporte
    private static final double TELEPORT = 3.0;
    // Desde qué velocidad corre y corre rápido (con margen, para no entrar y salir a cada paso)
    private static final float RUN = 0.2F;
    private static final float FAST = 0.34F;
    private static final float MARGIN = 0.025F;
    private float speed;
    private boolean running;
    private boolean fast;
    // (null solo mientras se construye: el constructor de Player ya llama a algunos de estos métodos)
    private final Mob mob;

    MobDouble(ClientLevel level, Mob mob) {
        super(level, new GameProfile(UUID.nameUUIDFromBytes(("comfysscarymonsters:" + mob.getUUID()).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "mob"));
        this.mob = mob;
        // (el mismo número que el mob: la pausa de impacto y las hojas trabadas de Comfy's Combat van por número)
        setId(mob.getId());
        copy();
        setOldPosAndRot();
    }

    // Cada tick: donde está y hacia dónde mira el mob. Las animaciones de andar miden los pasos con lo que avanza y las piernas de un
    // jugador: a un mob pequeño (un bebé) o grande se le cuenta lo avanzado a su escala, para que sus pies no patinen
    void copy() {
        float size = MobDoubles.size(mob);
        setPos(mob.getX(), mob.getY(), mob.getZ());
        double dx = (mob.getX() - mob.xo) / size;
        double dz = (mob.getZ() - mob.zo) / size;
        double step = Math.sqrt(dx * dx + dz * dz);
        if (step * size > TELEPORT) {
            step = 0.0;
            dx = 0.0;
            dz = 0.0;
        }
        double fit = step > 1.0E-4 ? stride(step) / step : 1.0;
        speed += ((float) (step * fit) - speed) * 0.4F;
        running = speed > (running ? RUN - MARGIN : RUN);
        fast = speed > (fast ? FAST - MARGIN : FAST);
        xo = mob.getX() - dx * fit;
        yo = mob.yo;
        zo = mob.getZ() - dz * fit;
        setYRot(mob.getYRot());
        setXRot(mob.getXRot());
        yRotO = mob.yRotO;
        xRotO = mob.xRotO;
        yBodyRot = mob.yBodyRot;
        yBodyRotO = mob.yBodyRotO;
        yHeadRot = mob.yHeadRot;
        yHeadRotO = mob.yHeadRotO;
        hurtTime = mob.hurtTime;
        hurtDuration = mob.hurtDuration;
        fallDistance = mob.fallDistance;
        tickCount++;
    }

    // Lo que se les cuenta a las piernas de un paso (bloques, a la escala de un jugador). Un zombi normal hace 0,12: con 0,17-0,28 ya se le ve
    // venir corriendo, aunque para un jugador sea andar. Ahí se le cuenta algo más, para que lo parezca (el pie resbala un poco, no se nota)
    private static double stride(double step) {
        if (step <= HURRY_FROM) {
            return step;
        }
        if (step <= HURRY) {
            return HURRY_FROM + (step - HURRY_FROM) * 2.2;
        }
        if (step <= SPRINT) {
            return Mth.lerp((step - HURRY) / (SPRINT - HURRY), HURRY_FROM + (HURRY - HURRY_FROM) * 2.2, SPRINT);
        }
        return step <= EASY_STEP ? step : Math.min(MAX_STEP, EASY_STEP + (step - EASY_STEP) * 0.35);
    }

    @Override
    public boolean onGround() {
        return mob == null ? super.onGround() : mob.onGround();
    }

    @Override
    public Vec3 getDeltaMovement() {
        return mob == null ? super.getDeltaMovement() : mob.getDeltaMovement();
    }

    @Override
    public Pose getPose() {
        return mob == null ? super.getPose() : mob.getPose();
    }

    @Override
    public boolean isAlive() {
        return mob == null ? super.isAlive() : mob.isAlive();
    }

    @Override
    public boolean isInWater() {
        return mob == null ? super.isInWater() : mob.isInWater();
    }

    @Override
    public boolean isUnderWater() {
        return mob == null ? super.isUnderWater() : mob.isUnderWater();
    }

    @Override
    public double getFluidHeight(TagKey<Fluid> fluid) {
        return mob == null ? super.getFluidHeight(fluid) : mob.getFluidHeight(fluid);
    }

    @Override
    public boolean onClimbable() {
        return mob == null ? super.onClimbable() : mob.onClimbable();
    }

    @Override
    public boolean isPassenger() {
        return mob == null ? super.isPassenger() : mob.isPassenger();
    }

    @Override
    public BlockPos blockPosition() {
        return mob == null ? super.blockPosition() : mob.blockPosition();
    }

    @Override
    public boolean isSprinting() {
        return mob == null ? super.isSprinting() : running || mob.isSprinting();
    }

    // ¿Va a velocidad de carrera? Se mira lo que avanza de verdad: los mobs no "corren" como estado, solo tienen más velocidad (hordas, Luna
    // Zombi, pociones, otros mods...)
    boolean isRunning() {
        return running;
    }

    boolean isRunningFast() {
        return fast;
    }

    @Override
    public boolean isSpectator() {
        return false;
    }

    @Override
    public boolean isCreative() {
        return false;
    }

    // ---- Lo que lleva y lo que hace con ello

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return mob == null ? super.getItemBySlot(slot) : mob.getItemBySlot(slot);
    }

    @Override
    public HumanoidArm getMainArm() {
        return mob == null ? super.getMainArm() : mob.getMainArm();
    }

    @Override
    public boolean isUsingItem() {
        return mob == null ? super.isUsingItem() : mob.isUsingItem();
    }

    @Override
    public ItemStack getUseItem() {
        return mob == null ? super.getUseItem() : mob.getUseItem();
    }

    @Override
    public InteractionHand getUsedItemHand() {
        return mob == null ? super.getUsedItemHand() : mob.getUsedItemHand();
    }

    @Override
    public int getTicksUsingItem() {
        return mob == null ? super.getTicksUsingItem() : mob.getTicksUsingItem();
    }

    @Override
    public int getUseItemRemainingTicks() {
        return mob == null ? super.getUseItemRemainingTicks() : mob.getUseItemRemainingTicks();
    }
}
