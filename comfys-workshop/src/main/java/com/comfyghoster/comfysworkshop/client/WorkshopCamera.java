package com.comfyghoster.comfysworkshop.client;

import com.comfyghoster.comfysworkshop.TableTarget;
import com.comfyghoster.comfysworkshop.block.WorkbenchBlock;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Estado y cálculo de la cámara de la mesa: al abrir la mesa, la cámara viaja desde los ojos del jugador hasta un punto sobre
// la mesa mirando al tapete (como en el vídeo de referencia); al cerrar, vuelve. Lo aplica CameraMixin cada fotograma.
// Con F se entra en el modo "inspeccionar": la cámara se centra y se acerca al objeto de la receta, que se puede girar
public final class WorkshopCamera {
    // Segundos que tarda el viaje de ida y de vuelta, y el paso a inspeccionar
    private static final float DURATION = 0.7F;
    private static final float INSPECT_DURATION = 0.5F;
    // Altura de la superficie de la mesa dentro de su bloque (15 de 16)
    public static final double TABLE_TOP = 15.0 / 16.0;
    // Cuánto (en bloques) se corre la vista hacia la izquierda de la mesa para dejar sitio al libro
    private static final double SIDE_SHIFT = 1.1;

    private static boolean open;
    private static float progress;
    private static boolean inspect;
    private static float inspectProgress;
    private static long lastNanos;

    // Objeto que flota encima de la mesa (la vista previa de la receta elegida) y su giro
    public static ItemStack preview = ItemStack.EMPTY;
    public static long previewStartNanos;
    public static float previewYaw;
    public static float previewPitch;
    public static boolean dragging;
    private static long lastPreviewNanos;

    private WorkshopCamera() {
    }

    public static void open() {
        open = true;
        lastNanos = System.nanoTime();
    }

    public static void close() {
        open = false;
        inspect = false;
        dragging = false;
        preview = ItemStack.EMPTY;
    }

    public static void setPreview(ItemStack stack) {
        preview = stack;
        previewStartNanos = System.nanoTime();
    }

    public static boolean isInspecting() {
        return inspect;
    }

    public static void setInspect(boolean value) {
        inspect = value;
        dragging = false;
    }

    // 0 = vista normal (con el libro), 1 = inspeccionando (sin libro, cámara centrada)
    public static float inspectEased() {
        float t = Mth.clamp(inspectProgress, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // true mientras la cámara esté fuera de su sitio normal (viajando, parada en la mesa o volviendo)
    public static boolean active() {
        return open || progress > 0;
    }

    public static boolean isOpen() {
        return open;
    }

    // Suavizado de arranque y llegada
    private static float eased() {
        float t = Mth.clamp(progress, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // Centro del tapete, sobre la superficie de la mesa. La mesa mide 4 bloques de ancho y 2 de fondo, y TableTarget apunta a su
    // pieza raíz (delante, a la izquierda, abajo). El tapete está en el centro del ancho (1,5 bloques a la derecha del centro de
    // la raíz) y un poco hacia el fondo (7 dieciseisavos hacia atrás desde el centro de la raíz)
    public static Vec3 mat() {
        BlockPos pos = TableTarget.pos;
        Direction facing = TableTarget.facing;
        Direction right = WorkbenchBlock.rightOf(facing);
        double back = 7.0 / 16.0;
        return new Vec3(
                pos.getX() + 0.5 + right.getStepX() * 1.5 - facing.getStepX() * back,
                pos.getY() + TABLE_TOP,
                pos.getZ() + 0.5 + right.getStepZ() * 1.5 - facing.getStepZ() * back);
    }

    // Hace girar el objeto flotante (poco a poco si nadie lo arrastra) y lo devuelve a su sitio si ya no se inspecciona
    public static void tickPreview() {
        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastPreviewNanos) / 1.0E9F, 0, 0.1F);
        lastPreviewNanos = now;
        if (!dragging) {
            previewYaw += dt * (inspect ? 10.0F : 40.0F);
            if (!inspect) {
                previewPitch += (0 - previewPitch) * Math.min(1, dt * 6);
            }
        }
    }

    // Devuelve {x, y, z, yaw, pitch} de la cámara en este fotograma, o null si no hay que tocarla
    public static double[] compute(Vec3 normalPos, float normalYaw, float normalPitch) {
        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastNanos) / 1.0E9F, 0, 0.1F);
        lastNanos = now;
        progress = Mth.clamp(progress + (open ? dt : -dt) / DURATION, 0, 1);
        inspectProgress = Mth.clamp(inspectProgress + (inspect && open ? dt : -dt) / INSPECT_DURATION, 0, 1);
        if (progress <= 0 || TableTarget.pos == null) {
            return null;
        }
        Direction facing = TableTarget.facing;
        Direction right = WorkbenchBlock.rightOf(facing);
        float ie = inspectEased();
        // Vista normal: la cámara y su punto de mira se corren a la izquierda, así la mesa queda en la parte derecha de la
        // pantalla y el libro no la tapa. Inspeccionando: sin desplazamiento, más cerca y mirando al objeto que flota
        double lateral = -SIDE_SHIFT * (1 - ie);
        Vec3 look = mat().add(0, Mth.lerp(ie, 0.12F, 0.4F), 0).add(right.getStepX() * lateral, 0, right.getStepZ() * lateral);
        double distance = Mth.lerp(ie, 3.2F, 1.6F);
        double height = Mth.lerp(ie, 2.0F, 0.75F);
        Vec3 goal = look.add(facing.getStepX() * distance, height, facing.getStepZ() * distance);
        // Si hay un bloque en medio (techo, pared), se acerca la cámara para no atravesarlo
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null) {
            var hit = mc.level.clip(new ClipContext(look, goal, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                goal = look.add(hit.getLocation().subtract(look).scale(0.9));
            }
        }
        Vec3 dir = look.subtract(goal);
        double horizontal = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        float goalYaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
        float goalPitch = (float) (-(Mth.atan2(dir.y, horizontal) * Mth.RAD_TO_DEG));
        float e = eased();
        Vec3 p = normalPos.lerp(goal, e);
        return new double[] { p.x, p.y, p.z, Mth.rotLerp(e, normalYaw, goalYaw), Mth.lerp(e, normalPitch, goalPitch) };
    }
}
