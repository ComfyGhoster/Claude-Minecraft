package com.comfyghoster.comfystales.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;

import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Look;
import com.comfyghoster.comfystales.client.ui.MenuIcon;
import com.comfyghoster.comfystales.client.ui.TalesSkin;
import com.comfyghoster.comfystales.client.ui.TalesUi;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;

// PERSONALIZAR: cambiar la skin y lo que se ve de tu personaje, con el estilo de los menús de Tales (todo en texto, sin cajas).
// - a la izquierda, tus skins guardadas (con su carita), y traer más: de un archivo, arrastrándolo a la ventana o por el nombre de un jugador
// - en el centro, tu personaje de cuerpo entero: se gira arrastrándolo y la rueda lo acerca
// - a la derecha, qué se ve: los brazos, la ropa de la skin, cada pieza de la armadura y las capas de la skin
// Todo se prueba en el muñeco; "Ponérmela" lo guarda y lo ven los demás jugadores
public class PersonalizeScreen extends Screen implements TalesSkin.Skinned {
    private static final int ROW_H = 24;
    private static final long CONFIRM_MS = 3000L;

    private final Screen parent;
    private final long openedAt = Util.getMillis();
    // Lo que se está probando ("" = la skin de tu cuenta)
    private String chosen;
    private boolean clothes;
    private int hidden;
    private boolean changed;

    private EditBox search;
    private String typed = "";
    private boolean searching;
    private Component message;
    private int messageColor;
    private long messageAt;
    private long deleteArmedAt;

    private float yaw = -22.0f;
    private float yawSpeed;
    private float zoom = 1.0f;
    private float zoomTarget = 1.0f;
    private boolean dragging;
    private float scroll;
    private float scrollTarget;
    private long lastFrame;
    private String lastHot = "";

    // Dónde va cada cosa
    private int leftX, leftW, listTop, listBottom, rightX, rightW, centerX, bottom;

