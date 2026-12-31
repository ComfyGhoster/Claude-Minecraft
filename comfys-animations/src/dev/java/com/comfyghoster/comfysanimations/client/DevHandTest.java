package com.comfyghoster.comfysanimations.client;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-manos.txt): LAS MANOS QUE TOCAN (HandReach). En cada escena pone un objeto, lo
// mira, lo acciona de verdad, lo vuelve a accionar y aparta la vista; saca una secuencia de fotos y mide en el modelo DIBUJADO a cuánto queda el
// puño del sitio que toca. El archivo dice las escenas, separadas por comas: <objeto>[-opción...]; opciones: lejos, zurdo, espada, ocupadas,
// agachado, ojos, pasa (anda por delante sin pararse), corre
public final class DevHandTest {
    private static final int LOOK = 14;
    private static final int USE = 34;
    private static final int CLOSE = 62;
    private static final int AGAIN = 74;
    private static final int AWAY = 100;
    private static final int END = 116;
    private static final int[] SHOTS = { LOOK + 3, LOOK + 8, USE - 2, USE + 2, USE + 4, USE + 6, USE + 9, USE + 14, USE + 24, CLOSE + 4, CLOSE + 9, AGAIN + 3,
            AGAIN + 6, AGAIN + 10, AWAY - 1, AWAY + 3, AWAY + 7, AWAY + 13 };
    private static int ticks = -1;
    private static String[] scenes;
    private static int scene;
    private static int t;
    private static BlockPos base;
    private static BlockPos object;
    private static Vec3 aim;
    private static int waited;
    private static ArmorStand camera;
    // "otro": quien toca es otro jugador (simulado en el cliente); el bloque lo cambia el servidor
    private static net.minecraft.client.player.RemotePlayer other;
    private static final float[] fist = new float[2];
    private static final float[] weight = new float[2];
    private static final Vec3[] lastFist = new Vec3[2];
    private static float fastest;
    private static long lastFrame;

