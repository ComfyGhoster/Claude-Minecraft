package com.comfyghoster.comfysanimations.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

// ALGO QUE SE TOCA CON LAS MANOS (para HandReach): dónde se agarra cada objeto y cómo se mueve ese sitio al accionarlo. Solo geometría: no sabe de
// brazos ni de animaciones
//  - PALANCA: la punta del mango. En Minecraft salta de un lado al otro; aquí recorre su arco en unos ticks
//  - BOTÓN: su cara; al pulsarlo, la mano se hunde un poco
//  - HOJA (puerta, trampilla, valla): el pomo o el borde de abrir, por el lado en el que está el jugador, girando sobre sus bisagras
//  - TAPA (cofre, cofre doble y del End, barril, caja de shulker): dos sitios en el borde que da al jugador, que siguen a la tapa de verdad
//  - PUNTO: cualquier otra cosa que se usa (una mesa, una campana...): el sitio exacto que se tocó
final class Touch {
    enum Kind {
        LEVER, BUTTON, LEAF, LID, POINT
    }

    // El centro del puño queda a esta distancia de la superficie (bloques)
    private static final double PALM = 0.05;
    // Por dónde se coge el mango de la palanca (bloques desde su base: mide 10 píxeles)
    private static final float HANDLE = 8.8f / 16.0f;
    // Lo que tarda la mano en llevar el mango o la hoja (ticks)
    private static final int LEVER_TICKS = 7;
    private static final int LEAF_TICKS = 9;
    private static final int PRESS_TICKS = 5;
    // La mano acompaña a la hoja solo la primera parte del recorrido, y la suelta
    private static final float LEAF_PART = 0.6f;
    // La hoja no se tira encima de uno mismo: la mano no se acerca más que esto al cuerpo
    private static final double CLOSEST = 0.45;

    final BlockPos pos;
    final Kind kind;
    private final Level level;
    private final Vec3 spot;
    private BlockState state;
    // Abierta o encendida
    private boolean on;
    private boolean toggled;
    // Dónde va la mano en el recorrido (0 = cerrada o apagada, 1 = abierta o encendida), y desde dónde salió
    private float turn;
    private float turnO;
    private float from;
    private int moving = -1;
    // Recién accionada, sin saber aún si el servidor la ha movido
    private int pending;
    private int press = -1;
    // Cuánto está abierta la tapa (0 a 1)
    private float lid;
    private float lidO;
    // La cara del cofre que da al jugador, y el lado de la hoja en el que está (+1 = hacia donde se abre)
    private Direction near = Direction.NORTH;
    private int side = 1;

    private Touch(Level level, BlockPos pos, BlockState state, Kind kind, Vec3 spot, Vec3 eye) {
        this.level = level;
        this.pos = pos;
        this.state = state;
        this.kind = kind;
        this.spot = spot;
        on = isOn(state);
        turn = on ? 1.0f : 0.0f;
        turnO = turn;
        from = turn;
        lid = kind == Kind.LID ? openness(1.0f) : 0.0f;
        lidO = lid;
        chooseSide(eye, 0.0);
        facePlayer(eye, true);
    }

    // Por qué lado de la hoja va la mano (justo en el canto, el que ya llevaba)
    private void chooseSide(Vec3 eye, double margin) {
        if (kind == Kind.LEAF) {
            Leaf leaf = leaf(eye);
            double d = eye.subtract(leaf.at(turn)).dot(leaf.normal(turn));
            if (Math.abs(d) >= margin) {
                side = d >= 0.0 ? 1 : -1;
            }
        }
    }

    static Kind kindOf(BlockState state) {
        var block = state.getBlock();
        if (block instanceof LeverBlock && state.hasProperty(LeverBlock.POWERED)) {
            return Kind.LEVER;
        }
        if (block instanceof ButtonBlock) {
            return Kind.BUTTON;
        }
        if (block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock) {
            return Kind.LEAF;
        }
        return block instanceof ChestBlock || block instanceof EnderChestBlock || block instanceof BarrelBlock || block instanceof ShulkerBoxBlock
                ? Kind.LID : null;
    }

