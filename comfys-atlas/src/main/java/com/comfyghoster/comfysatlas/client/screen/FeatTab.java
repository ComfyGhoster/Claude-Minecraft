package com.comfyghoster.comfysatlas.client.screen;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.client.ClientFeats;
import com.comfyghoster.comfysatlas.feat.Feat;

import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

// LA SECCIÓN DE LOGROS, los de Minecraft y los de otros mods, con el estilo del libro:
//  - página IZQUIERDA: las categorías (Minecraft, Nether, El End, Aventura, Agricultura...), lo que llevas de la elegida y su lista, en el orden en que
//    salen unos de otros. Se puede ver todo, lo pendiente o lo conseguido
//  - página DERECHA: el logro elegido, con su medalla (de madera si falta, de latón si lo tienes; cuadrada, redonda o de estrella según lo difícil que sea) y
//    CÓMO CONSEGUIRLO, explicado de verdad (los textos comfysatlas.howto.*); si son muchas cosas, cuáles te faltan
public class FeatTab implements AtlasScreen.Tab {
    private static final int ROW = 17;
    private static final int CATEGORY = 24;
    private static final Pattern TRIM = Pattern.compile("([a-z_]+)_armor_trim");

    private static final List<String> ORDER = List.of("minecraft:story/root", "minecraft:nether/root", "minecraft:end/root", "minecraft:adventure/root",
            "minecraft:husbandry/root");

    private enum Filter {
        ALL, PENDING, DONE
    }

    private static ResourceLocation category;
    private static ResourceLocation selected;
    private static Filter filter = Filter.ALL;
    private static int firstCategory;

    private final AtlasScreen screen;
    private final ClientFeats feats = new ClientFeats();
    private final List<Feat> categories = new ArrayList<>();
    private final List<Feat> rows = new ArrayList<>();
    private boolean open;
    private int builtVersion = -1;
    private Filter builtFilter;
    private ResourceLocation builtCategory;
    private int doneHere, totalHere, doneAll, totalAll;
    private int scroll;
    private int detailScroll;
    private int detailHeight;
    @Nullable
    private ResourceLocation detailFor;
    // Dónde quedó "Antes: ..." en la página derecha
    private int parentY = Integer.MIN_VALUE;

    public FeatTab(AtlasScreen screen) {
        this.screen = screen;
    }

    @Override
    public Component name() {
        return Component.translatable("comfysatlas.tab.feats");
    }

    @Override
    public int color() {
        return 0xB9812A;
    }

    private boolean current() {
        return screen.tabs.get(screen.currentTab()) == this;
    }

    @Override
    public void tick() {
        if (current() && !open) {
            open = true;
            feats.open();
        }
        feats.tick();
    }

    @Override
    public void removed() {
        if (open) {
            open = false;
            feats.close();
        }
    }

    private int listTop() {
        return screen.pageY + 86;
    }

    private int listBottom() {
        return screen.pageY + screen.pageH - 8;
    }

    private void rebuild() {
        if (builtVersion == ClientFeats.version && builtFilter == filter && category != null && category.equals(builtCategory)) {
            return;
        }
        categories.clear();
        rows.clear();
        doneHere = totalHere = doneAll = totalAll = 0;
        for (Feat feat : feats.all()) {
            if (feat.parent().isEmpty()) {
                categories.add(feat);
            }
        }
        // (las de Minecraft primero y en su orden; las de otros mods, detrás)
        categories.sort(Comparator.comparingInt(c -> {
            int i = ORDER.indexOf(c.id().toString());
            return i < 0 ? ORDER.size() : i;
        }));
        if (categories.stream().noneMatch(c -> c.id().equals(category))) {
            category = categories.isEmpty() ? null : categories.getFirst().id();
        }
        for (Feat feat : feats.all()) {
            boolean done = feats.done(feat);
            totalAll++;
            doneAll += done ? 1 : 0;
            if (!feat.category().equals(category)) {
                continue;
            }
            totalHere++;
            doneHere += done ? 1 : 0;
            if (filter == Filter.ALL || (filter == Filter.DONE) == done) {
                rows.add(feat);
            }
        }
        if (rows.stream().noneMatch(r -> r.id().equals(selected))) {
            selected = rows.isEmpty() ? null : rows.getFirst().id();
        }
        builtVersion = ClientFeats.version;
        builtFilter = filter;
        builtCategory = category;
        clampScroll();
    }

