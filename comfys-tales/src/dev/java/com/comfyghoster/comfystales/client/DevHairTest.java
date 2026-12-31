package com.comfyghoster.comfystales.client;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.Races;
import com.mojang.authlib.GameProfile;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfystales-pelo.txt. Entra en un mundo plano y fotografía TODOS los
// peinados (de frente, de perfil, por la espalda y tres cuartos), los colores, las barbas y los casos difíciles (cascos, sombreros, orejas,
// capa, agachado, mirando arriba y abajo, cabeza girada), y el muestrario del creador. Capturas en run/screenshots/comfystales-pelo-*.png.
// Si el archivo tiene texto, solo las láminas cuyo nombre lo contenga
public final class DevHairTest {
    private static final int BROWN = 3;
    private static int ticks = -1;
    private static int screenAt = -1;
    private static List<Sheet> sheets;
    private static int current = -1;
    private static int shownAt;

    // Una figura: cómo es, hacia dónde mira el cuerpo, cuánto gira la cabeza y cuánto la inclina, qué lleva y si está agachada
    record Figure(String label, Appearance look, float yaw, float headYaw, float pitch, ItemStack helmet, ItemStack chest, Garments.Garment[] clothes,
            boolean crouch, String race) {
        static Figure of(String label, Appearance look, float yaw) {
            return new Figure(label, look, yaw, 0, 0, ItemStack.EMPTY, ItemStack.EMPTY, new Garments.Garment[0], false, "human");
        }

        Figure head(float turn, float tilt) {
            return new Figure(label, look, yaw, turn, tilt, helmet, chest, clothes, crouch, race);
        }

        Figure with(ItemStack h, ItemStack c) {
            return new Figure(label, look, yaw, headYaw, pitch, h, c, clothes, crouch, race);
        }

        Figure wearing(Garments.Garment... g) {
            return new Figure(label, look, yaw, headYaw, pitch, helmet, chest, g, crouch, race);
        }

        Figure crouching() {
            return new Figure(label, look, yaw, headYaw, pitch, helmet, chest, clothes, true, race);
        }

        Figure race(String r) {
            return new Figure(label, look, yaw, headYaw, pitch, helmet, chest, clothes, crouch, r);
        }
    }

    record Sheet(String name, int columns, int rows, float zoom, List<Figure> figures) {
    }

    private DevHairTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    // (el modelo de mujer, siempre con la skin de Alex: runClient -Pjugador=Alex9; con Steve, todos hombres. "woman" ya solo dice cuál iría mejor)
    static Appearance look(boolean woman, int hair, int color, int beard, int ears) {
        boolean female = Minecraft.getInstance().getUser().getName().startsWith("Alex");
        return new Appearance(true, female, female, 1.0f, 0.3f, -1, 0, hair, color, beard, ears);
    }

    private static int style(String name) {
        return java.util.Arrays.asList(Appearance.HAIR_STYLES).indexOf(name);
    }