    // El bloque que cuenta: el de abajo de una puerta y siempre la misma mitad de un cofre doble (así, mirar la otra mitad no es mirar otra cosa)
    static BlockPos anchor(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
            return pos.below();
        }
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) == ChestType.RIGHT) {
            return pos.relative(ChestBlock.getConnectedDirection(state));
        }
        return pos.immutable();
    }

    // Lo que hay en ese sitio (null = nada que se toque así)
    static Touch of(Level level, BlockPos pos, Vec3 eye) {
        BlockState state = level.getBlockState(pos);
        Kind kind = kindOf(state);
        return kind == null ? null : new Touch(level, pos, state, kind, null, eye);
    }

    static Touch point(Level level, BlockPos pos, Vec3 spot, Vec3 eye) {
        return new Touch(level, pos, level.getBlockState(pos), Kind.POINT, spot, eye);
    }

    // Cada tick. false = ya no está (lo han roto o cambiado por otra cosa)
    boolean tick(Vec3 eye) {
        turnO = turn;
        lidO = lid;
        if (kind == Kind.POINT) {
            return true;
        }
        BlockState now = level.getBlockState(pos);
        if (kindOf(now) != kind || now.getBlock() != state.getBlock()) {
            return false;
        }
        state = now;
        if (isOn(now) != on) {
            on = !on;
            toggled = true;
            pending = 0;
            if (kind == Kind.LEVER || kind == Kind.LEAF) {
                from = turn;
                moving = 0;
                // (una valla, al abrirla, cambia de sentido: siempre se abre hacia el otro lado)
                chooseSide(eye, 0.0);
            }
        }
        if (press >= 0 && ++press > PRESS_TICKS) {
            press = -1;
        }
        float goal = on ? 1.0f : 0.0f;
        if (moving >= 0) {
            int length = kind == Kind.LEVER ? LEVER_TICKS : LEAF_TICKS;
            moving++;
            // (arranca costando un poco y llega frenando)
            float part = kind == Kind.LEAF ? Mth.lerp(LEAF_PART, from, goal) : goal;
            turn = Mth.lerp(Pose.smooth(Math.min(1.0f, moving / (float) length)), from, part);
            if (moving >= length) {
                moving = -1;
            }
        } else if (pending > 0) {
            // (la mano empieza a hacer fuerza en cuanto se pulsa, sin esperar al servidor)
            pending--;
            turn += ((on ? 0.75f : 0.25f) - turn) * 0.35f;
        } else if (kind == Kind.LEVER) {
            turn += (goal - turn) * 0.4f;
        } else {
            chooseSide(eye, 0.1);
        }
        if (kind == Kind.LID) {
            float open = openness(1.0f);
            toggled |= lid <= 0.0f && open > 0.0f;
            // (el barril no tiene tapa: se abre de golpe)
            lid = state.getBlock() instanceof BarrelBlock ? lid + Mth.clamp(open - lid, -0.2f, 0.2f) : open;
        }
        facePlayer(eye, false);
        return true;
    }

    // Se acaba de accionar (solo se sabe del jugador local: antes de que conteste el servidor)
    void push() {
        press = 0;
        if (kind == Kind.LEVER) {
            pending = 6;
        }
    }

    // La hoja que se soltó a medio camino: la próxima vez, la mano va a donde está de verdad
    void settle() {
        if (moving < 0) {
            turn = on ? 1.0f : 0.0f;
            turnO = turn;
        }
    }

    // ¿Ha cambiado desde la última vez que se preguntó?
    boolean takeToggled() {
        boolean was = toggled;
        toggled = false;
        return was;
    }

    boolean isMoving() {
        return moving >= 0 || press >= 0;
    }

    // Una tapa abierta o moviéndose
    boolean isLidUp() {
        return kind == Kind.LID && (lid > 0.02f || lidO > 0.02f);
    }

    // Dónde va el puño de esa mano. both = van las dos (una a cada lado)
    Vec3 at(boolean right, boolean both, Vec3 eye, float partial) {
        return switch (kind) {
            case LEVER -> lever(eye, Mth.lerp(partial, turnO, turn));
            case BUTTON -> button(partial);
            case LEAF -> {
                Leaf leaf = leaf(eye);
                float q = Mth.lerp(partial, turnO, turn);
                Vec3 p = grip(leaf, q);
                // (moviéndola hacia uno: se para antes de darse con ella)
                float rest = on ? 0.0f : 1.0f;
                for (int i = 0; i < 12 && moving >= 0 && p.subtract(eye).horizontalDistance() < CLOSEST; i++) {
                    q = Mth.lerp(0.15f, q, rest);
                    p = grip(leaf, q);
                }
                yield p;
            }
            case LID -> lid(right, both, eye, Mth.lerp(partial, lidO, lid));
            case POINT -> spot;
        };
    }

    // Con la tapa cerrada o la hoja quieta: para saber si se llega
    Vec3 atRest(boolean right, boolean both, Vec3 eye) {
        return kind == Kind.LID ? lid(right, both, eye, 0.0f) : at(right, both, eye, 1.0f);
    }

    private static boolean isOn(BlockState state) {
        BooleanProperty property = state.hasProperty(BlockStateProperties.OPEN) ? BlockStateProperties.OPEN : BlockStateProperties.POWERED;
        return state.hasProperty(property) && state.getValue(property);
    }

    private static Vec3 vec(Direction d) {
        return Vec3.atLowerCornerOf(d.getNormal());
    }

    // ---- PALANCA: el mango del modelo de Minecraft (10 píxeles desde la base, a 45 grados a un lado u otro), girado como lo gira su estado
    private Vec3 lever(Vec3 eye, float q) {
        AttachFace face = state.getValue(LeverBlock.FACE);
        int x = face == AttachFace.FLOOR ? 0 : face == AttachFace.WALL ? 90 : 180;
        float y = state.getValue(LeverBlock.FACING).toYRot() + (face == AttachFace.CEILING ? 0.0f : 180.0f);
        float a = Mth.lerp(q, 45.0f, -45.0f) * Mth.DEG_TO_RAD;
        Quaternionf turned = new Quaternionf().rotateYXZ(-y * Mth.DEG_TO_RAD, -x * Mth.DEG_TO_RAD, 0.0f);
        Vector3f root = turned.transform(new Vector3f(0.0f, 1.0f / 16.0f - 0.5f, 0.0f));
        Vector3f along = turned.transform(new Vector3f(0.0f, Mth.cos(a), Mth.sin(a)));
        // (por la punta; si queda muy por encima del hombro, la mano lo coge algo más abajo: es donde se llega)
        float above = (float) (pos.getY() + 0.5 + root.y + along.y * HANDLE - (eye.y - 0.35));
        // (y lo mismo si apunta hacia el otro lado y la punta queda lejos, como en una palanca de suelo)
        double dx = pos.getX() + 0.5 + root.x + along.x * HANDLE - eye.x;
        double dz = pos.getZ() + 0.5 + root.z + along.z * HANDLE - eye.z;
        double far = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        float away = Mth.clamp((float) ((along.x * dx + along.z * dz) / far) / 0.7f, 0.0f, 1.0f);
        float hold = HANDLE - 3.0f / 16.0f * Pose.smooth(above / 0.5f) - 4.0f / 16.0f * away * Pose.smooth((float) (far - 0.7) / 0.3f);
        hold = Math.max(hold, 4.0f / 16.0f);
        return Vec3.atCenterOf(pos).add(root.x + along.x * hold, root.y + along.y * hold, root.z + along.z * hold);
    }

    // ---- BOTÓN
    private Vec3 button(float partial) {
        VoxelShape shape = state.getShape(level, pos);
        AABB box = shape.isEmpty() ? new AABB(0.4, 0.4, 0.4, 0.6, 0.6, 0.6) : shape.bounds();
        Direction out = switch (state.getValue(ButtonBlock.FACE)) {
            case FLOOR -> Direction.UP;
            case CEILING -> Direction.DOWN;
            default -> state.getValue(ButtonBlock.FACING);
        };
        double thick = switch (out.getAxis()) {
            case X -> box.getXsize();
            case Y -> box.getYsize();
            default -> box.getZsize();
        };
        float p = press < 0 ? 0.0f : Mth.sin(Mth.clamp((press + partial) / PRESS_TICKS, 0.0f, 1.0f) * Mth.PI);
        // (antes de pulsar, el dedo un poco por delante; al pulsar, hasta el fondo)
        return box.getCenter().add(Vec3.atLowerCornerOf(pos)).add(vec(out).scale(thick * 0.5 + PALM + 0.02 - 0.05 * p));
    }

    // ---- HOJA: gira sobre una bisagra. Cerrada va hacia "free" y abierta hacia "open"
    private record Leaf(Vec3 hinge, Vec3 free, Vec3 open, double length, double half, double offset) {
        Vec3 at(float q) {
            double c = Math.cos(q * Mth.HALF_PI);
            double s = Math.sin(q * Mth.HALF_PI);
            return hinge.add(free.scale(length * c + offset * s)).add(open.scale(length * s + offset * c));
        }

        Vec3 normal(float q) {
            return open.scale(Math.cos(q * Mth.HALF_PI)).subtract(free.scale(Math.sin(q * Mth.HALF_PI)));
        }
    }

    private Vec3 grip(Leaf leaf, float q) {
        return leaf.at(q).add(leaf.normal(q).scale(side * (leaf.half + PALM)));
    }

    private Leaf leaf(Vec3 eye) {
        Vec3 center = Vec3.atCenterOf(pos);
        double half = 1.5 / 16.0;
        if (state.getBlock() instanceof DoorBlock) {
            Direction facing = state.getValue(DoorBlock.FACING);
            Vec3 free = vec(state.getValue(DoorBlock.HINGE) == DoorHingeSide.LEFT ? facing.getClockWise() : facing.getCounterClockWise());
            // (el pomo: arriba de la mitad de abajo, cerca del borde)
            Vec3 hinge = center.subtract(vec(facing).scale(0.5)).subtract(free.scale(0.5)).add(0.0, 0.5, 0.0);
            return new Leaf(hinge, free, vec(facing), 13.0 / 16.0, half, half);
        }
        if (state.getBlock() instanceof TrapDoorBlock) {
            Direction facing = state.getValue(TrapDoorBlock.FACING);
            Vec3 free = vec(facing);
            double up = state.getValue(TrapDoorBlock.HALF) == Half.BOTTOM ? 1.0 : -1.0;
            Vec3 along = vec(facing.getClockWise());
            double c = Mth.clamp(eye.subtract(center).dot(along), -0.3, 0.3);
            Vec3 hinge = center.subtract(free.scale(0.5)).add(0.0, -0.5 * up, 0.0).add(along.scale(c));
            return new Leaf(hinge, free, new Vec3(0.0, up, 0.0), 14.5 / 16.0, half, half);
        }
        // Valla: dos hojas que se juntan en el centro. Se abre la que queda a la derecha del que la mira, por su borde
        Direction facing = state.getValue(FenceGateBlock.FACING);
        Vec3 toEye = eye.subtract(center);
        Direction look = toEye.dot(vec(facing)) > 0.0 ? facing.getOpposite() : facing;
        Vec3 out = vec(look.getClockWise());
        double low = state.getValue(FenceGateBlock.IN_WALL) ? 3.0 / 16.0 : 0.0;
        return new Leaf(center.add(out.scale(0.5)).add(0.0, 13.0 / 16.0 - 0.5 - low, 0.0), out.scale(-1.0), vec(facing), 6.5 / 16.0, 1.0 / 16.0, 0.0);
    }

    // ---- TAPA
    private void facePlayer(Vec3 eye, boolean first) {
        if (kind != Kind.LID) {
            return;
        }
        Vec3 d = eye.subtract(middle());
        Direction to = Direction.getNearest(d.x, 0.0, d.z);
        // (junto a la esquina no cambia de cara a cada paso)
        if (to.getAxis().isHorizontal() && (first || d.dot(vec(to)) > d.dot(vec(near)) + 0.2)) {
            near = to;
        }
    }

    private boolean isDouble() {
        return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE;
    }

    private Vec3 middle() {
        Vec3 center = Vec3.atCenterOf(pos);
        return isDouble() ? center.add(vec(ChestBlock.getConnectedDirection(state)).scale(0.5)) : center;
    }

    private float openness(float partial) {
        if (state.getBlock() instanceof BarrelBlock) {
            return on ? 1.0f : 0.0f;
        }
        if (level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity box) {
            return box.getProgress(partial);
        }
        float open = level.getBlockEntity(pos) instanceof LidBlockEntity own ? own.getOpenNess(partial) : 0.0f;
        if (isDouble() && level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state))) instanceof LidBlockEntity other) {
            open = Math.max(open, other.getOpenNess(partial));
        }
        return open;
    }

    private Vec3 lid(boolean right, boolean both, Vec3 eye, float open) {
        Vec3 middle = middle();
        boolean box = state.getBlock() instanceof BarrelBlock || state.getBlock() instanceof ShulkerBoxBlock;
        Direction facing = box ? near : state.getValue(ChestBlock.FACING);
        boolean sideways = near.getAxis() != facing.getAxis();
        // A lo largo del borde (hacia la derecha del que mira): cuánto mide, y dónde va cada mano, delante del cuerpo y sin salirse
        Vec3 along = vec(near.getCounterClockWise());
        double extent = (box ? 0.5 : isDouble() && !sideways ? 15.0 / 16.0 : 7.0 / 16.0) - 1.5 / 16.0;
        double apart = Math.min(both ? isDouble() && !sideways ? 0.4 : 0.28 : 0.08, extent);
        double c = Mth.clamp(eye.subtract(middle).dot(along), apart - extent, extent - apart) + (right ? apart : -apart);
        double bottom = pos.getY();
        if (box) {
            double height = Mth.clamp(eye.y - 0.45 - bottom, 0.2, 0.9);
            Vec3 p = new Vec3(middle.x, bottom + height, middle.z).add(along.scale(c)).add(vec(near).scale(0.5 + PALM));
            // (la caja de shulker sube la tapa; el barril, un tirón corto)
            double lift = state.getBlock() instanceof BarrelBlock ? 0.06 * Mth.sin(open * Mth.PI) : 0.5 * open;
            return p.add(vec(state.getValue(BlockStateProperties.FACING)).scale(lift));
        }
        // La tapa del cofre gira sobre su borde de atrás, a 9 píxeles del suelo (como la dibuja ChestRenderer)
        Vec3 front = vec(facing);
        double outward = (isDouble() && sideways ? 15.0 : 7.0) / 16.0 + PALM;
        double u = sideways ? 7.0 / 16.0 + front.dot(along) * c : near == facing ? 14.0 / 16.0 + PALM : -PALM;
        Vec3 edge = sideways ? vec(near).scale(outward) : along.scale(c);
        double shut = 1.0 - open;
        double a = (1.0 - shut * shut * shut) * Mth.HALF_PI;
        double v = 3.5 / 16.0;
        Vec3 pivot = new Vec3(middle.x, bottom + 9.0 / 16.0, middle.z).subtract(front.scale(7.0 / 16.0)).add(edge);
        Vec3 onLid = pivot.add(front.scale(u * Math.cos(a) - v * Math.sin(a))).add(0.0, u * Math.sin(a) + v * Math.cos(a), 0.0);
        // Le dan el empujón de salida y, antes de que se aleje más de lo que llega el brazo, bajan a apoyarse en el borde de la caja
        Vec3 onBox = pivot.add(front.scale(u)).add(0.0, 1.5 / 16.0, 0.0);
        return onLid.lerp(onBox, Pose.smooth((open - 0.12f) / 0.45f));
    }
}
