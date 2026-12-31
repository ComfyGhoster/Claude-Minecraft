package com.comfyghoster.comfysatlas.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.network.QuestNotifyPayload;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;

// EL AVISO DE MISIÓN (arriba a la derecha): una tira de pergamino con borde de cuero cosido, el icono del Atlas (o una casilla marcada si
// es un objetivo) y dos líneas a tinta. En "misión completada" se estampa un sello de lacre que cae con un pequeño rebote.
// Si Comfy's HUD tiene ahí arriba la vida, el hambre y la armadura, sale justo DEBAJO, como el "Está sonando" de Comfy's Melodies
public class QuestToast implements Toast {
    private static final ResourceLocation BG = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "textures/gui/toast.png");
    private static final ResourceLocation ICONS = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "textures/gui/icons.png");
    private static final ResourceLocation SEAL = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "textures/gui/deco_seal.png");
    public static final int INK = 0xFF3B2A1A;
    public static final int INK_RED = 0xFF8A2A22;

    private final int kind;
    private final Component line;
    private final Component title;
    // Los avisos que se están viendo: {a qué altura los puso Minecraft, cuándo se dibujaron por última vez, a qué altura se ven, 1 = ya se va}
    private static final Map<QuestToast, float[]> LIVE = new WeakHashMap<>();
    private static final long START = Util.getMillis();
    private float down = -1.0f;

    public QuestToast(int kind, Component line, Component title) {
        this.kind = kind;
        this.line = line;
        this.title = title;
    }

    // Hasta dónde llegan por abajo la vida, el hambre y la armadura de Comfy's HUD si están arriba a la derecha (0 si no está Pack, no se ven o
    // el jugador las ha movido). Por reflexión: el Atlas funciona sin Pack
    private static int hudBottom() {
        if (!ModList.get().isLoaded("comfyshud")) {
            return 0;
        }
        try {
            Class<?> element = Class.forName("com.comfyghoster.comfyshud.client.HudLayout$Element");
            Object box = Class.forName("com.comfyghoster.comfyshud.client.HudLayout").getMethod("shown", element).invoke(null,
                    element.getField("STATS").get(null));
            if (box == null) {
                return 0;
            }
            float bottom = ((Number) box.getClass().getMethod("bottom").invoke(box)).floatValue();
            float right = ((Number) box.getClass().getMethod("right").invoke(box)).floatValue();
            Window window = Minecraft.getInstance().getWindow();
            boolean here = bottom < window.getGuiScaledHeight() * 0.5f && right > window.getGuiScaledWidth() - 160;
            return here ? Mth.ceil(bottom) + 4 : 0;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return 0;
        }
    }

    // Minecraft reparte la esquina en 5 franjas de 32 píxeles. El aviso de arriba del todo pide también las franjas que tapa el HUD (por las que
    // baja); los que van debajo de él, solo la suya. Recién entrado al mundo aún no se sabe dónde está el HUD: pide más de las que hay, y así
    // Minecraft lo deja en la cola hasta que se sepa
    @Override
    public int slotCount() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.tickCount < 20) {
            return 6;
        }
        float now = Util.getMillis() - START;
        for (float[] other : LIVE.values()) {
            if (other[0] < 1.0f && other[3] == 0.0f && now - other[1] < 500.0f) {
                return 1;
            }
        }
        return Math.min(5, Mth.positiveCeilDiv(height() + hudBottom(), 32));
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent component, long time) {
        float slot = g.pose().last().pose().m31();
        float now = Util.getMillis() - START;
        boolean leaving = time >= 5000L * component.getNotificationDisplayTimeMultiplier();
        // Debajo del HUD y de los avisos de misión que tenga encima
        float top = Math.max(slot, hudBottom());
        for (Map.Entry<QuestToast, float[]> other : LIVE.entrySet()) {
            float[] o = other.getValue();
            if (other.getKey() != this && o[0] < slot && now - o[1] < 100.0f) {
                top = Math.max(top, o[2] + height());
            }
        }
        float wanted = top - slot;
        down = down < 0.0f ? wanted : down + (wanted - down) * 0.2f;
        LIVE.put(this, new float[] { slot, now, slot + down, leaving ? 1.0f : 0.0f });
        g.pose().pushPose();
        g.pose().translate(0.0f, Math.round(down), 0.0f);
        draw(g, time);
        g.pose().popPose();
        return leaving ? Visibility.HIDE : Visibility.SHOW;
    }

    private void draw(GuiGraphics g, long time) {
        Font font = Minecraft.getInstance().font;
        RenderSystem.enableBlend();
        g.blit(BG, 0, 0, 0, 0, width(), height(), 160, 32);
        if (kind == QuestNotifyPayload.OBJECTIVE) {
            g.blit(ICONS, 10, 11, 9, 0, 9, 9, 64, 64);
        } else {
            g.renderItem(ComfysAtlas.ATLAS.get().getDefaultInstance(), 6, 8);
        }
        g.drawString(font, line, 28, 7, INK_RED, false);
        g.drawString(font, QuestHud.fit(font, title, width() - (kind == QuestNotifyPayload.COMPLETED ? 56 : 36)), 28, 18, INK, false);
        if (kind == QuestNotifyPayload.COMPLETED) {
            // El sello cae (grande → su tamaño) en los primeros 300 ms
            float t = Mth.clamp(time / 300f, 0f, 1f);
            float s = 1.0f + (1 - t) * 1.2f;
            g.pose().pushPose();
            g.pose().translate(width() - 14, 16, 0);
            g.pose().scale(s * 0.75f, s * 0.75f, 1);
            g.setColor(1, 1, 1, Math.min(1, t * 2));
            g.blit(SEAL, -12, -12, 0, 0, 24, 24, 24, 24);
            g.setColor(1, 1, 1, 1);
            g.pose().popPose();
        }
    }
}
