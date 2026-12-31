package com.comfyghoster.comfyscore.client;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Predicate;

import com.comfyghoster.comfyscore.ComfysCore;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

// Compatibilidad con Entity Model Features (EMF), el mod que usan los resource packs como Fresh Animations (y su extensión "FA+Player")
// para animar los modelos. EMF recoloca brazos y piernas en cada fotograma, DESPUÉS de Player Animator, y taparía las animaciones de los
// mods Comfy's (solo se vería lo que mueve el cuerpo entero: giros, inclinaciones).
// 1) Su API permite registrar una "condición de pausa": mientras devuelva true para una entidad, EMF no le aplica sus animaciones.
//    Aquí: mientras el jugador tiene puesta una animación de algún mod Comfy's, o mientras un mod lo pide para cualquier ser
//    (api.client.EmfPoses.pauseWhile: los zombis que gatean de Scary Monsters...). También la "condición de modelo normal" (vanillaModelWhile).
// 2) Con los puentes EMF Compat (emf_compat_core + emf_compat_better_combat) eso no basta: el núcleo QUITA la pausa mientras algún
//    complemento guarda una "postura" para el jugador, y el de Better Combat guarda la suya (la "postura de arma") siempre que se lleva un
//    arma; luego la aplica por encima de EMF. Así que hacemos lo mismo que su modo genérico: al terminar de colocar las piezas
//    (PlayerModelMixin), copiamos brazos y piernas de nuestra animación y se los damos al núcleo como una postura propia y EXCLUSIVA (el
//    núcleo aplica solo esa, no la de Better Combat). La cabeza y lo demás siguen con Fresh Animations. Al terminar la animación se borra.
//    Un mod que coloca la pose en otro momento llama él mismo a sharePose (Tales, Scary Monsters).
// Cada mod Comfy's se apunta con su propia "fuente" (api.client.EmfPoses): Combat "comfyscombat", Movements "comfysmovements"...
// Todo por reflexión: si alguno de estos mods no está instalado, no pasa nada.
// (Antes había una copia de esta clase en Combat, Movements, Tales y Scary Monsters; ahora es una sola)
public final class EmfBridge {
    private record Source(String name, Predicate<AbstractClientPlayer> animating) {
    }

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();
    private static final List<Predicate<Entity>> PAUSE = new CopyOnWriteArrayList<>();
    private static final List<Predicate<Entity>> VANILLA_MODEL = new CopyOnWriteArrayList<>();
    // Para cada fuente, los jugadores a los que se les ha pasado una postura (para borrarla al terminar)
    private static final Map<String, Set<UUID>> POSED = new ConcurrentHashMap<>();

    private static boolean bridge;
    private static Method savePoses;
    private static Method clearPoses;
    private static Method setExclusive;
    private static Method clearExclusive;
    private static Method setBodyFollowDelta;
    private static Method isLocalPlayerInFirstPerson;
    private static Constructor<?> armSnapshot;
    private static Constructor<?> legSnapshot;

    private EmfBridge() {
    }

    public static void addSource(String name, Predicate<AbstractClientPlayer> animating) {
        for (Source source : SOURCES) {
            if (source.name().equals(name)) {
                return;
            }
        }
        SOURCES.add(new Source(name, animating));
    }

    public static void addPauseCondition(Predicate<Entity> condition) {
        PAUSE.add(condition);
    }

    public static void addVanillaModelCondition(Predicate<Entity> condition) {
        VANILLA_MODEL.add(condition);
    }

    // ¿Tiene puesta alguna animación de algún mod Comfy's?
    private static boolean anyAnimating(AbstractClientPlayer player) {
        for (Source source : SOURCES) {
            if (source.animating().test(player)) {
                return true;
            }
        }
        return false;
    }

    private static boolean any(List<Predicate<Entity>> conditions, Entity entity) {
        for (Predicate<Entity> condition : conditions) {
            if (condition.test(entity)) {
                return true;
            }
        }
        return false;
    }

    // Con todos los mods ya cargados (ComfysCoreClient, en la preparación del cliente)
    public static void register() {
        if (ModList.get().isLoaded("entity_model_features")) {
            try {
                Class<?> api = Class.forName("traben.entity_model_features.EMFAnimationApi");
                Method registerPause = api.getMethod("registerPauseCondition", Function.class);
                // EMF nos pasa la entidad que va a animar (su tipo EMFEntity lo implementan las propias entidades)
                Function<Object, Boolean> pause = entity -> (entity instanceof AbstractClientPlayer player && anyAnimating(player))
                        || (entity instanceof Entity e && any(PAUSE, e));
                registerPause.invoke(null, pause);
                try {
                    Method registerVanilla = api.getMethod("registerVanillaModelCondition", Function.class);
                    Function<Object, Boolean> vanilla = entity -> entity instanceof Entity e && any(VANILLA_MODEL, e);
                    registerVanilla.invoke(null, vanilla);
                } catch (NoSuchMethodException e) {
                    // (versión de EMF sin esta condición: solo la pausa)
                }
                ComfysCore.LOGGER.info("Entity Model Features found: its animations pause during the Comfy's animations");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                ComfysCore.LOGGER.warn("Entity Model Features is installed but its API could not be used; "
                        + "resource pack animations may hide the Comfy's animations", e);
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
                ComfysCore.LOGGER.info("EMF Compat found: the Comfy's animations are shared with it as their own poses");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                ComfysCore.LOGGER.warn("EMF Compat is installed but could not be reached; with a weapon in hand some Comfy's animations "
                        + "may be hidden", e);
            }
        }
    }

    // Lo llama PlayerModelMixin al terminar de colocar las piezas de un jugador (ya con las animaciones aplicadas)
    public static void afterSetupAnim(PlayerModel<?> model, AbstractClientPlayer player) {
        if (!bridge) {
            return;
        }
        for (Source source : SOURCES) {
            sharePose(source.name(), model, player, source.animating().test(player));
            if (!bridge) {
                return;
            }
        }
    }

    // La pose de ahora (brazos y piernas) como postura exclusiva de "source" en EMF Compat; con posed = false se borra la que tuviera
    public static void sharePose(String source, PlayerModel<?> model, AbstractClientPlayer player, boolean posed) {
        if (!bridge) {
            return;
        }
        UUID uuid = player.getUUID();
        Set<UUID> posedPlayers = POSED.computeIfAbsent(source, s -> ConcurrentHashMap.newKeySet());
        try {
            // En primera persona el puente no actúa (y ahí ya se ven bien): no hace falta nada
            if (posed && !(boolean) isLocalPlayerInFirstPerson.invoke(null, uuid)) {
                Map<String, Object> legs = new HashMap<>();
                legs.put("left_leg", legSnapshot.newInstance(model.leftLeg, true));
                legs.put("right_leg", legSnapshot.newInstance(model.rightLeg, true));
                savePoses.invoke(null, uuid, source, armSnapshot.newInstance(model.leftArm), armSnapshot.newInstance(model.rightArm), legs);
                setExclusive.invoke(null, uuid, source);
                // El puente de Better Combat también desplaza el cuerpo para que siga a sus brazos: aquí no
                setBodyFollowDelta.invoke(null, uuid, null);
                posedPlayers.add(uuid);
            } else if (posedPlayers.remove(uuid)) {
                clearPoses.invoke(null, uuid, source);
                clearExclusive.invoke(null, uuid, source);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCore.LOGGER.warn("Talking to EMF Compat failed; disabling this compatibility", e);
            bridge = false;
        }
    }
}