    private void clampScroll() {
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() * ROW - (listBottom() - listTop())));
        firstCategory = Mth.clamp(firstCategory, 0, Math.max(0, categories.size() - categoriesShown()));
    }

    private int categoriesShown() {
        return Math.max(1, (screen.pageW - 40) / CATEGORY);
    }

    private int categoryX(int i) {
        int shown = Math.min(categories.size(), categoriesShown());
        return screen.leftX + (screen.pageW - shown * CATEGORY) / 2 + (i - firstCategory) * CATEGORY;
    }

    // ---------- dibujo ----------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        rebuild();
        Font font = Minecraft.getInstance().font;
        int x = screen.leftX, w = screen.pageW, top = screen.pageY;
        BookArt.sketch(g, x, top, w, screen.pageH, true);
        BookArt.sketch(g, screen.rightX, top, w, screen.pageH, false);
        screen.renderFoliage(g);
        Component title = Component.translatable("comfysatlas.feats.title");
        g.drawString(font, title, x + w / 2 - font.width(title) / 2, top + 9, BookArt.INK, false);
        BookArt.flourish(g, x + w / 2, top + 19, Math.min(96, w - 60));
        Component tip = renderCategories(g, mouseX, mouseY);
        renderList(g, font, mouseX, mouseY);
        Component detailTip = renderDetail(g, font, mouseX, mouseY);
        tip = tip != null ? tip : detailTip;
        if (tip != null) {
            g.renderTooltip(font, font.split(tip, 190), mouseX, mouseY);
        }
    }

    @Nullable
    private Component renderCategories(GuiGraphics g, int mouseX, int mouseY) {
        Component tip = null;
        int y = screen.pageY + 31;
        int last = Math.min(categories.size(), firstCategory + categoriesShown());
        for (int i = firstCategory; i < last; i++) {
            Feat c = categories.get(i);
            int x = categoryX(i);
            boolean on = c.id().equals(category);
            boolean hover = mouseX >= x && mouseX < x + 22 && mouseY >= y - 2 && mouseY < y + 22;
            int lift = on ? 2 : hover ? 1 : 0;
            BookArt.frame(g, x, y - lift);
            if (!on && !hover) {
                AtlasScreen.tint(g, 0.82f, 0.78f, 0.72f, 1.0f);
            }
            g.renderItem(c.display().getIcon(), x + 3, y + 3 - lift);
            AtlasScreen.tint(g, 1, 1, 1, 1);
            if (on) {
                // (la elegida: subrayada a tinta roja)
                ScrollBar.pill(g, x + 3, y + 22, x + 19, y + 25, BookArt.INK_RED);
            }
            if (hover) {
                tip = c.display().getTitle().copy().append(CommonComponents.NEW_LINE)
                        .append(c.display().getDescription().copy().withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
        if (firstCategory > 0) {
            BookArt.icon(g, categoryX(firstCategory) - 10, y + 7, 27, 0, 7, 7);
        }
        if (last < categories.size()) {
            BookArt.icon(g, categoryX(last) + 2, y + 7, 27, 0, 7, 7);
        }
        return tip;
    }

    private void renderList(GuiGraphics g, Font font, int mouseX, int mouseY) {
        int x = screen.leftX + 14, w = screen.pageW - 26, top = screen.pageY;
        Feat here = categories.stream().filter(c -> c.id().equals(category)).findFirst().orElse(null);
        if (here == null) {
            BookArt.wrapped(g, font, Component.translatable("comfysatlas.feats.none"), x, top + 62, w, BookArt.INK_FADED, 10);
            return;
        }
        // La categoría, lo que llevas de ella y una barra
        String count = doneHere + "/" + totalHere;
        g.drawString(font, font.plainSubstrByWidth(here.display().getTitle().getString(), w - font.width(count) - 8), x, top + 58, BookArt.INK_RED, false);
        g.drawString(font, count, x + w - font.width(count), top + 58, BookArt.INK_SOFT, false);
        bar(g, x, top + 68, w, totalHere == 0 ? 0.0f : doneHere / (float) totalHere);
        // Todos / Pendientes / Conseguidos
        int fx = x;
        for (Filter f : Filter.values()) {
            Component label = filterName(f);
            BookArt.filter(g, font, label, fx, top + 75, f == filter, mouseX, mouseY);
            fx += font.width(label) + 9;
        }
        int lt = listTop(), lb = listBottom();
        AtlasScreen.clip(g, screen.leftX, lt, screen.leftX + screen.pageW, lb);
        int y = lt - scroll;
        if (rows.isEmpty()) {
            BookArt.wrapped(g, font, Component.translatable(filter == Filter.DONE ? "comfysatlas.feats.none_done" : "comfysatlas.feats.none_pending"), x, lt + 6, w,
                    BookArt.INK_FADED, 10);
        }
        for (Feat feat : rows) {
            if (y + ROW >= lt && y < lb) {
                row(g, font, feat, x - 4, y, w + 4, mouseY >= lt && mouseY < lb && mouseX >= x - 4 && mouseX < x + w && mouseY >= y && mouseY < y + ROW);
            }
            y += ROW;
        }
        g.disableScissor();
        int total = rows.size() * ROW, view = lb - lt;
        if (total > view) {
            ScrollBar.draw(g, screen.leftX + screen.pageW - 9, ScrollBar.WIDTH, lt, lb, view / (double) total, scroll / (double) Math.max(1, total - view), 0x303B2A1A,
                    0xC05B4028);
        }
    }

    private void row(GuiGraphics g, Font font, Feat feat, int x, int y, int w, boolean hover) {
        boolean done = feats.done(feat);
        boolean chosen = feat.id().equals(selected);
        if (chosen) {
            ScrollBar.pill(g, x, y, x + w, y + ROW, 0x283B2A1A);
            g.fill(x, y + 1, x + 2, y + ROW - 1, BookArt.INK_RED);
        } else if (hover) {
            ScrollBar.pill(g, x, y, x + w, y + ROW, 0x143B2A1A);
        }
        // (cada logro, un poco más adentro que aquel del que sale)
        int in = filter == Filter.ALL ? Math.min(feat.depth(), 5) * 4 : 0;
        if (in > 0) {
            g.fill(x + in, y + 3, x + in + 1, y + ROW / 2 + 1, 0x503B2A1A);
            g.fill(x + in, y + ROW / 2, x + in + 3, y + ROW / 2 + 1, 0x503B2A1A);
        }
        int ix = x + 4 + in;
        medal(g, font, feat, ix, y, 16);
        String right = done ? "" : feat.steps().isEmpty() ? "" : feats.steps(feat) + "/" + feat.steps().size();
        int room = x + w - 6 - (done ? 11 : right.isEmpty() ? 0 : font.width(right) + 4) - (ix + 20);
        String name = feats.secret(feat) ? "???" : feat.display().getTitle().getString();
        if (font.width(name) > room) {
            name = font.plainSubstrByWidth(name, room - 6) + "…";
        }
        g.drawString(font, name, ix + 20, y + 5, done || chosen ? BookArt.INK : BookArt.INK_SOFT, false);
        if (done) {
            BookArt.icon(g, x + w - 15, y + 4, 9, 0, 9, 9);
        } else if (!right.isEmpty()) {
            g.drawString(font, right, x + w - 6 - font.width(right), y + 5, BookArt.INK_FADED, false);
        }
    }

    // La medalla con su objeto dentro (o una interrogación, si es secreto)
    private void medal(GuiGraphics g, Font font, Feat feat, int x, int y, int size) {
        AdvancementType type = feat.display().getType();
        BookArt.medal(g, x, y, size, type == AdvancementType.CHALLENGE ? 2 : type == AdvancementType.GOAL ? 1 : 0, feats.done(feat));
        if (feats.secret(feat)) {
            g.drawString(font, "?", x + size / 2 - 2, y + size / 2 - 3, BookArt.INK_SOFT, false);
            return;
        }
        float k = size == 16 ? 0.5625f : 1.0f;
        g.pose().pushPose();
        g.pose().translate(x + size / 2.0f - 8 * k, y + size / 2.0f - 8 * k, 0);
        g.pose().scale(k, k, 1);
        g.renderItem(feat.display().getIcon(), 0, 0);
        g.pose().popPose();
    }

    // Una barra a tinta: lo hecho, en verde hoja
    private static void bar(GuiGraphics g, int x, int y, int w, float part) {
        ScrollBar.pill(g, x, y, x + w, y + 4, 0x403B2A1A);
        int fill = Math.round(w * Mth.clamp(part, 0.0f, 1.0f));
        if (fill >= 3) {
            ScrollBar.pill(g, x, y, x + fill, y + 4, 0xFF5B8A35);
            g.fill(x + 1, y + 1, x + fill - 1, y + 2, 0xFF86B04E);
        }
    }

    private static Component filterName(Filter f) {
        return Component.translatable("comfysatlas.feats." + f.name().toLowerCase(Locale.ROOT));
    }

    @Nullable
    private Component renderDetail(GuiGraphics g, Font font, int mouseX, int mouseY) {
        parentY = Integer.MIN_VALUE;
        int x = screen.rightX + 14, w = screen.pageW - 26, top = screen.pageY + 10, bottom = screen.pageY + screen.pageH - 6;
        Feat feat = find(selected);
        if (feat == null) {
            return null;
        }
        if (!feat.id().equals(detailFor)) {
            // (al abrir la sección, el elegido, a la vista en la lista)
            if (detailFor == null) {
                show(feat.id());
            }
            detailFor = feat.id();
            detailScroll = 0;
        }
        boolean done = feats.done(feat);
        boolean secret = feats.secret(feat);
        AtlasScreen.clip(g, screen.rightX + 4, screen.pageY + 2, screen.rightX + screen.pageW - 2, bottom);
        int y = top - detailScroll;
        // La medalla, el nombre y qué es
        medal(g, font, feat, x, y, 30);
        int tx = x + 36;
        int tw = w - 36 - (done ? 28 : 0);
        int ty = y + 2;
        ty += BookArt.wrapped(g, font, secret ? Component.literal("???") : feat.display().getTitle(), tx, ty, tw, BookArt.INK, 10);
        Component kind = Component.translatable("comfysatlas.feats.type." + feat.display().getType().getSerializedName());
        ty += BookArt.wrapped(g, font, kind, tx, ty + 1, tw, BookArt.INK_FADED, 10);
        if (done) {
            BookArt.seal(g, x + w - 26, y);
        }
        y = Math.max(y + 34, ty + 4);
        BookArt.flourish(g, x + w / 2, y, Math.min(96, w));
        y += 11;
        // Cómo conseguirlo
        y = heading(g, font, Component.translatable("comfysatlas.feats.how"), x, y, w);
        if (secret) {
            y += BookArt.wrapped(g, font, Component.translatable("comfysatlas.feats.secret"), x, y, w, BookArt.INK_SOFT, 10) + 4;
        } else {
            String how = "comfysatlas.howto." + feat.id().getNamespace() + "." + feat.id().getPath().replace('/', '.');
            boolean explained = I18n.exists(how);
            y += BookArt.wrapped(g, font, explained ? Component.translatable(how) : feat.display().getDescription(), x, y, w, BookArt.INK, 10) + 4;
            if (explained) {
                // (y lo que dice Minecraft, que a veces es una adivinanza)
                y += BookArt.wrapped(g, font, Component.literal("«" + feat.display().getDescription().getString() + "»"), x + 6, y, w - 12, BookArt.INK_FADED, 10) + 4;
            }
            if (!feat.steps().isEmpty()) {
                y = steps(g, font, feat, x, y + 2, w, done);
            }
        }
        if (done) {
            AdvancementProgress progress = feats.progress(feat);
            Instant when = progress == null ? null : progress.getFirstProgressDate();
            if (when != null) {
                String date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Minecraft.getInstance().getLocale()).format(when.atZone(ZoneId.systemDefault()));
                y += BookArt.wrapped(g, font, Component.translatable("comfysatlas.feats.date", date), x, y + 2, w, BookArt.INK_RED, 10) + 4;
            }
        }
        // De cuál sale: se pulsa para ir a él
        Component tip = null;
        Feat parent = find(feat.parent().orElse(null));
        if (parent != null && !done && !feats.done(parent)) {
            Component before = Component.translatable("comfysatlas.feats.before", feats.secret(parent) ? Component.literal("???") : parent.display().getTitle());
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y + 1 && mouseY < y + 12 && mouseY < bottom;
            g.drawString(font, font.plainSubstrByWidth(before.getString(), w), x, y + 2, hover ? BookArt.INK_RED : BookArt.INK_SOFT, false);
            parentY = y + 1;
            y += 14;
            if (hover) {
                tip = Component.translatable("comfysatlas.feats.before.tip");
            }
        }
        g.disableScissor();
        detailHeight = y + detailScroll - top + 4;
        if (detailHeight > bottom - top && detailScroll < detailHeight - (bottom - top)) {
            BookArt.icon(g, screen.rightX + screen.pageW / 2 - 3, bottom - 8, 34, 0, 7, 7);
        }
        return tip;
    }

    private static int heading(GuiGraphics g, Font font, Component text, int x, int y, int w) {
        g.drawString(font, text, x, y, BookArt.INK_RED, false);
        g.fill(x, y + 10, x + w, y + 11, 0x603B2A1A);
        return y + 15;
    }

    // Lo que falta de una lista larga (biomas, monstruos, comidas...)
    private int steps(GuiGraphics g, Font font, Feat feat, int x, int y, int w, boolean done) {
        int have = done ? feat.steps().size() : feats.steps(feat);
        String count = have + "/" + feat.steps().size();
        g.drawString(font, Component.translatable(done ? "comfysatlas.feats.progress" : "comfysatlas.feats.missing"), x, y, BookArt.INK_RED, false);
        g.drawString(font, count, x + w - font.width(count), y, BookArt.INK_SOFT, false);
        bar(g, x, y + 10, w, have / (float) feat.steps().size());
        y += 18;
        if (!done) {
            List<String> names = new ArrayList<>();
            for (String step : feat.steps()) {
                if (!feats.stepDone(feat, step)) {
                    names.add(stepName(step));
                }
            }
            names.sort(String.CASE_INSENSITIVE_ORDER);
            y += BookArt.wrapped(g, font, Component.literal(String.join(", ", names)), x, y, w, BookArt.INK_SOFT, 10) + 4;
        }
        return y;
    }

    // El nombre de una de esas cosas en el idioma del jugador: el logro solo dice "minecraft:plains", "apple"...
    private static String stepName(String step) {
        Matcher trim = TRIM.matcher(step);
        if (trim.find() && I18n.exists("trim_pattern.minecraft." + trim.group(1))) {
            return I18n.get("trim_pattern.minecraft." + trim.group(1));
        }
        ResourceLocation id = ResourceLocation.tryParse(step);
        if (id == null) {
            return step.replace('_', ' ');
        }
        String path = id.getPath().replace('/', '.');
        for (String kind : new String[] { "comfysatlas.variant", "biome", "entity", "item", "block", "effect" }) {
            String key = kind + "." + id.getNamespace() + "." + path;
            if (I18n.exists(key)) {
                return I18n.get(key);
            }
        }
        return path.replace('_', ' ').replace('.', ' ');
    }

    @Nullable
    private Feat find(@Nullable ResourceLocation id) {
        if (id != null) {
            for (Feat feat : feats.all()) {
                if (feat.id().equals(id)) {
                    return feat;
                }
            }
        }
        return null;
    }

    // ---------- entrada ----------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int y = screen.pageY + 31;
        if (my >= y - 2 && my < y + 24) {
            int last = Math.min(categories.size(), firstCategory + categoriesShown());
            for (int i = firstCategory; i < last; i++) {
                if (mx >= categoryX(i) && mx < categoryX(i) + 22) {
                    if (!categories.get(i).id().equals(category)) {
                        category = categories.get(i).id();
                        selected = null;
                        scroll = 0;
                        screen.play(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.7f);
                    }
                    return true;
                }
            }
        }
        Font font = Minecraft.getInstance().font;
        int fx = screen.leftX + 14, fy = screen.pageY + 75;
        if (my >= fy - 1 && my < fy + 10) {
            for (Filter f : Filter.values()) {
                int fw = font.width(filterName(f));
                if (mx >= fx && mx < fx + fw) {
                    if (f != filter) {
                        filter = f;
                        scroll = 0;
                        screen.play(SoundEvents.BOOK_PAGE_TURN, 1.3f, 0.5f);
                    }
                    return true;
                }
                fx += fw + 9;
            }
        }
        if (mx >= screen.leftX + 10 && mx < screen.leftX + screen.pageW - 10 && my >= listTop() && my < listBottom()) {
            int i = (int) ((my - listTop() + scroll) / ROW);
            if (i >= 0 && i < rows.size()) {
                select(rows.get(i).id());
                return true;
            }
        }
        Feat feat = find(selected);
        if (feat != null && my >= parentY && my < parentY + 11 && mx >= screen.rightX + 14 && mx < screen.rightX + screen.pageW - 12) {
            Optional<ResourceLocation> parent = feat.parent();
            if (parent.isPresent()) {
                filter = Filter.ALL;
                select(parent.get());
                rebuild();
                show(selected);
                return true;
            }
        }
        return false;
    }

    // Mueve la lista hasta que se vea ese logro
    private void show(ResourceLocation id) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).id().equals(id)) {
                scroll = (i - 2) * ROW;
                clampScroll();
            }
        }
    }

    private void select(ResourceLocation id) {
        if (!id.equals(selected)) {
            selected = id;
            screen.play(SoundEvents.BOOK_PAGE_TURN, 1.3f, 0.6f);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        if (x >= screen.leftX && x < screen.leftX + screen.pageW) {
            if (y >= listTop()) {
                scroll -= (int) (amount * ROW * 2);
            } else {
                firstCategory -= (int) Math.signum(amount);
            }
            clampScroll();
            return true;
        }
        if (x >= screen.rightX && x < screen.rightX + screen.pageW) {
            detailScroll = Mth.clamp(detailScroll - (int) (amount * 14), 0, Math.max(0, detailHeight - (screen.pageH - 16)));
            return true;
        }
        return false;
    }

    // (para las pruebas)
    public static void devSelect(String categoryId, String id) {
        category = ResourceLocation.parse(categoryId);
        selected = ResourceLocation.parse(id);
        filter = Filter.ALL;
    }
}
