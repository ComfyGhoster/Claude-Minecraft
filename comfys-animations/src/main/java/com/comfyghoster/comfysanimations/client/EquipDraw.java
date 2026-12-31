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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

// SACAR EL OBJETO DEL BOLSILLO (escrito desde cero para Comfy's Animations, 2026-12-22).
// Al cambiar el objeto de la mano principal (rueda del ratón, teclas 1-9, coger algo del suelo a la mano vacía...), el brazo de esa mano baja
// por el costado de la pierna, como quien mete la mano en el bolsillo, y sube con el objeto nuevo hasta su postura de siempre, con un
// pequeño impulso hacia delante al final ("aquí está"). Mientras la mano está en el bolsillo el objeto no se ve: va apareciendo al subir.
//  - Pasando objetos rápido con la rueda, la mano se queda abajo "buscando" y solo sube cuando te decides
//  - Guardar el objeto (quedarse con la mano vacía) hace el mismo gesto: la mano va al bolsillo y vuelve vacía
//  - No se hace cuando no tiene sentido: nadando, gateando, durmiendo, planeando, en escaleras de mano ni usando un objeto
//  - Se ve en todos los jugadores, no solo en el tuyo
// CAPA: comfysanimations:equip_draw, prioridad 656. Solo toca el brazo de la mano principal (y la cabeza, que mira un poco hacia abajo).
// Por encima de los pasos (650), la postura de la espada de Combat (651), el sigilo (652) y la cojera (655); por debajo de la antorcha (657;
// la de la mano principal espera a que la mano salga del bolsillo), comer y trepar (658), las manos que tocan (660) y todo lo de Combat y Movements: un golpe nada más cambiar de
// objeto manda sobre el gesto.
// En PRIMERA PERSONA: Comfy's First Person lee firstPerson(player, tickDelta) por reflexión y lleva la mano de la vista al bolsillo (sale
// por abajo de la pantalla; mirando abajo con el cuerpo entero se ve llegar a la pierna) y la vuelve a subir con el objeto. El objeto se
// esconde igual que en tercera persona (la escala de rightItem/leftItem de aquí también vale allí)
public final class EquipDraw {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "equip_draw");
    private static final int LAYER_PRIORITY = 656;

    // Los tiempos (ticks, a velocidad 1): bajar al bolsillo, la mano dentro, y subir con el objeto
    private static final float DOWN = 3.5f;
    private static final float HOLD = 1.5f;
    private static final float UP = 5.0f;
    private static final float TOTAL = DOWN + HOLD + UP;

    // La postura en el bolsillo (radianes): el brazo cae algo hacia atrás, abierto lo justo para quedar al costado del muslo, y el codo un
    // poco doblado (la mano entra en el bolsillo de delante). La cabeza mira un poco hacia abajo
    private static final float POCKET_PITCH = 0.32f;
    private static final float POCKET_OPEN = 0.16f;
    private static final float POCKET_INWARD = 0.12f;
    private static final float POCKET_ELBOW = 0.5f;
    private static final float HEAD_DOWN = 0.18f;
    // El impulso al final de la subida: el brazo se adelanta un poco más que su postura y vuelve
    private static final float PRESENT = 0.28f;

    private EquipDraw() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Draw::new);
    }

    private static Draw of(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Draw draw ? draw : null;
    }

    // Cada tick (desde BodyTicker): a todos los jugadores que se ven
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Draw draw = of(player);
            if (draw != null) {
                draw.update();
            }
        }
    }

    // PARA OTROS MODS (por reflexión, nombre estable): ¿está ahora este jugador sacando o guardando un objeto?
    public static boolean drawing(AbstractClientPlayer player) {
        Draw draw = of(player);
        return draw != null && draw.isActive();
    }

    // ¿Está la mano bajando al bolsillo o dentro? (al subir ya no: ahí la antorcha de la mano principal empieza a alzarse, ver TorchLight)
    static boolean inPocket(AbstractClientPlayer player) {
        Draw draw = of(player);
        return draw != null && draw.time < DOWN + HOLD;
    }

    // PARA COMFY'S FIRST PERSON (por reflexión, nombre estable): { cuánto está la mano en el bolsillo (0 a 1), el impulso final (0 a 1) },
    // o null si no está haciendo el gesto
    public static float[] firstPerson(AbstractClientPlayer player, float tickDelta) {
        Draw d = of(player);
        if (d == null || !d.isActive()) {
            return null;
        }
        float t = Mth.lerp(tickDelta, d.timeO, d.time);
        return t >= TOTAL ? null : new float[] { d.pocket(t), d.present(t) };
    }

    // Para las pruebas
    public static String debug(AbstractClientPlayer player) {
        Draw d = of(player);
        return d == null ? "-" : String.format("t=%.1f activo=%s", d.time, d.isActive());
    }

    private static final class Draw implements IAnimation {
        private final AbstractClientPlayer player;
        // El objeto de la mano principal en el último tick (y la casilla, para el jugador propio)
        private ItemStack last = ItemStack.EMPTY;
        private int lastSlot = -1;
        private boolean seen;
        // El tiempo del gesto (ticks ya multiplicados por la velocidad); TOTAL o más = no se hace nada
        private float time = TOTAL;
        private float timeO = TOTAL;
        private float speed = 1.0f;

        Draw(AbstractClientPlayer player) {
            this.player = player;
        }

        void update() {
            timeO = time;
            ItemStack now = player.getMainHandItem();
            int slot = player instanceof LocalPlayer local ? local.getInventory().selected : -1;
            // ¿Cambió el objeto? (el mismo objeto con otro daño o cantidad no cuenta; dos espadas iguales en casillas distintas sí, en el
            // jugador propio, que sabe en qué casilla está)
            boolean changed = seen && (!ItemStack.isSameItem(now, last) || (slot != lastSlot && !(now.isEmpty() && last.isEmpty())));
            seen = true;
            last = now;
            lastSlot = slot;
            if (changed && Config.EQUIP_DRAW.get() && fits()) {
                speed = Config.EQUIP_DRAW_SPEED.get().floatValue();
                if (time >= TOTAL) {
                    time = 0.0f;
                    timeO = 0.0f;
                } else if (time > DOWN) {
                    // (ya estaba en el bolsillo o subiendo: vuelve a la mano dentro del bolsillo, buscando otra cosa)
                    time = DOWN;
                }
            }
            if (time < TOTAL) {
                if (!fits()) {
                    time = TOTAL;
                    timeO = TOTAL;
                    return;
                }
                time = Math.min(TOTAL, time + speed);
            }
        }

        // ¿Tiene sentido el gesto ahora?
        private boolean fits() {
            return player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isSwimming() && !player.isVisuallySwimming()
                    && !player.isVisuallyCrawling() && !player.isFallFlying() && !player.onClimbable() && !player.isAutoSpinAttack()
                    && !player.isUsingItem();
        }

        // Cuánto está la mano en el bolsillo (0 = en su postura, 1 = dentro), cuánto se ve el objeto y el impulso final
        private float pocket(float t) {
            if (t < DOWN) {
                return Pose.smooth(t / DOWN);
            }
            if (t < DOWN + HOLD) {
                return 1.0f;
            }
            return 1.0f - Pose.smooth(Mth.clamp((t - DOWN - HOLD) / UP, 0.0f, 1.0f));
        }

        private float present(float t) {
            float u = (t - DOWN - HOLD) / UP;
            if (u <= 0.35f || u >= 1.0f) {
                return 0.0f;
            }
            return Mth.sin((u - 0.35f) / 0.65f * Mth.PI);
        }

        @Override
        public boolean isActive() {
            return time < TOTAL || timeO < TOTAL;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            boolean right = player.getMainArm() == HumanoidArm.RIGHT;
            String arm = right ? "rightArm" : "leftArm";
            String item = right ? "rightItem" : "leftItem";
            boolean isArm = arm.equals(modelName);
            boolean isItem = item.equals(modelName);
            boolean isHead = "head".equals(modelName);
            if (!isArm && !isItem && !isHead) {
                return value0;
            }
            float t = Mth.lerp(tickDelta, timeO, time);
            if (t >= TOTAL) {
                return value0;
            }
            float p = pocket(t);
            if (isItem) {
                // Dentro del bolsillo el objeto no se ve; aparece al subir (la mitad de la subida ya está entero)
                if (type != TransformType.SCALE) {
                    return value0;
                }
                float shown = t < DOWN + HOLD ? (t < DOWN ? 1.0f - Pose.smooth(t / DOWN) : 0.0f)
                        : Pose.smooth(Mth.clamp((t - DOWN - HOLD) / (UP * 0.5f), 0.0f, 1.0f));
                // (al guardar el objeto la mano vuelve vacía: no hay nada que esconder después)
                float s = Mth.lerp(shown, 0.0f, 1.0f);
                return new Vec3f(value0.getX() * s, value0.getY() * s, value0.getZ() * s);
            }
            if (isHead) {
                if (type != TransformType.ROTATION) {
                    return value0;
                }
                return new Vec3f(value0.getX() + HEAD_DOWN * p, value0.getY(), value0.getZ());
            }
            float side = right ? 1.0f : -1.0f;
            if (type == TransformType.BEND) {
                // (bendy-lib: los codos se doblan en negativo)
                return new Vec3f(Mth.lerp(p, value0.getX(), 0.0f), Mth.lerp(p, value0.getY(), -POCKET_ELBOW), 0.0f);
            }
            if (type != TransformType.ROTATION) {
                return value0;
            }
            float pitch = Mth.lerp(p, value0.getX(), POCKET_PITCH) - present(t) * PRESENT;
            float yaw = Mth.lerp(p, value0.getY(), side * POCKET_INWARD);
            float open = Mth.lerp(p, value0.getZ(), side * POCKET_OPEN);
            return new Vec3f(pitch, yaw, open);
        }
    }
}