    // Lo que se puede pulsar en este fotograma
    private record Hit(String id, int x, int y, int w, int h, Runnable action) {
        boolean at(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Hit> hits = new ArrayList<>();

    public PersonalizeScreen(Screen parent) {
        super(Component.translatable("menu.comfystales.look_title"));
        this.parent = parent;
        this.chosen = SkinWardrobe.wornName();
        this.clothes = SkinWardrobe.clothes();
        this.hidden = SkinWardrobe.hidden();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("menu.comfystales.look_" + key, args);
    }

    // ================================================================================================================ Montarla
    @Override
    public void added() {
        super.added();
        SkinWardrobe.reload();
        if (selected() == null) {
            chosen = "";
        }
        preview();
    }

    @Override
    public void removed() {
        ClientLooks.setPreview(null);
        SkinWardrobe.release();
        super.removed();
    }

    @Override
    protected void init() {
        int margin = Math.max(18, Math.round(width * 0.055f));
        leftX = margin;
        leftW = Mth.clamp(Math.round(width * 0.27f), 120, 210);
        rightW = Mth.clamp(Math.round(width * 0.22f), 112, 180);
        rightX = width - margin - rightW;
        centerX = (leftX + leftW + rightX) / 2;
        bottom = height - TalesUi.barHeight(height) - 10;
        int header = headerY() + 12 + Math.round(8 * titleScale()) + 8 + 6;
        search = new EditBox(font, leftX + 14, header + 6, leftW - 20, 12, text("search"));
        search.setBordered(false);
        search.setMaxLength(16);
        search.setValue(typed);
        search.setResponder(value -> typed = value);
        search.setFilter(value -> value.matches("[A-Za-z0-9_]*"));
        addWidget(search);
        listTop = header + 26;
        listBottom = bottom - 32;
    }

    private int headerY() {
        return TalesUi.barHeight(height) + Math.round(height * 0.035f);
    }

    private float titleScale() {
        return Mth.clamp(height / 130.0f, 1.5f, 2.8f);
    }

    private SkinWardrobe.Skin selected() {
        return SkinWardrobe.skins().stream().filter(s -> s.name.equals(chosen)).findFirst().orElse(null);
    }

    private Look look() {
        SkinWardrobe.Skin skin = selected();
        return new Look(skin == null ? new byte[0] : skin.png, skin != null && skin.slim, clothes, hidden);
    }

    private void preview() {
        ClientLooks.setPreview(look());
    }

    private void touch() {
        changed = true;
        preview();
    }

    private void say(Component what, int color) {
        message = what;
        messageColor = color;
        messageAt = Util.getMillis();
    }

    // ================================================================================================================ Lo que hace
    private void choose(String name) {
        if (!name.equals(chosen)) {
            // (al probar la primera skin, con su ropa: es lo que se espera ver)
            if (chosen.isEmpty() && !name.isEmpty()) {
                clothes = true;
            }
            chosen = name;
            deleteArmedAt = 0L;
            touch();
        }
    }

    private void wear() {
        SkinWardrobe.wear(chosen, clothes, hidden);
        ClientLooks.wear(look());
        changed = false;
        say(text("worn"), TalesUi.accent());
    }

    private void add(String name, byte[] png, boolean slim) {
        try {
            choose(SkinWardrobe.add(name, png, slim));
            preview();
            say(text("added", chosen), TalesUi.accent());
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not save the skin", e);
            say(text("error_save"), TalesUi.RED);
        }
    }

    private void addFile(Path file) {
        try {
            byte[] png = SkinFiles.read(file);
            String name = file.getFileName().toString().replaceFirst("\\.[^.]*$", "");
            add(name, png, SkinFiles.looksSlim(Files.readAllBytes(file)));
        } catch (SkinFiles.BadSkin e) {
            say(text("error_" + e.getMessage()), TalesUi.RED);
        } catch (IOException e) {
            say(text("error_not_image"), TalesUi.RED);
        }
    }

    // La ventana de elegir archivo de Windows. Va en otro hilo: mientras está abierta, el juego sigue
    private void pickFile() {
        Util.ioPool().execute(() -> {
            String path;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer filter = stack.mallocPointer(1);
                filter.put(stack.UTF8("*.png")).flip();
                path = TinyFileDialogs.tinyfd_openFileDialog(text("pick").getString(), null, filter, "PNG", false);
            }
            if (path != null) {
                Minecraft.getInstance().execute(() -> {
                    if (Minecraft.getInstance().screen == this) {
                        addFile(Path.of(path));
                    }
                });
            }
        });
    }

    // Soltar archivos sobre la ventana del juego
    @Override
    public void onFilesDrop(List<Path> files) {
        files.stream().limit(20).forEach(this::addFile);
    }

    private void findPlayer() {
        String name = typed.strip();
        if (name.length() < 2 || searching) {
            return;
        }
        searching = true;
        say(text("searching", name), TalesUi.TEXT_DIM);
        SkinFiles.ofPlayer(name).whenComplete((found, error) -> Minecraft.getInstance().execute(() -> {
            searching = false;
            if (Minecraft.getInstance().screen != this) {
                return;
            }
            if (found != null) {
                search.setValue("");
                add(found.name(), found.skin(), found.slim());
                return;
            }
            Throwable cause = error;
            while (cause instanceof CompletionException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            say(text("error_" + (cause instanceof SkinFiles.BadSkin ? cause.getMessage() : "no_internet")), TalesUi.RED);
        }));
    }

    private void delete() {
        SkinWardrobe.Skin skin = selected();
        if (skin == null) {
            return;
        }
        // (hay que pulsarlo dos veces)
        if (Util.getMillis() - deleteArmedAt > CONFIRM_MS) {
            deleteArmedAt = Util.getMillis();
            return;
        }
        deleteArmedAt = 0L;
        boolean worn = skin.name.equals(SkinWardrobe.wornName());
        SkinWardrobe.remove(skin);
        chosen = "";
        touch();
        if (worn) {
            wear();
        }
        say(text("deleted"), TalesUi.TEXT_DIM);
    }

    // ================================================================================================================ Dibujarla
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // (todo va en render)
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        long now = Util.getMillis();
        float dt = lastFrame == 0L ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        float t = (now - openedAt) / 1000.0f;
        float in = TalesUi.smooth(t / 0.45f);
        int rgb = TalesUi.accent();
        // (el juego, desenfocado: que no se lea el HUD ni el chat de detrás)
        renderBlurredBackground(partialTick);
        g.fillGradient(0, 0, width, height, TalesUi.argb(0.55f * in, 0x000000), TalesUi.argb(0.72f * in, 0x000000));
        TalesUi.sideShade(g, width, height, 0.42f, Math.round(0xA8 * in));
        TalesUi.rightShade(g, rightX - Math.round(width * 0.08f), width, height, Math.round(0x88 * in));
        TalesUi.header(g, font, leftX, headerY(), text("top"), text("title"), null, titleScale(), in, rgb, leftW);

        drawCharacter(g, mouseX, mouseY, dt, in);
        drawSkins(g, mouseX, mouseY, dt, in, rgb);
        drawOptions(g, mouseX, mouseY, t, rgb);
        drawBottom(g, mouseX, mouseY, in, rgb);

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 900.0f);
        TalesUi.bars(g, width, height, t / 0.35f);
        g.pose().popPose();

