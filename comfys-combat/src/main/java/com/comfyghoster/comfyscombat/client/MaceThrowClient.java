package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.buildLoop;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Downed;
import com.comfyghoster.comfyscombat.MaceThrowPayload;
import com.comfyghoster.comfyscombat.Swords;
import com.comfyghoster.comfyscombat.Weapons;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.MaceItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El LANZAMIENTO LIBRE del mazo en el cliente. Manteniendo el BOTÓN DERECHO con el mazo en la mano se ALZA: el mazo sube por encima del
// hombro, el torso se enrosca atrás, el otro brazo apunta adonde se mira y las piernas se abren con las rodillas dobladas (se ve en
// tercera y en primera persona). Con el mazo alzado, el CLIC IZQUIERDO lo lanza (latigazo del brazo con todo el cuerpo). Soltar el botón
// derecho lo baja. El servidor (MaceThrow) es quien lo saca de la mano y crea el mazo lanzado (ThrownMace)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class MaceThrowClient {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "mace_throw");
    // Por encima de las herramientas (1045) y la guardia con escudo (1050); por debajo de los golpes (1100) y del derribo (2100)
    private static final int LAYER_PRIORITY = 1090;
    private static final int FADE_IN_TICKS = 5;
    private static final int FADE_OUT_TICKS = 5;
    // Lo que dura el latigazo del lanzamiento, y cuánto tiempo tras lanzar el clic izquierdo no hace nada más (no golpea, no carga)
    static final int THROW_TICKS = 12;
    private static final int THROW_LOCK_TICKS = 8;

    private static final KeyframeAnimation RAISE_RIGHT = createRaise(false);
    private static final KeyframeAnimation RAISE_LEFT = createRaise(true);
    private static final KeyframeAnimation THROW_RIGHT = createThrow(false);
    private static final KeyframeAnimation THROW_LEFT = createThrow(true);

    // Lo que tiene puesto cada jugador que se ve: RAISE o THROW (con el tick en que empezó el lanzamiento)
    private static final Map<AbstractClientPlayer, long[]> ACTIVE = ByIdentity.map();

    private static long ticks;
    // El jugador de esta pantalla
    private static boolean raised;
    private static long throwAt = Long.MIN_VALUE / 2;

    private MaceThrowClient() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                // (al andar o correr, las piernas y el torso se sueltan hacia los pasos, como al cubrirse: antes se quedaban clavadas en la
                // postura abierta. Al lanzar, el torso conserva parte de su giro: es lo que da la fuerza)
                player -> new ModifierLayer<>(null, new Aim(player), new GuardStride(player, () -> true, () -> isThrowing(player) ? 0.6 : 0.0)));
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // ¿El botón derecho es para alzar el mazo? (lo pregunta la guardia: entonces no hay guardia)
    static boolean ownsRightClick(LocalPlayer player) {
        return enabled() && Weapons.isMaceWeapon(player.getMainHandItem());
    }

    private static boolean enabled() {
        return Config.MACE_THROW.get() && Config.MACE_COMBAT.get() && Config.SWORD_COMBAT.get();
    }

    // Cayendo con el mazo: el golpe aplastante de Minecraft (no se convierte en un golpe de combo)
    static boolean vanillaSmash(LocalPlayer player) {
        return Swords.isMace(player.getMainHandItem()) && MaceItem.canSmashAttack(player);
    }

    // ¿El clic izquierdo no debe empezar a cargar? (alzado, recién lanzado, o cayendo con el golpe aplastante)
    static boolean blocksCharge(LocalPlayer player) {
        return ownsLeftClick() || MaceDive.isBusy() || vanillaSmash(player);
    }

    // ¿El clic izquierdo es para lanzar? (mazo alzado, o recién lanzado: ese mismo clic no empieza además una embestida)
    static boolean ownsLeftClick() {
        return raised || ticks - throwAt < THROW_LOCK_TICKS;
    }

    // Recién lanzado el tridente con el clic izquierdo: ese mismo clic no empieza también un golpe
    static void afterTrident(LocalPlayer player, boolean thrown) {
        throwAt = ticks;
        if (thrown) {
            play(player, MaceThrowPayload.THROW);
            CameraShake.kick(1);
        }
    }

    public static boolean isRaised() {
        return raised;
    }

    // Los clics con el mazo alzado: el izquierdo lo lanza; el derecho no usa nada (ni abre cofres) mientras. true = ya está
    static boolean intercept(InputEvent.InteractionKeyMappingTriggered event, LocalPlayer player) {
        if (event.isAttack() && ticks - throwAt < THROW_LOCK_TICKS) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return true;
        }
        if (!raised) {
            return false;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.isAttack()) {
            throwNow(player);
        }
        return true;
    }

    private static void throwNow(LocalPlayer player) {
        raised = false;
        throwAt = ticks;
        PacketDistributor.sendToServer(new MaceThrowPayload(player.getId(), MaceThrowPayload.THROW));
        play(player, MaceThrowPayload.THROW);
        CameraShake.kick(1);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            raised = false;
            return;
        }
        boolean want = mc.screen == null && mc.options.keyUse.isDown() && ownsRightClick(player) && canAct(player) && !MaceDive.isBusy()
                && !SpinController.isBusy() && !RushController.isBusy() && ticks - throwAt >= THROW_TICKS;
        if (want && !raised) {
            raised = true;
            PacketDistributor.sendToServer(new MaceThrowPayload(player.getId(), MaceThrowPayload.RAISE));
            play(player, MaceThrowPayload.RAISE);
        } else if (!want && raised) {
            raised = false;
            PacketDistributor.sendToServer(new MaceThrowPayload(player.getId(), MaceThrowPayload.LOWER));
            play(player, MaceThrowPayload.LOWER);
        }
        // Los lanzamientos que ya acabaron: fuera la animación
        if (ACTIVE.isEmpty()) {
            return;
        }
        for (Map.Entry<AbstractClientPlayer, long[]> entry : ACTIVE.entrySet().toArray(new Map.Entry[0])) {
            long[] state = entry.getValue();
            if (state[0] == MaceThrowPayload.THROW && ticks - state[1] >= THROW_TICKS) {
                play(entry.getKey(), MaceThrowPayload.LOWER);
            }
        }
    }

    private static boolean canAct(LocalPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isPassenger() && !player.isFallFlying()
                && !player.isSwimming() && !Downed.isDowned(player) && !player.isUsingItem();
    }

    // Lo que hacen los demás (servidor -> aquí)
    public static void onPayload(MaceThrowPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity entity = mc.level.getEntity(payload.playerId());
        if (entity instanceof AbstractClientPlayer player && player != mc.player) {
            play(player, payload.action());
        }
    }

    private static void play(AbstractClientPlayer player, int action) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null) {
            return;
        }
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        switch (action) {
            case MaceThrowPayload.RAISE -> {
                ACTIVE.put(player, new long[] { MaceThrowPayload.RAISE, ticks });
                layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.OUTQUAD),
                        new KeyframeAnimationPlayer(left ? RAISE_LEFT : RAISE_RIGHT));
            }
            case MaceThrowPayload.THROW -> {
                ACTIVE.put(player, new long[] { MaceThrowPayload.THROW, ticks });
                layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(1, Ease.LINEAR),
                        new KeyframeAnimationPlayer(left ? THROW_LEFT : THROW_RIGHT));
            }
            default -> {
                if (ACTIVE.remove(player) != null && layer.getAnimation() != null) {
                    layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
                }
            }
        }
    }

    private static boolean isThrowing(AbstractClientPlayer player) {
        long[] state = ACTIVE.get(player);
        return state != null && state[0] == MaceThrowPayload.THROW;
    }

    // ¿Tiene alzado el mazo (o lo está lanzando)? (para la primera persona y quien lo necesite)
    public static boolean isHolding(AbstractClientPlayer player) {
        return ACTIVE.containsKey(player);
    }

    // Tu jugador es otro (reapareció o cambió de dimensión): el mazo alzado se baja también en el servidor (ClientReset)
    static void onNewPlayer(LocalPlayer player) {
        if (raised) {
            PacketDistributor.sendToServer(new MaceThrowPayload(player.getId(), MaceThrowPayload.LOWER));
        }
        reset();
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        ACTIVE.clear();
        raised = false;
    }

    // La postura alzada (en bucle, con la respiración y el peso del mazo que se balancea un poco)
    private static KeyframeAnimation createRaise(boolean left) {
        double m = left ? -1.0 : 1.0;
        int length = 32;
        return buildLoop("mace_raise_" + (left ? "left" : "right"), length, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var frontLeg = left ? a.rightLeg : a.leftLeg;
            var backLeg = left ? a.leftLeg : a.rightLeg;
            // El mazo por encima y detrás del hombro, el codo bien doblado (el peso cuelga atrás)
            track(main.pitch, 0, -158, length / 2.0, -163, length, -158);
            track(main.yaw, 0, 26 * m, length, 26 * m);
            track(main.roll, 0, 12 * m, length, 12 * m);
            track(main.bend, 0, 62 * Taijutsu.ARM_BEND, length / 2.0, 66 * Taijutsu.ARM_BEND, length, 62 * Taijutsu.ARM_BEND);
            // El otro brazo, estirado hacia donde va a lanzar
            track(other.pitch, 0, -84, length / 2.0, -86, length, -84);
            track(other.yaw, 0, -30 * m, length, -30 * m);
            track(other.bend, 0, 12 * Taijutsu.ARM_BEND, length, 12 * Taijutsu.ARM_BEND);
            // El torso enroscado hacia el lado del mazo y algo echado atrás
            track(a.body.yaw, 0, -30 * m, length, -30 * m);
            track(a.body.pitch, 0, 8, length / 2.0, 10, length, 8);
            track(a.body.y, 0, -0.08, length / 2.0, -0.1, length, -0.08);
            // Piernas abiertas: la del otro lado delante, la del mazo detrás cargando el peso
            track(frontLeg.pitch, 0, -22, length, -22);
            track(frontLeg.yaw, 0, -8 * m, length, -8 * m);
            track(frontLeg.bend, 0, 30, length / 2.0, 34, length, 30);
            track(backLeg.pitch, 0, 16, length, 16);
            track(backLeg.yaw, 0, 12 * m, length, 12 * m);
            track(backLeg.bend, 0, 26, length / 2.0, 30, length, 26);
        });
    }

    // El lanzamiento: el brazo del mazo da un latigazo por encima del hombro hacia delante, el torso se desenrosca y la pierna de atrás
    // pasa delante; el otro brazo tira hacia atrás para dar fuerza
    private static KeyframeAnimation createThrow(boolean left) {
        double m = left ? -1.0 : 1.0;
        return build("mace_throw_" + (left ? "left" : "right"), THROW_TICKS, false, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var frontLeg = left ? a.rightLeg : a.leftLeg;
            var backLeg = left ? a.leftLeg : a.rightLeg;
            key(main.pitch, 0, -162, Ease.INQUAD);
            key(main.pitch, 2, -112, Ease.OUTQUAD);
            key(main.pitch, 5, -60, Ease.OUTCUBIC);
            key(main.pitch, THROW_TICKS, 0, Ease.INOUTSINE);
            key(main.yaw, 0, 26 * m, Ease.INQUAD);
            key(main.yaw, 2, -2 * m, Ease.OUTQUAD);
            key(main.yaw, 5, -26 * m, Ease.OUTCUBIC);
            key(main.yaw, THROW_TICKS, 0, Ease.INOUTSINE);
            key(main.bend, 0, 64 * Taijutsu.ARM_BEND, Ease.INQUAD);
            key(main.bend, 2, 6 * Taijutsu.ARM_BEND, Ease.OUTQUAD);
            key(main.bend, THROW_TICKS, 10 * Taijutsu.ARM_BEND, Ease.INOUTSINE);
            key(other.pitch, 0, -84, Ease.INQUAD);
            key(other.pitch, 2, -30, Ease.OUTQUAD);
            key(other.pitch, 5, 25, Ease.OUTCUBIC);
            key(other.pitch, THROW_TICKS, 0, Ease.INOUTSINE);
            key(other.yaw, 0, -30 * m, Ease.INQUAD);
            key(other.yaw, 5, -10 * m, Ease.OUTCUBIC);
            key(other.yaw, THROW_TICKS, 0, Ease.INOUTSINE);
            key(a.body.yaw, 0, -30 * m, Ease.INQUAD);
            key(a.body.yaw, 2, 18 * m, Ease.OUTQUAD);
            key(a.body.yaw, 5, 34 * m, Ease.OUTCUBIC);
            key(a.body.yaw, THROW_TICKS, 0, Ease.INOUTSINE);
            key(a.body.pitch, 0, 8, Ease.INQUAD);
            key(a.body.pitch, 2, -16, Ease.OUTQUAD);
            key(a.body.pitch, 5, -22, Ease.OUTCUBIC);
            key(a.body.pitch, THROW_TICKS, 0, Ease.INOUTSINE);
            key(a.body.y, 0, -0.08, Ease.INQUAD);
            key(a.body.y, 3, -0.16, Ease.OUTQUAD);
            key(a.body.y, THROW_TICKS, 0, Ease.INOUTSINE);
            key(frontLeg.pitch, 0, -22, Ease.INQUAD);
            key(frontLeg.pitch, 3, -30, Ease.OUTQUAD);
            key(frontLeg.pitch, THROW_TICKS, 0, Ease.INOUTSINE);
            key(frontLeg.bend, 0, 30, Ease.INQUAD);
            key(frontLeg.bend, 3, 46, Ease.OUTQUAD);
            key(frontLeg.bend, THROW_TICKS, 0, Ease.INOUTSINE);
            key(backLeg.pitch, 0, 16, Ease.INQUAD);
            key(backLeg.pitch, 3, 28, Ease.OUTQUAD);
            key(backLeg.pitch, THROW_TICKS, 0, Ease.INOUTSINE);
            key(backLeg.bend, 0, 26, Ease.INQUAD);
            key(backLeg.bend, 3, 18, Ease.OUTQUAD);
            key(backLeg.bend, THROW_TICKS, 0, Ease.INOUTSINE);
        });
    }

    private static void track(State axis, double... tickAndValue) {
        for (int i = 0; i + 1 < tickAndValue.length; i += 2) {
            key(axis, (int) tickAndValue[i], tickAndValue[i + 1], Ease.INOUTSINE);
        }
    }

    // El brazo que apunta y el del mazo siguen algo la mirada (apuntando arriba suben, abajo bajan)
    private static final class Aim extends AbstractModifier {
        private final AbstractClientPlayer player;

        Aim(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            long[] state = ACTIVE.get(player);
            if (state == null || state[0] != MaceThrowPayload.RAISE || type != TransformType.ROTATION) {
                return value;
            }
            boolean left = player.getMainArm() == HumanoidArm.LEFT;
            String mainArm = left ? "leftArm" : "rightArm";
            String otherArm = left ? "rightArm" : "leftArm";
            float pitch = Mth.lerp(tickDelta, player.xRotO, player.getXRot()) * Mth.DEG_TO_RAD;
            if (otherArm.equals(modelName)) {
                return value.add(new Vec3f(pitch * 0.85f, 0.0f, 0.0f));
            }
            if (mainArm.equals(modelName)) {
                return value.add(new Vec3f(pitch * 0.35f, 0.0f, 0.0f));
            }
            return value;
        }
    }
}
