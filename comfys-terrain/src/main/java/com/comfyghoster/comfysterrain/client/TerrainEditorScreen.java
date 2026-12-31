package com.comfyghoster.comfysterrain.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.Random;

import com.comfyghoster.comfysterrain.ComfysTerrain;
import com.comfyghoster.comfysterrain.worldgen.ComfysChunkGenerator;
import com.comfyghoster.comfysterrain.worldgen.TerrainPresets;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Param;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Tab;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.WorldOptions;

// El EDITOR de terreno, el que se abre con "Personalizar" al elegir el tipo de mundo Comfy's Terrain.
// A la izquierda: pestañas (Continentes, Montañas, Ríos y lagos, Biomas, Cuevas) con deslizadores; al pasar el ratón por uno sale
// una ayuda corta. A la derecha: el MAPA del mundo con tu semilla, que se recalcula al mover algo (arrastra para moverte, rueda para
// acercar, doble clic para volver al centro). Abajo: preajustes (de serie y tuyos), guardar el tuyo, nueva semilla, Hecho/Cancelar.
public class TerrainEditorScreen extends Screen {
    private static final int PREVIEW_SIZE = 384;
    private static final int ROW_H = 22;

    private final CreateWorldScreen parent;
    private final ComfysChunkGenerator baseGen;
    private TerrainSettings settings;
    private long seed;
    private boolean seedChanged;
    private Tab tab = Tab.CONTINENTS;
    private final MapPreview preview = new MapPreview();

    // Vista del mapa: centro y bloques que caben de lado a lado
    private double viewX;
    private double viewZ;
    private double span = 12000.0;
    private long dirtyAt = 0L;
    private boolean everRequested;

    // Texturas de la vista previa (una por tamaño)
    private final java.util.Map<Integer, DynamicTexture> textures = new java.util.HashMap<>();
    private final java.util.Map<Integer, ResourceLocation> textureIds = new java.util.HashMap<>();
    private MapPreview.Result shown;

    // Diseño
    private int leftX;
    private int leftW;
    private int listTop;
    private int listBottom;
    private int mapX;
    private int mapY;
    private int mapS;
    private int scroll;
    private Param dragging;
    private boolean draggingMap;
    private double dragStartX;
    private double dragStartY;
    private double dragViewX;
    private double dragViewZ;
    private long lastClick;
    private Param hoverParam;
    private Object lastHover;

    private final List<TerrainPresets.Preset> presets = new ArrayList<>();
    private int presetIndex;
    private EditBox nameBox;
    private Component status = Component.empty();
    private long statusUntil;
    private final List<Btn> buttons = new ArrayList<>();

