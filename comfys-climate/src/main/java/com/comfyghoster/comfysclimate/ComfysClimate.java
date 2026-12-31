package com.comfyghoster.comfysclimate;

import java.util.function.Supplier;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// Comfy's Climate: un sistema de FRÍO y CALOR justo (ver Climate). Cada jugador tiene una temperatura del cuerpo, de -100 (congelándose)
// a +100 (asándose), que va siguiendo poco a poco a la del sitio donde está. Se guarda con el jugador (sobrevive a salir del mundo) y
// vuelve a 0 al morir
@Mod(ComfysClimate.MODID)
public class ComfysClimate {
    public static final String MODID = "comfysclimate";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID);
    // La temperatura del cuerpo (-100 a 100)
    public static final Supplier<AttachmentType<Float>> BODY = ATTACHMENTS.register("body",
            () -> AttachmentType.builder(() -> 0.0f).serialize(Codec.FLOAT).build());

    public ComfysClimate(IEventBus modEventBus, ModContainer container) {
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(ClimateNetwork::register);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }
}
