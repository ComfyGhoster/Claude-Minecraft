package com.comfyghoster.comfyspack.client;

import java.lang.reflect.Method;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyspack.ComfysPack;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

// Dibuja al jugador como "muñeco" de interfaz (el retrato del HUD y el personaje del inventario de fantasía).
// - Mientras dibuja, "standing" hace que el personaje parezca quieto y de pie aunque esté nadando, saltando, agachado,
//   andando, montado o planeando (lo hacen los Mixins de client/mixin mirando esta marca). Golpear sí se ve
// - Punchy Moves: se le avisa de que es un muñeco de interfaz, igual que hace con el inventario normal (su "gui doll"),
//   para que aplique sus animaciones de interfaz (por ejemplo los ojos) y no las de moverse por el mundo
public final class Portrait {
    private static boolean standing;

    // Capas de Player Animator que SÍ se ven en el muñeco: las de Comfy's Combat (giros, patada giratoria, combos, guardia, la
    // postura de pelea y la estocada del salto). Las de Comfy's Movements solo cuando es la caída fuerte (ver layersToShow). Todo lo
    // demás (escalar, nadar, zambullida, dash, esquive, correr a saltitos, emotes...) se oculta mientras se dibuja el muñeco
    // (La postura de combate, "comfyscombat:stance", NO: tiene saltitos al andar y no se quiere ver nada que parezca saltar. Y de la capa
    // de golpes se oculta la estocada del salto, ver layerShown)
    private static final String[] COMBAT_LAYERS = { "comfyscombat:spin", "comfyscombat:fists" };
    private static final String MOVEMENTS_LAYER = "comfysmovements:moves";
    // Las capas que se dejan pasar durante este dibujado (null = no se está dibujando un muñeco: se ve todo normal)
    private static java.util.Set<dev.kosmx.playerAnim.api.layered.IAnimation> shownLayers;
    // ¿Alguna de ellas está animando ahora? (entonces los brazos no se enderezan: se ve la animación)
    private static boolean animating;

    private static boolean hardLandingResolved;
    private static Method hardLanding;

    private static boolean punchyResolved;
    private static Method punchyEnter;
    private static Method punchyLeave;

    private Portrait() {
    }

    public static boolean forceStanding() {
        return standing;
    }

    // Lo pregunta el Mixin de la pila de capas de Player Animator: ¿se ve esta capa? Siempre sí salvo mientras se dibuja el muñeco
    public static boolean layerShown(dev.kosmx.playerAnim.api.layered.IAnimation layer) {
        if (shownLayers == null) {
            return true;
        }
        return shownLayers.contains(layer) && !isJumpAnimation(layer);
    }

    // La estocada del salto de Comfy's Combat (jump_stab_air / jump_stab_land, van en la capa de golpes): es una animación de salto,
    // no se enseña en el muñeco
    private static boolean isJumpAnimation(dev.kosmx.playerAnim.api.layered.IAnimation layer) {
        if (layer instanceof dev.kosmx.playerAnim.api.layered.ModifierLayer<?> modifier
                && modifier.getAnimation() instanceof dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer keyframes) {
            String name = keyframes.getData().getName();
            return name != null && name.startsWith("jump_stab");
        }
        return false;
    }

    // ¿Hay ahora una animación permitida en marcha (un golpe, un giro...)? Entonces el Mixin de los brazos los deja como van
    public static boolean animating() {
        return animating;
    }

    // Las capas permitidas de este jugador: las de Combat siempre, y la de Movements solo en la caída fuerte
    private static java.util.Set<dev.kosmx.playerAnim.api.layered.IAnimation> layersToShow(Player player) {
        java.util.Set<dev.kosmx.playerAnim.api.layered.IAnimation> layers = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if (!(player instanceof net.minecraft.client.player.AbstractClientPlayer clientPlayer)) {
            return layers;
        }
        try {
            var data = dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess.getPlayerAssociatedData(clientPlayer);
            for (String id : COMBAT_LAYERS) {
                if (data.get(net.minecraft.resources.ResourceLocation.parse(id)) instanceof dev.kosmx.playerAnim.api.layered.IAnimation layer) {
                    layers.add(layer);
                }
            }
            if (isHardLanding(clientPlayer)
                    && data.get(net.minecraft.resources.ResourceLocation.parse(MOVEMENTS_LAYER)) instanceof dev.kosmx.playerAnim.api.layered.IAnimation layer) {
                layers.add(layer);
            }
        } catch (RuntimeException | LinkageError e) {
            ComfysPack.LOGGER.warn("Could not read the Player Animator layers; the doll shows no animations", e);
        }
        return layers;
    }

