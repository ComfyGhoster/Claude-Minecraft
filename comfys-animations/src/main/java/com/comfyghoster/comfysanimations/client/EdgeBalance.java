package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

// HACER EQUILIBRIO: de pie sobre algo estrecho (vallas, muros, paneles, barrotes, cadenas...) o en el BORDE de un bloque (con el centro
// del cuerpo sobre el vacío), el jugador abre los brazos para equilibrarse y el cuerpo se tambalea un poco, sin parar:
//  - sobre una valla: brazos en cruz que suben y bajan alternos (como un funambulista) y el torso se mece de lado a lado
//  - en un borde: se echa hacia atrás, lejos del vacío, y los brazos dan vueltas para no caerse (más rápido cuanto más fuera está)
// Agachado (que en Minecraft impide caer) se tambalea mucho menos. Se calcula para todos los jugadores que se ven
public final class EdgeBalance {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "edge_balance");
    // Encima de los pasos (650) y de las manos que tocan (660); las acciones (900) y los golpes mandan sobre ella
    private static final int LAYER_PRIORITY = 665;

    private EdgeBalance() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Balance::new);
    }

    // Cada tick (desde BodyTicker)
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Balance balance) {
                balance.update();
            }
        }
    }

    private static final class Balance implements IAnimation {
        private final AbstractClientPlayer player;
        // Cuánto se ve (0 a 1), lo "al borde" que está (0 a 1), si es una valla, hacia dónde queda el vacío (en el cuerpo) y el reloj
        private float amount;
        private float amountO;
        private float edge;
        private float narrow;
        private float voidForward;
        private float voidSide;
        private float time;
        private float timeO;

        Balance(AbstractClientPlayer player) {
            this.player = player;
        }

        void update() {
            amountO = amount;
            timeO = time;
            float want = 0.0f;
            if (Config.EDGE_BALANCE.get() && player.onGround() && player.isAlive() && !player.isSpectator() && !player.isPassenger()
                    && !player.isSwimming() && !player.isVisuallyCrawling() && !player.isUsingItem()) {
                Level level = player.level();
                double x = player.getX();
                double y = player.getY() - 0.05;
                double z = player.getZ();
                BlockPos below = BlockPos.containing(x, y, z);
                VoxelShape shape = level.getBlockState(below).getCollisionShape(level, below);
                // (las vallas y los muros miden 1,5 de alto: encima, los pies están en el bloque de arriba)
                if (shape.isEmpty() || shape.bounds().maxY < 0.9) {
                    BlockPos lower = below.below();
                    VoxelShape tall = level.getBlockState(lower).getCollisionShape(level, lower);
                    if (!tall.isEmpty() && tall.bounds().maxY > 1.0) {
                        below = lower;
                        shape = tall;
                    }
                }
                if (!shape.isEmpty()) {
                    AABB box = shape.bounds();
                    // Algo estrecho bajo los pies (una valla mide 0,25 de ancho; un muro, 0,5)
                    if (Math.min(box.getXsize(), box.getZsize()) <= 0.55 && box.maxY > 0.9) {
                        narrow += (1.0f - narrow) * 0.3f;
                        want = 1.0f;
                    } else {
                        narrow *= 0.7f;
                    }
                } else {
                    narrow *= 0.7f;
                }
                if (want == 0.0f && !solidUnder(level, x, y, z)) {
                    // En el borde: el centro del cuerpo está sobre el vacío. Hacia dónde está el apoyo (lo contrario es el vacío)
                    float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
                    double fx = -Mth.sin(yaw);
                    double fz = Mth.cos(yaw);
                    double sx = -Mth.cos(yaw);
                    double sz = -Mth.sin(yaw);
                    float f = 0.0f;
                    float s = 0.0f;
                    int hits = 0;
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4.0;
                        double dx = Math.cos(a) * 0.3;
                        double dz = Math.sin(a) * 0.3;
                        if (!solidUnder(level, x + dx, y, z + dz)) {
                            f += (float) (dx * fx + dz * fz);
                            s += (float) (dx * sx + dz * sz);
                        } else {
                            hits++;
                        }
                    }
                    // Solo si hay una CAÍDA de verdad hacia el vacío (más de un bloque): un escalón o una losa no cuentan
                    float flen = Mth.sqrt(f * f + s * s);
                    boolean drop = false;
                    if (flen > 1.0e-3f) {
                        double vx = x + (f / flen * fx + s / flen * sx) * 0.6;
                        double vz = z + (f / flen * fz + s / flen * sz) * 0.6;
                        drop = !solidUnder(level, vx, y, vz) && !solidUnder(level, vx, y - 1.0, vz);
                    }
                    if (hits > 0 && drop) {
                        float len = Mth.sqrt(f * f + s * s);
                        if (len > 1.0e-3f) {
                            voidForward += (f / len - voidForward) * 0.3f;
                            voidSide += (s / len - voidSide) * 0.3f;
                        }
                        // Cuanto menos apoyo queda alrededor, más al borde
                        edge += (Mth.clamp((8 - hits) / 6.0f, 0.3f, 1.0f) - edge) * 0.3f;
                        want = 1.0f;
                    }
                }
                if (player.isCrouching()) {
                    want *= 0.45f;
                }
                // Solo mirando hacia abajo (a partir de unos 30°, del todo a 50°): si no miras el vacío, no te tambaleas
                want *= Mth.clamp((player.getXRot() - 30.0f) / 20.0f, 0.0f, 1.0f);
            }
            if (want == 0.0f) {
                edge *= 0.8f;
            }
            amount += (want - amount) * (want > amount ? 0.2f : 0.15f);
            if (amount < 0.01f && want == 0.0f) {
                amount = 0.0f;
            }
            // El reloj del tambaleo: más deprisa en el borde
            time += 1.0f + edge * 0.8f;
        }

        // ¿Hay suelo justo debajo de ese punto?
        private static boolean solidUnder(Level level, double x, double y, double z) {
            BlockPos pos = BlockPos.containing(x, y, z);
            VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                return false;
            }
            double lx = x - pos.getX();
            double lz = z - pos.getZ();
            for (AABB box : shape.toAabbs()) {
                if (lx >= box.minX && lx <= box.maxX && lz >= box.minZ && lz <= box.maxZ) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean isActive() {
            return amount > 0.0f || amountO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            float w = Mth.lerp(tickDelta, amountO, amount);
            if (w <= 0.001f || (type != TransformType.ROTATION && type != TransformType.BEND)) {
                return value0;
            }
            float t = Mth.lerp(tickDelta, timeO, time);
            // Un tambaleo que no se repite igual (dos senos de distinto ritmo)
            float wobble = Mth.sin(t * 0.21f) * 0.7f + Mth.sin(t * 0.53f + 1.3f) * 0.3f;
            float fence = narrow;
            float brink = 1.0f - fence;
            switch (modelName) {
                case "body" -> {
                    if (type != TransformType.ROTATION) {
                        return value0;
                    }
                    // De lado a lado (más en la valla) y, en el borde, echado hacia atrás del vacío
                    float roll = wobble * (0.06f * fence + 0.03f * brink) - voidSide * 0.08f * edge * brink;
                    float pitch = -voidForward * 0.1f * edge * brink + wobble * 0.02f * brink;
                    return new Vec3f(value0.getX() + pitch * w, value0.getY(), value0.getZ() + roll * w);
                }
                case "rightArm", "leftArm" -> {
                    boolean right = "rightArm".equals(modelName);
                    float sign = right ? 1.0f : -1.0f;
                    if (type == TransformType.BEND) {
                        return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), -0.25f), 0.0f);
                    }
                    // Brazos en cruz (algo por debajo de la horizontal). En la valla suben y bajan alternos con el tambaleo; en el borde
                    // dan vueltas (molinillo) hacia delante
                    // (suave: los brazos algo abiertos, sin llegar a la cruz, y un vaivén pequeño)
                    float open = 0.75f + wobble * 0.18f * sign * fence;
                    float pitch = 0.0f;
                    if (brink > 0.0f) {
                        float spin = t * (0.25f + 0.15f * edge) + (right ? 0.0f : Mth.PI);
                        pitch = Mth.sin(spin) * 0.3f * edge * brink;
                        open = Mth.lerp(brink, open, 0.65f + Mth.cos(spin) * 0.12f * edge);
                    }
                    return new Vec3f(Mth.lerp(w, value0.getX(), pitch), Mth.lerp(w, value0.getY(), 0.0f), Mth.lerp(w, value0.getZ(), open * sign));
                }
                default -> {
                    return value0;
                }
            }
        }
    }
}