    private static List<Sheet> build() {
        List<Sheet> out = new ArrayList<>();
        int[] colors = { 3, 7, 1, 5, 2, 8, 0, 4, 6, 9, 11, 13 };
        String[] order = Appearance.HAIR_ORDER;
        for (int page = 0; page * 7 < order.length - 1; page++) {
            List<Figure> f = new ArrayList<>();
            for (float yaw : new float[] { 205.0f, 180.0f, 270.0f, 0.0f }) {
                for (int i = 0; i < 7; i++) {
                    int at = 1 + page * 7 + i;
                    if (at < order.length) {
                        f.add(Figure.of(order[at], look(at % 2 == 1 && at > 12, style(order[at]), colors[at % colors.length], 0, 0), yaw));
                    } else {
                        f.add(null);
                    }
                }
            }
            out.add(new Sheet("estilos-" + (page + 1), 7, 4, 1.0f, f));
        }
        List<Figure> c = new ArrayList<>();
        for (int i = 0; i < Appearance.HAIR_COLORS.length; i++) {
            c.add(Figure.of("color " + i, look(false, style("short"), i, 0, 0), 215.0f));
        }
        for (int i = 0; i < Appearance.HAIR_COLORS.length; i++) {
            c.add(Figure.of("color " + i, look(true, style("painted_long"), i, 0, 0), 330.0f));
        }
        out.add(new Sheet("colores", 10, 3, 1.0f, c));
        List<Figure> b = new ArrayList<>();
        for (float yaw : new float[] { 205.0f, 180.0f, 270.0f }) {
            for (int i = 1; i < 7; i++) {
                b.add(Figure.of("barba " + i, look(false, style("short"), BROWN, i, 0), yaw));
            }
        }
        out.add(new Sheet("barbas", 6, 3, 1.3f, b));
        ItemStack iron = new ItemStack(Items.IRON_HELMET);
        ItemStack plate = new ItemStack(Items.IRON_CHESTPLATE);
        List<Figure> h = new ArrayList<>();
        for (float yaw : new float[] { 205.0f, 330.0f }) {
            h.add(Figure.of("casco", look(false, style("short"), 5, 5, 0), yaw).with(iron, plate));
            h.add(Figure.of("casco larga", look(true, style("long"), 7, 0, 0), yaw).with(iron, plate));
            h.add(Figure.of("casco trenzas", look(true, style("braids"), 4, 0, 0), yaw).with(iron, plate));
            h.add(Figure.of("paja", look(true, style("painted_long"), 8, 0, 0), yaw).wearing(Garments.STRAW_HAT, Garments.LINEN_SHIRT));
            h.add(Figure.of("gorro", look(false, style("wolf"), 3, 0, 0), yaw).wearing(Garments.WOOL_CAP, Garments.HOODIE));
            h.add(Figure.of("vaquero", look(false, style("mullet"), 4, 2, 0), yaw).wearing(Garments.COWBOY_HAT, Garments.LEATHER_JACKET));
            h.add(Figure.of("boina", look(true, style("bob"), 0, 0, 0), yaw).wearing(Garments.BARD_BERET, Garments.TUNIC));
            h.add(Figure.of("calabaza", look(true, style("long"), 5, 0, 0), yaw).with(new ItemStack(Items.CARVED_PUMPKIN), ItemStack.EMPTY));
        }
        out.add(new Sheet("cabezas", 8, 2, 1.2f, h));
        List<Figure> e = new ArrayList<>();
        String[] s = { "short", "messy", "long", "bob", "ponytail", "painted_long", "curly", "emo" };
        for (float yaw : new float[] { 205.0f, 270.0f }) {
            for (int i = 0; i < 8; i++) {
                e.add(Figure.of("orejas " + s[i], look(i % 2 == 1, style(s[i]), 3 + i % 5, 0, 1 + i % 5), yaw).race(i == 7 ? "elf" : "human"));
            }
        }
        out.add(new Sheet("orejas", 8, 2, 1.2f, e));
        List<Figure> p = new ArrayList<>();
        for (String name : new String[] { "long", "hime", "high_ponytail", "braids", "painted_long" }) {
            Appearance a = look(!name.equals("braids"), style(name), 7, 0, 0);
            p.add(Figure.of("arriba", a, 270.0f).head(0, -70));
            p.add(Figure.of("abajo", a, 270.0f).head(0, 70));
            p.add(Figure.of("agachado", a, 270.0f).crouching());
            p.add(Figure.of("agachado arriba", a, 300.0f).head(0, -45).crouching());
            p.add(Figure.of("girada", a, 330.0f).head(50, 0));
            p.add(Figure.of("girada abajo", a, 200.0f).head(-50, 30));
            p.add(Figure.of("con ropa", a, 300.0f).wearing(Garments.HOODIE));
            p.add(Figure.of("con peto", a, 290.0f).with(ItemStack.EMPTY, plate));
        }
        out.add(new Sheet("posturas", 8, 5, 0.62f, p));
        return out;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        File file = new File(mc.gameDirectory, "comfystales-pelo.txt");
        if (ticks < 0) {
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen) && file.exists()) {
                ticks = 0;
                DevCreatorTest.openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (screenAt < 0) {
            if (mc.screen instanceof CharacterScreen) {
                screenAt = ticks;
                String only = "";
                try {
                    only = Files.readString(file.toPath()).trim();
                } catch (java.io.IOException ignored) {
                    // (todas)
                }
                String filter = only;
                sheets = build().stream().filter(sheet -> filter.isEmpty() || java.util.Arrays.stream(filter.split(",")).anyMatch(sheet.name()::contains)).toList();
            } else if (ticks > 400) {
                mc.stop();
            }
            return;
        }
        int t = ticks - screenAt;
        if (t < 60 && mc.screen instanceof CharacterScreen screen) {
            String[] names = { "long", "quiff", "wavy" };
            if (t % 18 == 2 && t / 18 < 3) {
                screen.devSet(look(t / 18 != 1, style(names[t / 18]), 7 - t / 18 * 2, 0, 0), Races.byId("human"), "HAIR", 0, t / 18 == 2 ? 330.0f : 200.0f);
            } else if (t % 18 == 14 && t / 18 < 3) {
                shot(mc, "creador-" + t / 18);
            }
            return;
        }
        if (current < 0 || ticks - shownAt > 9) {
            current++;
            if (current == sheets.size()) {
                // Y el creador en una ventana pequeña
                mc.getWindow().setWindowed(854, 480);
                CharacterScreen screen = new CharacterScreen(false);
                mc.setScreen(screen);
                shownAt = ticks + 20;
                return;
            }
            if (current > sheets.size()) {
                mc.stop();
                return;
            }
            shownAt = ticks;
            mc.setScreen(new SheetScreen(sheets.get(current)));
        } else if (current == sheets.size() && ticks - shownAt == -10 && mc.screen instanceof CharacterScreen screen) {
            screen.devSet(look(true, style("bob"), 5, 0, 0), Races.byId("human"), "HAIR", 0, 200.0f);
        } else if (ticks - shownAt == 6) {
            shot(mc, current == sheets.size() ? "creador-chico" : sheets.get(current).name());
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-pelo-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }

    // Una lámina: todas las figuras a la vez, de cintura para arriba
    private static final class SheetScreen extends Screen {
        private final Sheet sheet;
        private final List<RemotePlayer> players = new ArrayList<>();

        SheetScreen(Sheet sheet) {
            super(Component.literal("pelo"));
            this.sheet = sheet;
        }

        @Override
        protected void init() {
            Minecraft mc = Minecraft.getInstance();
            if (!players.isEmpty()) {
                return;
            }
            for (Figure f : sheet.figures()) {
                if (f == null) {
                    players.add(null);
                    continue;
                }
                RemotePlayer p = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "x")) {
                    @Override
                    public net.minecraft.client.resources.PlayerSkin getSkin() {
                        return mc.player.getSkin();
                    }

                    @Override
                    public boolean isCrouching() {
                        return f.crouch();
                    }
                };
                ClientAppearance.setPreview(p.getUUID(), f.look());
                com.comfyghoster.comfystales.PlayerRaces.setKnown(p.getUUID(), f.race());
                p.setItemSlot(EquipmentSlot.HEAD, f.helmet());
                p.setItemSlot(EquipmentSlot.CHEST, f.chest());
                ClientWardrobe.onWorn(p.getId(), java.util.Arrays.stream(f.clothes()).map(Garments.Garment::id).toList());
                if (f.crouch()) {
                    p.setPose(Pose.CROUCHING);
                }
                players.add(p);
            }
        }

        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            g.fill(0, 0, width, height, 0xFF6E7480);
            float w = width / (float) sheet.columns();
            float h = height / (float) sheet.rows();
            for (int i = 0; i < players.size(); i++) {
                RemotePlayer p = players.get(i);
                if (p == null) {
                    continue;
                }
                Figure f = sheet.figures().get(i);
                float cx = w * (i % sheet.columns() + 0.5f);
                float top = h * (i / sheet.columns());
                float size = Math.min(w, h) * 0.95f * sheet.zoom();
                p.yBodyRot = p.yBodyRotO = f.yaw();
                p.setYRot(f.yaw());
                p.yRotO = f.yaw();
                p.yHeadRot = p.yHeadRotO = f.yaw() + f.headYaw();
                p.setXRot(f.pitch());
                p.xRotO = f.pitch();
                Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
                Quaternionf camera = new Quaternionf().rotateX(-10.0f * Mth.DEG_TO_RAD);
                pose.mul(camera);
                g.enableScissor((int) (cx - w / 2) + 1, (int) top + 1, (int) (cx + w / 2) - 1, (int) (top + h) - 1);
                InventoryScreen.renderEntityInInventory(g, cx, top + size * 2.12f, size, new Vector3f(), pose, camera, p);
                g.disableScissor();
                g.drawString(font, f.label(), (int) (cx - w / 2) + 3, (int) top + 3, 0xFFFFFFFF);
            }
        }
    }
}
