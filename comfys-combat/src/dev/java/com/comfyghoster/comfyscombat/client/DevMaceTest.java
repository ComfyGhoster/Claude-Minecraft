package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Knockdown;
import com.comfyghoster.comfyscombat.MaceSlam;
import com.comfyghoster.comfyscombat.Swords;
import com.comfyghoster.comfyscombat.ThrownMace;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-mazo.txt. EL MAZO en Comfy's Combat:
//  1) la postura pesada a dos manos (3ª y 1ª persona)
//  2) un combo contra un zombi (capturas del golpe), y el lanzador + el remate BUMERÁN (mirando arriba)
//  3) el AZOTE cargado: los bloques saltan (solo dibujo: se comparan los bloques antes y después) y los zombis vuelan y caen derribados
//  4) el LANZAMIENTO LIBRE: la postura alzada, el lanzamiento, el rebote, la baliza de luz de noche (de lejos y de cerca) y la recogida:
//     en el inventario debe quedar EXACTAMENTE un mazo, con sus encantamientos y su nombre
//  5) el mazo lanzado al vacío y a la lava: vuelve solo al inventario
//  6) el golpe aplastante de Minecraft sigue funcionando cayendo con el mazo
// Capturas en run/screenshots/comfyscombat-mazo-*.png y resultados en el registro ("[DevMaceTest]")
public final class DevMaceTest {
    private static final String WORLD = "comfyscombat-mazo";
    private static int ticks = -1;
    private static int groundY;
    private static final List<UUID> MOBS = new ArrayList<>();
    private static final Map<BlockPos, BlockState> BEFORE = new HashMap<>();
    private static ItemStack original = ItemStack.EMPTY;
    private static float healthBefore;

