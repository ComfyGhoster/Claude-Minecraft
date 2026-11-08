package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad con Entity Model Features (EMF), el mod que usan los resource packs como Fresh Animations (y su extensión
// "FA+Player") para animar el modelo del jugador. EMF recoloca brazos y piernas en cada fotograma, DESPUÉS de Player
// Animator, y taparía la carga y el giro (solo se vería lo que mueve el cuerpo entero).
// 1) Su API permite registrar una "condición de pausa": mientras devuelva true para una entidad, EMF no le aplica sus
//    animaciones. Aquí: mientras el jugador tiene puesta una animación del giro. Basta si no hay EMF Compat.
// 2) Con los puentes EMF Compat (emf_compat_core + emf_compat_better_combat) eso no basta: el núcleo QUITA la pausa mientras
//    algún complemento guarda una "postura" para el jugador, y el de Better Combat guarda la suya (la "postura de arma")
//    siempre que se lleva un arma, como la espada del giro; luego la aplica por encima de EMF. Así que hacemos lo mismo que
//    su modo genérico: al terminar de colocar las piezas (PlayerModelMixin), copiamos brazos y piernas de nuestra animación
//    y se los damos al núcleo como una postura propia y EXCLUSIVA (el núcleo aplica solo esa, no la de Better Combat). La
//    cabeza y lo demás siguen con Fresh Animations. Al terminar la animación se borra y todo vuelve a ser como siempre.
// Todo por reflexión: si alguno de estos mods no está instalado, no pasa nada
public final class EmfCompat {
    // Nombre de nuestra "fuente" de posturas en EMF Compat (Comfy's Movements usa la suya: no se pisan)
    private static final String SOURCE = "comfyscombat";

    private static boolean bridge;
    private static Method savePoses;
    private static Method clearPoses;
    private static Method setExclusive;
    private static Method clearExclusive;
    private static Method setBodyFollowDelta;
    private static Method isLocalPlayerInFirstPerson;
    private static Constructor<?> armSnapshot;
    private static Constructor<?> legSnapshot;
    // Jugadores a los que les hemos dejado una postura guardada (para borrarla al terminar la animación)
    private static final Set<UUID> POSED = new HashSet<>();

    private EmfCompat() {
    }

    public static void register() {
        if (ModList.get().isLoaded("entity_model_features")) {
            try {
                Method registerPause = Class.forName("traben.entity_model_features.EMFAnimationApi")
                        .getMethod("registerPauseCondition", Function.class);
                // EMF nos pasa la entidad que va a animar (su tipo EMFEntity lo implementan las propias entidades)
                Function<Object, Boolean> condition = entity -> entity instanceof AbstractClientPlayer player && isAnimating(player);
                registerPause.invoke(null, condition);
                ComfysCombat.LOGGER.info("Entity Model Features found: its player animations pause during the spin attack");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                ComfysCombat.LOGGER.warn("Entity Model Features is installed but its API could not be used; "
                        + "resource pack player animations may hide the spin attack pose", e);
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
                // Como su modo genérico: brazos con (pieza) y piernas con (pieza, true)
                armSnapshot = snapshot.getConstructor(ModelPart.class);
                legSnapshot = snapshot.getConstructor(ModelPart.class, boolean.class);
                bridge = true;
                ComfysCombat.LOGGER.info("EMF Compat found: the spin attack pose is shared with it as its own pose");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                ComfysCombat.LOGGER.warn("EMF Compat is installed but could not be reached; with a weapon in hand the spin attack pose may be hidden", e);
            }
        }
    }

    // ¿Tiene puesta alguna animación de este mod? (el giro o el combate a mano)
    private static boolean isAnimating(AbstractClientPlayer player) {
        return SpinAnimator.isAnimating(player) || FistAnimator.isAnimating(player) || StanceAnimator.isAnimating(player);
    }

    // Lo llama PlayerModelMixin al terminar de colocar las piezas de un jugador (ya con nuestra animación aplicada)
    public static void afterSetupAnim(PlayerModel<?> model, AbstractClientPlayer player) {
        if (!bridge) {
            return;
        }
        UUID uuid = player.getUUID();
        try {
            // En primera persona el puente no actúa (y ahí ya se ve bien): no hace falta nada
            boolean share = isAnimating(player) && !(boolean) isLocalPlayerInFirstPerson.invoke(null, uuid);
            if (share) {
                Map<String, Object> legs = new HashMap<>();
                legs.put("left_leg", legSnapshot.newInstance(model.leftLeg, true));
                legs.put("right_leg", legSnapshot.newInstance(model.rightLeg, true));
                savePoses.invoke(null, uuid, SOURCE, armSnapshot.newInstance(model.leftArm), armSnapshot.newInstance(model.rightArm), legs);
                setExclusive.invoke(null, uuid, SOURCE);
                // El puente de Better Combat también desplaza el cuerpo para que siga a sus brazos: aquí no
                setBodyFollowDelta.invoke(null, uuid, null);
                POSED.add(uuid);
            } else if (POSED.remove(uuid)) {
                clearPoses.invoke(null, uuid, SOURCE);
                clearExclusive.invoke(null, uuid, SOURCE);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCombat.LOGGER.warn("Talking to EMF Compat failed; disabling this compatibility", e);
            bridge = false;
        }
    }
}
