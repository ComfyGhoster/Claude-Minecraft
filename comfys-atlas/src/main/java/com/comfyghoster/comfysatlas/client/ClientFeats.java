package com.comfyghoster.comfysatlas.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.feat.Feat;
import com.comfyghoster.comfysatlas.network.FeatsPayload;
import com.comfyghoster.comfysatlas.network.FeatsRequestPayload;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

// LOS LOGROS EN EL CLIENTE: la lista entera se la pide al servidor (si allí también está el Atlas; si no, los que Minecraft ya ha mandado), y lo conseguido
// lo cuenta Minecraft, que avisa de cada cambio mientras la sección está abierta
public final class ClientFeats implements ClientAdvancements.Listener {
    private static List<Feat> feats = List.of();
    private static List<Feat> arriving = new ArrayList<>();
    private static boolean whole;
    private static ClientPacketListener from;
    // Sube cuando cambia algo (para rehacer lo que se ve)
    public static int version;

    private final Map<ResourceLocation, AdvancementProgress> progress = new HashMap<>();

    // Al abrir la sección
    public void open() {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();
        if (connection == null) {
            return;
        }
        if (connection != from) {
            from = connection;
            feats = List.of();
            whole = false;
        }
        progress.clear();
        connection.getAdvancements().setListener(this);
        if (!whole) {
            known(connection);
        }
        // (siempre: un /reload puede haberlos cambiado)
        if (connection.hasChannel(FeatsRequestPayload.TYPE)) {
            PacketDistributor.sendToServer(new FeatsRequestPayload());
        }
        version++;
    }

    public void close() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            connection.getAdvancements().setListener(null);
        }
    }

    // Lo que Minecraft ya le ha contado al cliente
    private static void known(ClientPacketListener connection) {
        feats = Feat.collect(connection.getAdvancements().getTree());
    }

    public static void onPayload(FeatsPayload payload) {
        if (payload.first()) {
            arriving = new ArrayList<>();
        }
        arriving.addAll(payload.feats());
        if (payload.last()) {
            feats = List.copyOf(arriving);
            arriving = new ArrayList<>();
            whole = true;
            version++;
        }
    }

    public List<Feat> all() {
        return feats;
    }

    @Nullable
    public AdvancementProgress progress(Feat feat) {
        return progress.get(feat.id());
    }

    public boolean done(Feat feat) {
        AdvancementProgress p = progress.get(feat.id());
        return p != null && p.isDone();
    }

    // Cuántas de sus partes lleva hechas
    public int steps(Feat feat) {
        AdvancementProgress p = progress.get(feat.id());
        if (p == null) {
            return 0;
        }
        int n = 0;
        for (String step : feat.steps()) {
            var criterion = p.getCriterion(step);
            if (criterion != null && criterion.isDone()) {
                n++;
            }
        }
        return n;
    }

    public boolean stepDone(Feat feat, String step) {
        AdvancementProgress p = progress.get(feat.id());
        return p != null && p.getCriterion(step) != null && p.getCriterion(step).isDone();
    }

    // Los secretos no se cuentan hasta conseguirlos
    public boolean secret(Feat feat) {
        return feat.display().isHidden() && !done(feat);
    }

    // ---- Lo que avisa Minecraft

    @Override
    public void onUpdateAdvancementProgress(AdvancementNode node, AdvancementProgress now) {
        progress.put(node.holder().id(), now);
        version++;
    }

    @Override
    public void onSelectedTabChanged(@Nullable AdvancementHolder tab) {
    }

    @Override
    public void onAddAdvancementRoot(AdvancementNode node) {
        changed();
    }

    @Override
    public void onRemoveAdvancementRoot(AdvancementNode node) {
        changed();
    }

    @Override
    public void onAddAdvancementTask(AdvancementNode node) {
        changed();
    }

    @Override
    public void onRemoveAdvancementTask(AdvancementNode node) {
        changed();
    }

    @Override
    public void onAdvancementsCleared() {
        progress.clear();
        changed();
    }

    private boolean stale;

    private void changed() {
        stale = true;
    }

    public void tick() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (stale && connection != null) {
            stale = false;
            if (!whole) {
                known(connection);
                version++;
            }
        }
    }
}
