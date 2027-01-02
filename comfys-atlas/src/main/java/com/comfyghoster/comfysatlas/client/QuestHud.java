package com.comfyghoster.comfysatlas.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.comfyghoster.comfysatlas.client.screen.AtlasScreen;
import com.comfyghoster.comfysatlas.quest.QuestObjective;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// LAS MISIONES EN LA PANTALLA (2026-12-29, pedido del usuario): en el centro a la izquierda, SIN FONDO, con el estilo de los ajustes de Comfy's
// Tales: un rótulo pequeño dorado, el título de cada misión, una línea fina que se apaga hacia la derecha con un punto del color de tu raza, y
// debajo los objetivos en letra más pequeña y apagada.
// Es discreto: en reposo se ve medio transparente y, cuando algo avanza, se ilumina unos segundos. La misión que avanzó la última va primero. Al
// cumplir un objetivo se tacha con una raya que lo cruza; al completar la misión, se queda un momento y se desvanece
public final class QuestHud {
    private static final int GOLD = 0xE9C873;
    private static final int TEXT = 0xE9E6DA;
    private static final int TEXT_DIM = 0xB5B4A6;
    private static final int LEFT = 14;
    private static final int MAX_QUESTS = 3;
    private static final int MAX_OBJECTIVES = 4;
    // Lo que se queda iluminado tras un avance, lo que se ve una misión completada y lo que tarda en apagarse (milisegundos)
    private static final long BRIGHT_MS = 6000L;
    private static final long DONE_MS = 4500L;
    private static final float FADE_MS = 700.0f;
    private static final float STRIKE_MS = 450.0f;
    private static final float REST = 0.62f;

    // Cuándo avanzó cada misión, cuándo se cumplió cada objetivo ("misión|objetivo") y cuándo se completó cada misión, vistos en esta sesión
    private static final Map<ResourceLocation, Long> CHANGED = new HashMap<>();
    private static final Map<String, Long> OBJECTIVE_DONE = new HashMap<>();
    private static final Map<ResourceLocation, Long> QUEST_DONE = new HashMap<>();
    private static long shownSince = -1L;
    private static float light = REST;
    private static long lastFrame;

    private static boolean accentResolved;
    private static MethodHandle accent;
    private static boolean packResolved;
    private static Method packShown;
    private static Method[] packBox;
    private static Object[] packElements;

