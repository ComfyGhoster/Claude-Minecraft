package com.comfyghoster.comfyscore.client;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfyscore.ComfysCore;
import com.comfyghoster.comfyscore.CoreConfig;
import com.comfyghoster.comfyscore.api.client.FirstPersonActions;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;

// ANIMACIONES EN PRIMERA PERSONA (sin Comfy's First Person ni el mod "First-person Model"): mientras haces un ataque o un movimiento de
// Comfy's (puñetazos, espada, guardia, giro, dash, volteretas, deslizarse, paredes, salto de valla, gateo, comer, nadar...), en primera
// persona se dejan de ver las manos de siempre de Minecraft y se ven TUS BRAZOS de verdad, con la animación (y lo que llevan en la mano).
// Cuando acaba, vuelven las manos normales.
// Cómo: Player Animator sabe dibujar "en primera persona con el modelo" (FirstPersonMode.THIRD_PERSON_MODEL): dibuja el cuerpo desde los
// ojos enseñando solo los brazos. Esta capa, la más alta, se enciende mientras alguna capa de "acción" está activa y pide ese modo.
// Además ENCUADRA los brazos, solo en esa pasada de primera persona: quita el giro y la inclinación del cuerpo (si no, en una voltereta los
// brazos darían vueltas alrededor de la cámara), los adelanta un poco y los cierra, para que entren en la vista sin perder el gesto. Con
// AnimationStackMixin, en esa pasada se aplican todas las capas activas (no solo las que piden primera persona).
// Qué capas cuentan como acción lo dice cada mod al arrancar (api.client.FirstPersonActions): Combat, Movements y Animations las suyas.
// Ese mismo registro (con el tipo de cada capa) lo lee Comfy's First Person para su primera persona completa.
// Antes había una copia de esta clase en Combat y otra en Movements; ahora es una sola
public final class FirstPersonArms {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCore.MODID, "first_person");
    // La más alta: va por encima de todo para encuadrar el resultado final
    private static final int LAYER_PRIORITY = 5000;
    // Las capas que cuentan como "acción" (las de pasos, postura de combate, ballesta... no: se ven casi siempre y quitarían las manos de
    // Minecraft todo el rato)
    private static final List<ResourceLocation> ACTION_LAYERS = new CopyOnWriteArrayList<>();
    // Todas las capas registradas, por tipo (las lee Comfy's First Person, que encuadra cada tipo a su manera; ver api.client.FirstPersonActions)
    private static final Map<FirstPersonActions.Kind, List<ResourceLocation>> BY_KIND = new EnumMap<>(FirstPersonActions.Kind.class);
    private static final Map<FirstPersonActions.Kind, List<ResourceLocation>> READ_ONLY = new EnumMap<>(FirstPersonActions.Kind.class);

    static {
        for (FirstPersonActions.Kind kind : FirstPersonActions.Kind.values()) {
            List<ResourceLocation> list = new CopyOnWriteArrayList<>();
            BY_KIND.put(kind, list);
            READ_ONLY.put(kind, Collections.unmodifiableList(list));
        }
    }
    // Las "suaves" (casi siempre encendidas o de poca acción): con Punchy cargado y firstPersonYieldToPunchy, no toman la primera persona,
    // para que Punchy anime andar, estar quieto, nadar, comer... Las de ATAQUES y MOVIMIENTOS (puñetazos, espada, guardia, dash, paredes,
    // valla) sí la toman mientras duran: nuestra animación manda sobre Punchy solo durante la acción y luego le devuelve la vista
    private static final Set<ResourceLocation> SOFT_LAYERS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    // Otras primeras personas que también necesitan que se apliquen todas las capas (Comfy's First Person)
    private static final List<BooleanSupplier> ALL_LAYERS_WHEN = new CopyOnWriteArrayList<>();
    private static final FirstPersonConfiguration SHOW_ALL = new FirstPersonConfiguration(true, true, true, true);

    // ¿Está ahora nuestra primera persona? (lo mira AnimationStackMixin)
    private static volatile boolean active;
    private static Boolean punchy;
    private static Boolean otherMod;

    private FirstPersonArms() {
    }

    // basic = también cuenta para la primera persona básica de Core (si no, solo la conoce Comfy's First Person)
    public static synchronized void addActionLayer(ResourceLocation layer, FirstPersonActions.Kind kind, boolean soft, boolean basic) {
        List<ResourceLocation> list = BY_KIND.get(kind);
        if (!list.contains(layer)) {
            list.add(layer);
        }
        if (basic && !ACTION_LAYERS.contains(layer)) {
            ACTION_LAYERS.add(layer);
        }
        if (soft) {
            SOFT_LAYERS.add(layer);
        }
    }

    public static List<ResourceLocation> layersOf(FirstPersonActions.Kind kind) {
        return READ_ONLY.get(kind);
    }

    public static void addAllLayersCondition(BooleanSupplier condition) {
        ALL_LAYERS_WHEN.add(condition);
    }

    public static boolean isActive() {
        return active;
    }

    // ¿Hay que aplicar todas las capas en la pasada de primera persona? (AnimationStackMixin)
    public static boolean allLayers() {
        if (active) {
            return true;
        }
        for (BooleanSupplier condition : ALL_LAYERS_WHEN) {
            if (condition.getAsBoolean()) {
                return true;
            }
        }
        return false;
    }

    public static void registerLayer() {
        if (otherFirstPersonMod()) {
            ComfysCore.LOGGER.warn("First-person Model (firstperson) is installed: the first-person arms of the Comfy's mods are turned off "
                    + "so they are not drawn twice. Remove it to use them");
        }
        // Con Comfy's First Person instalado, la primera persona la lleva ese mod (sus manos siempre visibles y su encuadre)
        if (ModList.get().isLoaded("comfysfirstperson")) {
            return;
        }
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Arms::new);
    }

    // ¿Está Punchy (Punchy Moves o Punchy First Person: cualquier mod cuyo id contenga "punchy") y hay que cederle la primera persona en
    // lo que no es una acción nuestra? (A diferencia de First-person Model, con Punchy NO se apaga la nuestra)
    private static boolean yieldToPunchy() {
        if (punchy == null) {
            punchy = ModList.get().getMods().stream().anyMatch(m -> m.getModId().contains("punchy"));
        }
        return punchy && CoreConfig.FIRST_PERSON_YIELD_TO_PUNCHY.get();
    }

    private static boolean otherFirstPersonMod() {
        if (otherMod == null) {
            otherMod = ModList.get().isLoaded("firstperson");
        }
        return otherMod;
    }

    private static final class Arms implements IAnimation {
        private final AbstractClientPlayer player;

        Arms(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public boolean isActive() {
            Minecraft mc = Minecraft.getInstance();
            if (player != mc.player) {
                return false;
            }
            boolean on = CoreConfig.CLIENT_SPEC.isLoaded() && CoreConfig.FIRST_PERSON_ANIMATIONS.get() && !otherFirstPersonMod()
                    && mc.options.getCameraType().isFirstPerson() && !player.isSleeping() && anyAction();
            active = on;
            return on;
        }

        private boolean anyAction() {
            var data = PlayerAnimationAccess.getPlayerAssociatedData(player);
            boolean yield = yieldToPunchy();
            for (ResourceLocation id : ACTION_LAYERS) {
                if (yield && SOFT_LAYERS.contains(id)) {
                    continue;
                }
                if (data.get(id) instanceof IAnimation anim && anim.isActive()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull FirstPersonMode getFirstPersonMode(float tickDelta) {
            return FirstPersonMode.THIRD_PERSON_MODEL;
        }

        @Override
        public @NotNull FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
            return SHOW_ALL;
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (!FirstPersonMode.isFirstPersonPass()) {
                return value0;
            }
            // La vista sigue a la cabeza: el cuerpo se gira lo que la cabeza va por delante de él, y los brazos suben o bajan con la mirada
            float yawDiff = Mth.wrapDegrees(Mth.lerp(tickDelta, player.yHeadRotO, player.yHeadRot) - Mth.lerp(tickDelta, player.yBodyRotO, player.yBodyRot))
                    * Mth.DEG_TO_RAD;
            float look = Mth.lerp(tickDelta, player.xRotO, player.getXRot()) * Mth.DEG_TO_RAD;
            return frame(modelName, type, value0, yawDiff, look);
        }
    }

    // Cuánto se bajan y adelantan los hombros en primera persona (píxeles del modelo)
    private static final float ARM_DOWN = 3.0f;
    private static final float ARM_FORWARD = -3.5f;

    // El encuadre de primera persona (solo en esa pasada)
    private static Vec3f frame(String modelName, TransformType type, Vec3f value0, float yawDiff, float look) {
        switch (modelName) {
            case "body", "torso" -> {
                // El cuerpo quieto respecto a la cámara (los brazos cuelgan de él)
                if (type == TransformType.ROTATION || type == TransformType.POSITION) {
                    return type == TransformType.ROTATION && "body".equals(modelName) ? new Vec3f(0.0f, -yawDiff, 0.0f)
                            : new Vec3f(0.0f, 0.0f, 0.0f);
                }
                return value0;
            }
            case "rightArm", "leftArm" -> {
                if (type == TransformType.POSITION) {
                    // Los hombros, algo más abajo y adelante que en el modelo: desde los ojos, los brazos quedaban enormes y pegados a la cámara
                    return new Vec3f(value0.getX() * 0.85f, value0.getY() + ARM_DOWN, value0.getZ() + ARM_FORWARD);
                }
                if (type != TransformType.ROTATION) {
                    return value0;
                }
                // Adelantados y algo más arriba (colgando quedarían fuera de la vista), menos abiertos a los lados y, si apuntan muy
                // arriba (agarrado a una pared), bajados hasta el borde de arriba de la pantalla para que se vean
                // (se comprime en la franja que se ve: los brazos caídos suben al borde de abajo y los muy arriba bajan al de arriba)
                float pitch = value0.getX() * 0.8f - 0.6f;
                if (pitch > -0.8f) {
                    pitch = -0.8f + (pitch + 0.8f) * 0.35f;
                } else if (pitch < -1.9f) {
                    pitch = -1.9f + (pitch + 1.9f) * 0.2f;
                }
                pitch += look;
                float yaw = value0.getY() * 0.6f;
                float roll = Mth.clamp(value0.getZ() * 0.45f, -0.6f, 0.6f);
                return new Vec3f(pitch, yaw, roll);
            }
            default -> {
                return value0;
            }
        }
    }
}
