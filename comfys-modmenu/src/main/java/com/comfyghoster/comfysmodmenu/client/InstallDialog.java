package com.comfyghoster.comfysmodmenu.client;

import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.T;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.clamp01;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.easeOut;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.sound;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.withAlpha;

// EL AVISO DE INSTALAR O ACTUALIZAR: qué se va a descargar, cómo va, y el recordatorio de reiniciar. Lo usan la tienda y la lista de mods; cada
// una pone sus botones (Buttons) y oscurece su ventana (dim). Las teclas de los botones son "confirm", "dismiss" y "close-now"
final class InstallDialog {
    interface Buttons {
        void add(String key, Component label, int x, int y, boolean primary, boolean enabled);
    }

    private Installer.Phase lastPhase = Installer.Phase.IDLE;
    private long dialogAt;

    // blockRest = lo que hay detrás deja de poder pulsarse
    // (coffee = hay a quién apoyar: el mod que se ve tiene redes de su creador)
    void draw(GuiGraphics g, Font font, boolean coffee, int left, int top, int right, int bottom, Runnable blockRest, IntConsumer dim, Buttons buttons) {
        Installer.Job job = Installer.job();
        Installer.Phase phase = job.phase();
        if (phase != lastPhase) {
            if (lastPhase == Installer.Phase.IDLE) {
                dialogAt = Util.getMillis();
            }
            lastPhase = phase;
            if (phase == Installer.Phase.DONE) {
                // (comprado en la tienda: el aldeano, contento)
                if (Installer.job().update()) {
                    sound(SoundEvents.PLAYER_LEVELUP, 1.4f, 0.35f);
                } else {
                    sound(SoundEvents.VILLAGER_YES, 1.0f, 0.8f);
                }
            } else if (phase == Installer.Phase.ERROR) {
                sound(SoundEvents.VILLAGER_NO, 1.0f, 0.4f);
            }
        }
        if (phase == Installer.Phase.IDLE) {
            return;
        }
        float appear = easeOut(clamp01((Util.getMillis() - dialogAt) / 160.0f));
        blockRest.run();
        int w = 380;
        int inner = w - 24;
        // Los textos, según el momento
        Component text = switch (phase) {
            case PLANNING -> Component.translatable("comfysmodmenu.shop.planning");
            case CONFIRM -> confirmText(job);
            case DOWNLOADING -> Component.translatable("comfysmodmenu.shop.downloading");
            case CHECKING -> Component.translatable("comfysmodmenu.shop.checking");
            case DONE -> job.update() ? doneText(Component.translatable("comfysmodmenu.updates.done"), job)
                    : job.kind() == Filters.Kind.MOD ? doneText(Component.translatable("comfysmodmenu.shop.done"), job)
                    : Component.translatable("comfysmodmenu.shop.done." + job.kind().api(), job.world());
            default -> job.error();
        };
        List<FormattedCharSequence> lines = font.split(text, inner);
        int files = phase == Installer.Phase.PLANNING || phase == Installer.Phase.ERROR ? 0 : Math.min(7, job.items().size());
        boolean more = files < job.items().size() && files > 0;
        int h = 30 + lines.size() * 10 + 8 + files * 12 + (more ? 12 : 0) + (phase == Installer.Phase.DOWNLOADING ? 16 : 0) + 34;
        int x0 = (left + right - w) / 2;
        int y0 = (top + bottom - h) / 2 + Math.round((1.0f - appear) * 10);
        int x1 = x0 + w;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        dim.accept(withAlpha(0x90000000, appear));
        Round.fill(g, x0 + 3, y0 + 4, x1 + 3, y0 + h + 4, 5, 0x55000000);
        Round.fill(g, x0 - 1, y0 - 1, x1 + 1, y0 + h + 1, 5, T.outline());
        Round.fill(g, x0, y0, x1, y0 + h, 4, T.panel());
        Round.top(g, x0, y0, x1, y0 + 20, 4, T.bar());
        g.fill(x0, y0 + 20, x1, y0 + 21, T.barLine());
        g.fill(x0 + 8, y0 + 5, x0 + 11, y0 + 15, phase == Installer.Phase.ERROR ? T.restart() : T.accent());
        Component title = Component.literal(job.title().toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD);
        g.drawString(font, font.split(title, inner - 20).get(0), x0 + 16, y0 + 6, T.text(), false);
        int y = y0 + 28;
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x0 + 12, y, T.text(), false);
            y += 10;
        }
        if (phase == Installer.Phase.PLANNING || phase == Installer.Phase.CHECKING) {
            g.drawString(font, ".".repeat((int) ((Util.getMillis() / 350) % 4)), x0 + 12 + font.width(lines.get(lines.size() - 1)), y - 10, T.text(), false);
        }
        y += 6;
        for (int i = 0; i < files; i++) {
            Installer.Item item = job.items().get(i);
            String size = item.size() < 104858 ? Math.max(1, item.size() / 1024) + " KB" : String.format(Locale.ROOT, "%.1f MB", item.size() / 1048576.0);
            String type = "release".equals(item.type()) ? "" : " (" + item.type() + ")";
            g.fill(x0 + 13, y + 2, x0 + 17, y + 6, item.main() ? T.accent() : T.buttonShadow());
            g.drawString(font, font.plainSubstrByWidth(item.title() + "  " + item.version() + type, inner - 60), x0 + 22, y,
                    item.main() ? T.text() : T.subtext(), false);
            g.drawString(font, size, x1 - 12 - font.width(size), y, T.subtext(), false);
            y += 12;
        }
        if (more) {
            g.drawString(font, "+" + (job.items().size() - files), x0 + 22, y, T.subtext(), false);
        }
        if (phase == Installer.Phase.DOWNLOADING) {
            int by = y0 + h - 46;
            Round.fill(g, x0 + 12, by, x1 - 12, by + 8, 2, T.outline());
            Round.fill(g, x0 + 13, by + 1, x1 - 13, by + 7, 1, T.toggleOff());
            Round.fill(g, x0 + 13, by + 1, x0 + 13 + Math.round((inner - 2) * Installer.progress()), by + 7, 1, T.accent());
        }
        // Los botones
        int by = y0 + h - 28;
        switch (phase) {
            case CONFIRM -> {
                Component install = Component.translatable(job.items().get(0).older() ? "comfysmodmenu.updates.switch" : job.update() ? "comfysmodmenu.updates.install"
                        : "comfysmodmenu.shop.install").withStyle(ChatFormatting.BOLD);
                int bx = x1 - 12 - font.width(install) - 14;
                buttons.add("confirm", install, bx, by, true, true);
                Component cancel = Component.translatable("gui.cancel");
                buttons.add("dismiss", cancel, bx - 4 - font.width(cancel) - 14, by, false, true);
            }
            case DONE -> {
                Component keep = Component.translatable(job.update() ? "comfysmodmenu.updates.keep" : "comfysmodmenu.shop.keep").withStyle(ChatFormatting.BOLD);
                int bx = x1 - 12 - font.width(keep) - 14;
                buttons.add("dismiss", keep, bx, by, true, true);
                if (job.kind() == Filters.Kind.MOD) {
                    Component close = Component.translatable("comfysmodmenu.restart_now");
                    bx -= 4 + font.width(close) + 14;
                    buttons.add("close-now", close, bx, by, false, true);
                    // Recién instalado, un buen momento para apoyar a quien lo hizo: cierra este aviso y baja hasta su sección
                    if (coffee) {
                        Component cup = Component.literal("     " + CreatorSection.TITLE);
                        bx -= 4 + font.width(cup) + 14;
                        buttons.add("coffee", cup, bx, by, false, true);
                        ShopIcons.CUP.draw(g, bx + 5, by + 3);
                    }
                }
            }
            default -> {
                Component label = Component.translatable(phase == Installer.Phase.ERROR ? "gui.ok" : "gui.cancel");
                buttons.add("dismiss", label, x1 - 12 - font.width(label) - 14, by, false, phase != Installer.Phase.CHECKING);
            }
        }
        g.pose().popPose();
    }

    private static Component withNotes(Component text, Installer.Job job) {
        return job.also().isEmpty() ? text : text.copy().append("\n").append(String.join("\n", job.also()));
    }

    // Ya está; y si otros mods que trabajan con él también tienen versión nueva, se recomienda (como mucho 4)
    private static Component doneText(Component text, Installer.Job job) {
        if (job.also().isEmpty()) {
            return text;
        }
        return text.copy().append("\n").append(Component.translatable("comfysmodmenu.updates.recommended")).append("\n")
                .append(String.join("\n", job.also().subList(0, Math.min(4, job.also().size()))));
    }

    // Qué va a pasar: a dónde va cada cosa y, si hace falta, lo que pide tener además o lo que tiene que cambiar a la vez
    private static Component confirmText(Installer.Job job) {
        if (job.kind() == Filters.Kind.MOD) {
            return withNotes(Component.translatable(job.update() ? "comfysmodmenu.updates.confirm" : "comfysmodmenu.shop.confirm"), job);
        }
        Component text = Component.translatable("comfysmodmenu.shop.confirm." + job.kind().api(), job.world());
        return job.also().isEmpty() ? text : text.copy().append(" ").append(Component.translatable("comfysmodmenu.shop.also", String.join(", ", job.also())));
    }
}
