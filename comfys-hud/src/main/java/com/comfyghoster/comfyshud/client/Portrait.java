package com.comfyghoster.comfyshud.client;

import java.lang.reflect.Method;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyshud.ComfysHud;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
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

    // ¿Hay una animación permitida en marcha en el muñeco? (un golpe, un giro...: entonces los brazos no se enderezan, se ve la animación)
    private static boolean animating;

    private static boolean punchyResolved;
    private static Method punchyEnter;
    private static Method punchyLeave;

    private Portrait() {
    }

    public static boolean forceStanding() {
        return standing;
    }

    // ¿Hay ahora una animación permitida en marcha (un golpe, un giro...)? Entonces el Mixin de los brazos los deja como van
    public static boolean animating() {
        return animating;
    }

    // ¿Está alzando la antorcha ahora el muñeco con ese brazo? Entonces el Mixin de los brazos lo deja como va
    public static boolean torchRaised(boolean right) {
        return playerAnimator() && PortraitLayers.torchRaised(right);
    }

    // Player Animator es opcional: todo lo que usa sus clases está en PortraitLayers, que solo se carga si está instalado
    private static boolean playerAnimator() {
        return ModList.get().isLoaded("playeranimator");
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
            ComfysHud.LOGGER.debug("Entity Model Features found: its animations pause while the portrait is drawn");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysHud.LOGGER.warn("Entity Model Features is installed but its API could not be used; the portrait may show "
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
        if (keepStanding && playerAnimator()) {
            animating = PortraitLayers.begin(player);
        }
        punchy(true);
        try {
            drawSmooth(graphics, feetX, feetY, scale / player.getScale(), player);
        } finally {
            punchy(false);
            standing = false;
            animating = false;
            if (keepStanding && playerAnimator()) {
                PortraitLayers.end();
            }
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

    // Lo mismo que hace InventoryScreen.renderEntityInInventory, pero con el "tick parcial" REAL de este fotograma. Minecraft siempre
    // pasa 1,0 (la pose del último tick), así que el muñeco solo se movía 20 veces por segundo y se veía lento; con el parcial real
    // las animaciones (golpes, giros, la respiración) avanzan en cada fotograma
    // Hasta cuándo no se dibuja el muñeco tras un fallo (milisegundos)
    private static long pauseUntil;
    // Escala de profundidad mínima del muñeco (ver "profundidad estirada" en drawSmooth). Con 200 el retrato del HUD se estira unas
    // 3,8 veces (probado: con 4 la armadura de GeckoLib ya tapa bien la piel de Tales) y el muñeco grande del inventario casi nada
    private static final float DEPTH_TARGET = 200.0f;

    private static void drawSmooth(GuiGraphics graphics, float feetX, float feetY, float scale, Player player) {
        Minecraft mc = Minecraft.getInstance();
        // Al salir del mundo o recargar recursos (ETF / EMF rehacen los modelos) el modelo del jugador puede estar a medias un instante: dibujarlo
        // entonces rompía el juego (Player Animator: "getAndActivateMutator is null"). No se dibuja sin mundo ni justo tras un fallo
        if (mc.level == null || System.currentTimeMillis() < pauseUntil) {
            return;
        }
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        graphics.pose().pushPose();
        graphics.pose().translate(feetX, feetY, 50.0);
        graphics.pose().scale(scale, scale, -scale);
        graphics.pose().mulPose(new Quaternionf().rotateZ(Mth.PI));
        Lighting.setupForEntityInInventory();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        dispatcher.overrideCameraOrientation(new Quaternionf().conjugate().rotateY(Mth.PI));
        dispatcher.setRenderShadow(false);
        // Se dibuja con una copia de la pila de poses: si algo falla a mitad, la pila de la interfaz no queda desordenada
        PoseStack local = new PoseStack();
        local.mulPose(graphics.pose().last().pose());
        // PROFUNDIDAD ESTIRADA (arreglo de la armadura, 2026-12-21): en la interfaz el muñeco es pequeño (el del HUD mide ~50 de
        // escala) y las capas que van casi pegadas una encima de otra (la armadura 3D de GeckoLib, como Fantasy Armor, sobre la piel
        // de Comfy's Tales) quedaban a la "misma" profundidad: se peleaban y ganaba la piel, que se dibuja después (el pecho se veía
        // desnudo con la armadura puesta). En el mundo y en el muñeco grande del inventario no pasaba porque hay más separación.
        // Como la interfaz no tiene perspectiva, estirar SOLO la profundidad (eje Z de la pantalla) no cambia lo que se ve, pero
        // separa esas capas lo bastante. Se toca solo la matriz de posiciones: la de normales (la luz) queda igual que antes
        float depthStretch = Math.max(1.0f, DEPTH_TARGET / Math.max(1.0f, scale));
        local.last().pose().scale(1.0f, 1.0f, depthStretch);
        try {
            RenderSystem.runAsFancy(() -> dispatcher.render(player, 0.0, 0.0, 0.0, 0.0f, partial, local,
                    graphics.bufferSource(), LightTexture.FULL_BRIGHT));
            graphics.flush();
        } catch (RuntimeException e) {
            // (un fallo de otro mod con el modelo del jugador: se salta este momento y se reintenta pasados dos segundos)
            pauseUntil = System.currentTimeMillis() + 2000L;
            ComfysHud.LOGGER.warn("Could not draw the player portrait; skipping it for a moment", e);
            try {
                graphics.flush();
            } catch (RuntimeException ignored) {
                // (el búfer pudo quedar a medias)
            }
        }
        dispatcher.setRenderShadow(true);
        graphics.pose().popPose();
        Lighting.setupFor3DItems();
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
                    ComfysHud.LOGGER.warn("Punchy Moves is installed but its GUI doll mode was not found; portraits use the normal pose", e);
                }
            }
        }
        Method method = enter ? punchyEnter : punchyLeave;
        if (method != null) {
            try {
                method.invoke(null);
            } catch (ReflectiveOperationException | RuntimeException e) {
                ComfysHud.LOGGER.warn("Calling Punchy Moves failed; disabling the compatibility", e);
                punchyEnter = null;
                punchyLeave = null;
            }
        }
    }
}