    private DevMaceTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-mazo.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (t == 5) {
            onServer(server, id, p -> {
                server.setDifficulty(Difficulty.EASY, true);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 900, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.SATURATION, 20 * 900, 1, false, false));
                p.serverLevel().setDayTime(6000L);
                groundY = (int) Math.floor(p.getY());
                p.getInventory().clearContent();
                p.getInventory().selected = 0;
                p.getInventory().setItem(0, testMace(p));
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, 0.0f);
            });
            return;
        }
        if (t < 40) {
            return;
        }
        script(mc, server, player, id, t - 40);
    }

    // El mazo de prueba: Densidad III, Irrompibilidad II y un nombre (para comprobar que vuelve igual)
    private static ItemStack testMace(ServerPlayer p) {
        ItemStack mace = new ItemStack(Items.MACE);
        var enchantments = p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        mace.enchant(enchantments.getOrThrow(Enchantments.DENSITY), 3);
        mace.enchant(enchantments.getOrThrow(Enchantments.UNBREAKING), 2);
        mace.set(DataComponents.CUSTOM_NAME, Component.literal("Mazo de prueba"));
        return mace;
    }

    private static void script(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, int s) {
        // ---- 1) Postura (de perfil en 3ª persona, luego 1ª)
        if (s == 0) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            look(player, 0.0f, 10.0f);
        }
        if (s == 40) {
            shot(mc, "01-postura-3p");
            ComfysCombat.LOGGER.info("[DevMaceTest] postura: puesta={}", SwordStance.isHolding(player));
        }
        if (s == 42) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (s == 50) {
            shot(mc, "02-postura-1p");
        }
        // ---- 2) Combo contra un zombi (de perfil)
        if (s == 55) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> {
                clearMobs(p.serverLevel());
                spawnZombie(p.serverLevel(), 0.5, groundY, 3.0, 200.0f);
            });
        }
        if (s >= 56 && s < 140) {
            look(player, 0.0f, 12.0f);
            if (s >= 60 && s < 135) {
                side(player);
            }
        }
        if (s == 62 || s == 80 || s == 98) {
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        if (s == 62 + 5) {
            shot(mc, "03-combo-1-preparacion");
        }
        if (s == 62 + 8) {
            shot(mc, "04-combo-1-golpe");
        }
        if (s == 98 + 11) {
            shot(mc, "05-combo-3-golpe");
        }
        if (s == 130) {
            onServer(server, id, p -> logMobs(p.serverLevel(), "combo"));
        }
        // ---- Lanzador + bumerán: mirando arriba
        if (s == 140) {
            onServer(server, id, p -> {
                clearMobs(p.serverLevel());
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, 0.0f);
                spawnZombie(p.serverLevel(), 0.5, groundY, 2.6, 200.0f);
            });
        }
        if (s >= 141 && s < 215) {
            look(player, 0.0f, -60.0f);
            side(player);
        }
        if (s >= 148 && s < 200 && s % 3 == 0) {
            ComfysCombat.LOGGER.info("[DevMaceTest] lanzador tick {}: golpe={} combo={} paso={} tosses={}", s, FistAnimator.currentStrike(player),
                    FistController.lastCombo, FistController.step, MaceFx.devTosses());
        }
        if (s == 150) {
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        if (s == 150 + 9) {
            shot(mc, "06-lanzador");
        }
        if (s == 168) {
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        if (s == 168 + 10) {
            shot(mc, "07-bumeran-ida");
            ComfysCombat.LOGGER.info("[DevMaceTest] bumeran: en vuelo={} mazo en la mano={}", MaceFx.devTosses(),
                    Swords.isMace(player.getMainHandItem()));
        }
        if (s == 168 + 18) {
            shot(mc, "08-bumeran-vuelta");
        }
        if (s == 168 + 24) {
            shot(mc, "08b-bumeran-recogido");
        }
        if (s == 214) {
            onServer(server, id, p -> logMobs(p.serverLevel(), "bumeran"));
        }
        // ---- 3) Azote cargado: zombis alrededor; se guardan los bloques de la zona para compararlos luego
        if (s == 220) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                clearMobs(level);
                p.teleportTo(level, 0.5, groundY, 0.5, 0.0f, 0.0f);
                spawnZombie(level, 0.5, groundY, 4.0, 200.0f);
                spawnZombie(level, 3.5, groundY, 3.0, 200.0f);
                spawnZombie(level, -2.5, groundY, 4.5, 200.0f);
                spawnZombie(level, 1.5, groundY, 6.5, 200.0f);
                BEFORE.clear();
                for (BlockPos pos : BlockPos.betweenClosed(-12, groundY - 4, -12, 12, groundY + 3, 14)) {
                    BEFORE.put(pos.immutable(), level.getBlockState(pos));
                }
            });
        }
        if (s >= 221 && s < 330) {
            look(player, 0.0f, 4.0f);
            if (s > 225 && s < 290) {
                // (algo girado para ver el azote de lado)
                player.yBodyRot = -40.0f;
                player.yBodyRotO = -40.0f;
            }
        }
        if (s == 230) {
            mc.options.keyAttack.setDown(true);
        }
        if (s == 255) {
            shot(mc, "09-azote-carga");
            ComfysCombat.LOGGER.info("[DevMaceTest] azote: cargando={}", SpinController.isBusy());
        }
        if (s == 280) {
            mc.options.keyAttack.setDown(false);
        }
        if (s == 280 + 6) {
            shot(mc, "10-azote-golpe");
        }
        if (s == 280 + 9) {
            shot(mc, "11-azote-bloques");
            ComfysCombat.LOGGER.info("[DevMaceTest] azote: bloques saltando={}", MaceFx.devJumpingBlocks());
        }
        if (s == 280 + 14) {
            shot(mc, "12-azote-mobs-volando");
            onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevMaceTest] azote: esperan caer derribados={}", MaceSlam.devPending()));
        }
        if (s == 280 + 30) {
            shot(mc, "13-azote-derribados");
            onServer(server, id, p -> logMobs(p.serverLevel(), "azote"));
        }
        if (s == 280 + 45) {
            onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                int changed = 0;
                for (Map.Entry<BlockPos, BlockState> entry : BEFORE.entrySet()) {
                    if (level.getBlockState(entry.getKey()) != entry.getValue()) {
                        changed++;
                    }
                }
                long falling = level.getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class,
                        new AABB(-30, groundY - 10, -30, 30, groundY + 30, 30)).size();
                ComfysCombat.LOGGER.info("[DevMaceTest] azote: bloques comparados={} cambiados={} bloques que caen={}", BEFORE.size(), changed,
                        falling);
            });
        }
        // ---- Azote en 1ª persona
        if (s == 340) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            onServer(server, id, p -> {
                clearMobs(p.serverLevel());
                spawnZombie(p.serverLevel(), 0.5, groundY, 3.5, 200.0f);
                spawnZombie(p.serverLevel(), 2.5, groundY, 4.5, 200.0f);
            });
        }
        if (s >= 341 && s < 420) {
            look(player, 0.0f, 8.0f);
        }
        if (s == 345) {
            mc.options.keyAttack.setDown(true);
        }
        if (s == 365) {
            shot(mc, "14-azote-carga-1p");
        }
        if (s == 390) {
            mc.options.keyAttack.setDown(false);
        }
        if (s == 390 + 7) {
            shot(mc, "15-azote-golpe-1p");
        }
        if (s == 390 + 12) {
            shot(mc, "16-azote-mobs-1p");
        }
        // ---- 4) Lanzamiento libre (3ª persona, de perfil)
        if (s == 430) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> {
                clearMobs(p.serverLevel());
                p.teleportTo(p.serverLevel(), 0.5, groundY, -10.5, 0.0f, 0.0f);
                original = p.getMainHandItem().copy();
                // (un muro a 12 bloques para que rebote) y un zombi en medio
                for (int x = -4; x <= 4; x++) {
                    for (int y = 0; y < 4; y++) {
                        p.serverLevel().setBlockAndUpdate(new BlockPos(x, groundY + y, 4), Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
                spawnZombie(p.serverLevel(), 0.5, groundY, -3.0, 200.0f);
                ComfysCombat.LOGGER.info("[DevMaceTest] lanzar: mazo antes = {} encantamientos={} durabilidad={}", original.getHoverName().getString(),
                        original.getEnchantments(), original.getDamageValue());
            });
        }
        if (s >= 431 && s < 520) {
            look(player, 0.0f, -6.0f);
            if (s < 470) {
                side(player);
            }
        }
        if (s == 440) {
            mc.options.keyUse.setDown(true);
        }
        if (s == 455) {
            shot(mc, "17-lanzar-postura-3p");
            ComfysCombat.LOGGER.info("[DevMaceTest] lanzar: alzado={}", MaceThrowClient.isRaised());
        }
        if (s == 458) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (s == 464) {
            shot(mc, "18-lanzar-postura-1p");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (s == 470) {
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        if (s == 472) {
            mc.options.keyUse.setDown(false);
        }
        if (s == 473) {
            shot(mc, "19-lanzar-latigazo");
        }
        if (s == 479) {
            shot(mc, "20-lanzar-vuelo");
            onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevMaceTest] lanzar: en la mano={} mazos en el inventario={} mazos lanzados={}",
                    p.getMainHandItem(), countMaces(p), thrown(p.serverLevel()).size()));
        }
        if (s == 490) {
            shot(mc, "21-lanzar-rebote");
        }
        if (s == 540) {
            shot(mc, "22-lanzar-en-el-suelo");
            onServer(server, id, p -> {
                for (ThrownMace mace : thrown(p.serverLevel())) {
                    ComfysCombat.LOGGER.info("[DevMaceTest] lanzar: mazo en {} parado={}", mace.position(), mace.isResting());
                }
                logMobs(p.serverLevel(), "lanzar");
            });
        }
        // (un paso a un lado tras lanzarlo: si rebota de vuelta hacia el jugador, lo cazaría al vuelo y no habría baliza que ver)
        if (s == 481) {
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), -7.5, groundY, -12.5, 0.0f, 0.0f));
        }
        // ---- Baliza de noche, de lejos y de cerca
        if (s == 550) {
            onServer(server, id, p -> {
                p.serverLevel().setDayTime(18000L);
                List<ThrownMace> maces = thrown(p.serverLevel());
                if (!maces.isEmpty()) {
                    ThrownMace mace = maces.get(0);
                    p.teleportTo(p.serverLevel(), mace.getX() - 22.0, groundY, mace.getZ() - 22.0, -45.0f, 0.0f);
                }
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (s >= 552 && s < 600) {
            ThrownMace mace = clientMace(mc);
            if (mace != null) {
                face(player, mace);
            }
        }
        if (s == 575) {
            shot(mc, "23-baliza-noche-lejos");
            ComfysCombat.LOGGER.info("[DevMaceTest] baliza: motas del camino={}", MaceFx.devMotes());
        }
        if (s == 578) {
            onServer(server, id, p -> {
                List<ThrownMace> maces = thrown(p.serverLevel());
                if (!maces.isEmpty()) {
                    ThrownMace mace = maces.get(0);
                    p.teleportTo(p.serverLevel(), mace.getX() - 3.5, groundY, mace.getZ() - 3.5, -45.0f, 20.0f);
                }
            });
        }
        if (s == 595) {
            shot(mc, "24-baliza-noche-cerca");
        }
        // ---- Recogida: se pone encima
        if (s == 605) {
            onServer(server, id, p -> {
                List<ThrownMace> maces = thrown(p.serverLevel());
                if (!maces.isEmpty()) {
                    p.teleportTo(p.serverLevel(), maces.get(0).getX(), maces.get(0).getY(), maces.get(0).getZ(), 0.0f, 0.0f);
                }
            });
        }
        if (s == 620) {
            onServer(server, id, p -> {
                ItemStack back = findMace(p);
                boolean sameEnchants = back.getEnchantments().equals(original.getEnchantments());
                boolean sameName = back.getHoverName().getString().equals(original.getHoverName().getString());
                ComfysCombat.LOGGER.info("[DevMaceTest] recoger: mazos en el inventario={} mazos lanzados={} mismos encantamientos={} mismo nombre={}"
                        + " durabilidad antes={} ahora={} casilla={}", countMaces(p), thrown(p.serverLevel()).size(), sameEnchants, sameName,
                        original.getDamageValue(), back.getDamageValue(), p.getInventory().findSlotMatchingItem(back));
                p.serverLevel().setDayTime(6000L);
            });
        }
        // ---- 5) Al vacío y a la lava: vuelve solo
        if (s == 630) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, groundY, -10.5, 0.0f, 0.0f);
                p.getInventory().selected = p.getInventory().findSlotMatchingItem(findMace(p));
                com.comfyghoster.comfyscombat.MaceThrow.devRaise(p);
                boolean ok = com.comfyghoster.comfyscombat.MaceThrow.throwMace(p);
                ComfysCombat.LOGGER.info("[DevMaceTest] vacio: lanzado={} mazos en el inventario={}", ok, countMaces(p));
            });
        }
        if (s == 634) {
            onServer(server, id, p -> {
                for (ThrownMace mace : thrown(p.serverLevel())) {
                    mace.setPos(mace.getX(), p.serverLevel().getMinBuildHeight() - 20.0, mace.getZ());
                }
            });
        }
        if (s == 640) {
            onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevMaceTest] vacio: mazos en el inventario={} mazos lanzados={}", countMaces(p),
                    thrown(p.serverLevel()).size()));
        }
        if (s == 645) {
            onServer(server, id, p -> {
                p.getInventory().selected = Math.max(0, p.getInventory().findSlotMatchingItem(findMace(p)));
                com.comfyghoster.comfyscombat.MaceThrow.devRaise(p);
                com.comfyghoster.comfyscombat.MaceThrow.throwMace(p);
                p.serverLevel().setBlockAndUpdate(new BlockPos(8, groundY - 1, 8), Blocks.LAVA.defaultBlockState());
            });
        }
        if (s == 649) {
            onServer(server, id, p -> {
                for (ThrownMace mace : thrown(p.serverLevel())) {
                    mace.setPos(8.5, groundY - 0.9, 8.5);
                    mace.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                }
            });
        }
        if (s == 656) {
            onServer(server, id, p -> {
                ComfysCombat.LOGGER.info("[DevMaceTest] lava: mazos en el inventario={} mazos lanzados={} encantamientos intactos={}", countMaces(p),
                        thrown(p.serverLevel()).size(), findMace(p).getEnchantments().equals(original.getEnchantments()));
                p.serverLevel().setBlockAndUpdate(new BlockPos(8, groundY - 1, 8), Blocks.GRASS_BLOCK.defaultBlockState());
            });
        }
        // ---- 6) El golpe aplastante de Minecraft: cayendo sobre un zombi
        if (s == 665) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                clearMobs(level);
                for (int x = -4; x <= 4; x++) {
                    for (int y = 0; y < 4; y++) {
                        level.setBlockAndUpdate(new BlockPos(x, groundY + y, 4), Blocks.AIR.defaultBlockState());
                    }
                }
                p.getInventory().selected = Math.max(0, p.getInventory().findSlotMatchingItem(findMace(p)));
                LivingEntity z = spawnZombie(level, 0.5, groundY, 20.5, 200.0f);
                healthBefore = z.getHealth();
                p.teleportTo(level, 0.5, groundY + 9.0, 20.5, 0.0f, 90.0f);
            });
        }
        if (s > 666 && s < 700) {
            look(player, 0.0f, 90.0f);
            if (player.fallDistance > 3.0f && mc.hitResult != null && mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY
                    && ticks % 1000 != 999) {
                KeyMapping.click(mc.options.keyAttack.getKey());
                ComfysCombat.LOGGER.info("[DevMaceTest] aplastante: clic cayendo, caida={} combo ocupado={}", player.fallDistance,
                        FistController.isBusy());
                ticks += 0;
            }
        }
        if (s == 702) {
            onServer(server, id, p -> {
                for (LivingEntity mob : mobs(p.serverLevel())) {
                    ComfysCombat.LOGGER.info("[DevMaceTest] aplastante: vida antes={} ahora={} (golpe normal del mazo ~6; aplastante, mucho más)",
                            healthBefore, mob.getHealth());
                }
            });
        }
        if (s == 720) {
            onServer(server, id, p -> clearMobs(p.serverLevel()));
            ComfysCombat.LOGGER.info("[DevMaceTest] fin");
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    private static void look(LocalPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
    }

    // (de perfil: el cuerpo girado 90° respecto a la cámara)
    private static void side(LocalPlayer player) {
        player.yBodyRot = -90.0f;
        player.yBodyRotO = -90.0f;
        player.yHeadRot = -90.0f;
        player.yHeadRotO = -90.0f;
    }

    private static void face(LocalPlayer player, ThrownMace mace) {
        double dx = mace.getX() - player.getX();
        double dz = mace.getZ() - player.getZ();
        double dy = mace.getY() + 1.5 - player.getEyeY();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        look(player, yaw, pitch);
    }

    private static ThrownMace clientMace(Minecraft mc) {
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof ThrownMace mace) {
                return mace;
            }
        }
        return null;
    }

    private static List<ThrownMace> thrown(ServerLevel level) {
        return level.getEntitiesOfClass(ThrownMace.class, new AABB(-200, level.getMinBuildHeight() - 64, -200, 200, 400, 200));
    }

    private static int countMaces(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (Swords.isMace(p.getInventory().getItem(i))) {
                n += p.getInventory().getItem(i).getCount();
            }
        }
        return n;
    }

    private static ItemStack findMace(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (Swords.isMace(p.getInventory().getItem(i))) {
                return p.getInventory().getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    private static LivingEntity spawnZombie(ServerLevel level, double x, double y, double z, float health) {
        Zombie zombie = EntityType.HUSK.create(level);
        zombie.moveTo(x, y, z, 180.0f, 0.0f);
        zombie.setYHeadRot(180.0f);
        zombie.setYBodyRot(180.0f);
        zombie.setSilent(true);
        zombie.setPersistenceRequired();
        // (sin setNoAi: un mob sin IA no tiene física, no saltaría ni caería; lentitud enorme para que no se mueva)
        zombie.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 120, 10, false, false));
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        zombie.setHealth(health);
        level.addFreshEntity(zombie);
        MOBS.add(zombie.getUUID());
        return zombie;
    }

    private static List<LivingEntity> mobs(ServerLevel level) {
        List<LivingEntity> list = new ArrayList<>();
        for (UUID uuid : MOBS) {
            if (level.getEntity(uuid) instanceof LivingEntity living && living.isAlive()) {
                list.add(living);
            }
        }
        return list;
    }

    private static void logMobs(ServerLevel level, String what) {
        for (LivingEntity mob : mobs(level)) {
            ComfysCombat.LOGGER.info("[DevMaceTest] {}: zombi en {} vida={} derribado={} en el suelo={}", what, mob.blockPosition(), mob.getHealth(),
                    Knockdown.isDown(mob), mob.onGround());
        }
    }

    private static void clearMobs(ServerLevel level) {
        for (LivingEntity mob : mobs(level)) {
            mob.discard();
        }
        MOBS.clear();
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
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(56L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-mazo-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevMaceTest] {}", message.getString()));
    }
}
