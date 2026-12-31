package com.comfyghoster.comfyscombat.client;

import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

// El empujón del derribado (Espacio): una voltereta hacia delante por el suelo. Desde la pose a gatas apoya las manos, rueda
// hecho una bola (piernas y brazos encogidos), se sienta un instante y cae de nuevo a gatas. Es la misma voltereta que el
// esquive hacia delante de Comfy's Movements, pero empezando y terminando a gatas.
// Empieza y termina en la pose a gatas de Comfy's Movements (cuerpo inclinado 100° hacia delante, echado 0,38 bloques
// atrás): por eso solo se pone cuando esa pose está (MovementsCompat.isOnAllFours). Sin Movements, Minecraft dibuja al
// derribado tumbado boca abajo y la voltereta no encajaría: entonces solo se desliza.
// El cuerpo va de 260 (lo mismo que -100) a -100: una vuelta entera hacia delante. Ángulos de la pieza = ángulo que se ve
// MÁS la inclinación del cuerpo
public final class DownedRoll {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "downed_roll");
    // Por encima de la pose de reanimar (1060) y de la de gatear de Movements (950)
    private static final int LAYER_PRIORITY = 1070;
    private static final int LENGTH_TICKS = 14;
    // El fundido final hacia la pose a gatas (es la misma, así que casi no se nota)
    private static final int FADE_OUT_TICKS = 3;

    private static final KeyframeAnimation ROLL = build();
    private static final Map<AbstractClientPlayer, Long> STARTED = ByIdentity.map();
    private static long ticks;

    private DownedRoll() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> new ModifierLayer<>());
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // Tu empujón (DownedClient) o el de otro jugador (el servidor lo avisa)
    public static void play(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null || !MovementsCompat.isOnAllFours(player)) {
            return;
        }
        // Sin fundido al empezar: arranca justo en la pose a gatas
        layer.setAnimation(new KeyframeAnimationPlayer(ROLL));
        STARTED.put(player, ticks);
    }

    // Cada tick (lo llama DownedClient): termina las volteretas con un fundido suave
    static void tick() {
        ticks++;
        STARTED.entrySet().removeIf(entry -> {
            AbstractClientPlayer player = entry.getKey();
            if (player.isRemoved() || ticks - entry.getValue() >= LENGTH_TICKS) {
                ModifierLayer<IAnimation> layer = layerOf(player);
                if (layer != null && layer.getAnimation() != null) {
                    layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
                }
                return true;
            }
            return false;
        });
    }

    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    private static KeyframeAnimation build() {
        KeyframeAnimation.AnimationBuilder a = new KeyframeAnimation.AnimationBuilder(AnimationFormat.UNKNOWN);
        a.setName("downed_roll");
        a.setAuthor("ComfyGhoster");
        // Cuerpo: a gatas (260) -> apoya las manos con la cabeza abajo (235, 200) -> boca abajo sobre los hombros (150) ->
        // rodando sobre la espalda, encogido (90) -> sentándose (30) -> sentado (0) -> otra vez a gatas (-100)
        key(a.body.pitch, 0, 260, Ease.LINEAR);
        key(a.body.pitch, 2, 235, Ease.OUTQUAD);
        key(a.body.pitch, 4, 200, Ease.LINEAR);
        key(a.body.pitch, 6, 150, Ease.LINEAR);
        key(a.body.pitch, 8, 90, Ease.LINEAR);
        key(a.body.pitch, 10, 30, Ease.LINEAR);
        key(a.body.pitch, 11, 0, Ease.OUTQUAD);
        key(a.body.pitch, 14, -100, Ease.INQUAD);
        // La altura del cuerpo sigue a cada fase: boca abajo se sube (si no, la cabeza atravesaría el suelo); rodando sobre
        // la espalda y sentado, la cadera baja casi hasta el suelo. Y lo echado atrás de la pose a gatas (body.z)
        key(a.body.y, 0, -0.01, Ease.LINEAR);
        key(a.body.y, 2, 0.15, Ease.INOUTSINE);
        key(a.body.y, 4, 0.4, Ease.INOUTSINE);
        key(a.body.y, 6, 0.45, Ease.LINEAR);
        key(a.body.y, 8, -0.45, Ease.INOUTSINE);
        key(a.body.y, 10, -0.6, Ease.INOUTSINE);
        key(a.body.y, 11, -0.6, Ease.LINEAR);
        key(a.body.y, 14, -0.01, Ease.INOUTSINE);
        key(a.body.z, 0, 0.38, Ease.LINEAR);
        key(a.body.z, 4, 0.2, Ease.INOUTSINE);
        key(a.body.z, 8, 0.0, Ease.INOUTSINE);
        key(a.body.z, 11, 0.0, Ease.LINEAR);
        key(a.body.z, 14, 0.38, Ease.INOUTSINE);
        // Brazos: apoyados (a gatas), empujando el suelo, encogidos al rodar, estirándose para caer otra vez sobre las manos
        arms(a, 0, -108, 5);
        arms(a, 2, -120, 8);
        arms(a, 4, -140, 12);
        arms(a, 6, -60, 18);
        arms(a, 8, -60, 18);
        arms(a, 11, -40, 10);
        arms(a, 14, -108, 5);
        // Piernas: de rodillas, empujando atrás, encogidas al rodar, sentado con las piernas al frente, otra vez de rodillas
        legs(a, 0, -92, -92);
        legs(a, 2, -85, -85);
        legs(a, 4, -40, -40);
        legs(a, 6, -90, -90);
        legs(a, 8, -90, -90);
        legs(a, 10, -85, -80);
        legs(a, 11, -80, -75);
        legs(a, 14, -92, -92);
        a.beginTick = 0;
        a.endTick = LENGTH_TICKS;
        a.stopTick = LENGTH_TICKS;
        return a.build();
    }

    private static void arms(KeyframeAnimation.AnimationBuilder a, int tick, double pitch, double spread) {
        key(a.rightArm.pitch, tick, pitch, Ease.INOUTSINE);
        key(a.leftArm.pitch, tick, pitch, Ease.INOUTSINE);
        key(a.rightArm.roll, tick, spread, Ease.INOUTSINE);
        key(a.leftArm.roll, tick, -spread, Ease.INOUTSINE);
    }

    private static void legs(KeyframeAnimation.AnimationBuilder a, int tick, double rightPitch, double leftPitch) {
        key(a.rightLeg.pitch, tick, rightPitch, Ease.INOUTSINE);
        key(a.leftLeg.pitch, tick, leftPitch, Ease.INOUTSINE);
    }

    // Un fotograma: "en el tick X, este eje vale Y" (grados en los giros; bloques en body.y/body.z)
    private static void key(State axis, int tick, double value, Ease ease) {
        axis.setEnabled(true);
        axis.addKeyFrame(tick, (float) value, ease, 0, true);
    }
}
