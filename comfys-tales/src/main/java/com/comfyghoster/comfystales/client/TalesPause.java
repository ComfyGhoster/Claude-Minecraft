package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.ui.MenuIcon;
import com.comfyghoster.comfystales.client.ui.ModLookup;
import com.comfyghoster.comfystales.client.ui.TalesUi;
import com.comfyghoster.comfystales.mixin.ButtonAccessor;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// El menú de PAUSA de Comfy's Tales, con el estilo del menú principal: el título a la izquierda y las opciones en texto debajo.
//
// COMPATIBILIDAD: la pantalla de pausa NO se sustituye. Minecraft la monta como siempre y los demás mods meten en ella sus botones
// (Essential, los de mapas, los de capturas...). Justo al final (prioridad más baja) Tales recoge TODOS los botones:
// - los de Minecraft se esconden y en su lugar van los nuestros, que al pulsarlos llaman al botón original (así "Guardar y salir",
//   "Abrir en LAN"... hacen exactamente lo de siempre, incluido lo que otros mods les hayan añadido)
// - los de otros mods (con icono, con foto o con nombre) se quitan de encima del menú y pasan a "Más opciones", cada uno con un
//   nombre que se entiende (su texto, o su ayuda, o el nombre del mod) y su icono original en pequeño
// - los de ESSENTIAL son especiales (Essential dibuja sus botones y la figura del personaje aparte, en su propia capa): se dejan
//   en la pantalla pero escondidos, para que Essential aparte lo suyo; sus funciones también pasan a "Más opciones" (EssentialCompat)
// Si algo falla, el menú de Minecraft se queda tal cual.
public final class TalesPause {
    // Los textos de los botones de la pausa de Minecraft (y el de Mods de NeoForge)
    private static final Set<String> VANILLA = Set.of("menu.returnToGame", "gui.advancements", "gui.stats", "menu.sendFeedback",
            "menu.reportBugs", "menu.feedback", "menu.server_links", "menu.options", "menu.shareToLan", "menu.playerReporting",
            "fml.menu.mods", "menu.returnToMenu", "menu.disconnect");

    // El orden y el texto de nuestras opciones: clave del botón de Minecraft -> clave de nuestro texto
    private static final Map<String, String> ORDER = new LinkedHashMap<>();

    static {
        ORDER.put("menu.returnToGame", "pause_return");
        ORDER.put("menu.options", "pause_options");
        ORDER.put("#more", "pause_more");
        ORDER.put("gui.advancements", "pause_advancements");
        ORDER.put("gui.stats", "pause_stats");
        ORDER.put("menu.shareToLan", "pause_lan");
        ORDER.put("menu.playerReporting", "pause_social");
        ORDER.put("#gallery", "opt_gallery");
        ORDER.put("fml.menu.mods", "pause_mods");
        ORDER.put("menu.feedback", "pause_feedback");
        ORDER.put("menu.sendFeedback", "pause_feedback");
        ORDER.put("menu.server_links", "pause_links");
        ORDER.put("menu.returnToMenu", "pause_quit");
        ORDER.put("menu.disconnect", "pause_disconnect");
    }

    // Lo que se recogió en la pausa abierta ahora mismo
    private static PauseScreen current;
    private static final List<AbstractWidget> modWidgets = new ArrayList<>();
    private static final List<MenuButton> ours = new ArrayList<>();
    private static long openedAt;
    private static PauseScreen animated;
    // Tu personaje a la derecha, con su botón "Personalizar"
    private static PersonalizeButton personalize;
    // El "Está sonando" de Comfy's Melodies (arriba a la derecha), si está instalado
    private static NowPlayingButton nowPlaying;

