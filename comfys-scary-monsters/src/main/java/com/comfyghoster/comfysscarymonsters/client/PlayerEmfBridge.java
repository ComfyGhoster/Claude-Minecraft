package com.comfyghoster.comfysscarymonsters.client;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Para la postura del JUGADOR agarrado (brazos arriba). La pausa de EMF (EmfCompat) no basta si está el puente "EMF Compat"
// (emf_compat_core + emf_compat_better_combat): ese núcleo QUITA la pausa mientras algún complemento guarda una "postura"
// para el jugador, y el de Better Combat guarda la suya siempre que llevas un arma. Así que hacemos lo mismo que en
// Comfy's Combat: copiamos brazos y piernas de nuestra postura y se los damos al núcleo como postura propia y EXCLUSIVA.
// Al terminar se borra. Todo por reflexión: si esos mods no están, no pasa nada
public final class PlayerEmfBridge {
    private static final String SOURCE = "comfysscarymonsters";

    private static boolean ready;
    private static boolean tried;
    private static Method savePoses;
    private static Method clearPoses;
    private static Method setExclusive;
    private static Method clearExclusive;
    private static Method setBodyFollowDelta;
    private static Method isLocalPlayerInFirstPerson;
    private static Constructor<?> armSnapshot;
    private static Constructor<?> legSnapshot;
    private static final Set<UUID> POSED = new HashSet<>();

    private PlayerEmfBridge() {
    }

    private static void init() {
        tried = true;
        if (!ModList.get().isLoaded("emf_compat_core")) {
            return;
        }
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
            ready = true;
            ComfysScaryMonsters.LOGGER.info("EMF Compat found: the grabbed player pose is shared with it as its own pose");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysScaryMonsters.LOGGER.warn("EMF Compat is installed but could not be reached; with a weapon in hand the grabbed pose may be hidden", e);
        }
    }

    // Lo llama el mixin al terminar de colocar las piezas de cada jugador. animating = tiene ahora una postura nuestra
    public static void afterPose(PlayerModel<?> model, AbstractClientPlayer player, boolean animating) {
        if (!tried) {
            init();
        }
        if (!ready) {
            return;
        }
        UUID uuid = player.getUUID();
        try {
            boolean share = animating && !(boolean) isLocalPlayerInFirstPerson.invoke(null, uuid);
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
            ComfysScaryMonsters.LOGGER.warn("Talking to EMF Compat failed; disabling this compatibility", e);
            ready = false;
        }
    }
}
