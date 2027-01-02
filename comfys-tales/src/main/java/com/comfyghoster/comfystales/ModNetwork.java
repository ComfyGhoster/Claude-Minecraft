package com.comfyghoster.comfystales;

import com.comfyghoster.comfystales.client.AbilityAnimator;
import com.comfyghoster.comfystales.client.ClientAbilities;
import com.comfyghoster.comfystales.client.ClientRaces;
import com.comfyghoster.comfystales.client.RootsRenderer;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    // ¿Al otro lado de esta conexión también está Comfy's Tales? (en el cliente: connection = la del servidor en el que juegas)
    public static boolean peerHasTales(net.minecraft.network.Connection connection) {
        return net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(connection, null, RacePayloads.UseAbility.TYPE.id());
    }

    // EN EL SERVIDOR, mientras alguien se conecta: si no tiene el mod, se le dice claramente qué le falta (si entrara, se le cortaría la conexión
    // con un error raro en cuanto viera una prenda)
    public static void requireTales(net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent event) {
        var listener = event.getListener();
        if (!listener.getConnection().isMemoryConnection() && !peerHasTales(listener.getConnection())) {
            // (en inglés y no como texto traducible: quien no tiene el mod tampoco tiene sus traducciones)
            listener.disconnect(net.minecraft.network.chat.Component.literal("This server needs the mod Comfy's Tales (same version as the server)."));
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // "optional()": con Tales en tu ordenador puedes entrar a servidores que no lo tienen. Al revés no: el servidor manda objetos, bloques
        // y efectos que un cliente sin Tales no conoce (ver requireTales). "6": la creación de personaje. "7": las caras (ojos, boca, expresiones). "9": las caras de Minecraft. "10": el aspecto (Look)
        PayloadRegistrar registrar = event.registrar("10").optional();
        // La creación de personaje: cómo es cada uno (a todos los que le ven) y el personaje creado (al servidor)
        registrar.playToClient(RacePayloads.AppearanceSync.TYPE, RacePayloads.AppearanceSync.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfystales.client.ClientAppearance.onSync(
                        payload.player(), payload.appearance())));
        registrar.playToServer(RacePayloads.CreateCharacter.TYPE, RacePayloads.CreateCharacter.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ServerRaces.create(player, payload.race(), payload.appearance());
                    }
                }));
        // El aspecto de "Personalizar" (skin y armadura a la vista): el tuyo al servidor, y él a los que te ven
        registrar.playToServer(Look.Set.TYPE, Look.Set.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ServerLooks.set(player, payload.look());
            }
        }));
        registrar.playToClient(Look.Sync.TYPE, Look.Sync.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfystales.client.ClientLooks.onSync(payload.player(), payload.look())));
        // Las caras: cómo es la de cada uno, la tuya (al servidor) y quién habla (para mover su boca)
        registrar.playToClient(FacePayloads.Sync.TYPE, FacePayloads.Sync.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfystales.client.ClientFaces.onSync(payload.player(),
                        payload.face())));
        registrar.playToServer(FacePayloads.Set.TYPE, FacePayloads.Set.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ServerFaces.set(player, payload.face());
            }
        }));
        registrar.playToServer(FacePayloads.Speak.TYPE, FacePayloads.Speak.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ServerFaces.speak(player, payload.text(), payload.durationMs());
            }
        }));
        registrar.playToClient(FacePayloads.Spoke.TYPE, FacePayloads.Spoke.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfystales.client.ClientFaces.onSpoke(payload.entityId(),
                        payload.text(), payload.durationMs())));
        // Los tatuajes: los de cada uno y los tuyos (al servidor)
        registrar.playToClient(TattooPayloads.Sync.TYPE, TattooPayloads.Sync.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfystales.client.ClientTattoos.onSync(payload.player(),
                        payload.tattoos())));
        registrar.playToServer(TattooPayloads.Set.TYPE, TattooPayloads.Set.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ServerTattoos.set(player, payload.tattoos());
            }
        }));
        // La ropa: abrir el inventario (desde un guardarropa antiguo), tu ropa, lo que lleva puesto cada uno y ponerse/quitarse prendas
        registrar.playToServer(WardrobePayloads.ClickSlot.TYPE, WardrobePayloads.ClickSlot.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ServerWardrobe.clickSlot(player, payload.slot(), payload.shift());
                    }
                }));
        registrar.playToServer(WardrobePayloads.WearFromSlot.TYPE, WardrobePayloads.WearFromSlot.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ServerWardrobe.wearFromMenuSlot(player, payload.menuSlot());
                    }
                }));
        registrar.playToClient(WardrobePayloads.Open.TYPE, WardrobePayloads.Open.CODEC,
                (payload, context) -> context.enqueueWork(com.comfyghoster.comfystales.client.ClientWardrobe::open));
        registrar.playToClient(WardrobePayloads.Mine.TYPE, WardrobePayloads.Mine.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfystales.client.ClientWardrobe.onMine(
                        payload.learned(), payload.equipped())));
        registrar.playToClient(WardrobePayloads.Worn.TYPE, WardrobePayloads.Worn.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfystales.client.ClientWardrobe.onWorn(
                        payload.entityId(), payload.equipped())));
        // (el de la pantalla antigua del guardarropa ya no hace nada: ponerse prendas "aprendidas" sin el objeto las duplicaría)
        registrar.playToServer(WardrobePayloads.Toggle.TYPE, WardrobePayloads.Toggle.CODEC, (payload, context) -> {
        });
        // Los manejadores del cliente van dentro de una lambda para que esas clases solo se carguen en el cliente
        registrar.playToClient(RacePayloads.Sync.TYPE, RacePayloads.Sync.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientRaces.onSync(payload.player(), payload.race())));
        registrar.playToClient(RacePayloads.OpenScreen.TYPE, RacePayloads.OpenScreen.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientRaces.requestScreen(payload.firstTime())));
        registrar.playToServer(RacePayloads.Choose.TYPE, RacePayloads.Choose.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ServerRaces.choose(player, payload.race());
                    }
                }));
        // Habilidades activas
        registrar.playToServer(RacePayloads.UseAbility.TYPE, RacePayloads.UseAbility.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ServerAbilities.use(player, payload.index());
                    }
                }));
        registrar.playToClient(RacePayloads.Cooldown.TYPE, RacePayloads.Cooldown.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientAbilities.onCooldown(payload.index(), payload.remaining(),
                        payload.total())));
        registrar.playToClient(RacePayloads.Cast.TYPE, RacePayloads.Cast.CODEC,
                (payload, context) -> context.enqueueWork(() -> AbilityAnimator.onCast(payload.entityId(), payload.ability())));
        registrar.playToClient(RacePayloads.Rooted.TYPE, RacePayloads.Rooted.CODEC,
                (payload, context) -> context.enqueueWork(() -> RootsRenderer.onRooted(payload.entityId(), payload.ticks())));
    }
}