    private record Btn(int x, int y, int w, int h, Component label, Runnable action) {
        boolean inside(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public TerrainEditorScreen(CreateWorldScreen parent, WorldCreationContext context) {
        super(Component.translatable("comfysterrain.editor.title"));
        this.parent = parent;
        if (context.selectedDimensions().overworld() instanceof ComfysChunkGenerator g) {
            this.baseGen = g;
        } else {
            this.baseGen = TerrainClient.defaultGenerator(context);
        }
        this.settings = baseGen.terrain();
        OptionalLong parsed = WorldOptions.parseSeed(parent.getUiState().getSeed());
        this.seed = parsed.isPresent() ? parsed.getAsLong() : new Random().nextLong();
        this.seedChanged = parsed.isEmpty();
        reloadPresets();
        this.presetIndex = findPreset(settings);
    }

    private void reloadPresets() {
        presets.clear();
        presets.addAll(TerrainPresets.builtIn());
        presets.addAll(TerrainPresets.user(gameDir()));
    }

    private static Path gameDir() {
        return net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath();
    }

    private int findPreset(TerrainSettings s) {
        for (int i = 0; i < presets.size(); i++) {
            if (presets.get(i).settings().equals(s)) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------------------------------------------------------------
    @Override
    protected void init() {
        leftX = 14;
        leftW = Mth.clamp(width * 2 / 5, 170, 250);
        listTop = 58;
        listBottom = height - 78;
        int top = 28;
        int bottomRoom = 62;
        int availW = width - (leftX + leftW + 26) - 18;
        int availH = height - top - bottomRoom;
        mapS = Math.max(80, Math.min(availW, availH));
        mapX = leftX + leftW + 26 + (availW - mapS) / 2;
        mapY = top + Math.max(0, (availH - mapS) / 2);

        buttons.clear();
        int by = mapY + mapS + 12;
        // Preajustes: ◀ nombre ▶
        int pw = Math.min(170, mapS);
        buttons.add(new Btn(mapX, by, 14, 14, Component.literal("<"), () -> cyclePreset(-1)));
        buttons.add(new Btn(mapX + pw - 14, by, 14, 14, Component.literal(">"), () -> cyclePreset(1)));
        buttons.add(new Btn(mapX + pw + 6, by, Math.max(60, mapS - pw - 6), 14, Component.translatable("comfysterrain.editor.new_seed"), this::newSeed));
        // Guardar con nombre
        int ny = by + 20;
        nameBox = new EditBox(font, mapX + 2, ny + 3, Math.max(60, mapS - 76), 10, Component.translatable("comfysterrain.editor.name"));
        nameBox.setBordered(false);
        nameBox.setMaxLength(40);
        nameBox.setHint(Component.translatable("comfysterrain.editor.name_hint").withColor(TerrainUi.TEXT_OFF));
        nameBox.setTextColor(0xFFFFFF);
        addRenderableWidget(nameBox);
        buttons.add(new Btn(mapX + mapS - 70, ny, 70, 16, Component.translatable("comfysterrain.editor.save"), this::savePreset));
        // Hecho / Cancelar
        int fy = height - 22;
        buttons.add(new Btn(leftX, fy, 80, 16, Component.translatable("gui.cancel"), this::onClose));
        buttons.add(new Btn(leftX + leftW - 80, fy, 80, 16, Component.translatable("gui.done"), this::done));
        buttons.add(new Btn(leftX + 84, fy, leftW - 168, 16, Component.translatable("comfysterrain.editor.reset"), () -> apply(TerrainSettings.DEFAULT)));
        if (!everRequested) {
            requestNow();
        }
    }

    private void cyclePreset(int dir) {
        reloadPresets();
        int n = presets.size();
        int i = presetIndex < 0 ? (dir > 0 ? 0 : n - 1) : Math.floorMod(presetIndex + dir, n);
        presetIndex = i;
        settings = presets.get(i).settings();
        markDirty(0L);
    }

    public void applyPresetIndex(int i) {
        reloadPresets();
        presetIndex = Math.floorMod(i, presets.size());
        settings = presets.get(presetIndex).settings();
        markDirty(0L);
    }

    public int presetCount() {
        return presets.size();
    }

    private void apply(TerrainSettings s) {
        settings = s;
        presetIndex = findPreset(s);
        markDirty(0L);
    }

    private void newSeed() {
        seed = new Random().nextLong();
        seedChanged = true;
        viewX = 0;
        viewZ = 0;
        markDirty(0L);
    }

    private void savePreset() {
        String name = nameBox.getValue().trim();
        if (name.isEmpty()) {
            setStatus(Component.translatable("comfysterrain.editor.need_name"));
            return;
        }
        try {
            Path p = TerrainPresets.save(gameDir(), name, settings);
            reloadPresets();
            presetIndex = findPreset(settings);
            setStatus(Component.translatable("comfysterrain.editor.saved", p.getFileName().toString()));
        } catch (Exception e) {
            ComfysTerrain.LOGGER.warn("Comfy's Terrain: no se pudo guardar el preajuste", e);
            setStatus(Component.translatable("comfysterrain.editor.save_failed"));
        }
    }

    private void setStatus(Component c) {
        status = c;
        statusUntil = System.currentTimeMillis() + 4000L;
    }

    private void done() {
        TerrainSettings s = settings;
        ComfysChunkGenerator gen = baseGen.withTerrain(s);
        parent.getUiState().updateDimensions((registries, dims) -> dims.replaceOverworldGenerator(registries, gen));
        // (si la semilla estaba vacía o la cambiaste aquí, se escribe para que el mundo salga igual que la vista previa)
        if (seedChanged) {
            parent.getUiState().setSeed(Long.toString(seed));
        }
        TerrainUi.click();
        minecraft.setScreen(parent);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        for (DynamicTexture t : textures.values()) {
            t.close();
        }
        for (ResourceLocation id : textureIds.values()) {
            minecraft.getTextureManager().release(id);
        }
        textures.clear();
        textureIds.clear();
    }

    private void markDirty(long delay) {
        dirtyAt = System.currentTimeMillis() + delay;
        if (delay == 0L) {
            requestNow();
        }
    }

    private void requestNow() {
        dirtyAt = 0L;
        everRequested = true;
        preview.request(baseGen.withTerrain(settings), seed, viewX, viewZ, span / PREVIEW_SIZE, PREVIEW_SIZE);
    }

    // Para las pruebas: ¿ya está la vista previa buena con los ajustes actuales?
    public boolean previewReady() {
        MapPreview.Result r = preview.latest();
        return r != null && r.full() && !preview.busy() && dirtyAt == 0L;
    }

    @Override
    public void tick() {
        if (dirtyAt != 0L && System.currentTimeMillis() >= dirtyAt) {
            requestNow();
        }
    }

    // ------------------------------------------------------------------------------------------------------------------------
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        TerrainUi.background(g, width, height);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        // Título
        TerrainUi.text(g, font, Component.literal("COMFY'S TERRAIN").withStyle(s -> s.withBold(true)), leftX, 8, 1.0f, 0xFF000000 | TerrainUi.GOLD);
        TerrainUi.text(g, font, Component.translatable("comfysterrain.editor.tagline"), leftX, 19, 0.75f, 0xFF000000 | TerrainUi.TEXT_DIM);
        TerrainUi.fadeLine(g, leftX, 28, leftW, 0.8f, TerrainUi.GOLD);

        renderTabs(g, mouseX, mouseY);
        renderSliders(g, mouseX, mouseY);
        renderMap(g, mouseX, mouseY);
        renderBottom(g, mouseX, mouseY);
    }

    private int[] tabX = new int[Tab.values().length];
    private int[] tabW = new int[Tab.values().length];
    private int[] tabY = new int[Tab.values().length];

    private void renderTabs(GuiGraphics g, int mouseX, int mouseY) {
        int x = leftX;
        int y = 36;
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            Component c = Component.translatable("comfysterrain.tab." + tabs[i].name().toLowerCase(java.util.Locale.ROOT));
            int w = font.width(c);
            if (x + w > leftX + leftW) {
                x = leftX;
                y += 11;
            }
            tabX[i] = x;
            tabW[i] = w;
            tabY[i] = y;
            boolean sel = tabs[i] == tab;
            boolean hot = mouseX >= x - 2 && mouseX < x + w + 2 && mouseY >= y - 2 && mouseY < y + 10;
            g.drawString(font, c, x, y, 0xFF000000 | (sel ? 0xFFFFFF : hot ? TerrainUi.TEXT : TerrainUi.TEXT_DIM), true);
            if (sel) {
                TerrainUi.fadeLine(g, x, y + 10, w + 4, 1.0f, TerrainUi.ACCENT);
            }
            x += w + 10;
        }
        listTop = y + 18;
    }

    private List<Param> tabParams() {
        List<Param> list = new ArrayList<>();
        for (Param p : Param.values()) {
            if (p.tab == tab) {
                list.add(p);
            }
        }
        return list;
    }

    private int maxScroll() {
        return Math.max(0, tabParams().size() * ROW_H - (listBottom - listTop));
    }

    private void renderSliders(GuiGraphics g, int mouseX, int mouseY) {
        List<Param> list = tabParams();
        scroll = Mth.clamp(scroll, 0, maxScroll());
        hoverParam = null;
        g.enableScissor(leftX - 4, listTop - 2, leftX + leftW + 6, listBottom);
        int y = listTop - scroll;
        for (Param p : list) {
            boolean hot = dragging == p || (mouseX >= leftX && mouseX < leftX + leftW && mouseY >= y && mouseY < y + ROW_H && mouseY >= listTop
                    && mouseY < listBottom);
            if (hot) {
                hoverParam = p;
            }
            double v = settings.get(p);
            double norm = (v - p.min) / (p.max - p.min);
            double defNorm = (p.def - p.min) / (p.max - p.min);
            int color = hot ? 0xFFFFFF : TerrainUi.TEXT;
            if (hot) {
                TerrainUi.leaf(g, leftX - 9, y + 4, 0xFF000000 | TerrainUi.ACCENT);
            }
            g.drawString(font, Component.translatable(p.langKey()), leftX, y, 0xFF000000 | color, true);
            String val = p.format.show(v);
            g.drawString(font, val, leftX + leftW - font.width(val), y, 0xFF000000 | (Math.abs(v - p.def) < 1e-6 ? TerrainUi.TEXT_DIM : TerrainUi.GOLD), true);
            TerrainUi.slider(g, leftX + 2, y + 13, leftW - 6, norm, defNorm, hot);
            y += ROW_H;
        }
        g.disableScissor();
        if (maxScroll() > 0) {
            int trackH = listBottom - listTop;
            int barH = Math.max(12, trackH * trackH / (list.size() * ROW_H));
            int barY = listTop + (trackH - barH) * scroll / maxScroll();
            g.fill(leftX + leftW + 4, barY, leftX + leftW + 6, barY + barH, 0x80E9C873);
        }
        // Ayuda del deslizador bajo el ratón
        if (hoverParam != lastHover && hoverParam != null) {
            TerrainUi.tick();
        }
        lastHover = hoverParam;
        Param help = hoverParam != null ? hoverParam : null;
        int hy = listBottom + 4;
        TerrainUi.fadeLine(g, leftX, hy - 2, leftW, 0.4f, 0xFFFFFF);
        Component text = help != null ? Component.translatable(help.helpKey()) : Component.translatable("comfysterrain.editor.help_" + tab.name().toLowerCase(java.util.Locale.ROOT));
        List<FormattedCharSequence> lines = font.split(text, leftW);
        for (int i = 0; i < Math.min(4, lines.size()); i++) {
            g.drawString(font, lines.get(i), leftX, hy + 2 + i * 10, 0xFF000000 | TerrainUi.TEXT_DIM, true);
        }
    }

    private void renderMap(GuiGraphics g, int mouseX, int mouseY) {
        TerrainUi.frame(g, mapX, mapY, mapS, mapS);
        g.fill(mapX, mapY, mapX + mapS, mapY + mapS, 0xFF1B2A3A);
        MapPreview.Result r = preview.latest();
        if (r != null && r != shown) {
            upload(r);
            shown = r;
        }
        if (shown != null) {
            ResourceLocation id = textureIds.get(shown.size());
            if (id != null) {
                double guiPerBlock = mapS / span;
                double imgBlocks = shown.size() * shown.bpp();
                double left = mapX + mapS / 2.0 + (shown.centerX() - imgBlocks / 2.0 - viewX) * guiPerBlock;
                double topY = mapY + mapS / 2.0 + (shown.centerZ() - imgBlocks / 2.0 - viewZ) * guiPerBlock;
                double sizeGui = imgBlocks * guiPerBlock;
                g.enableScissor(mapX, mapY, mapX + mapS, mapY + mapS);
                g.pose().pushPose();
                g.pose().translate(left, topY, 0.0);
                float sc = (float) (sizeGui / shown.size());
                g.pose().scale(sc, sc, 1.0f);
                g.blit(id, 0, 0, shown.size(), shown.size(), 0.0f, 0.0f, shown.size(), shown.size(), shown.size(), shown.size());
                g.pose().popPose();
                g.disableScissor();
            }
        }
        // Rosa de los vientos y escala
        int sx = mapX + 8;
        int sy = mapY + mapS - 10;
        double guiPerBlock = mapS / span;
        int scaleBlocks = niceScale(span / 5.0);
        int barW = (int) Math.round(scaleBlocks * guiPerBlock);
        g.fill(sx - 1, sy - 1, sx + barW + 1, sy + 3, 0x90000000);
        g.fill(sx, sy, sx + barW, sy + 2, 0xFFEDE3CF);
        TerrainUi.text(g, font, Component.literal(scaleBlocks >= 1000 ? (scaleBlocks / 1000.0 + " km").replace(".0 ", " ") : scaleBlocks + " m"), sx,
                sy - 9, 0.7f, 0xFFEDE3CF);
        TerrainUi.text(g, font, Component.literal("N"), mapX + mapS - 12, mapY + 5, 0.9f, 0xFF000000 | TerrainUi.GOLD);
        // Spawn (0, 0)
        int ox = (int) Math.round(mapX + mapS / 2.0 + (0 - viewX) * guiPerBlock);
        int oz = (int) Math.round(mapY + mapS / 2.0 + (0 - viewZ) * guiPerBlock);
        if (ox > mapX + 2 && ox < mapX + mapS - 2 && oz > mapY + 2 && oz < mapY + mapS - 2) {
            g.fill(ox - 2, oz, ox + 3, oz + 1, 0xFFFFFFFF);
            g.fill(ox, oz - 2, ox + 1, oz + 3, 0xFFFFFFFF);
        }
        if (preview.busy()) {
            float t = TerrainUi.seconds();
            for (int i = 0; i < 3; i++) {
                float a = 0.35f + 0.65f * (float) Math.max(0.0, Math.sin(t * 6.0 - i * 0.9));
                g.fill(mapX + mapS - 26 + i * 6, mapY + mapS - 8, mapX + mapS - 23 + i * 6, mapY + mapS - 5, TerrainUi.argb(a, TerrainUi.GOLD));
            }
        }
        // Información bajo el ratón
        Component info = Component.translatable("comfysterrain.editor.map_hint");
        if (shown != null && mouseX >= mapX && mouseX < mapX + mapS && mouseY >= mapY && mouseY < mapY + mapS) {
            double bx = viewX + (mouseX - mapX - mapS / 2.0) / guiPerBlock;
            double bz = viewZ + (mouseY - mapY - mapS / 2.0) / guiPerBlock;
            int px = (int) Math.floor((bx - shown.centerX()) / shown.bpp() + shown.size() / 2.0);
            int pz = (int) Math.floor((bz - shown.centerZ()) / shown.bpp() + shown.size() / 2.0);
            if (px >= 0 && pz >= 0 && px < shown.size() && pz < shown.size()) {
                int k = pz * shown.size() + px;
                Holder<Biome> b = shown.biomes()[k];
                Component biome = b == null ? Component.empty()
                        : b.unwrapKey().map(key -> (Component) Component.translatable(key.location().toLanguageKey("biome"))).orElse(Component.empty());
                info = Component.translatable("comfysterrain.editor.map_info", (int) bx, (int) bz, Math.round(shown.heights()[k]), biome);
            }
        }
        TerrainUi.text(g, font, info, mapX, mapY - 11, 0.75f, 0xFF000000 | TerrainUi.TEXT_DIM);
    }

    private static int niceScale(double v) {
        int[] steps = { 100, 200, 250, 500, 1000, 2000, 2500, 5000, 10000, 20000 };
        int best = steps[0];
        for (int s : steps) {
            if (s <= v) {
                best = s;
            }
        }
        return best;
    }

    private void upload(MapPreview.Result r) {
        int size = r.size();
        DynamicTexture tex = textures.get(size);
        if (tex == null) {
            tex = new DynamicTexture(size, size, false);
            textures.put(size, tex);
            ResourceLocation id = minecraft.getTextureManager().register("comfysterrain_preview_" + size, tex);
            textureIds.put(size, id);
        }
        NativeImage img = tex.getPixels();
        if (img == null) {
            return;
        }
        int[] argb = r.argb();
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int c = argb[z * size + x];
                int abgr = (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16);
                img.setPixelRGBA(x, z, abgr);
            }
        }
        tex.upload();
    }

