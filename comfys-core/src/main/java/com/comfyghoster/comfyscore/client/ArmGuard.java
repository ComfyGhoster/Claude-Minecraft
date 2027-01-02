package com.comfyghoster.comfyscore.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

import com.comfyghoster.comfyscore.ComfysCore;
import com.comfyghoster.comfyscore.api.client.ArmClear;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;

// LOS BRAZOS (NI EL ARMA QUE LLEVAN) NO ATRAVIESAN LA CABEZA NI EL PECHO, en ninguna animación de ningún mod Comfy's (golpes, saltos, colgarse, caerse, y las mezclas entre
// ellas) ni de ningún jugador. Mira la pose que sale de todas las capas de debajo y aparta el brazo lo justo (la cuenta: ArmClear). Solo en el cuerpo que se
// ve desde fuera: la primera persona tiene su propio encuadre. Usando un objeto no (comer, el catalejo, el arco: la mano va a la cara a propósito)
public final class ArmGuard implements IAnimation {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCore.MODID, "arm_guard");
    // Encima de los muelles (4400) y del suelo (4450); debajo de la primera persona (5000) y del agarre a dos manos (5050), que parte de esta pose
    private static final int LAYER_PRIORITY = 4460;
    private static final float FADE_TICKS = 4.0f;

    private final AbstractClientPlayer player;
    // Lo último que se ha visto de cada pieza (Player Animator las pide por separado: lo que aún no ha llegado vale del fotograma anterior)
    private final Vector3f head = new Vector3f();
    private final Vector3f headAt = new Vector3f();
    private final Vector3f torso = new Vector3f();
    private final Vector3f[] shoulder = { new Vector3f(-5.0f, 2.0f, 0.0f), new Vector3f(5.0f, 2.0f, 0.0f) };
    private final Vector3f[] elbow = { new Vector3f(), new Vector3f() };
    // (el brazo tal y como queda, y lo que la animación mueve el objeto de esa mano: para el arma)
    private final Vector3f[] turned = { new Vector3f(), new Vector3f() };
    private final Vector3f[] itemAt = { new Vector3f(), new Vector3f() };
    private float lastUse = -100.0f;

    private ArmGuard(AbstractClientPlayer player) {
        this.player = player;
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, ArmGuard::new);
    }

    @Override
    public boolean isActive() {
        return true;
    }

    @Override
    public void setupAnim(float tickDelta) {
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        if (type == TransformType.SCALE || FirstPersonMode.isFirstPersonPass()) {
            return value0;
        }
        switch (modelName) {
            case "head" -> {
                if (type == TransformType.ROTATION) {
                    set(head, value0);
                } else if (type == TransformType.POSITION) {
                    set(headAt, value0);
                }
            }
            case "torso" -> {
                if (type == TransformType.ROTATION) {
                    set(torso, value0);
                }
            }
            case "rightArm", "leftArm" -> {
                int i = modelName.equals("leftArm") ? 1 : 0;
                if (type == TransformType.POSITION) {
                    set(shoulder[i], value0);
                } else if (type == TransformType.BEND) {
                    set(elbow[i], value0);
                } else if (type == TransformType.ROTATION) {
                    Vec3f out = arm(i, tickDelta, value0);
                    set(turned[i], out);
                    return out;
                }
            }
            case "rightItem", "leftItem" -> {
                int i = modelName.equals("leftItem") ? 1 : 0;
                if (type == TransformType.POSITION) {
                    set(itemAt[i], value0);
                } else if (type == TransformType.ROTATION) {
                    return item(i, value0);
                }
            }
            default -> {
            }
        }
        return value0;
    }

    private Vec3f arm(int i, float tickDelta, Vec3f value0) {
        float now = player.tickCount + tickDelta;
        if (player.isUsingItem()) {
            lastUse = now;
        }
        float w = Mth.clamp((now - lastUse) / FADE_TICKS, 0.0f, 1.0f);
        if (w <= 0.0f || player.isSleeping()) {
            return value0;
        }
        Vector3f arm = new Vector3f(value0.getX(), value0.getY(), value0.getZ());
        Vector3f clear = ArmClear.clear(shoulder[i], arm, elbow[i].x, elbow[i].y, i == 1 ? 1.0f : -1.0f, headAt, head, torso);
        if (clear == null) {
            return value0;
        }
        arm.lerp(clear, w);
        return new Vec3f(arm.x, arm.y, arm.z);
    }

    private Vec3f item(int i, Vec3f value0) {
        ItemStack stack = player.getMainArm() == (i == 1 ? HumanoidArm.LEFT : HumanoidArm.RIGHT) ? player.getMainHandItem() : player.getOffhandItem();
        if (player.isUsingItem() || !isLong(stack)) {
            return value0;
        }
        Vector3f clear = ArmClear.blade(shoulder[i], turned[i], elbow[i].x, elbow[i].y, i == 1 ? 1.0f : -1.0f, itemAt[i],
                new Vector3f(value0.getX(), value0.getY(), value0.getZ()), headAt, head, torso);
        return clear == null ? value0 : new Vec3f(clear.x, clear.y, clear.z);
    }

    // ¿Es de los que se blanden? (también los de otros mods)
    private static boolean isLong(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof TieredItem || stack.getItem() instanceof TridentItem || stack.getItem() instanceof MaceItem
                || stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES));
    }

    private static void set(Vector3f to, Vec3f v) {
        to.set(v.getX(), v.getY(), v.getZ());
    }
}