    private QuestHud() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "quests"), QuestHud::layer);
    }

    static void clear() {
        CHANGED.clear();
        OBJECTIVE_DONE.clear();
        QUEST_DONE.clear();
        shownSince = -1L;
    }

    // Llegó una copia nueva de las misiones: qué ha cambiado respecto a la anterior (la primera, al entrar en el mundo, no cuenta como avance)
    static void onSync(List<ClientQuests.Quest> before, List<ClientQuests.Quest> after) {
        if (before.isEmpty()) {
            return;
        }
        long now = Util.getMillis();
        for (ClientQuests.Quest quest : after) {
            ResourceLocation id = quest.def().id();
            ClientQuests.Quest old = null;
            for (ClientQuests.Quest other : before) {
                if (other.def().id().equals(id)) {
                    old = other;
                }
            }
            if (old == null) {
                CHANGED.put(id, now);
                continue;
            }
            for (QuestObjective objective : quest.def().objectives()) {
                if (quest.progress(objective) != old.progress(objective)) {
                    CHANGED.put(id, now);
                    if (quest.done(objective)) {
                        OBJECTIVE_DONE.put(id + "|" + objective.id(), now);
                    }
                }
            }
            if (quest.state().completed && !old.state().completed) {
                CHANGED.put(id, now);
                QUEST_DONE.put(id, now);
            }
        }
    }

    // Una línea ya medida: qué se escribe, a qué escala, dónde y cómo
    private record Line(FormattedCharSequence text, int x, int y, float scale, int color, float alpha, float strike) {
    }

    private static void layer(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!Config.QUESTS_ON_HUD.get() || mc.player == null || mc.level == null || mc.options.hideGui || mc.player.isSpectator()
                || mc.getDebugOverlay().showDebugScreen() || mc.screen instanceof AtlasScreen
                // (sin el libro no hay dónde mirarlas: como el mapa)
                || !ComfysAtlasClient.hasAtlas(mc.player)) {
            shownSince = -1L;
            return;
        }
        long now = Util.getMillis();
        List<ClientQuests.Quest> quests = visible(now);
        if (quests.isEmpty()) {
            shownSince = -1L;
            return;
        }
        if (shownSince < 0L) {
            shownSince = now;
            lastFrame = now;
        }
        float enter = easeOut((now - shownSince) / FADE_MS);
        // La luz: sube al avanzar algo y vuelve despacio al reposo
        boolean bright = now - shownSince < BRIGHT_MS;
        for (ClientQuests.Quest quest : quests) {
            bright |= now - CHANGED.getOrDefault(quest.def().id(), Long.MIN_VALUE / 2) < BRIGHT_MS;
        }
        float step = 1.0f - (float) Math.exp(-Math.min(200L, now - lastFrame) / (bright ? 120.0f : 600.0f));
        lastFrame = now;
        light += ((bright ? 1.0f : REST) - light) * step;

        Font font = mc.font;
        int accentColor = accent();
        float gui = (float) mc.getWindow().getGuiScale();
        // (la letra pequeña, a un tamaño que caiga en píxeles enteros: si no, sale desigual)
        float small = Math.max(1.0f, Math.round(0.75f * gui)) / gui;
        int width = Mth.clamp(Math.round(g.guiWidth() * 0.25f), 90, 150);
        int rowSmall = Math.round(9 * small) + 2;

        List<Line> lines = new ArrayList<>();
        // {y, ancho, transparencia} de la línea fina de cada misión
        List<float[]> rules = new ArrayList<>();
        // {y, transparencia, 1 = cumplido} del punto de cada objetivo
        List<float[]> dots = new ArrayList<>();
        int y;
        // (si no caben todas en el hueco libre, se quitan las últimas)
        float[] room = room(g.guiHeight(), width);
        while (true) {
            lines.clear();
            rules.clear();
            dots.clear();
            y = 0;
            lines.add(new Line(Component.translatable("comfysatlas.hud.quests").withStyle(ChatFormatting.BOLD).getVisualOrderText(), 0, y, small, GOLD,
                    1.0f, 0.0f));
            y += rowSmall + 3;
            for (ClientQuests.Quest quest : quests) {
                ResourceLocation id = quest.def().id();
                Long finished = QUEST_DONE.get(id);
                float alpha = finished == null ? 1.0f : Mth.clamp((DONE_MS - (now - finished)) / FADE_MS, 0.0f, 1.0f);
                FormattedCharSequence title = fit(font, quest.def().title(), width);
                lines.add(new Line(title, 0, y, 1.0f, finished == null ? 0xFFFFFF : accentColor, alpha, 0.0f));
                y += 11;
                rules.add(new float[] { y, Math.min(width, font.width(title) + 24), alpha });
                y += 5;
                if (finished != null) {
                    lines.add(new Line(Component.translatable("comfysatlas.toast.completed").getVisualOrderText(), 0, y, small, TEXT_DIM, alpha, 0.0f));
                    y += rowSmall + 5;
                    continue;
                }
                for (QuestObjective objective : objectives(quest, now)) {
                    Long done = OBJECTIVE_DONE.get(id + "|" + objective.id());
                    boolean complete = quest.done(objective);
                    float strike = !complete ? 0.0f : done == null ? 1.0f : easeOut((now - done) / STRIKE_MS);
                    float objectiveAlpha = alpha * (complete ? 0.6f : 1.0f);
                    dots.add(new float[] { y + 3.5f * small, objectiveAlpha, complete ? 1.0f : 0.0f });
                    Component extra = complete ? null : detail(mc, quest, objective);
                    int extraWidth = extra == null ? 0 : Math.round((font.width(extra) + 6) * small);
                    List<FormattedCharSequence> split = font.split(objective.text(), Math.round((width - 7 - extraWidth) / small));
                    for (int i = 0; i < Math.min(2, split.size()); i++) {
                        lines.add(new Line(split.get(i), 7, y, small, complete ? TEXT_DIM : TEXT, objectiveAlpha, strike));
                        if (i == 0 && extra != null) {
                            lines.add(new Line(extra.getVisualOrderText(), 7 + Math.round((font.width(split.get(0)) + 6) * small), y, small, accentColor,
                                    objectiveAlpha, 0.0f));
                        }
                        y += rowSmall;
                    }
                }
                y += 5;
            }
            if (y <= room[1] - room[0] || quests.size() <= 1) {
                break;
            }
            quests = quests.subList(0, quests.size() - 1);
        }
        // Centrado en la pantalla, sin pisar lo que haya arriba o abajo
        int top = Math.round(Math.max(room[0], Math.min((g.guiHeight() - y) / 2.0f, room[1] - y)));

        g.pose().pushPose();
        // (entra deslizándose un poco desde la izquierda)
        g.pose().translate(LEFT - Math.round((1.0f - enter) * 10.0f), top, 0.0f);
        float all = enter * light;
        for (float[] rule : rules) {
            int ry = Math.round(rule[0]);
            fadeLine(g, 0, ry, Math.round(rule[1]), 0.7f * all * rule[2], 0xFFFFFF);
            g.fill(0, ry - 1, 4, ry + 2, argb(all * rule[2], accentColor));
        }
        for (float[] dot : dots) {
            int dy = Math.round(dot[0]);
            g.fill(1, dy - 1, 3, dy + 1, argb(all * dot[1], dot[2] > 0.0f ? TEXT_DIM : accentColor));
        }
        for (Line line : lines) {
            float a = all * line.alpha();
            if (a < 0.03f) {
                continue;
            }
            g.pose().pushPose();
            g.pose().translate(line.x(), line.y(), 0.0f);
            g.pose().scale(line.scale(), line.scale(), 1.0f);
            g.drawString(font, line.text(), 0, 0, argb(a, line.color()), true);
            if (line.strike() > 0.0f) {
                g.fill(0, 4, Math.round(font.width(line.text()) * line.strike()), 5, argb(a, accentColor));
            }
            g.pose().popPose();
        }
        g.pose().popPose();
    }

    // El hueco libre a la izquierda, {desde, hasta}: entre las piezas del HUD de Comfy's HUD que estén en ese lado (la barra de objetos arriba
    // y el muñeco abajo, o donde el jugador las haya puesto). Por reflexión: el Atlas funciona sin Pack
    private static float[] room(int screen, int width) {
        float[] room = { 6.0f, screen - 6.0f };
        if (!packResolved) {
            packResolved = true;
            if (ModList.get().isLoaded("comfyshud")) {
                try {
                    Class<?> element = Class.forName("com.comfyghoster.comfyshud.client.HudLayout$Element");
                    Method method = Class.forName("com.comfyghoster.comfyshud.client.HudLayout").getMethod("shown", element);
                    Class<?> box = method.getReturnType();
                    packBox = new Method[] { box.getMethod("x"), box.getMethod("right"), box.getMethod("y"), box.getMethod("bottom") };
                    packElements = element.getEnumConstants();
                    packShown = method;
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysAtlas.LOGGER.warn("[Comfy's Atlas] Could not read the HUD layout of Comfy's HUD", e);
                }
            }
        }
        if (packShown == null) {
            return room;
        }
        try {
            for (Object element : packElements) {
                Object box = packShown.invoke(null, element);
                if (box == null || ((Number) packBox[0].invoke(box)).floatValue() > LEFT + width || ((Number) packBox[1].invoke(box)).floatValue() < LEFT) {
                    continue;
                }
                float y = ((Number) packBox[2].invoke(box)).floatValue();
                float bottom = ((Number) packBox[3].invoke(box)).floatValue();
                if ((y + bottom) / 2.0f < screen / 2.0f) {
                    room[0] = Math.max(room[0], bottom + 6.0f);
                } else {
                    room[1] = Math.min(room[1], y - 6.0f);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            packShown = null;
        }
        return room;
    }

    // Las que se ven: activas (y las recién completadas), primero la que avanzó la última
    private static List<ClientQuests.Quest> visible(long now) {
        List<ClientQuests.Quest> list = new ArrayList<>();
        for (ClientQuests.Quest quest : ClientQuests.all()) {
            Long finished = QUEST_DONE.get(quest.def().id());
            if (!quest.state().completed || finished != null && now - finished < DONE_MS) {
                list.add(quest);
            }
        }
        list.sort((a, b) -> Long.compare(CHANGED.getOrDefault(b.def().id(), 0L), CHANGED.getOrDefault(a.def().id(), 0L)));
        return list.size() > MAX_QUESTS ? list.subList(0, MAX_QUESTS) : list;
    }

    // Los objetivos que faltan, y los recién cumplidos mientras se tachan
    private static List<QuestObjective> objectives(ClientQuests.Quest quest, long now) {
        List<QuestObjective> list = new ArrayList<>();
        for (QuestObjective objective : quest.def().objectives()) {
            Long done = OBJECTIVE_DONE.get(quest.def().id() + "|" + objective.id());
            if (list.size() < MAX_OBJECTIVES && (!quest.done(objective) || done != null && now - done < BRIGHT_MS)) {
                list.add(objective);
            }
        }
        return list;
    }

    // Lo que acompaña al objetivo: "2/5", o a cuántos bloques está el lugar
    private static Component detail(Minecraft mc, ClientQuests.Quest quest, QuestObjective objective) {
        if (objective.count() > 1) {
            return Component.literal(quest.progress(objective) + "/" + objective.count());
        }
        if (objective.type() == QuestObjective.Type.LOCATION && objective.dimension().equals(mc.level.dimension())) {
            BlockPos pos = objective.resolvedPos(mc.level);
            if (pos != null) {
                double dx = pos.getX() + 0.5 - mc.player.getX();
                double dz = pos.getZ() + 0.5 - mc.player.getZ();
                return Component.literal(Math.round(Math.sqrt(dx * dx + dz * dz)) + " m");
            }
        }
        return null;
    }

    // El texto en una sola línea; si no cabe, acaba en puntos suspensivos
    static FormattedCharSequence fit(Font font, Component text, int width) {
        if (font.width(text) <= width) {
            return text.getVisualOrderText();
        }
        FormattedText cut = FormattedText.composite(font.substrByWidth(text, width - font.width("...")), FormattedText.of("..."));
        return net.minecraft.locale.Language.getInstance().getVisualOrder(cut);
    }

    // El color de tu raza en Comfy's Tales (por reflexión: el Atlas funciona sin Tales). Sin Tales, dorado
    private static int accent() {
        if (!accentResolved) {
            accentResolved = true;
            if (ModList.get().isLoaded("comfystales")) {
                try {
                    accent = MethodHandles.publicLookup().findStatic(Class.forName("com.comfyghoster.comfystales.client.ui.TalesUi"), "accent",
                            MethodType.methodType(int.class));
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysAtlas.LOGGER.warn("[Comfy's Atlas] Could not read the race color of Comfy's Tales", e);
                }
            }
        }
        if (accent != null) {
            try {
                return (int) accent.invokeExact();
            } catch (Throwable t) {
                accent = null;
            }
        }
        return 0xE2B65A;
    }

    private static int argb(float alpha, int rgb) {
        return Math.max(5, Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f)) << 24 | rgb & 0xFFFFFF;
    }

    private static float easeOut(float x) {
        float c = 1.0f - Mth.clamp(x, 0.0f, 1.0f);
        return 1.0f - c * c * c;
    }

    // Una línea de 1 píxel que se apaga hacia la derecha
    private static void fadeLine(GuiGraphics g, int x, int y, int w, float alpha, int rgb) {
        for (int i = 0; i < w; i++) {
            g.fill(x + i, y, x + i + 1, y + 1, Math.round((1.0f - i / (float) w) * 0xC0 * alpha) << 24 | rgb);
        }
    }
}
