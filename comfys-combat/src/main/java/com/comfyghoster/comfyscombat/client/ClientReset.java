package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

// Al reaparecer o cambiar de dimensión, tu jugador es otro objeto: lo que estuviera a medias (golpe, carga, picado, forcejeo...) se deja,
// para que nada se quede enganchado. Si además cambia el mundo, fuera también los efectos anclados a sus coordenadas y a sus entidades
// (si no, las marcas y chispas aparecían en el mismo sitio de la otra dimensión). Al salir del mundo cada clase se limpia en su onLogout
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
final class ClientReset {
    private ClientReset() {
    }

    @SubscribeEvent
    static void onNewPlayer(ClientPlayerNetworkEvent.Clone event) {
        LocalPlayer player = event.getNewPlayer();
        SpinController.onNewPlayer(player);
        RushController.onNewPlayer(player);
        FistController.onNewPlayer();
        PlungeController.reset();
        JumpStabController.reset();
        MaceDive.reset();
        MaceThrowClient.onNewPlayer(player);
        AirRisingController.reset();
        TangleClient.reset();
        WaterLatch.reset();
        ClashSkid.reset();
        LockOn.reset();
        BladeLockClient.release(player.getId());
        TumbleClient.release(player.getId());
        if (event.getOldPlayer().clientLevel != player.clientLevel) {
            BladeLockClient.reset();
            TumbleClient.reset();
            KnockdownClient.reset();
            DuelClient.reset();
            HitStop.reset();
            ReachHighlight.reset();
            ChargeFx.clear();
            ChargeSound.reset();
            clearEffects();
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClashSkid.reset();
        DuelClient.reset();
        FistAnimator.forgetPlayers();
        clearEffects();
    }

    private static void clearEffects() {
        SwingTrails.clear();
        SpinWindFx.clear();
        SweepMarks.clear();
        LegTrail.clear();
        ClashFx.clear();
        ImpactFx.reset();
        MaceFx.reset();
    }
}