        // El "tic" al pasar por encima de algo nuevo
        String hot = hits.stream().filter(h -> h.at(mouseX, mouseY)).map(Hit::id).findFirst().orElse("");
        if (!hot.isEmpty() && !hot.equals(lastHot)) {
            TalesUi.hover();
        }
        lastHot = hot;
    }

    private boolean hit(String id, int x, int y, int w, int h, int mouseX, int mouseY, Runnable action) {
        Hit hit = new Hit(id, x, y, w, h, action);
        hits.add(hit);
        return hit.at(mouseX, mouseY) && !dragging;
    }

    // ---- El personaje
    private void drawCharacter(GuiGraphics g, int mouseX, int mouseY, float dt, float alpha) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || alpha < 0.05f) {
            return;
        }
        if (!dragging) {
            yaw += yawSpeed * dt;
            yawSpeed *= (float) Math.exp(-3.5f * dt);
        }
        zoom = Mth.lerp(Math.min(1.0f, dt * 9.0f), zoom, zoomTarget);
        float top = TalesUi.barHeight(height) + 26;
        float feet = bottom - 34;
        float scale = (feet - top) / 2.15f;
        // (al acercarse, se centra en la cabeza y el pecho)
        float drawn = scale * zoom;
        float feetY = Mth.lerp((zoom - 1.0f) / 1.2f, feet, feet + scale * 1.35f);
        // El suelo: un claro de luz suave bajo los pies y motas que suben
        int rgb = TalesUi.accent();
        int rx = Math.round(drawn * 0.62f);
        int ry = Math.max(4, Math.round(drawn * 0.13f));
        for (int y = -ry; y <= ry; y++) {
            float k = (float) Math.sqrt(1.0 - y * y / (double) (ry * ry));
            int half = Math.round(rx * k);
            g.fill(centerX - half, Math.round(feetY) + y, centerX + half, Math.round(feetY) + y + 1, TalesUi.argb(0.05f + 0.10f * k * alpha, rgb));
        }
        float time = TalesUi.seconds();
        for (int i = 0; i < 14; i++) {
            float life = (time * (0.10f + i % 5 * 0.022f) + i * 0.37f) % 1.0f;
            float x = centerX + Mth.sin(i * 2.4f + time * 0.5f) * rx * (0.5f + i % 4 * 0.2f);
            float y = feetY - life * drawn * 1.7f;
            float a = Mth.sin(life * Mth.PI) * 0.6f * alpha;
            g.fill(Math.round(x), Math.round(y), Math.round(x) + 1 + i % 2, Math.round(y) + 1, TalesUi.argb(a, i % 3 == 0 ? TalesUi.GOLD : rgb));
        }
        float lookX = dragging ? 0.0f : Mth.clamp((mouseX - centerX) / (width * 0.4f), -1.0f, 1.0f);
        float lookY = dragging ? 0.0f : Mth.clamp((mouseY - (feetY - 1.6f * drawn)) / (height * 0.5f), -1.0f, 1.0f);
        // (de espaldas, la cabeza no sigue al ratón: miraría al revés)
        float facing = Math.max(0.0f, Mth.cos(yaw * Mth.DEG_TO_RAD));
        g.flush();
        g.enableScissor(leftX + leftW, TalesUi.barHeight(height), rightX, Math.round(bottom - 22));
        ClientLooks.withPreview(() -> PaperDoll.draw(g, player, centerX, feetY, drawn, yaw, -lookX * facing, lookY * facing));
        g.disableScissor();
        // (el nombre, arriba)
        Component name = player.getName();
        g.drawString(font, name, centerX - font.width(name) / 2, TalesUi.barHeight(height) + 9, TalesUi.argb(alpha * 0.9f, TalesUi.TEXT), true);
    }

    // ---- Tus skins
    private void drawSkins(GuiGraphics g, int mouseX, int mouseY, float dt, float alpha, int rgb) {
        // El buscador: una lupa, lo que se escribe y una línea
        int sy = search.getY();
        boolean focus = search.isFocused();
        glass(g, leftX + 1, sy, TalesUi.argb(alpha, focus ? 0xFFFFFF : TalesUi.TEXT_DIM));
        if (typed.isEmpty() && !focus) {
            g.drawString(font, fit(text("search"), leftW - 22), leftX + 14, sy, TalesUi.argb(alpha * 0.7f, TalesUi.TEXT_DIM), true);
        }
        search.render(g, mouseX, mouseY, 0.0f);
        TalesUi.fadeLine(g, leftX, sy + 11, leftW, alpha * (focus ? 1.0f : 0.45f), focus ? rgb : 0xFFFFFF);

        List<SkinWardrobe.Skin> skins = SkinWardrobe.skins();
        int content = (skins.size() + 1) * ROW_H;
        scrollTarget = Mth.clamp(scrollTarget, 0.0f, Math.max(0, content - (listBottom - listTop)));
        scroll = Mth.lerp(Math.min(1.0f, dt * 14.0f), scroll, scrollTarget);
        g.enableScissor(leftX - 14, listTop, leftX + leftW, listBottom);
        int y = listTop - Math.round(scroll);
        PlayerSkin own = accountSkin();
        row(g, "", text("account"), text("account_sub"), own.texture(), y, mouseX, mouseY, alpha, rgb);
        for (SkinWardrobe.Skin skin : skins) {
            y += ROW_H;
            if (y > listTop - ROW_H && y < listBottom) {
                row(g, skin.name, Component.literal(skin.name), text(skin.slim ? "arms_slim" : "arms_wide"), SkinWardrobe.texture(skin), y, mouseX, mouseY, alpha, rgb);
            }
        }
        g.disableScissor();
        if (content > listBottom - listTop) {
            int tall = listBottom - listTop;
            int knob = Math.max(10, tall * tall / content);
            int at = listTop + Math.round((tall - knob) * scroll / Math.max(1, content - tall));
            g.fill(leftX + leftW - 1, at, leftX + leftW, at + knob, TalesUi.argb(alpha * 0.6f, rgb));
        }
        // Traer una de un archivo
        int fy = bottom - 24;
        boolean hot = hit("file", leftX - 8, fy - 3, leftW, 13, mouseX, mouseY, this::pickFile);
        TalesUi.menuItem(g, font, text("import"), leftX, fy, 1.0f, hot, alpha, rgb, TalesUi.seconds());
        g.drawString(font, fit(text("drop"), leftW), leftX, fy + 13, TalesUi.argb(alpha * 0.55f, TalesUi.TEXT_DIM), true);
    }

    // La skin de tu cuenta (sin lo que lleves puesto de aquí)
    private static PlayerSkin accountSkin() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getSkinManager().getInsecureSkin(mc.getGameProfile());
    }

    private void row(GuiGraphics g, String id, Component name, Component sub, ResourceLocation texture, int y, int mouseX, int mouseY, float alpha, int rgb) {
        boolean on = id.equals(chosen);
        boolean inList = mouseY >= listTop && mouseY < listBottom;
        boolean over = hit("skin:" + id, leftX - 8, Math.max(listTop, y), leftW, Math.max(0, Math.min(ROW_H - 2, listBottom - y)), mouseX, mouseY, () -> choose(id)) && inList;
        int face = 16;
        int fx = leftX + (on ? 3 : over ? 2 : 0);
        if (texture != null) {
            // (la cara y, encima, la segunda capa de la cabeza)
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            float light = on || over ? 1.0f : 0.78f;
            g.setColor(light, light, light, alpha);
            g.blit(texture, fx, y + 2, face, face, 8, 8, 8, 8, 64, 64);
            g.blit(texture, fx, y + 2, face, face, 40, 8, 8, 8, 64, 64);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        int tx = fx + face + 6;
        boolean worn = id.equals(SkinWardrobe.wornName());
        g.drawString(font, fit(name, leftX + leftW - tx - 12), tx, y + 2, TalesUi.argb(alpha, on ? 0xFFFFFF : over ? TalesUi.TEXT : TalesUi.TEXT_DIM), true);
        Component small = worn ? text("wearing") : sub;
        g.pose().pushPose();
        g.pose().translate(tx, y + 12, 0.0f);
        g.pose().scale(0.8f, 0.8f, 1.0f);
        g.drawString(font, small, 0, 0, TalesUi.argb(alpha * (worn ? 0.95f : 0.65f), worn ? rgb : TalesUi.TEXT_DIM), true);
        g.pose().popPose();
        if (on) {
            TalesUi.fadeLine(g, leftX, y + 20, leftW - 14, alpha * 0.9f, rgb);
            TalesUi.arrow(g, leftX - 9 + Math.round((Mth.sin(TalesUi.seconds() * 5.0f) + 1.0f) * 1.2f), y + 10, true, TalesUi.argb(alpha, rgb));
        }
    }

    private static void glass(GuiGraphics g, int x, int y, int argb) {
        g.fill(x + 2, y, x + 5, y + 1, argb);
        g.fill(x + 2, y + 6, x + 5, y + 7, argb);
        g.fill(x, y + 2, x + 1, y + 5, argb);
        g.fill(x + 6, y + 2, x + 7, y + 5, argb);
        g.fill(x + 1, y + 1, x + 2, y + 2, argb);
        g.fill(x + 5, y + 1, x + 6, y + 2, argb);
        g.fill(x + 1, y + 5, x + 2, y + 6, argb);
        g.fill(x + 5, y + 5, x + 7, y + 7, argb);
        g.fill(x + 7, y + 7, x + 9, y + 9, argb);
    }

    // ---- Qué se ve
    private void drawOptions(GuiGraphics g, int mouseX, int mouseY, float t, int rgb) {
        LocalPlayer player = Minecraft.getInstance().player;
        int rows = 2 + 4 + PlayerModelPart.values().length;
        int top = TalesUi.barHeight(height) + 12;
        int free = bottom - 4 - top - 3 * 17;
        int rowH = Mth.clamp(free / rows, 10, 17);
        int y = top;
        int index = 0;
        SkinWardrobe.Skin skin = selected();
        y = section(g, "section_skin", y, t, rgb);
        y = option(g, "slim", text("slim"), null, skin != null ? skin.slim : accountSkin().model() == PlayerSkin.Model.SLIM, skin != null, y, rowH, index++, t, mouseX, mouseY, rgb, () -> {
            SkinWardrobe.setSlim(skin, !skin.slim);
            touch();
        });
        y = option(g, "clothes", text("clothes"), null, clothes || !TalesClientConfig.underwearBody(), TalesClientConfig.underwearBody(), y, rowH, index++, t, mouseX, mouseY, rgb, () -> {
            clothes = !clothes;
            touch();
        });
        y = section(g, "section_armor", y + 4, t, rgb);
        String[] pieces = { "helmet", "chest", "legs", "boots" };
        for (int i = 0; i < 4; i++) {
            int bit = 1 << i;
            ItemStack stack = player == null ? ItemStack.EMPTY : player.getInventory().armor.get(3 - i);
            y = option(g, pieces[i], text(pieces[i]), stack, (hidden & bit) == 0, true, y, rowH, index++, t, mouseX, mouseY, rgb, () -> {
                hidden ^= bit;
                touch();
            });
        }
        y = section(g, "section_layers", y + 4, t, rgb);
        var options = Minecraft.getInstance().options;
        for (PlayerModelPart part : PlayerModelPart.values()) {
            // (estas son las de Minecraft: se guardan y se cuentan a los demás solas)
            y = option(g, part.getId(), part.getName(), null, options.isModelPartEnabled(part), true, y, rowH, index++, t, mouseX, mouseY, rgb, () -> {
                options.toggleModelPart(part, !options.isModelPartEnabled(part));
                options.save();
            });
        }
    }

    private int section(GuiGraphics g, String key, int y, float t, int rgb) {
        float a = TalesUi.smooth((t - 0.15f) / 0.4f);
        g.drawString(font, text(key).copy().withStyle(s -> s.withBold(true)), rightX, y, TalesUi.argb(a, TalesUi.GOLD), true);
        TalesUi.fadeLine(g, rightX, y + 10, rightW, a * 0.5f, 0xFFFFFF);
        return y + 13;
    }

    // (la pastilla mide 8 menos que su caja: así queda un poco más baja que la fila y no se pega a la siguiente)
    private int option(GuiGraphics g, String id, Component label, ItemStack stack, boolean on, boolean active, int y, int rowH, int index, float t, int mouseX,
            int mouseY, int rgb, Runnable action) {
        float a = TalesUi.easeOut((t - 0.2f - index * 0.025f) / 0.3f);
        if (a <= 0.02f) {
            return y + rowH;
        }
        int x = rightX + Math.round((1.0f - a) * 12.0f);
        boolean hot = active && hit("option:" + id, rightX - 4, y, rightW + 8, rowH, mouseX, mouseY, action);
        int tx = x;
        if (stack != null) {
            // (la pieza que llevas, en pequeño; si no llevas, un puntito)
            if (!stack.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(x - 1, y + (rowH - 12) / 2.0f, 0.0f);
                g.pose().scale(0.75f, 0.75f, 1.0f);
                g.renderItem(stack, 0, 0);
                g.pose().popPose();
            } else {
                g.fill(x + 4, y + rowH / 2 - 1, x + 6, y + rowH / 2 + 1, TalesUi.argb(a * 0.5f, TalesUi.TEXT_DIM));
            }
            tx += 15;
        }
        int pillW = 20;
        int color = !active ? TalesUi.TEXT_OFF : hot ? 0xFFFFFF : on ? TalesUi.TEXT : TalesUi.TEXT_DIM;
        g.drawString(font, fit(label, rightX + rightW - pillW - 8 - tx), tx, y + (rowH - 8) / 2, TalesUi.argb(a, color), true);
        TalesUi.toggle(g, font, rightX + rightW - pillW - 4, y - 3, pillW + 4, rowH + 5, on, false, active, rgb, null);
        if (hot) {
            TalesUi.fadeLine(g, x, y + rowH - 1, rightW - pillW - 8, 0.8f, rgb);
        }
        return y + rowH;
    }

    // ---- Abajo: ponérsela, borrar y volver
    private void drawBottom(GuiGraphics g, int mouseX, int mouseY, float alpha, int rgb) {
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 600.0f);
        boolean worn = !changed && chosen.equals(SkinWardrobe.wornName());
        Component label = worn ? text("wearing") : text("wear");
        int w = font.width(label) + 60;
        int y = bottom - 16;
        boolean hot = !worn && hit("wear", centerX - w / 2, y, w, 18, mouseX, mouseY, this::wear);
        float icon = MenuIcon.size(16);
        int half = font.width(label) / 2;
        MenuIcon.PERSON.draw(g, centerX - half - icon - 4, y + 8, icon, hot, alpha * (worn ? 0.6f : 1.0f));
        g.drawString(font, label, centerX - half, y + 4, TalesUi.argb(alpha, worn ? rgb : hot ? 0xFFFFFF : TalesUi.TEXT), true);
        TalesUi.centerLine(g, centerX, y + 15, half + 8, alpha * (hot ? 1.0f : 0.4f), hot ? rgb : 0xFFFFFF);

        Component back = text("back");
        int bw = font.width(back);
        int bx = rightX + rightW - bw;
        boolean backHot = hit("back", bx - 14, y, bw + 18, 16, mouseX, mouseY, this::onClose);
        g.drawString(font, back, bx, y + 4, TalesUi.argb(alpha, backHot ? 0xFFFFFF : TalesUi.TEXT_DIM), true);
        if (backHot) {
            TalesUi.arrow(g, bx - 9, y + 8, false, TalesUi.argb(alpha, rgb));
            TalesUi.centerLine(g, bx + bw / 2, y + 15, bw / 2 + 5, 1.0f, rgb);
        }
        if (selected() != null) {
            boolean armed = Util.getMillis() - deleteArmedAt < CONFIRM_MS;
            Component remove = text(armed ? "delete_sure" : "delete");
            int rw = font.width(remove);
            boolean removeHot = hit("delete", rightX - 2, y, rw + 6, 16, mouseX, mouseY, this::delete);
            g.drawString(font, remove, rightX, y + 4, TalesUi.argb(alpha, armed ? TalesUi.RED : removeHot ? 0xFFFFFF : TalesUi.TEXT_DIM), true);
            if (removeHot) {
                TalesUi.fadeLine(g, rightX, y + 15, rw + 4, 1.0f, TalesUi.RED);
            }
        }
        // El aviso (guardada, no es una skin...), sobre el botón
        float age = (Util.getMillis() - messageAt) / 1000.0f;
        if (message != null && (age < 3.5f || searching)) {
            float a = alpha * (searching ? 1.0f : Mth.clamp((3.5f - age) / 0.6f, 0.0f, 1.0f));
            g.drawString(font, message, centerX - font.width(message) / 2, y - 11, TalesUi.argb(a, messageColor), true);
        }
        g.pose().popPose();
    }

    private Component fit(Component label, int room) {
        return TalesOptionsScreen.fit(font, label, room);
    }

    // ================================================================================================================ Ratón y teclado
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean inSearch = mouseX >= leftX && mouseX < leftX + leftW && mouseY >= search.getY() - 3 && mouseY < search.getY() + 12;
        setFocused(inSearch ? search : null);
        search.setFocused(inSearch);
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (Hit hit : List.copyOf(hits)) {
                if (hit.at(mouseX, mouseY)) {
                    TalesUi.click();
                    hit.action().run();
                    return true;
                }
            }
            if (!inSearch && mouseX > leftX + leftW && mouseX < rightX - 6) {
                dragging = true;
                yawSpeed = 0.0f;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            yaw += (float) dragX * 1.3f;
            // (al soltarlo sigue girando un poco)
            yawSpeed = (float) Mth.clamp(dragX * 45.0, -420.0, 420.0);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < leftX + leftW) {
            scrollTarget -= (float) scrollY * ROW_H;
        } else {
            zoomTarget = Mth.clamp(zoomTarget + (float) scrollY * 0.15f, 1.0f, 2.2f);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (search.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            findPlayer();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    // Para las pruebas
    void devChoose(Path file) {
        addFile(file);
    }

    void devPress(String id) {
        hits.stream().filter(h -> h.id().equals(id)).findFirst().ifPresent(h -> h.action().run());
    }

    String devState() {
        return "elegida=" + chosen + " ropa=" + clothes + " oculta=" + hidden + " skins=" + SkinWardrobe.skins().size() + " aviso="
                + (message == null ? "-" : message.getString());
    }
}
