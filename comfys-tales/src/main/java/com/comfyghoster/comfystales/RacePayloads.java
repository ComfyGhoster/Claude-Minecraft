package com.comfyghoster.comfystales;

import java.util.UUID;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Los mensajes del mod entre cliente y servidor
public final class RacePayloads {
    // Lo más largo que puede ser el nombre de una raza que manda un cliente
    private static final int MAX_ID = 64;

    private RacePayloads() {
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, name));
    }

    // Servidor -> cliente: "la raza de este jugador es esta" ("" = ninguna). Del propio jugador y de los que tiene cerca
    // (hace falta para ver a los demás elfos correr a saltitos)
    public record Sync(UUID player, String race) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = typeOf("race_sync");
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Sync::player,
                ByteBufCodecs.STRING_UTF8, Sync::race, Sync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> cliente: "abre la pantalla de elección" (firstTime = es la primera vez, aún no tiene raza)
    public record OpenScreen(boolean firstTime) implements CustomPacketPayload {
        public static final Type<OpenScreen> TYPE = typeOf("open_race_screen");
        public static final StreamCodec<ByteBuf, OpenScreen> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, OpenScreen::firstTime, OpenScreen::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Cliente -> servidor: "uso mi habilidad activa número index" (Ctrl+F)
    public record UseAbility(int index) implements CustomPacketPayload {
        public static final Type<UseAbility> TYPE = typeOf("use_ability");
        public static final StreamCodec<ByteBuf, UseAbility> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, UseAbility::index, UseAbility::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> el jugador: "tu activa número index está en recarga: le quedan remaining ticks de total"
    public record Cooldown(int index, int remaining, int total) implements CustomPacketPayload {
        public static final Type<Cooldown> TYPE = typeOf("ability_cooldown");
        public static final StreamCodec<ByteBuf, Cooldown> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Cooldown::index,
                ByteBufCodecs.VAR_INT, Cooldown::remaining,
                ByteBufCodecs.VAR_INT, Cooldown::total, Cooldown::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> los que ven al jugador (y él): "ha lanzado esta habilidad" (para animarle)
    public record Cast(int entityId, String ability) implements CustomPacketPayload {
        public static final Type<Cast> TYPE = typeOf("ability_cast");
        public static final StreamCodec<ByteBuf, Cast> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Cast::entityId,
                ByteBufCodecs.STRING_UTF8, Cast::ability, Cast::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> los que ven a esa criatura: "está enraizada durante ticks" (para dibujar las raíces en sus pies)
    public record Rooted(int entityId, int ticks) implements CustomPacketPayload {
        public static final Type<Rooted> TYPE = typeOf("rooted");
        public static final StreamCodec<ByteBuf, Rooted> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Rooted::entityId,
                ByteBufCodecs.VAR_INT, Rooted::ticks, Rooted::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Cliente -> servidor: "elijo esta raza"
    public record Choose(String race) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = typeOf("choose_race");
        public static final StreamCodec<ByteBuf, Choose> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(MAX_ID), Choose::race, Choose::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> cliente: "así es el personaje de este jugador" (de sí mismo y de los que tiene cerca)
    public record AppearanceSync(UUID player, Appearance appearance) implements CustomPacketPayload {
        public static final Type<AppearanceSync> TYPE = typeOf("appearance_sync");
        public static final StreamCodec<ByteBuf, AppearanceSync> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, AppearanceSync::player,
                Appearance.STREAM_CODEC, AppearanceSync::appearance, AppearanceSync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Cliente -> servidor: "este es el personaje que me he creado" (raza y apariencia, desde la pantalla de creación)
    public record CreateCharacter(String race, Appearance appearance) implements CustomPacketPayload {
        public static final Type<CreateCharacter> TYPE = typeOf("create_character");
        public static final StreamCodec<ByteBuf, CreateCharacter> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(MAX_ID), CreateCharacter::race,
                Appearance.STREAM_CODEC, CreateCharacter::appearance, CreateCharacter::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
