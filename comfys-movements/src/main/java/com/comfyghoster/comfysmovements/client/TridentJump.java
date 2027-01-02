package com.comfyghoster.comfysmovements.client;

import static com.comfyghoster.comfysmovements.client.AnimKit.build;
import static com.comfyghoster.comfysmovements.client.AnimKit.key;

import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.mojang.blaze3d.vertex.PoseStack;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// SALTAR CON EL TRIDENTE EN LA MANO. El primer salto, apoyado en el asta, sube un poquito más (PUSH); lo demás es cómo se ve (a ti y a los demás: cada ordenador mira lo que lleva el
// jugador, así que no hace falta ningún mensaje nuevo):
// - el salto: busca un bloque (delante, a los lados o bajo los pies), lo clava AHÍ y se empuja con él como con una pértiga, con las rodillas recogidas; al
//   llegar arriba lo arranca. Las puntas se quedan quietas en ese punto mientras el cuerpo sube (aim, que llama TridentPlantMixin al dibujarlo). Si no
//   encuentra dónde clavarlo, salta como siempre
// - el doble salto: se tumba en el aire boca abajo y barre el suelo con el tridente, y ese tajo lo lanza hacia arriba. En primera persona la vista baja
//   con el cuerpo y se ve el suelo (MoveCamera.lookDown)
public final class TridentJump {
    // Dónde lo clavó cada jugador y cuándo (ticks de su edad)
    private record Plant(Vec3 at, int start) {
    }

    private static final Map<Player, Plant> PLANTS = new WeakHashMap<>();
    // Clavado hasta HOLD; en RELEASE ya está arrancado del todo (ticks)
    private static final float GRAB_TICKS = 1.5f;
    private static final float HOLD_TICKS = 6.5f;
    private static final float RELEASE_TICKS = 10.0f;
    // El tridente de Minecraft en la mano (bloques): de la mano a las puntas, lo que puede resbalar el asta por las manos y lo que se hunde
    private static final float TIP = 13.0f / 16.0f;
    // (del asta que queda por encima de la mano, se deja siempre un trozo para agarrarla también con la otra)
    private static final float SHAFT = 11.0f / 16.0f;
    private static final float MAX_STRETCH = 1.6f;
    private static final float SINK = 3.0f / 16.0f;

    // Lo que empuja de más el asta al clavarla (bloques por tick): de 1,25 a casi 1,5 bloques de altura
    private static final double PUSH = 0.045;

    private TridentJump() {
    }

    // ¿Lo tiene clavado ahora? (o acaba de clavarlo)
    static boolean isPlanted(Player player) {
        Plant plant = PLANTS.get(player);
        return plant != null && player.tickCount - plant.start() <= RELEASE_TICKS;
    }

