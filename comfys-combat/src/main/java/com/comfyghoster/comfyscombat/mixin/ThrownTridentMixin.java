package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.StuckTrident;
import com.comfyghoster.comfyscombat.TridentPayload;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// El tridente clavado en un techo o una pared: aguanta un rato, tiembla, se suelta y cae (ver StuckTrident)
@Mixin(ThrownTrident.class)
public abstract class ThrownTridentMixin extends AbstractArrow implements StuckTrident {
    @Unique
    private int comfyscombat$stuckTicks;
    @Unique
    private Direction comfyscombat$face;
    // (cliente) cuándo se clavó y cuándo empezó a soltarse (en ticks de su vida; muy atrás = nunca)
    @Unique
    private int comfyscombat$hitAt = -1000;
    @Unique
    private int comfyscombat$warnAt = -1;

    protected ThrownTridentMixin(EntityType<? extends AbstractArrow> type, Level level) {
        super(type, level);
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        comfyscombat$face = hit.getDirection();
        comfyscombat$stuckTicks = 0;
        comfyscombat$hitAt = tickCount;
        comfyscombat$warnAt = -1;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void comfyscombat$hold(CallbackInfo ci) {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        int seconds = Config.TRIDENT_STUCK_SECONDS.get();
        // (el que vuelve solo, por Lealtad, no se queda clavado)
        if (!inGround || isNoPhysics() || isRemoved() || comfyscombat$face == null || comfyscombat$face == Direction.UP || seconds <= 0) {
            comfyscombat$stuckTicks = 0;
            return;
        }
        ThrownTrident self = (ThrownTrident) (Object) this;
        int left = seconds * 20 - ++comfyscombat$stuckTicks;
        if (left == WARN_TICKS) {
            StuckTrident.send(self, false, Vec3.ZERO);
        }
        if (left <= WARN_TICKS && left > 0 && left % 12 == 0) {
            StuckTrident.crumbs(level, self, 4);
            level.playSound(null, blockPosition(), SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.25f, 1.6f + 0.3f * random.nextFloat());
        }
        if (left <= 0) {
            StuckTrident.crumbs(level, self, 10);
            level.playSound(null, blockPosition(), SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.7f, 0.8f);
            comfyscombat$release(Vec3.ZERO);
        }
    }

    // El tridente de un jugador no desaparece nunca con el tiempo (Minecraft lo borra al minuto). Los de los ahogados y las copias del creativo, sí
    @Inject(method = "tickDespawn", at = @At("HEAD"), cancellable = true)
    private void comfyscombat$keep(CallbackInfo ci) {
        if (pickup == AbstractArrow.Pickup.ALLOWED) {
            ci.cancel();
        }
    }

    // Si cae al vacío, vuelve a su dueño (o a sus pies, si no le cabe)
    @Override
    protected void onBelowWorld() {
        if (!level().isClientSide && !isRemoved() && pickup == AbstractArrow.Pickup.ALLOWED && getOwner() instanceof ServerPlayer owner && owner.isAlive()) {
            ItemStack stack = getPickupItem();
            discard();
            if (!owner.getInventory().add(stack)) {
                ItemEntity drop = owner.drop(stack, false);
                if (drop != null) {
                    drop.setNoPickUpDelay();
                    drop.setTarget(owner.getUUID());
                    drop.setUnlimitedLifetime();
                }
            }
            return;
        }
        super.onBelowWorld();
    }

    @Override
    public void comfyscombat$release(Vec3 velocity) {
        Vec3 out = comfyscombat$face == null ? new Vec3(0.0, -1.0, 0.0) : Vec3.atLowerCornerOf(comfyscombat$face.getNormal());
        // (nunca hacia dentro del bloque: se volvería a clavar en el mismo sitio)
        Vec3 away = velocity.subtract(out.scale(Math.min(0.0, velocity.dot(out)))).add(out.scale(0.06));
        comfyscombat$fall(position().add(out.scale(0.2)), away);
        hasImpulse = true;
        StuckTrident.send((ThrownTrident) (Object) this, true, away);
    }

    @Unique
    private void comfyscombat$fall(Vec3 at, Vec3 velocity) {
        setPos(at);
        inGround = false;
        inGroundTime = 0;
        comfyscombat$stuckTicks = 0;
        comfyscombat$warnAt = -1;
        // (también pone a cero lo que le queda para desaparecer)
        lerpMotion(velocity.x, velocity.y, velocity.z);
    }

    @Override
    public void comfyscombat$onPayload(TridentPayload payload) {
        if (payload.loose()) {
            comfyscombat$fall(payload.at(), payload.velocity());
        } else {
            comfyscombat$warnAt = tickCount;
        }
    }

    @Override
    public boolean comfyscombat$stuck() {
        return inGround && !isNoPhysics();
    }

    @Override
    public boolean comfyscombat$isOf(Player player) {
        return player != null && ownedBy(player);
    }

    @Override
    public Direction comfyscombat$face() {
        return comfyscombat$face;
    }

    // Vibra al clavarse (fuerte y se apaga) y, antes de soltarse, cada vez más
    @Override
    public float comfyscombat$wobble(float partialTick) {
        float t = tickCount + partialTick - comfyscombat$hitAt;
        float angle = t >= 0.0f && t < 24.0f ? 13.0f * (float) Math.exp(-t / 5.5f) * Mth.sin(t * 2.4f) : 0.0f;
        if (comfyscombat$warnAt >= 0) {
            float w = tickCount + partialTick - comfyscombat$warnAt;
            angle += 4.5f * Mth.clamp(w / WARN_TICKS, 0.0f, 1.0f) * Mth.sin(w * 1.9f);
        }
        return angle;
    }

    // En una pared, además, el asta se va venciendo hacia abajo
    @Override
    public float comfyscombat$droop(float partialTick) {
        if (comfyscombat$warnAt < 0 || comfyscombat$face == null || comfyscombat$face.getAxis().isVertical()) {
            return 0.0f;
        }
        float k = Mth.clamp((tickCount + partialTick - comfyscombat$warnAt) / WARN_TICKS, 0.0f, 1.0f);
        return 22.0f * k * k;
    }

    @Override
    public boolean isCurrentlyGlowing() {
        return super.isCurrentlyGlowing() || level().isClientSide && StuckTrident.Glow.client.test((ThrownTrident) (Object) this);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void comfyscombat$save(CompoundTag tag, CallbackInfo ci) {
        if (comfyscombat$face != null) {
            tag.putInt("ComfysFace", comfyscombat$face.get3DDataValue());
            tag.putInt("ComfysStuck", comfyscombat$stuckTicks);
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void comfyscombat$load(CompoundTag tag, CallbackInfo ci) {
        if (tag.contains("ComfysFace")) {
            comfyscombat$face = Direction.from3DDataValue(tag.getInt("ComfysFace"));
            comfyscombat$stuckTicks = tag.getInt("ComfysStuck");
        }
    }
}
