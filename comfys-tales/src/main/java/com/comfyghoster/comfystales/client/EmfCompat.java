package com.comfyghoster.comfystales.client;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad con Entity Model Features (EMF), el mod de los resource packs como Fresh Animations (y "FA+Player"),
// que recoloca brazos y piernas del jugador DESPUÉS de Player Animator y taparía los saltitos. Es lo mismo que hacen
// Comfy's Movements y Comfy's Combat (allí está explicado con detalle):
// 1) mientras el jugador brinca, se le pide a EMF que pause sus animaciones en él
// 2) con EMF Compat (el puente de Better Combat), se le pasa la pose de brazos y piernas como una "postura" propia y
//    exclusiva al terminar de colocar las piezas (mixin/PlayerModelMixin)
// Todo por reflexión: si alguno de estos mods no está instalado, no pasa nada
public final class EmfCompat {
    // Nuestra "fuente" de posturas en EMF Compat (Movements y Combat usan las suyas: no se pisan)
    private static final String SOURCE = "comfystales";

    private static boolean bridge;
    private static Method savePoses;
    private static Method clearPoses;
    private static Method setExclusive;
    private static Method clearExclusive;
    private static Method setBodyFollowDelta;
    private static Method isLocalPlayerInFirstPerson;
    private static Constructor<?> armSnapshot;
    private static Constructor<?> legSnapshot;
    private static final Set<UUID> POSED = new HashSet<>();

    private EmfCompat() {
    }

    public static void register() {
        if (ModList.get().isLoaded("entity_model_features")) {
            try {
                Method registerPause = Class.forName("traben.entity_model_features.EMFAnimationApi")
                        .getMethod("registerPauseCondition", Function.class);
                Function<Object, Boolean> condition = entity -> entity instanceof AbstractClientPlayer player
                        && isAnimating(player);
                registerPause.invoke(null, condition);
                ComfysTales.LOGGER.info("Entity Model Features found: its player animations pause while running like a deer");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                ComfysTales.LOGGER.warn("Entity Model Features is installed but its API could not be used; "
                        + "resource pack player animations may hide the Deer Step animation", e);
            }
        }
        if (ModList.get().isLoaded("emf_compat_core")) {
            try {
                Class<?> poseManager = Class.forName("strm.emfcompat.core.PoseManager");
                Class<?> snapshot = Class.forName("strm.emfcompat.core.PoseSnapshot");
                savePoses = poseManager.getMethod("savePoses", UUID.class, String.class, snapshot, snapshot, Map.class);
                clearPoses = poseManager.getMethod("clearPoses", UUID.class, String.class);
                setExclusive = poseManager.getMethod("setExclusive", UUID.class, String.class);
                clearExclusive = poseManager.getMethod("clearExclusive", UUID.class, String.class);
                setBodyFollowDelta = poseManager.getMethod("setBodyFollowDelta", UUID.class, org.joml.Vector3f.class);
                isLocalPlayerInFirstPerson = Class.forName("strm.emfcompat.core.EMFCompatCore")
                        .getMethod("isLocalPlayerInFirstPerson", UUID.class);
                armSnapshot = snapshot.getConstructor(ModelPart.class);
                legSnapshot = snapshot.getConstructor(ModelPart.class, boolean.class);
                bridge = true;
                ComfysTales.LOGGER.info("EMF Compat found: the Deer Step animation is shared with it as its own pose");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                ComfysTales.LOGGER.warn("EMF Compat is installed but could not be reached; with a weapon in hand the Deer Step animation may be hidden", e);
            }
        }
    }

    // Nuestras animaciones: los saltitos del elfo o lanzar una habilidad
    private static boolean isAnimating(AbstractClientPlayer player) {
        return DeerStepAnimator.isAnimating(player) || AbilityAnimator.isAnimating(player);
    }

    // Lo llama PlayerModelMixin al terminar de colocar las piezas de un jugador (ya con los saltitos aplicados)
    public static void afterSetupAnim(PlayerModel<?> model, AbstractClientPlayer player) {
        if (!bridge) {
            return;
        }
        UUID uuid = player.getUUID();
        try {
            boolean share = isAnimating(player) && !(boolean) isLocalPlayerInFirstPerson.invoke(null, uuid);
            if (share) {
                Map<String, Object> legs = new HashMap<>();
                legs.put("left_leg", legSnapshot.newInstance(model.leftLeg, true));
                legs.put("right_leg", legSnapshot.newInstance(model.rightLeg, true));
                savePoses.invoke(null, uuid, SOURCE, armSnapshot.newInstance(model.leftArm), armSnapshot.newInstance(model.rightArm), legs);
                setExclusive.invoke(null, uuid, SOURCE);
                setBodyFollowDelta.invoke(null, uuid, null);
                POSED.add(uuid);
            } else if (POSED.remove(uuid)) {
                clearPoses.invoke(null, uuid, SOURCE);
                clearExclusive.invoke(null, uuid, SOURCE);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysTales.LOGGER.warn("Talking to EMF Compat failed; disabling this compatibility", e);
            bridge = false;
        }
    }
}