    // El bloque donde clavarlo: primero delante (más lejos cuanto más rápido va), luego a los lados y por último alrededor de los pies. Tiene que haber suelo
    // de verdad a esa altura (o un escalón) y nada en medio. null = no hay
    static Vec3 findPlant(Player player) {
        Vec3 motion = new Vec3(player.getX() - player.xo, 0.0, player.getZ() - player.zo);
        double ahead = 0.55 + Math.min(0.5, motion.length() * 2.0);
        double yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        for (double distance : new double[] { ahead, 0.45, 0.25 }) {
            for (int turn : new int[] { 0, -35, 35, -80, 80, 180 }) {
                double angle = yaw + turn * Mth.DEG_TO_RAD;
                Vec3 found = groundAt(player, player.getX() - Math.sin(angle) * distance, player.getZ() + Math.cos(angle) * distance);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Vec3 groundAt(Player player, double x, double z) {
        var level = player.level();
        var hit = level.clip(new ClipContext(new Vec3(x, player.getY() + 0.9, z), new Vec3(x, player.getY() - 1.1, z), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || hit.isInside() || hit.getDirection() != Direction.UP) {
            return null;
        }
        // (que no haya una valla o un muro entre el cuerpo y ese punto)
        Vec3 at = hit.getLocation();
        var between = level.clip(new ClipContext(player.position().add(0.0, 1.1, 0.0), at.add(0.0, 0.05, 0.0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        return between.getType() == HitResult.Type.MISS ? at : null;
    }

    // Cómo se dibujó el asta la última vez (desde fuera y desde los ojos, aparte: la sombra también se dibuja): el giro que se le dio en la mano y lo que
    // resbaló por ella, en píxeles
    private record Shaft(float[] turn, int tick) {
    }

    private static final Map<Player, Shaft[]> SHAFTS = new WeakHashMap<>();
    private static final float[] STRAIGHT = { 0.0f, 0.0f, 0.0f, 1.0f, 0.0f };

    // null si no está en uno de estos saltos (ver MovementsClientApi.tridentJump)
    static float[] inHand(AbstractClientPlayer player, boolean firstPerson) {
        Move look = MoveAnimator.look(player);
        if (look != Move.TRIDENT_JUMP && look != Move.TRIDENT_JUMP_LEFT && look != Move.TRIDENT_DOUBLE_JUMP && look != Move.TRIDENT_DOUBLE_JUMP_LEFT
                || !holds(player)) {
            return null;
        }
        Shaft[] shafts = SHAFTS.get(player);
        Shaft shaft = shafts == null ? null : shafts[firstPerson ? 1 : 0];
        float[] turn = shaft == null || Math.abs(player.tickCount - shaft.tick()) > 1 ? STRAIGHT : shaft.turn();
        boolean twice = look == Move.TRIDENT_DOUBLE_JUMP || look == Move.TRIDENT_DOUBLE_JUMP_LEFT;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float drop = player == Minecraft.getInstance().player ? MoveCamera.viewDrop(partial) : 0.0f;
        return new float[] { turn[0], turn[1], turn[2], turn[3], turn[4], twice ? 1.0f : 0.0f, MoveAnimator.age(player) + partial, drop };
    }

    // Al dibujar el tridente en la mano: lo gira y lo corre a lo largo para que las puntas estén en el punto donde se clavó
    public static void aim(LivingEntity entity, HumanoidArm arm, PoseStack poseStack) {
        if (!(entity instanceof Player player) || arm != player.getMainArm() || !isPlanted(player) || !holds(player)) {
            return;
        }
        Plant plant = PLANTS.get(player);
        Minecraft mc = Minecraft.getInstance();
        float age = player.tickCount - plant.start() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        float weight = Math.min(Mth.clamp(age / GRAB_TICKS, 0.0f, 1.0f), Mth.clamp((RELEASE_TICKS - age) / (RELEASE_TICKS - HOLD_TICKS), 0.0f, 1.0f));
        weight = weight * weight * (3.0f - 2.0f * weight);
        // (todo lo que se dibuja en el mundo va respecto a la cámara. En el inventario no: ahí la mano "está" lejísimos y no se toca)
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        Matrix4f matrix = poseStack.last().pose();
        Vector3f hand = matrix.transformPosition(new Vector3f());
        if (player.position().subtract(camera).distanceToSqr(hand.x, hand.y, hand.z) > 16.0) {
            return;
        }
        Vector3f target = new Matrix4f(matrix).invert().transformPosition(plant.at().subtract(camera).toVector3f());
        float distance = target.length();
        // (si el punto queda ya lejos, corriendo, lo va soltando)
        weight *= Mth.clamp((2.9f - distance) / 0.35f, 0.0f, 1.0f);
        if (weight <= 0.0f || distance < 0.05f) {
            return;
        }
        target.normalize();
        Quaternionf turn = new Quaternionf().slerp(new Quaternionf().rotationTo(new Vector3f(0.0f, 1.0f, 0.0f), target), weight);
        poseStack.mulPose(turn);
        // (en lo más alto el asta no llega por poco: se estira lo justo, para que las puntas no se despeguen del bloque)
        float stretch = Mth.clamp((distance + SINK) / (TIP + SHAFT), 1.0f, MAX_STRETCH);
        poseStack.scale(1.0f, 1.0f + (stretch - 1.0f) * weight, 1.0f);
        float slide = Mth.clamp((distance + SINK) / stretch - TIP, -0.3f, SHAFT) * weight;
        poseStack.translate(0.0f, slide, 0.0f);
        SHAFTS.computeIfAbsent(player, p -> new Shaft[2])[dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode.isFirstPersonPass() ? 1 : 0] =
                new Shaft(new float[] { turn.x, turn.y, turn.z, turn.w, slide * 16.0f }, player.tickCount);
    }

    static boolean holds(Player player) {
        return carries(player) && !player.isUsingItem();
    }

    // Encadenando saltos, la animación de aterrizar no estorba al salto siguiente
    static boolean chains(Player player, Move current) {
        return current != null && current.name().startsWith("LAND_") && carries(player);
    }

    // (también apuntando con él)
    static boolean carries(Player player) {
        return Config.TRIDENT_JUMPS.get() && player.getMainHandItem().getItem() instanceof TridentItem;
    }

    // El empujón de la pértiga, al saltar con él clavado (solo el propio jugador: los demás ya lo ven subir)
    static void push(Player player) {
        Vec3 v = player.getDeltaMovement();
        if (v.y > 0.0) {
            player.setDeltaMovement(v.x, v.y + PUSH, v.z);
        }
    }

    static Move look(Player player, Move move) {
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        if (move == Move.DOUBLE_JUMP) {
            return left ? Move.TRIDENT_DOUBLE_JUMP_LEFT : Move.TRIDENT_DOUBLE_JUMP;
        }
        return left ? Move.TRIDENT_JUMP_LEFT : Move.TRIDENT_JUMP;
    }

    static void register() {
        for (boolean left : new boolean[] { false, true }) {
            MoveAnimations.ANIMATIONS.put(left ? Move.TRIDENT_JUMP_LEFT : Move.TRIDENT_JUMP,
                    build("trident_jump" + (left ? "_left" : ""), 14, false, a -> vault(a, left)));
            MoveAnimations.ANIMATIONS.put(left ? Move.TRIDENT_DOUBLE_JUMP_LEFT : Move.TRIDENT_DOUBLE_JUMP,
                    build("trident_double_jump" + (left ? "_left" : ""), 17, false, a -> slashDown(a, left)));
        }
    }

    // {tick, valor}...: todo suave
    private static void track(State axis, double m, double... frames) {
        for (int i = 0; i < frames.length; i += 2) {
            key(axis, (int) frames[i], frames[i + 1] * m, Ease.INOUTSINE);
        }
    }

    // La pértiga: las manos empujan hacia abajo mientras el cuerpo sube con las rodillas recogidas (el tridente lo orienta aim)
    private static void vault(KeyframeAnimation.AnimationBuilder a, boolean left) {
        double m = left ? -1.0 : 1.0;
        var main = left ? a.leftArm : a.rightArm;
        var other = left ? a.rightArm : a.leftArm;
        var mainLeg = left ? a.leftLeg : a.rightLeg;
        var otherLeg = left ? a.rightLeg : a.leftLeg;
        // El tridente de pie en el centro; el cuerpo, echado hacia delante en diagonal; los dos brazos RECTOS hacia el asta, en V (la segunda mano la lleva
        // justo a ella Comfy's Combat)
        track(main.pitch, 1, 0, 0, 1, -66, 4, -64, 7, -60, 10, -58, 14, -20);
        track(main.yaw, m, 0, 0, 1, -33, 4, -34, 7, -35, 10, -36, 14, -20);
        track(main.bend, 1, 0, 0, 1, 0, 10, 0, 14, -10);
        track(other.pitch, 1, 0, 0, 1, -80, 4, -78, 7, -74, 10, -70, 14, -20);
        track(other.yaw, m, 0, 0, 1, 30, 4, 31, 7, 32, 10, 33, 14, 20);
        track(other.bend, 1, 0, 0, 1, 0, 10, 0, 14, -10);
        track(a.body.pitch, 1, 0, 0, 1, -18, 4, -34, 7, -36, 10, -24, 14, 0);
        track(a.body.y, 1, 0, 0, 1, -0.08, 4, 0, 14, 0);
        track(a.body.yaw, m, 0, 0, 14, 0);
        track(a.head.pitch, 1, 0, 0, 4, -20, 7, -20, 10, -12, 14, 0);
        // (las piernas, detrás, siguiendo la diagonal del cuerpo)
        track(mainLeg.pitch, 1, 0, 0, 1, 6, 5, -26, 9, -12, 14, 0);
        track(otherLeg.pitch, 1, 0, 0, 1, -8, 5, 4, 9, 6, 14, 0);
        track(mainLeg.bend, 1, 0, 0, 1, 20, 5, 62, 9, 36, 14, 0);
        track(otherLeg.bend, 1, 0, 0, 1, 20, 5, 34, 9, 22, 14, 0);
    }

    // El tajo: se vuelca hasta quedar TUMBADO EN EL AIRE, boca abajo mirando al suelo, y el tridente barre por debajo de un lado al otro, casi horizontal,
    // con los brazos colgando hacia el suelo; las piernas quedan estiradas detrás. Luego recoge las rodillas y se endereza
    private static void slashDown(KeyframeAnimation.AnimationBuilder a, boolean left) {
        double m = left ? -1.0 : 1.0;
        var main = left ? a.leftArm : a.rightArm;
        var other = left ? a.rightArm : a.leftArm;
        var mainLeg = left ? a.leftLeg : a.rightLeg;
        var otherLeg = left ? a.rightLeg : a.leftLeg;
        var item = left ? a.leftItem : a.rightItem;
        track(a.body.pitch, 1, 0, 0, 3, -74, 6, -86, 10, -78, 14, -24, 17, 0);
        track(a.body.yaw, m, 0, 0, 2, -14, 6, 12, 10, 8, 17, 0);
        track(a.body.roll, m, 0, 0, 2, -14, 6, 14, 10, 8, 17, 0);
        track(main.pitch, 1, 0, 0, 2, -86, 6, -78, 10, -66, 14, -24, 17, 0);
        track(main.yaw, m, 0, 0, 2, 84, 4, 20, 6, -58, 10, -50, 14, -12, 17, 0);
        track(main.bend, 1, 0, 0, 2, -24, 4, -4, 10, -10, 17, 0);
        track(other.pitch, 1, 0, 0, 2, -80, 6, -70, 10, -56, 14, -18, 17, 0);
        track(other.yaw, m, 0, 0, 2, 62, 4, 32, 6, -22, 10, -14, 17, 0);
        track(other.bend, 1, 0, 0, 2, -30, 4, -10, 10, -18, 17, 0);
        track(item.pitch, 1, 0, 0, 2, -58, 6, -52, 10, -44, 14, -20, 17, 0);
        // (sin giros de la postura de debajo: solo estos)
        track(item.yaw, 1, 0, 0, 17, 0);
        track(item.roll, 1, 0, 0, 17, 0);
        // (la cabeza sigue al cuerpo: mira al suelo)
        track(a.head.pitch, 1, 0, 0, 3, 8, 10, 6, 17, 0);
        track(mainLeg.pitch, 1, 0, 0, 2, -24, 5, 14, 10, 10, 14, -30, 17, 0);
        track(otherLeg.pitch, 1, 0, 0, 2, -12, 5, 4, 10, 2, 14, -18, 17, 0);
        track(mainLeg.bend, 1, 0, 0, 2, 50, 5, 22, 10, 26, 14, 60, 17, 0);
        track(otherLeg.bend, 1, 0, 0, 2, 40, 5, 10, 10, 14, 14, 46, 17, 0);
    }

    // Busca dónde clavar el tridente y lo clava: esquirlas del bloque y su golpe seco
    static void plant(AbstractClientPlayer player) {
        Vec3 at = findPlant(player);
        if (at == null) {
            PLANTS.remove(player);
            return;
        }
        PLANTS.put(player, new Plant(at, player.tickCount));
        chips(player, at.x, at.y, at.z, 10, 0.06);
        player.level().playLocalSound(player, SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.3f, 1.3f);
    }

    // El tajo al suelo: el abanico de viento, la onda contra el suelo (si está cerca) y las esquirlas
    static void slash(AbstractClientPlayer player) {
        double down = 0.0;
        while (down < 3.0 && player.level().noCollision(player.getBoundingBox().move(0.0, -down - 0.25, 0.0))) {
            down += 0.25;
        }
        WindFx.groundSlash(player, down, player.getMainArm() == HumanoidArm.LEFT ? 1.0 : -1.0);
        if (down < 3.0) {
            chips(player, player.getX(), player.getY() - down, player.getZ(), 22, 0.18);
        }
        player.level().playLocalSound(player, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.45f, 1.35f);
    }

    private static void chips(AbstractClientPlayer player, double x, double y, double z, int count, double speed) {
        BlockState state = player.level().getBlockState(BlockPos.containing(x, y - 0.2, z));
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return;
        }
        var random = player.getRandom();
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            player.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), x + Math.cos(angle) * 0.2, y + 0.1, z + Math.sin(angle) * 0.2,
                    Math.cos(angle) * speed, 0.1 + random.nextDouble() * 0.1, Math.sin(angle) * speed);
        }
    }
}
