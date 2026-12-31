package com.comfyghoster.comfysanimations.client;


import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// EL CUERPO NO ATRAVIESA LAS COSAS (tercera persona). La caja de choque de Minecraft (0,6 de ancho) no se toca: lo que se corrige es lo que
// SE VE. Es la capa más alta de tercera persona (4500): recibe la pose final de todas las demás (pasos, manos que tocan, Combat...) y
// solo cambia lo que se metería dentro de un bloque:
//  - BRAZOS: cada tick se calcula dónde quedan el codo y la mano con la pose de ahora (cinemática directa, con el doblez de bendy-lib) y
//    se lanza un rayo por el brazo y otro por el antebrazo contra las formas de choque REALES de los bloques (VoxelShape: losas, vallas,
//    escaleras...). Si alguno choca, la mano se lleva a la superficie (la misma mano, sacada fuera de la pared por su normal: así se
//    respeta la intención de la animación) y el codo se dobla lo justo (cinemática inversa, ley de los cosenos) => la mano queda APOYADA.
//    Pegado de lado a una pared, el hombro (el modelo es más ancho que la caja de choque) se mete un poco hacia dentro
//  - CABEZA: mirando abajo junto a una pared, la cabeza (que gira desde el cuello) se metería en ella: se levanta un poco y se aparta
//  - Todo entra y sale con suavidad (pesos que se acercan poco a poco) y no hace nada si nada choca
// Rendimiento: solo jugadores a menos de 24 bloques, primero una comprobación barata de "¿hay algo sólido cerca?" y, si no, nada más;
// si hay algo, unos 6 rayos cortos por jugador y tick
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class BodyContact {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "body_contact");
    // Por encima de todas las capas de tercera persona (Combat 1100, caída de Cinematics 2000) y por debajo de la primera persona (5000)
    private static final int LAYER_PRIORITY = 4500;
    // Píxeles del modelo a bloques (el jugador se dibuja a 0,9375)
    private static final double PX = 0.9375 / 16.0;
    // Del pivote del hombro al codo (doblez de bendy-lib, a mitad de la pieza) y del codo al final de la mano (píxeles)
    private static final double UPPER = 4.0;
    private static final double LOWER = 6.0;
    // Lo que se separa el centro de la mano de la superficie (media mano más un pelín, bloques)
    private static final double PALM = 0.135;
    // Lo que sobresale por delante de la mano un objeto (espada, ballesta...), bloques
    private static final double ITEM = 0.45;
    private static final double RANGE_SQR = 24.0 * 24.0;

    // (solo para las pruebas: apagarla para comparar)
    static boolean disabled;

    private BodyContact() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Contact::new);
    }

    // ---- Para otras animaciones (FoliageSweep de Comfy's Animations...): ¿esa mano está apoyada en algo? (0 = nada, 1 = del todo)
    public static float handWeight(Player player, boolean rightHand) {
        if (player instanceof AbstractClientPlayer p && PlayerAnimationAccess.getPlayerAssociatedData(p).get(LAYER_ID) instanceof Contact c) {
            return c.weight[rightHand ? 0 : 1];
        }
        return 0.0f;
    }

    // ¿Se está apoyando en una superficie con alguna mano (o con las manos que tocan paredes de HandReach)?
    public static boolean isBracing(Player player) {
        return handWeight(player, true) > 0.3f || handWeight(player, false) > 0.3f
                || (player instanceof AbstractClientPlayer p && HandReach.mode(p) == 1);
    }

    // Lo que la animación de apartar vegetación (FoliageSweep, del mismo mod) usa esa mano: entonces esta cede
    private static float foliage(Player player, boolean right) {
        return Mth.clamp(FoliageSweep.handWeight(player, right), 0.0f, 1.0f);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Contact c) {
                c.update(player.distanceToSqr(cam) < RANGE_SQR
                        && !(player == mc.player && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == player));
            }
        }
    }

    // ---- Matemáticas del brazo en el espacio del modelo (píxeles; +x = izquierda del jugador, +y = abajo, -z = delante)

    // Aplica el giro de una pieza (Minecraft gira Z·Y·X) a un vector
    private static double[] rotate(double rx, double ry, double rz, double x, double y, double z) {
        double c = Math.cos(rx);
        double s = Math.sin(rx);
        double y1 = y * c - z * s;
        double z1 = y * s + z * c;
        c = Math.cos(ry);
        s = Math.sin(ry);
        double x2 = x * c + z1 * s;
        double z2 = -x * s + z1 * c;
        c = Math.cos(rz);
        s = Math.sin(rz);
        return new double[] { x2 * c - y1 * s, x2 * s + y1 * c, z2 };
    }

    private static final class Contact implements IAnimation {
        private final AbstractClientPlayer player;
        // Lo que llega de las capas de abajo en el último fotograma (por brazo: posición, giro y doblez; cabeza: giro)
        private final float[][] inPos = { { -5.0f, 2.0f, 0.0f }, { 5.0f, 2.0f, 0.0f } };
        private final float[][] inRot = new float[2][3];
        private final float[][] inBend = new float[2][2];
        private final float[] headRot = new float[3];
        private boolean seen;
        // Por brazo (0 derecho, 1 izquierdo): peso de la corrección, su valor anterior, el giro corregido (x, y) y el codo (y el anterior)
        final float[] weight = new float[2];
        private final float[] weightO = new float[2];
        private final float[][] fix = new float[2][3];
        private final float[][] fixO = new float[2][3];
        // Hombro metido hacia dentro (píxeles) junto a una pared lateral
        private final float[] tuck = new float[2];
        private final float[] tuckO = new float[2];
        // Cabeza: cuánto se levanta (radianes) y cuánto se echa atrás (píxeles)
        private float headLift;
        private float headLiftO;
        private float headBack;
        private float headBackO;

        Contact(AbstractClientPlayer player) {
            this.player = player;
        }

        void update(boolean near) {
            for (int a = 0; a < 2; a++) {
                weightO[a] = weight[a];
                tuckO[a] = tuck[a];
                System.arraycopy(fix[a], 0, fixO[a], 0, 3);
            }
            headLiftO = headLift;
            headBackO = headBack;
            boolean on = near && seen && player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isPassenger()
                    && !player.isSwimming() && !player.isFallFlying() && !player.isVisuallyCrawling();
            Level level = player.level();
            // Comprobación barata: ¿hay algo sólido alrededor de la parte de arriba del cuerpo? Si no, todo se suelta y no se lanza ningún rayo
            if (on) {
                AABB box = player.getBoundingBox();
                AABB upper = new AABB(box.minX - 0.75, box.minY + 0.4, box.minZ - 0.75, box.maxX + 0.75, box.maxY + 0.3, box.maxZ + 0.75);
                on = !level.noCollision(upper);
            }
            seen = false;
            float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
            Vec3 fwd = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
            Vec3 rightV = new Vec3(-Mth.cos(yaw), 0.0, -Mth.sin(yaw));
            for (int a = 0; a < 2; a++) {
                boolean right = a == 0;
                float want = 0.0f;
                float tuckWant = 0.0f;
                if (on) {
                    float[] solved = solveArm(level, a, fwd, rightV);
                    if (solved != null) {
                        want = 1.0f - foliage(player, right);
                        if (weight[a] < 0.02f) {
                            // (empieza desde la pose que llega: sin salto)
                            fix[a][0] = inRot[a][0];
                            fix[a][1] = inRot[a][1];
                            fix[a][2] = inBend[a][1];
                            System.arraycopy(fix[a], 0, fixO[a], 0, 3);
                        }
                        for (int i = 0; i < 3; i++) {
                            fix[a][i] += (solved[i] - fix[a][i]) * 0.5f;
                        }
                    }
                    tuckWant = sideTuck(level, right, rightV);
                }
                weight[a] = approach(weight[a], want, want > weight[a] ? 0.45f : 0.25f);
                tuck[a] = approach(tuck[a], tuckWant, 0.35f);
            }
            float[] head = on ? solveHead(level) : null;
            headLift = approach(headLift, head == null ? 0.0f : head[0], 0.35f);
            headBack = approach(headBack, head == null ? 0.0f : head[1], 0.35f);
        }

        private static float approach(float v, float target, float k) {
            float n = v + (target - v) * k;
            return Math.abs(n - target) < 0.005f ? target : n;
        }

        // Del espacio del modelo (píxeles, relativo al cuerpo) al mundo (bloques): solo la dirección
        private Vec3 toWorld(double[] m, Vec3 fwd, Vec3 rightV) {
            return rightV.scale(-m[0] * PX).add(0.0, -m[1] * PX, 0.0).add(fwd.scale(-m[2] * PX));
        }

        private Vec3 base() {
            return player.position();
        }

        // Un punto del modelo (píxeles) en el mundo: el modelo va 1,501 (escalado) por encima de los pies
        private Vec3 point(double[] m, Vec3 fwd, Vec3 rightV) {
            return base().add(rightV.scale(-m[0] * PX)).add(0.0, (1.501 * 16.0 - m[1]) * PX, 0.0).add(fwd.scale(-m[2] * PX));
        }

        // BRAZO: ¿la pose de ahora mete el brazo o la mano en algo? Si sí, el giro (x, y) y el codo para dejar la mano apoyada encima
        private float[] solveArm(Level level, int a, Vec3 fwd, Vec3 rightV) {
            float[] p = inPos[a];
            float[] r = inRot[a];
            double bend = inBend[a][1];
            Vec3 shoulder = point(new double[] { p[0], p[1], p[2] }, fwd, rightV);
            Vec3 elbow = shoulder.add(toWorld(rotate(r[0], r[1], r[2], 0.0, UPPER, 0.0), fwd, rightV));
            double[] low = rotate(r[0], r[1], r[2], 0.0, UPPER + LOWER * Math.cos(bend), LOWER * Math.sin(bend));
            Vec3 hand = shoulder.add(toWorld(low, fwd, rightV));
            Vec3 forearm = hand.subtract(elbow);
            Vec3 tip = forearm.lengthSqr() > 1.0e-6 ? hand.add(forearm.normalize().scale(PALM)) : hand;
            BlockHitResult hit = clip(level, shoulder, elbow);
            if (hit == null) {
                hit = clip(level, elbow, tip);
            }
            if (hit == null) {
                // Lo que lleva en la mano (sale de la mano hacia "delante" del antebrazo): si la punta se mete, la mano se retira lo que sobra
                boolean right = a == 0;
                boolean mainRight = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
                if ((right == mainRight ? player.getMainHandItem() : player.getOffhandItem()).isEmpty()) {
                    return null;
                }
                Vec3 itemDir = toWorld(rotate(r[0], r[1], r[2], 0.0, Math.sin(bend), -Math.cos(bend)), fwd, rightV);
                if (itemDir.lengthSqr() < 1.0e-6) {
                    return null;
                }
                itemDir = itemDir.normalize();
                Vec3 grip = hand.subtract(forearm.normalize().scale(0.06));
                BlockHitResult itemHit = clip(level, grip, grip.add(itemDir.scale(ITEM)));
                if (itemHit == null) {
                    return null;
                }
                double over = ITEM - itemHit.getLocation().subtract(grip).dot(itemDir) + 0.04;
                return aim(hand.subtract(itemDir.scale(over)).subtract(shoulder), fwd, rightV, r[1]);
            }
            // La mano, sacada de la pared por su normal hasta quedar encima de la superficie
            Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            double depth = hand.subtract(hit.getLocation()).dot(n);
            Vec3 target = hand.add(n.scale(PALM - depth));
            return aim(target.subtract(shoulder), fwd, rightV, r[1]);
        }

        // Cinemática inversa en el espacio del modelo: giro x (y la guiñada y) y el codo (negativo = se dobla hacia delante, natural)
        private float[] aim(Vec3 d, Vec3 fwd, Vec3 rightV, float yawIn) {
            // (al espacio del modelo, en píxeles)
            double mx = -d.dot(rightV) / PX;
            double my = -d.y / PX;
            double mz = -d.dot(fwd) / PX;
            double dist = Math.sqrt(mx * mx + my * my + mz * mz);
            if (dist < 1.0e-3) {
                return null;
            }
            double reach = Math.min(dist, (UPPER + LOWER) * 0.999);
            double cosB = (reach * reach - UPPER * UPPER - LOWER * LOWER) / (2.0 * UPPER * LOWER);
            double bend = -Math.acos(Mth.clamp(cosB, -1.0, 1.0));
            // El brazo sin girar con ese codo: (0, wy, wz)
            double wy = UPPER + LOWER * Math.cos(bend);
            double wz = LOWER * Math.sin(bend);
            double horiz = Math.sqrt(mx * mx + mz * mz);
            double ry;
            double zLen;
            if (horiz < 0.15 * dist) {
                // (casi recto abajo o arriba: la guiñada de la animación, sin girarla)
                ry = yawIn;
                zLen = -mx * Math.sin(ry) - mz * Math.cos(ry);
                zLen = -Math.abs(zLen);
            } else {
                ry = Math.atan2(-mx, -mz);
                zLen = -horiz;
            }
            double rx = Math.atan2(zLen, my) - Math.atan2(wz, wy);
            return new float[] { (float) Mth.wrapDegrees(rx * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD, (float) ry, (float) bend };
        }

        // De lado a una pared: el modelo (con brazos) es más ancho que la caja de choque y el brazo se mete en ella: el hombro va hacia dentro
        private float sideTuck(Level level, boolean right, Vec3 rightV) {
            Vec3 out = right ? rightV : rightV.scale(-1.0);
            Vec3 from = player.position().add(0.0, 1.0, 0.0);
            BlockHitResult hit = clip(level, from, from.add(out.scale(0.6)));
            if (hit == null) {
                return 0.0f;
            }
            double side = hit.getLocation().subtract(from).dot(out);
            // (cara de fuera del brazo: hombro a 5 px más media pieza de 2 px... con algo de margen)
            double need = 7.3 * PX + 0.02 - side;
            return need <= 0.0 ? 0.0f : (float) Math.min(2.5, need / PX);
        }

        // CABEZA: lo más adelantado de la cabeza (gira desde el cuello) contra la pared que tiene delante
        private float[] solveHead(Level level) {
            float yaw = player.yHeadRot * Mth.DEG_TO_RAD;
            Vec3 face = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
            Vec3 neck = player.position().add(0.0, (player.isCrouching() ? 1.18 : 1.501 * 0.9375), 0.0);
            Vec3 from = neck.add(0.0, 0.2, 0.0);
            BlockHitResult hit = clip(level, from, from.add(face.scale(0.75)));
            if (hit == null) {
                return null;
            }
            double wall = hit.getLocation().subtract(from).dot(face) - 0.02;
            float pitch = headRot[0];
            double ext = headFront(pitch);
            if (ext <= wall) {
                return null;
            }
            // Se levanta la cabeza (hasta 0,5 rad) lo que haga falta; lo que no se arregle así, se echa atrás
            float lift = 0.0f;
            if (pitch > 0.0f) {
                float lo = Math.max(0.0f, pitch - 0.5f);
                float hi = pitch;
                for (int i = 0; i < 8; i++) {
                    float mid = (lo + hi) * 0.5f;
                    if (headFront(mid) > wall) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                lift = pitch - hi;
                ext = headFront(hi);
            }
            float back = ext > wall ? (float) Math.min(3.0, (ext - wall) / PX) : 0.0f;
            return new float[] { lift, back };
        }

        // Hasta dónde llega por delante la cabeza (bloques, desde el cuello) con ese giro hacia abajo: esquinas delanteras de la caja de 8 px
        private static double headFront(float pitch) {
            double best = 0.0;
            for (int i = 0; i < 2; i++) {
                double y = i == 0 ? 0.0 : -8.0;
                double[] v = rotate(pitch, 0.0, 0.0, 0.0, y, -4.0);
                best = Math.max(best, -v[2]);
            }
            return best * PX;
        }

        private BlockHitResult clip(Level level, Vec3 from, Vec3 to) {
            if (from.distanceToSqr(to) < 1.0e-6) {
                return null;
            }
            BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            return hit.getType() == HitResult.Type.BLOCK && !hit.isInside() ? hit : null;
        }

        @Override
        public boolean isActive() {
            // (siempre activa para poder ver la pose que llega; si no hay nada que corregir, devuelve lo mismo)
            return true;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (disabled || FirstPersonMode.isFirstPersonPass()) {
                return value0;
            }
            int a = "rightArm".equals(modelName) ? 0 : "leftArm".equals(modelName) ? 1 : -1;
            if (a >= 0) {
                seen = true;
                float w = Mth.lerp(tickDelta, weightO[a], weight[a]);
                switch (type) {
                    case POSITION -> {
                        inPos[a][0] = value0.getX();
                        inPos[a][1] = value0.getY();
                        inPos[a][2] = value0.getZ();
                        float t = Mth.lerp(tickDelta, tuckO[a], tuck[a]);
                        return t <= 0.0f ? value0 : new Vec3f(value0.getX() + (a == 0 ? t : -t), value0.getY(), value0.getZ());
                    }
                    case ROTATION -> {
                        inRot[a][0] = value0.getX();
                        inRot[a][1] = value0.getY();
                        inRot[a][2] = value0.getZ();
                        if (w <= 0.001f) {
                            return value0;
                        }
                        float x = Mth.lerp(tickDelta, fixO[a][0], fix[a][0]);
                        float y = Mth.lerp(tickDelta, fixO[a][1], fix[a][1]);
                        return new Vec3f(Mth.lerp(w, value0.getX(), x), lerpAngle(w, value0.getY(), y), Mth.lerp(w, value0.getZ(), 0.0f));
                    }
                    case BEND -> {
                        inBend[a][0] = value0.getX();
                        inBend[a][1] = value0.getY();
                        if (w <= 0.001f) {
                            return value0;
                        }
                        float b = Mth.lerp(tickDelta, fixO[a][2], fix[a][2]);
                        return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), b), value0.getZ());
                    }
                    default -> {
                        return value0;
                    }
                }
            }
            if ("head".equals(modelName)) {
                if (type == TransformType.ROTATION) {
                    headRot[0] = value0.getX();
                    headRot[1] = value0.getY();
                    headRot[2] = value0.getZ();
                    float lift = Mth.lerp(tickDelta, headLiftO, headLift);
                    return lift <= 0.0f ? value0 : new Vec3f(value0.getX() - lift, value0.getY(), value0.getZ());
                }
                if (type == TransformType.POSITION) {
                    float back = Mth.lerp(tickDelta, headBackO, headBack);
                    return back <= 0.0f ? value0 : new Vec3f(value0.getX(), value0.getY(), value0.getZ() + back);
                }
            }
            return value0;
        }

        private static float lerpAngle(float w, float from, float to) {
            return from + Mth.wrapDegrees((to - from) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * w;
        }
    }
}