    private TalesPause() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof PauseScreen pause) || !TalesClientConfig.storyMenu()) {
            return;
        }
        try {
            rebuild(pause, event);
        } catch (RuntimeException e) {
            ComfysTales.LOGGER.warn("Could not restyle the pause menu; leaving Minecraft's", e);
            current = null;
        }
    }

    private static void rebuild(PauseScreen pause, ScreenEvent.Init.Post event) {
        Map<String, AbstractButton> vanilla = new LinkedHashMap<>();
        List<AbstractWidget> fromMods = new ArrayList<>();
        List<GuiEventListener> remove = new ArrayList<>();
        List<AbstractWidget> essential = new ArrayList<>();
        for (GuiEventListener child : pause.children()) {
            if (child instanceof StringWidget text) {
                // El título "Menú del juego" de Minecraft: lo sustituye el nuestro
                if (text.getMessage().getString().equals(pause.getTitle().getString())) {
                    remove.add(text);
                }
                continue;
            }
            if (!(child instanceof AbstractWidget widget)) {
                continue;
            }
            // Essential: sus representantes se quedan en la pantalla, escondidos (ver EssentialCompat). Los que tienen una función
            // (Host, Social...) van a "Más opciones", uno por nombre (hay dos de vestuario)
            if (EssentialCompat.isProxy(widget)) {
                essential.add(widget);
                continue;
            }
            String key = keyOf(widget.getMessage());
            if (widget.getClass() == Button.class && key != null && VANILLA.contains(key) && widget instanceof AbstractButton button) {
                vanilla.putIfAbsent(key, button);
                remove.add(widget);
            } else if (widget.visible) {
                fromMods.add(widget);
                remove.add(widget);
            }
        }
        // Sin botones de Minecraft (la pausa sin menú de F3 + Esc): no se toca nada
        if (vanilla.isEmpty()) {
            current = null;
            return;
        }
        for (GuiEventListener listener : remove) {
            event.removeListener(listener);
        }
        Set<String> essentialSeen = new java.util.HashSet<>();
        for (AbstractWidget widget : essential) {
            EssentialCompat.hide(widget);
            if (EssentialCompat.isAction(widget) && essentialSeen.add(EssentialCompat.labelId(widget))) {
                fromMods.add(widget);
            }
        }
        current = pause;
        modWidgets.clear();
        modWidgets.addAll(fromMods);
        ours.clear();
        // La animación de entrada, solo al abrir una pausa nueva (no al volver a ella desde los ajustes)
        if (animated != pause) {
            animated = pause;
            openedAt = Util.getMillis();
        }

        for (Map.Entry<String, String> entry : ORDER.entrySet()) {
            String key = entry.getKey();
            Component label = Component.translatable("menu.comfystales." + entry.getValue());
            MenuIcon icon = MenuIcon.of(entry.getValue());
            if (key.equals("#gallery")) {
                ours.add(new MenuButton(label, icon, () -> Minecraft.getInstance().setScreen(new com.comfyghoster.comfystales.client.gallery.GalleryScreen(pause)), -1));
                continue;
            }
            if (key.equals("#more")) {
                ours.add(new MenuButton(label, icon, () -> Minecraft.getInstance().setScreen(
                        new TalesOptionsScreen(pause, TalesOptionsScreen.Category.MORE, List.copyOf(modWidgets))), modWidgets.size()));
                continue;
            }
            AbstractButton original = vanilla.remove(key);
            if (original == null) {
                continue;
            }
            // "Comentarios" y "Enviar comentarios" son el mismo hueco: solo uno
            if (key.equals("menu.sendFeedback")) {
                vanilla.remove("menu.reportBugs");
            }
            MenuButton button = new MenuButton(label, icon, original::onPress, -1);
            button.active = original.active;
            ours.add(button);
        }
        // Cualquier botón de Minecraft que no estuviera en la lista, con su texto de siempre
        for (AbstractButton original : vanilla.values()) {
            MenuButton button = new MenuButton(original.getMessage(), null, original::onPress, -1);
            button.active = original.active;
            ours.add(Math.max(0, ours.size() - 1), button);
        }
        layout(pause);
        for (MenuButton button : ours) {
            event.addListener(button);
        }
        personalize = null;
        if (Minecraft.getInstance().player != null) {
            personalize = new PersonalizeButton(pause);
            personalize.place(pause);
            event.addListener(personalize);
        }
        nowPlaying = null;
        if (MelodiesBridge.available()) {
            nowPlaying = new NowPlayingButton(pause, MelodiesBridge.silencePhrase());
            nowPlaying.place(pause);
            event.addListener(nowPlaying);
        }
    }

    private static void layout(Screen screen) {
        int h = screen.height;
        float scale = textScale(h);
        int x = Math.max(22, Math.round(screen.width * 0.075f));
        int top = headerBottom(h) + 8;
        int bottom = h - TalesUi.barHeight(h) - Math.max(10, Math.round(h * 0.05f));
        int itemH = Mth.clamp((bottom - top) / Math.max(1, ours.size()), 12, Math.round(17 * scale));
        // Entre "Más opciones" y lo siguiente (y antes de salir) queda un pequeño hueco
        int y = top;
        for (int i = 0; i < ours.size(); i++) {
            MenuButton button = ours.get(i);
            if (i == ours.size() - 1) {
                y += itemH / 3;
            }
            button.setX(x - 10);
            button.setY(y - 2);
            button.setWidth(Math.round(screen.width * 0.30f));
            button.setHeight(itemH);
            button.scale = scale;
            button.index = i;
            y += itemH;
        }
    }

    private static float textScale(int h) {
        return Mth.clamp(h / 255.0f, 1.0f, 1.45f);
    }

    private static int headerY(int h) {
        return TalesUi.barHeight(h) + Math.round(h * 0.09f);
    }

    private static float titleScale(int h) {
        return Math.max(2.0f, h / 85.0f);
    }

    private static int headerBottom(int h) {
        return headerY(h) + 12 + Math.round(8 * titleScale(h)) + 8 + 15;
    }

    // El fondo: el juego oscurecido hacia la izquierda (donde va el menú) y un resplandor del color de la raza desde abajo.
    // Va debajo de los botones
    @SubscribeEvent
    public static void onBackground(ScreenEvent.BackgroundRendered event) {
        if (event.getScreen() != current || current == null) {
            return;
        }
        Screen screen = event.getScreen();
        GuiGraphics g = event.getGuiGraphics();
        int rgb = TalesUi.accent();
        float t = (Util.getMillis() - openedAt) / 1000.0f;
        float a = TalesUi.smooth(t / 0.4f);
        g.fillGradient(0, 0, screen.width, screen.height, TalesUi.argb(0.25f * a, 0x000000), TalesUi.argb(0.45f * a, 0x000000));
        TalesUi.sideShade(g, screen.width, screen.height, 0.55f, Math.round(0xC0 * a));
        g.fillGradient(0, Math.round(screen.height * 0.6f), screen.width, screen.height, 0x00000000, TalesUi.argb(0.3f * a, 0x000000));
        Minecraft mc = Minecraft.getInstance();
        double gui = mc.getWindow().getGuiScale();
        drawDoll(g, screen, (int) (mc.mouseHandler.xpos() / gui), (int) (mc.mouseHandler.ypos() / gui), TalesUi.smooth((t - 0.25f) / 0.5f));
    }

    // El título y las barras de cine, por encima de todo
    @SubscribeEvent
    public static void onRenderPost(ScreenEvent.Render.Post event) {
        if (event.getScreen() != current || current == null) {
            return;
        }
        Screen screen = event.getScreen();
        GuiGraphics g = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int rgb = TalesUi.accent();
        float t = (Util.getMillis() - openedAt) / 1000.0f;
        int h = screen.height;
        int x = Math.max(22, Math.round(screen.width * 0.075f));
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 300.0f);
        TalesUi.header(g, font, x, headerY(h), Component.translatable("menu.comfystales.options_top"),
                Component.translatable("menu.comfystales.pause"), Component.translatable("menu.comfystales.pause_tagline"),
                titleScale(h), TalesUi.smooth(t / 0.45f), rgb, Math.round(screen.width * 0.26f));
        TalesUi.bars(g, screen.width, h, t / 0.35f);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // TU PERSONAJE, a la derecha: entre "Está sonando" (arriba) y los consejos de Tips (abajo), sin tocar ninguno. Del torso para arriba, y el torso se
    // difumina hacia abajo, donde va el botón "Personalizar"

    // Lo que ocupan como mucho los consejos de Tips, desde la barra de abajo
    private static final int TIP_ROOM = 58;
    private static final int DOLL_GAP = 8;

    // {centro en x, arriba, abajo}: el hueco libre
    private static int[] dollRoom(Screen screen) {
        int h = screen.height;
        int margin = Math.max(22, Math.round(screen.width * 0.075f));
        int left = Math.round(screen.width * 0.62f);
        // (lo mismo que ocupa "Está sonando", con su pista de "Elegir canción", haya o no Melodies: que no salte de sitio)
        int top = headerY(h) + 14 + Math.round(9 * textScale(h)) + 18 + DOLL_GAP;
        int bottom = h - TalesUi.barHeight(h) - TIP_ROOM - DOLL_GAP;
        return new int[] { (left + screen.width - margin) / 2, top, bottom };
    }

    private static void drawDoll(GuiGraphics g, Screen screen, int mouseX, int mouseY, float alpha) {
        net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        int[] room = dollRoom(screen);
        float tall = room[2] - room[1];
        if (player == null || personalize == null || tall < 40) {
            return;
        }
        // De la coronilla (con sitio para un sombrero: 2,05 bloques) a la cadera (0,72): eso llena el hueco
        float scale = tall / 1.33f;
        float feetY = room[1] + 2.05f * scale;
        float lookX = Mth.clamp((mouseX - room[0]) / (screen.width * 0.5f), -1.0f, 1.0f);
        float lookY = Mth.clamp((mouseY - (feetY - 1.6f * scale)) / (screen.height * 0.6f), -1.0f, 1.0f);
        PaperDoll.drawFading(g, player, room[0], feetY, scale, -16.0f, -lookX, lookY, feetY - 1.12f * scale, feetY - 0.74f * scale, alpha);
    }

    // "Personalizar", sobre el final difuminado del torso
    static final class PersonalizeButton extends AbstractButton {
        private final PauseScreen pause;
        private boolean wasHot;

        PersonalizeButton(PauseScreen pause) {
            super(0, 0, 100, 20, Component.translatable("menu.comfystales.personalize"));
            this.pause = pause;
        }

        void place(Screen screen) {
            int[] room = dollRoom(screen);
            int w = Minecraft.getInstance().font.width(getMessage()) + 52;
            setWidth(w);
            setX(room[0] - w / 2);
            setY(room[2] - 20);
            visible = room[2] - room[1] >= 40;
        }

        @Override
        public void onPress() {
            Minecraft.getInstance().setScreen(new PersonalizeScreen(pause));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            float appear = TalesUi.smooth(((Util.getMillis() - openedAt) / 1000.0f - 0.5f) / 0.4f);
            if (appear <= 0.02f) {
                return;
            }
            boolean hot = isHoveredOrFocused();
            if (hot && !wasHot) {
                TalesUi.hover();
            }
            wasHot = hot;
            Font font = Minecraft.getInstance().font;
            float icon = MenuIcon.size(16);
            int textW = font.width(getMessage());
            int cx = getX() + getWidth() / 2 + Math.round(icon / 2.0f) + 2;
            int cy = getY() + getHeight() / 2;
            g.pose().pushPose();
            g.pose().translate(0.0f, 0.0f, 250.0f);
            MenuIcon.PERSON.draw(g, cx - textW / 2.0f - icon - 5, cy, icon, hot, appear);
            g.drawString(font, getMessage(), cx - textW / 2, cy - 4, TalesUi.argb(appear, hot ? 0xFFFFFF : TalesUi.TEXT), true);
            TalesUi.centerLine(g, cx, cy + 7, textW / 2 + 6, appear * (hot ? 1.0f : 0.45f), hot ? TalesUi.accent() : 0xFFFFFF);
            if (hot) {
                int beat = Math.round((Mth.sin(TalesUi.seconds() * 5.0f) + 1.0f) * 1.2f);
                TalesUi.arrow(g, cx + textW / 2 + 5 + beat, cy, true, TalesUi.argb(appear, TalesUi.accent()));
            }
            g.pose().popPose();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    // (el lienzo del muñeco, al cerrar la pausa)
    @SubscribeEvent
    public static void onClosing(ScreenEvent.Closing event) {
        if (event.getScreen() == current) {
            PaperDoll.release();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    // Los consejos del mod Tips ("Dato: ...") se dibujan abajo a la izquierda, pegados al borde: ahí quedaban tapados por la barra
    // negra de cine de abajo y encima de nuestra lista. En nuestra pausa se mueven a la derecha (que está libre) y justo encima de
    // la barra. Lo llama mixin/compat/TipRendererMixin antes y después de que Tips dibuje
    private static boolean tipMoved;

    public static void beginTip(GuiGraphics g, Screen screen) {
        tipMoved = false;
        if (screen == null || screen != current) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(Math.round(screen.width * 0.62f) - 10.0f, -TalesUi.barHeight(screen.height) - 2.0f, 0.0f);
        tipMoved = true;
    }

    public static void endTip(GuiGraphics g) {
        if (tipMoved) {
            tipMoved = false;
            g.pose().popPose();
        }
    }

    // Para la prueba de desarrollo (DevMenuTest)
    static List<AbstractWidget> modWidgetsForDev() {
        return List.copyOf(modWidgets);
    }

    // El nombre que se entiende de un botón de otro mod: su texto si lo tiene, si no la primera línea de su ayuda, y si tampoco,
    // "Botón de <mod>"
    static Component nameOf(AbstractWidget widget) {
        if (EssentialCompat.isProxy(widget)) {
            return EssentialCompat.nameOf(widget);
        }
        Component message = widget.getMessage();
        String text = message.getString().strip();
        if (text.codePoints().filter(Character::isLetter).count() >= 2) {
            return message;
        }
        Tooltip tooltip = widget.getTooltip();
        if (tooltip != null) {
            List<FormattedCharSequence> lines = tooltip.toCharSequence(Minecraft.getInstance());
            if (!lines.isEmpty()) {
                String first = TalesOptionsScreen.plain(lines.get(0)).strip();
                if (!first.isEmpty()) {
                    return Component.literal(first);
                }
            }
        }
        String mod = modOf(widget);
        if (mod != null) {
            return Component.translatable("menu.comfystales.mod_button", mod);
        }
        return Component.literal(widget.getClass().getSimpleName());
    }

    // ¿Tiene el botón su propio texto? (si no, es un botón de icono: en la lista se enseña su icono en pequeño)
    static boolean hasText(AbstractWidget widget) {
        // Los de Essential no se pueden dibujar como icono (los dibuja Essential): van solo con su nombre
        if (EssentialCompat.isProxy(widget)) {
            return true;
        }
        return widget.getMessage().getString().codePoints().filter(Character::isLetter).count() >= 2;
    }

    // El mod del botón: primero por lo que hace al pulsarlo (es código del mod aunque el botón sea uno normal de Minecraft) y si
    // no, por la clase del botón. null si no se sabe o si es de Minecraft
    static String modOf(AbstractWidget widget) {
        if (EssentialCompat.isProxy(widget)) {
            return "Essential";
        }
        if (widget instanceof Button button) {
            try {
                Object press = ((ButtonAccessor) button).comfystales$onPress();
                String mod = press == null ? null : ModLookup.modName(press.getClass());
                if (mod != null && !mod.equals("Minecraft")) {
                    return mod;
                }
            } catch (RuntimeException e) {
                // Si no se puede leer, se mira la clase
            }
        }
        String mod = ModLookup.modName(widget.getClass());
        return mod == null || mod.equals("Minecraft") ? null : mod;
    }

    // Pulsa un botón de otro mod desde "Más opciones". Si el botón no abre ninguna pantalla (por ejemplo, activa algo), se vuelve
    // al menú de pausa
    static void activate(AbstractWidget widget, Screen from) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (EssentialCompat.isProxy(widget)) {
                // Su onPress no hace nada: la acción está en el botón que dibuja Essential
                EssentialCompat.press(widget);
            } else if (widget instanceof AbstractButton button) {
                button.onPress();
            } else {
                double cx = widget.getX() + widget.getWidth() / 2.0;
                double cy = widget.getY() + widget.getHeight() / 2.0;
                widget.mouseClicked(cx, cy, 0);
                widget.mouseReleased(cx, cy, 0);
            }
        } catch (RuntimeException e) {
            ComfysTales.LOGGER.warn("A pause button from another mod failed when pressed from 'More options'", e);
        }
        if (mc.screen == from && current != null) {
            mc.setScreen(current);
        }
    }

    // "ESTÁ SONANDO" y el título de la canción, arriba a la derecha y sin caja, solo letra (como el resto de la pausa). Si no suena
    // nada, una frase ("Sintiendo el silencio"...). Al pasar el ratón: la flechita, la línea del color de la raza y "Elegir canción".
    // Al pulsarlo se abre la lista de canciones (TalesMusicScreen)
    static final class NowPlayingButton extends AbstractButton {
        private final PauseScreen pause;
        private final Component phrase;
        private float scale = 1.0f;
        private int right;
        private boolean wasHot;

        NowPlayingButton(PauseScreen pause, Component phrase) {
            super(0, 0, 100, 30, Component.translatable("comfysmelodies.pause.now_playing"));
            this.pause = pause;
            this.phrase = phrase;
        }

        // Se coloca según lo que diga (el texto cambia de ancho): pegado al margen derecho, a la altura del título de la izquierda
        void place(Screen screen) {
            Font font = Minecraft.getInstance().font;
            int h = screen.height;
            scale = textScale(h) * 0.95f;
            right = screen.width - Math.max(22, Math.round(screen.width * 0.075f));
            int w = Math.max(font.width(top()), Math.round(font.width(main()) * scale)) + 16;
            setX(right - w);
            setY(headerY(h) - 3);
            setWidth(w + 6);
            setHeight(14 + Math.round(9 * scale) + 12);
        }

        private Component top() {
            return Component.translatable(MelodiesBridge.nowPlaying() != null ? "comfysmelodies.pause.now_playing" : "comfysmelodies.pause.silent")
                    .withStyle(s -> s.withBold(true));
        }

        private Component main() {
            Component title = MelodiesBridge.nowPlaying();
            return title != null ? title : phrase.copy().withStyle(s -> s.withItalic(true));
        }

        @Override
        public void onPress() {
            Minecraft.getInstance().setScreen(new TalesMusicScreen(pause));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Font font = Minecraft.getInstance().font;
            Screen screen = Minecraft.getInstance().screen;
            if (screen != null) {
                place(screen);
            }
            float t = (Util.getMillis() - openedAt) / 1000.0f;
            float appear = Mth.clamp((t - 0.35f) / 0.4f, 0.0f, 1.0f);
            if (appear <= 0.0f) {
                return;
            }
            float a = TalesUi.easeOut(appear);
            boolean hot = isHoveredOrFocused();
            if (hot && !wasHot) {
                TalesUi.hover();
            }
            wasHot = hot;
            int rgb = TalesUi.accent();
            int slide = Math.round((1.0f - a) * 12.0f);
            int r = right + slide;
            int y = getY() + 3;
            boolean playing = MelodiesBridge.nowPlaying() != null;
            Component top = top();
            g.drawString(font, top, r - font.width(top), y, TalesUi.argb(a, playing ? TalesUi.GOLD : TalesUi.TEXT_DIM), true);
            Component main = main();
            int mainW = Math.round(font.width(main) * scale);
            int my = y + 12;
            g.pose().pushPose();
            g.pose().translate(r - mainW, my, 0.0f);
            g.pose().scale(scale, scale, 1.0f);
            g.drawString(font, main, 0, 0, TalesUi.argb(a, hot ? 0xFFFFFF : playing ? TalesUi.TEXT : TalesUi.TEXT_DIM), true);
            g.pose().popPose();
            int lineY = my + Math.round(8 * scale) + 3;
            if (hot) {
                // La línea se apaga hacia la izquierda (el texto va pegado a la derecha) y la flechita apunta al título
                int lw = mainW + 6;
                for (int i = 0; i < lw; i++) {
                    float f = 1.0f - i / (float) lw;
                    g.fill(r - i - 1, lineY, r - i, lineY + 1, TalesUi.argb(f * 0.75f * a, rgb));
                }
                int beat = Math.round((Mth.sin(TalesUi.seconds() * 5.0f) + 1.0f) * 1.2f);
                TalesUi.arrow(g, r - mainW - 9 - beat, my + Math.round(4 * scale), true, TalesUi.argb(a, rgb));
                Component hint = Component.translatable("comfysmelodies.pause.choose_hint");
                g.drawString(font, hint, r - font.width(hint), lineY + 4, TalesUi.argb(a * 0.85f, rgb), true);
            } else {
                g.fill(r - 5, lineY, r, lineY + 1, TalesUi.argb(a * 0.8f, rgb));
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    private static String keyOf(Component component) {
        return component.getContents() instanceof TranslatableContents translatable ? translatable.getKey() : null;
    }

    // Una opción del menú de pausa: texto grande, y al pasar el ratón la flechita y la línea del color de la raza. Las opciones
    // aparecen una detrás de otra al abrir el menú
    static final class MenuButton extends AbstractButton {
        private final MenuIcon icon;
        private final Runnable action;
        private final int count;
        float scale = 1.0f;
        int index;
        private boolean wasHot;

        MenuButton(Component label, MenuIcon icon, Runnable action, int count) {
            super(0, 0, 100, 14, label);
            this.icon = icon;
            this.action = action;
            this.count = count;
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Font font = Minecraft.getInstance().font;
            float t = (Util.getMillis() - openedAt) / 1000.0f;
            float appear = Mth.clamp((t - 0.15f - index * 0.05f) / 0.35f, 0.0f, 1.0f);
            if (appear <= 0.0f) {
                return;
            }
            float eased = TalesUi.easeOut(appear);
            boolean hot = active && isHoveredOrFocused();
            if (hot && !wasHot) {
                TalesUi.hover();
            }
            wasHot = hot;
            int x = getX() + 10 + Math.round((1.0f - eased) * -12.0f);
            int y = getY() + 2;
            Component label = getMessage();
            if (count > 0) {
                label = label.copy().append(Component.literal("  " + count).withStyle(s -> s.withColor(TalesUi.accent())));
            }
            float alpha = active ? eased : eased * 0.45f;
            TalesUi.menuItem(g, font, icon, label, x, y, scale, getHeight(), hot, hot, alpha, TalesUi.accent(), TalesUi.seconds());
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