    private DevHandTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ClientTickEvent.Post.class, e -> tick());
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, DevHandTest::measure);
        // (con Comfy's Tales: sin crear personaje ni cinemática de entrada)
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.Opening.class, e -> {
            if (ticks >= 0 && Minecraft.getInstance().level != null && e.getNewScreen() != null && e.getNewScreen().getClass().getName().contains("comfystales")) {
                e.setCanceled(true);
            }
        });
        // (la pantalla del cofre no se dibuja: taparía las manos)
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.Render.Pre.class, e -> {
            if (scenes != null && ticks > 60 && e.getScreen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
                e.setCanceled(true);
            }
        });
    }

    private static boolean has(String option) {
        return java.util.Arrays.asList(scenes[scene].trim().split("-")).contains(option);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File trigger = new File(mc.gameDirectory, "comfysanimations-manos.txt");
            // (con Comfy's Tales el menú es otro: vale cualquiera que lleve un rato puesto)
            waited = mc.screen != null && mc.level == null && mc.getOverlay() == null ? waited + 1 : 0;
            if ((mc.screen instanceof TitleScreen || waited > 160) && trigger.exists()) {
                ticks = 0;
                try {
                    scenes = Files.readString(trigger.toPath()).trim().split(",");
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (ticks < 60) {
            if (mc.screen != null) {
                mc.setScreen(null);
            }
            return;
        }
        if (scene >= scenes.length) {
            mc.stop();
            return;
        }
        boolean eyes = has("ojos");
        if (t == 0) {
            setup(mc, player, server);
        }
        if (t == 6 || t == AGAIN - 12) {
            aim = aimAt(player);
        }
        boolean looking = t >= LOOK && t < AWAY && aim != null;
        Vec3 d = aim == null ? new Vec3(0.0, 0.0, 1.0) : aim.subtract(player.getEyePosition());
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
        if (looking || has("pasa") && t >= LOOK) {
            player.setYRot(has("pasa") ? 0.0f : Mth.approachDegrees(player.getYRot(), yaw, 14.0f));
            player.setXRot(Mth.approachDegrees(player.getXRot(), pitch, 14.0f));
        } else {
            player.setYRot(Mth.approachDegrees(player.getYRot(), yaw + 60.0f, 14.0f));
            player.setXRot(Mth.approachDegrees(player.getXRot(), -10.0f, 14.0f));
        }
        if (has("pasa") && t > LOOK && t < LOOK + 40) {
            // (hacia el este, de lado, a paso de andar)
            player.setSprinting(has("corre"));
            player.setDeltaMovement(0.12, player.getDeltaMovement().y, 0.0);
        }
        if (has("otro")) {
            another(mc, player, server);
        }
        mc.options.keyShift.setDown(has("agachado"));
        if (!eyes && camera != null) {
            // (la cámara mira desde un lado; lo que apunta el jugador se pone a mano)
            mc.hitResult = player.pick(4.5, 1.0f, false);
        }
        boolean use = !has("pasa") && !has("otro") && (t == USE || t == AGAIN && mc.screen == null);
        if (use) {
            try {
                Method start = Minecraft.class.getDeclaredMethod("startUseItem");
                start.setAccessible(true);
                start.invoke(mc);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        if (t == CLOSE && mc.screen != null) {
            player.closeContainer();
        }
        if (t == AWAY - 4 && mc.screen != null) {
            player.closeContainer();
        }
        for (int shot : SHOTS) {
            if (t == shot) {
                Screenshot.grab(mc.gameDirectory, String.format("manos-%02d-%s-%03d.png", scene, scenes[scene].trim(), t), mc.getMainRenderTarget(),
                        message -> {
                        });
                ComfysAnimations.LOGGER.info(String.format(Locale.ROOT, "[DevHandTest] %-28s t=%3d modo=%d der=%.2f a %.3f izq=%.2f a %.3f rapidez=%.1f", scenes[scene].trim(), t,
                        HandReach.mode(other == null ? player : other), weight[0], fist[0], weight[1], fist[1], fastest));
                fastest = 0.0f;
            }
        }
        if (++t > END) {
            t = 0;
            scene++;
            if (other != null) {
                other.discard();
                other = null;
            }
            aim = null;
            if (mc.screen != null) {
                player.closeContainer();
            }
        }
    }

    private static void another(Minecraft mc, LocalPlayer player, MinecraftServer server) {
        if (t == 8) {
            other = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(net.minecraft.core.UUIDUtil.createOfflinePlayerUUID("Alex9"), "Alex9"));
            other.setId(-4242);
            other.moveTo(player.position());
            mc.level.addEntity(other);
            UUID id = player.getUUID();
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                p.teleportTo(p.getX() - 6.0, p.getY(), p.getZ() - 3.0);
            });
        }
        if (other == null) {
            return;
        }
        Vec3 d = (t >= LOOK && t < AWAY ? aim : aim.add(4.0, 1.0, 0.0)).subtract(other.getEyePosition());
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        other.lerpTo(other.getX(), other.getY(), other.getZ(), yaw, (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG), 3);
        other.lerpHeadTo(yaw, 3);
        other.setOnGround(true);
        if (t == USE || t == AGAIN) {
            other.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        if (t == USE + 1 || t == AGAIN + 1) {
            BlockPos at = object;
            server.execute(() -> {
                ServerLevel level = server.overworld();
                BlockState now = level.getBlockState(at);
                if (now.getBlock() instanceof DoorBlock door) {
                    door.setOpen(null, level, now, at, !now.getValue(DoorBlock.OPEN));
                } else if (now.hasProperty(LeverBlock.POWERED)) {
                    level.setBlock(at, now.cycle(LeverBlock.POWERED), 3);
                }
            });
        }
    }

    // Dónde queda el puño dibujado respecto al sitio que toca (bloques)
    private static void measure(RenderPlayerEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (scenes == null || scene >= scenes.length || t < 3 || event.getEntity() != (other == null ? mc.player : other)) {
            return;
        }
        float partial = event.getPartialTick();
        net.minecraft.client.player.AbstractClientPlayer p = other == null ? mc.player : other;
        var anim = PlayerAnimationAccess.getPlayerAnimLayer(p);
        Vec3f move = anim.get3DTransform("body", TransformType.POSITION, partial, Vec3f.ZERO);
        Vec3f turn = anim.get3DTransform("body", TransformType.ROTATION, partial, Vec3f.ZERO);
        float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
        long now = System.nanoTime();
        for (int a = 0; a < 2; a++) {
            ModelPart arm = a == 0 ? event.getRenderer().getModel().rightArm : event.getRenderer().getModel().leftArm;
            Vec3f bend = anim.get3DTransform(a == 0 ? "rightArm" : "leftArm", TransformType.BEND, partial, Vec3f.ZERO);
            Vector3f f = BowAim.fist(a == 0 ? -1.0f : 1.0f, new Vector3f(arm.x, arm.y, arm.z), BowAim.fromAngles(arm.xRot, arm.yRot, arm.zRot), bend.getY());
            f.sub(arm.x, arm.y, arm.z).mul(arm.yScale).add(arm.x, arm.y, arm.z);
            f.mul(0.9375f / 16.0f);
            Vector3f v = new Vector3f(-f.x, 1.501f * 0.9375f - f.y - 0.7f, f.z);
            new Quaternionf().rotationZYX(turn.getZ(), turn.getY(), turn.getX()).transform(v).add(move.getX(), move.getY() + 0.7f, move.getZ());
            Vec3 world = p.getPosition(partial).add(-Mth.cos(yaw) * v.x + Mth.sin(yaw) * v.z, v.y - (p.isCrouching() ? 0.125 : 0.0), -Mth.sin(yaw) * v.x - Mth.cos(yaw) * v.z);
            float[] at = HandReach.touch(p, a == 0, partial);
            weight[a] = at == null ? 0.0f : at[0];
            fist[a] = at == null ? 0.0f : (float) world.distanceTo(p.getEyePosition(partial).add(at[1], at[2], at[3]));
            if (lastFist[a] != null && now - lastFrame > 4_000_000L && now - lastFrame < 100_000_000L) {
                fastest = Math.max(fastest, (float) (world.distanceTo(lastFist[a]) / ((now - lastFrame) / 1.0e9)));
            }
            lastFist[a] = world;
        }
        lastFrame = now;
    }

    private static Vec3 aimAt(LocalPlayer player) {
        Touch touch = Touch.of(player.level(), Touch.anchor(object, player.level().getBlockState(object)), player.getEyePosition());
        if (touch == null) {
            return Vec3.atCenterOf(object);
        }
        if (touch.kind == Touch.Kind.LID) {
            Vec3 a = touch.at(true, true, player.getEyePosition(), 1.0f).lerp(touch.at(false, true, player.getEyePosition(), 1.0f), 0.5);
            return a.add(0.0, -0.05, 0.12);
        }
        if (touch.kind == Touch.Kind.LEAF) {
            Vec3 middle = player.level().getBlockState(object).getShape(player.level(), object).bounds().getCenter().add(Vec3.atLowerCornerOf(object));
            Vec3 hold = touch.at(true, false, player.getEyePosition(), 1.0f);
            return new Vec3(Mth.lerp(0.6, middle.x, hold.x), hold.y, Mth.lerp(0.6, middle.z, hold.z)).lerp(middle, player.level().getBlockState(object).getBlock() instanceof DoorBlock ? 0.0 : 0.3);
        }
        if (touch.kind == Touch.Kind.LEVER) {
            // (la base, que es lo que se puede señalar)
            BlockState s = player.level().getBlockState(object);
            return s.getShape(player.level(), object).bounds().getCenter().add(Vec3.atLowerCornerOf(object));
        }
        Vec3 g = touch.at(true, false, player.getEyePosition(), 1.0f);
        return g.add(g.subtract(player.getEyePosition()).normalize().scale(0.05));
    }

    private static void setup(Minecraft mc, LocalPlayer player, MinecraftServer server) {
        if (base == null) {
            base = player.blockPosition();
        }
        Config.IDLE_DELAY.set(120);
        boolean eyes = has("ojos");
        mc.options.hideGui = !eyes;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.mainHand().set(has("zurdo") ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
        mc.options.broadcastOptions();
        String what = scenes[scene].trim().split("-")[0];
        double z = 0.5;
        // (todo mirando al sur, +z: el objeto va delante)
        BlockPos front = base.offset(0, 0, 1);
        object = front.above();
        java.util.Map<BlockPos, BlockState> put = new java.util.LinkedHashMap<>();
        BlockState stone = Blocks.SMOOTH_STONE.defaultBlockState();
        double from = 0.45;
        switch (what) {
            case "pared" -> {
                put.put(front.offset(0, 1, 1), stone);
                put.put(object, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, Direction.NORTH));
            }
            case "suelo" -> {
                put.put(front, stone);
                from = 0.0;
                put.put(object, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.NORTH));
            }
            case "techo" -> {
                put.put(front.above(2), stone);
                put.put(object, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.CEILING).setValue(LeverBlock.FACING, Direction.EAST));
            }
            case "boton" -> {
                put.put(front.offset(0, 1, 1), stone);
                put.put(object, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.NORTH));
                from = 0.75;
            }
            case "cofre", "ender", "barril", "shulker", "doble" -> {
                object = front;
                from = 0.1;
                switch (what) {
                    case "cofre" -> put.put(front, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH));
                    case "ender" -> put.put(front, Blocks.ENDER_CHEST.defaultBlockState().setValue(EnderChestBlock.FACING, Direction.NORTH));
                    case "barril" -> put.put(front, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
                    case "shulker" -> put.put(front, Blocks.SHULKER_BOX.defaultBlockState());
                    default -> {
                        BlockState half = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
                        put.put(front, half.setValue(ChestBlock.TYPE, ChestType.LEFT));
                        put.put(front.relative(ChestBlock.getConnectedDirection(half.setValue(ChestBlock.TYPE, ChestType.LEFT))), half.setValue(ChestBlock.TYPE, ChestType.RIGHT));
                    }
                }
            }
            case "puertad", "puertai", "puertadentro", "puertadentroi" -> {
                // (mirando al sur la hoja queda en el borde de este lado; desde dentro, se mira por el otro)
                from = -0.1;
                DoorHingeSide hinge = what.endsWith("i") ? DoorHingeSide.LEFT : DoorHingeSide.RIGHT;
                Direction facing = what.contains("dentro") ? Direction.NORTH : Direction.SOUTH;
                if (what.contains("dentro")) {
                    from = 0.6;
                }
                object = front;
                BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HINGE, hinge);
                put.put(object, door);
                put.put(object.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            }
            case "valla" -> {
                object = front;
                put.put(front, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH));
                put.put(front.east(), Blocks.OAK_FENCE.defaultBlockState());
                put.put(front.west(), Blocks.OAK_FENCE.defaultBlockState());
            }
            case "trampilla" -> {
                // (en el suelo de una plataforma a media altura: se levanta hacia arriba)
                object = front;
                from = 0.0;
                put.put(front, Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.NORTH).setValue(TrapDoorBlock.HALF, Half.TOP));
            }
            default -> {
                object = front;
                from = 0.1;
                put.put(front, Blocks.CRAFTING_TABLE.defaultBlockState());
            }
        }
        double away = has("lejos") ? 2.2 : 0.0;
        double x = has("pasa") ? -2.0 : 0.0;
        double stand = from - away;
        onServer(server, player.getUUID(), p -> {
            ServerLevel level = p.serverLevel();
            level.setDayTime(5000L);
            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-4, 0, -4), base.offset(4, 4, 4))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            put.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.getInventory().clearContent();
            boolean full = has("ocupadas");
            p.setItemSlot(EquipmentSlot.MAINHAND, has("espada") || full ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.OFFHAND, full ? new ItemStack(Items.BREAD) : ItemStack.EMPTY);
            p.teleportTo(level, base.getX() + 0.5 + x, base.getY(), base.getZ() + 0.5 + stand, 0.0f, 0.0f);
        });
        if (eyes) {
            mc.setCameraEntity(player);
            camera = null;
        } else {
            // De lado y algo por delante (la mano derecha queda al oeste)
            ArmorStand stand3 = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
            boolean left = has("zurdo") || has("espada") || has("izq");
            Vec3 at = new Vec3(base.getX() + (left ? 2.3 : -1.3), base.getY() + 0.35, base.getZ() + 0.9 - away * 0.5);
            Vec3 look = new Vec3(base.getX() + 0.5, base.getY() + 1.45, base.getZ() + 1.0 - away * 0.5).subtract(at.add(0.0, 1.6, 0.0));
            float yaw = (float) (Mth.atan2(-look.x, look.z) * Mth.RAD_TO_DEG);
            float pitch = (float) (-Mth.atan2(look.y, look.horizontalDistance()) * Mth.RAD_TO_DEG) + 8.0f;
            stand3.moveTo(at.x, at.y, at.z, yaw, pitch);
            stand3.setYHeadRot(yaw);
            stand3.yHeadRotO = yaw;
            stand3.yBodyRot = yaw;
            stand3.setOldPosAndRot();
            camera = stand3;
            mc.setCameraEntity(stand3);
        }
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    private static void openWorld(Minecraft mc) {
        String name = "comfysanimations-manos";
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = "comfysanimations-manos-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