    private void renderBottom(GuiGraphics g, int mouseX, int mouseY) {
        // Nombre del preajuste entre las flechas
        int by = mapY + mapS + 12;
        int pw = Math.min(170, mapS);
        Component pname = presetIndex >= 0 ? presetName(presets.get(presetIndex)) : Component.translatable("comfysterrain.preset.custom");
        TerrainUi.label(g, font, pname, mapX + 14, by, pw - 28, 14, presetIndex >= 0 ? TerrainUi.GOLD : TerrainUi.TEXT);
        TerrainUi.text(g, font, Component.translatable("comfysterrain.editor.seed", Long.toString(seed)), mapX + pw + 6, by + 16, 0.6f,
                0xFF000000 | TerrainUi.TEXT_OFF);
        // Línea bajo el nombre del preajuste guardado
        int ny = by + 20;
        TerrainUi.fadeLine(g, mapX, ny + 14, Math.max(60, mapS - 76), nameBox.isFocused() ? 1.0f : 0.4f, nameBox.isFocused() ? TerrainUi.GOLD : 0xFFFFFF);
        for (Btn b : buttons) {
            boolean hot = b.inside(mouseX, mouseY);
            TerrainUi.button(g, font, b.x(), b.y(), b.w(), b.h(), b.label(), hot, true);
        }
        if (System.currentTimeMillis() < statusUntil) {
            TerrainUi.text(g, font, status, mapX, ny + 18, 0.7f, 0xFF000000 | TerrainUi.ACCENT);
        }
    }