    // Comfy's Movements (por reflexión): ¿está en la animación de caída fuerte?
    private static boolean isHardLanding(net.minecraft.client.player.AbstractClientPlayer player) {
        if (!hardLandingResolved) {
            hardLandingResolved = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    hardLanding = Class.forName("com.comfyghoster.comfysmovements.client.MoveAnimator")
                            .getMethod("isHardLanding", net.minecraft.client.player.AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysPack.LOGGER.warn("Comfy's Movements is installed but its hard landing could not be read (old version?); "
                            + "the portrait will not show it", e);
                }
            }
        }
        if (hardLanding == null) {
            return false;
        }
        try {
            return (boolean) hardLanding.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            hardLanding = null;
            return false;
        }
    }

    // Entity Model Features (lo usan Fresh Animations y su extensión para el jugador): sus animaciones se pausan mientras se
    // dibuja el retrato o el personaje del inventario (si no, se vería saltar, correr...). Por reflexión: sin EMF no pasa nada
    public static void registerEmfPause() {
        if (!ModList.get().isLoaded("entity_model_features")) {
            return;
        }
        try {
            Method registerPause = Class.forName("traben.entity_model_features.EMFAnimationApi")
                    .getMethod("registerPauseCondition", java.util.function.Function.class);
            java.util.function.Function<Object, Boolean> condition = entity -> standing;
            registerPause.invoke(null, condition);
            // Además, modelo "de Minecraft normal" mientras se dibuja el retrato: así tampoco actúan los añadidos que van
            // por debajo de EMF (Touch'n Motion inclinaba la cabeza y el torso al saltar)
            Class.forName("traben.entity_model_features.EMFAnimationApi")
                    .getMethod("registerVanillaModelCondition", java.util.function.Function.class).invoke(null, condition);
            ComfysPack.LOGGER.info("Entity Model Features found: its animations pause while the portrait is drawn");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysPack.LOGGER.warn("Entity Model Features is installed but its API could not be used; the portrait may show "
                    + "resource pack animations", e);
        }
    }

    // yaw: hacia dónde mira el cuerpo (0 = de frente a la pantalla, positivo = gira hacia su izquierda).
    // headYaw/headPitch: giro de la cabeza respecto al cuerpo y su inclinación (grados)
    public static void render(GuiGraphics graphics, Player player, float feetX, float feetY, float scale, float yaw,
            float headYaw, float headPitch, boolean keepStanding) {
        float bodyRot = player.yBodyRot;
        float bodyRotO = player.yBodyRotO;
        float yRot = player.getYRot();
        float xRot = player.getXRot();
        float xRotO = player.xRotO;
        float headRotO = player.yHeadRotO;
        float headRot = player.yHeadRot;
        // El muñeco no se mueve ni cae: sin posición anterior distinta (de la que algunos mods, como Touch'n Motion, sacan la velocidad
        // para inclinarlo al saltar o correr) y sin distancia de caída. Se devuelve todo al acabar
        double oldX = player.xo;
        double oldY = player.yo;
        double oldZ = player.zo;
        double oldXOld = player.xOld;
        double oldYOld = player.yOld;
        double oldZOld = player.zOld;
        float oldFall = player.fallDistance;
        if (keepStanding) {
            player.xo = player.xOld = player.getX();
            player.yo = player.yOld = player.getY();
            player.zo = player.zOld = player.getZ();
            player.fallDistance = 0.0f;
        }
        float body = 180.0f + yaw;
        player.yBodyRot = body;
        player.yBodyRotO = body;
        player.setYRot(body + headYaw);
        player.setXRot(Mth.clamp(headPitch, -60.0f, 60.0f));
        player.xRotO = player.getXRot();
        player.yHeadRot = body + Mth.clamp(headYaw, -70.0f, 70.0f);
        player.yHeadRotO = player.yHeadRot;
        standing = keepStanding;
        // Animaciones de Player Animator: solo las permitidas (combos, giros, caída fuerte...). Solo con "keepStanding" (el muñeco
        // de interfaz de pie); si no, sin filtro
        if (keepStanding) {
            shownLayers = layersToShow(player);
            animating = false;
            for (var layer : shownLayers) {
                if (layer.isActive() && layerShown(layer)) {
                    animating = true;
                }
            }
        }
        punchy(true);
        try {
            InventoryScreen.renderEntityInInventory(graphics, feetX, feetY, scale / player.getScale(), new Vector3f(),
                    new Quaternionf().rotateZ(Mth.PI), new Quaternionf(), player);
        } finally {
            punchy(false);
            standing = false;
            shownLayers = null;
            animating = false;
            player.yBodyRot = bodyRot;
            player.yBodyRotO = bodyRotO;
            player.setYRot(yRot);
            player.setXRot(xRot);
            player.xRotO = xRotO;
            player.yHeadRotO = headRotO;
            player.yHeadRot = headRot;
            player.xo = oldX;
            player.yo = oldY;
            player.zo = oldZ;
            player.xOld = oldXOld;
            player.yOld = oldYOld;
            player.zOld = oldZOld;
            player.fallDistance = oldFall;
        }
    }

    private static void punchy(boolean enter) {
        if (!punchyResolved) {
            punchyResolved = true;
            if (ModList.get().isLoaded("punchy_moves")) {
                try {
                    Class<?> tracker = Class.forName("punchymoves.client.render.AvatarRenderStateTracker");
                    punchyEnter = tracker.getMethod("enterGuiDoll");
                    punchyLeave = tracker.getMethod("leaveGuiDoll");
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysPack.LOGGER.warn("Punchy Moves is installed but its GUI doll mode was not found; portraits use the normal pose", e);
                }
            }
        }
        Method method = enter ? punchyEnter : punchyLeave;
        if (method != null) {
            try {
                method.invoke(null);
            } catch (ReflectiveOperationException | RuntimeException e) {
                ComfysPack.LOGGER.warn("Calling Punchy Moves failed; disabling the compatibility", e);
                punchyEnter = null;
                punchyLeave = null;
            }
        }
    }
}