    private static Component presetName(TerrainPresets.Preset p) {
        return p.builtIn() ? Component.translatable(p.name()) : Component.literal(p.name());
    }

    // ------------------------------------------------------------------------------------------------------------------------
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        nameBox.setFocused(false);
        for (Btn b : buttons) {
            if (b.inside(mx, my)) {
                TerrainUi.click();
                b.action().run();
                return true;
            }
        }
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            if (mx >= tabX[i] - 2 && mx < tabX[i] + tabW[i] + 2 && my >= tabY[i] - 2 && my < tabY[i] + 10) {
                if (tab != tabs[i]) {
                    tab = tabs[i];
                    scroll = 0;
                    TerrainUi.click();
                }
                return true;
            }
        }
        if (hoverParam != null && my >= listTop && my < listBottom) {
            dragging = hoverParam;
            setFromMouse(mx);
            return true;
        }
        if (mx >= mapX && mx < mapX + mapS && my >= mapY && my < mapY + mapS) {
            long now = System.currentTimeMillis();
            if (now - lastClick < 300L) {
                viewX = 0;
                viewZ = 0;
                span = 12000.0;
                markDirty(0L);
            }
            lastClick = now;
            draggingMap = true;
            dragStartX = mx;
            dragStartY = my;
            dragViewX = viewX;
            dragViewZ = viewZ;
            return true;
        }
        return false;
    }

    private void setFromMouse(double mx) {
        Param p = dragging;
        double t = Mth.clamp((mx - leftX - 2) / (leftW - 6), 0.0, 1.0);
        double v = p.min + (p.max - p.min) * t;
        // Se "pega" al valor por defecto si estás cerca
        if (Math.abs(v - p.def) < (p.max - p.min) * 0.015) {
            v = p.def;
        }
        if (v != settings.get(p)) {
            settings = settings.with(p, v);
            presetIndex = findPreset(settings);
            markDirty(140L);
        }
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging != null) {
            setFromMouse(mx);
            return true;
        }
        if (draggingMap) {
            double guiPerBlock = mapS / span;
            viewX = dragViewX - (mx - dragStartX) / guiPerBlock;
            viewZ = dragViewZ - (my - dragStartY) / guiPerBlock;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging != null) {
            dragging = null;
            markDirty(0L);
            return true;
        }
        if (draggingMap) {
            draggingMap = false;
            if (Math.abs(mx - dragStartX) + Math.abs(my - dragStartY) > 1.0) {
                markDirty(0L);
            }
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= mapX && mx < mapX + mapS && my >= mapY && my < mapY + mapS) {
            // Zoom hacia el punto del ratón
            double guiPerBlock = mapS / span;
            double bx = viewX + (mx - mapX - mapS / 2.0) / guiPerBlock;
            double bz = viewZ + (my - mapY - mapS / 2.0) / guiPerBlock;
            double f = sy > 0 ? 0.8 : 1.25;
            span = Mth.clamp(span * f, 800.0, 80000.0);
            double g2 = mapS / span;
            viewX = bx - (mx - mapX - mapS / 2.0) / g2;
            viewZ = bz - (my - mapY - mapS / 2.0) / g2;
            markDirty(220L);
            return true;
        }
        if (mx < leftX + leftW + 10) {
            scroll = Mth.clamp(scroll - (int) Math.round(sy * ROW_H), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    // Para las pruebas: elegir pestaña
    public void setTab(Tab t) {
        tab = t;
        scroll = 0;
    }

    public void setView(double x, double z, double s) {
        viewX = x;
        viewZ = z;
        span = s;
        markDirty(0L);
    }
}
