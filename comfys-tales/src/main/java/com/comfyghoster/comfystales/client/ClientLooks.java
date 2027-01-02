package com.comfyghoster.comfystales.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Look;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EL ASPECTO DE CADA JUGADOR en este ordenador ("Personalizar"): su skin elegida, si se ve su ropa y qué armadura no se dibuja. El tuyo sale de
// SkinWardrobe; el de los demás lo cuenta el servidor. Los mixins de getSkin preguntan aquí, así la skin sale igual en todas partes
@EventBusSubscriber(modid = ComfysTales.MODID, value = Dist.CLIENT)
public final class ClientLooks {
    private static final class Entry {
        final Look look;
        ResourceLocation texture;
        boolean broken;

        Entry(Look look) {
            this.look = look;
        }
    }

    private static final Map<UUID, Entry> LOOKS = new ConcurrentHashMap<>();
    private static int counter;
    // Lo que se está probando en la pantalla (solo mientras se dibuja el muñeco)
    private static Entry preview;
    private static boolean previewing;
    private static boolean sent;

    private ClientLooks() {
    }

    // ---- De dónde salen
    public static void onSync(UUID player, Look look) {
        Minecraft mc = Minecraft.getInstance();
        // (el tuyo manda desde aquí: el aviso del servidor puede llegar tarde, con el de antes)
        if (mc.player == null || !mc.player.getUUID().equals(player)) {
            put(player, look.sanitized());
        }
    }

    private static void put(UUID player, Look look) {
        Entry old = LOOKS.put(player, new Entry(look));
        release(old);
    }

    // Te pones este aspecto: se ve ya, y se le cuenta al servidor
    static void wear(Look look) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        put(mc.player.getUUID(), look);
        if (ClientWardrobe.serverHasTales()) {
            PacketDistributor.sendToServer(new Look.Set(look));
        }
    }

    // Al entrar a un mundo, el tuyo
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.getConnection() != null && !sent) {
            sent = true;
            wear(SkinWardrobe.current());
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        sent = false;
        List<Entry> old = new ArrayList<>(LOOKS.values());
        LOOKS.clear();
        old.forEach(ClientLooks::release);
    }

    private static void release(@Nullable Entry entry) {
        if (entry != null && entry.texture != null) {
            ResourceLocation texture = entry.texture;
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().getTextureManager().release(texture));
        }
    }

    // ---- Probarse uno: el muñeco se dibuja con este aspecto y el personaje del mundo no cambia
    static void setPreview(@Nullable Look look) {
        release(preview);
        preview = look == null ? null : new Entry(look);
    }

    static void withPreview(Runnable draw) {
        previewing = preview != null;
        try {
            draw.run();
        } finally {
            previewing = false;
        }
    }

    @Nullable
    private static Entry entry(@Nullable UUID player) {
        Minecraft mc = Minecraft.getInstance();
        if (previewing && mc.player != null && mc.player.getUUID().equals(player)) {
            return preview;
        }
        return player == null ? null : LOOKS.get(player);
    }

    // ---- Lo que se dibuja
    // La skin elegida por ese jugador (o la suya de siempre)
    public static PlayerSkin skin(@Nullable UUID player, PlayerSkin own) {
        Entry entry = entry(player);
        if (entry == null || !entry.look.hasSkin() || entry.broken) {
            return own;
        }
        if (entry.texture == null) {
            if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
                return own;
            }
            entry.texture = register(entry.look.skin());
            entry.broken = entry.texture == null;
            if (entry.broken) {
                return own;
            }
        }
        // (la capa y los élitros, los de su cuenta)
        return new PlayerSkin(entry.texture, null, own.capeTexture(), own.elytraTexture(), entry.look.slim() ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, true);
    }

    // Una skin de la memoria a la tarjeta gráfica (null si la imagen está mal)
    @Nullable
    static ResourceLocation register(byte[] png) {
        if (!Look.isSkinPng(png)) {
            return null;
        }
        try {
            NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
            if (image.getWidth() != Look.SIZE || image.getHeight() != Look.SIZE) {
                image.close();
                return null;
            }
            SkinFiles.solidBase(image);
            ResourceLocation location = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "look/" + counter++);
            Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
            return location;
        } catch (IOException | RuntimeException e) {
            ComfysTales.LOGGER.warn("A player skin could not be read", e);
            return null;
        }
    }

    // ¿Va en ropa interior (y lo viste el guardarropa) o se ve la ropa de su skin?
    public static boolean naked(AbstractClientPlayer player) {
        Entry entry = entry(player.getUUID());
        return TalesClientConfig.underwearBody() && (entry == null || !entry.look.clothes());
    }

    // Con la ropa de la skin a la vista, los brazos tienen que ser los de esa skin (null = los de su personaje)
    @Nullable
    static PlayerSkin.Model model(AbstractClientPlayer player) {
        Entry entry = entry(player.getUUID());
        if (entry == null || !entry.look.clothes()) {
            return null;
        }
        return player.getSkin().model();
    }

    // ---- La armadura que no se dibuja: mientras se le dibuja, esas casillas cuentan como vacías, y luego vuelven. Vale para la de cualquier mod, y no
    // cambia nada más: ni protege menos ni desaparece del inventario
    private record Hidden(Player player, int slot, ItemStack stack) {
    }

    private static final List<Hidden> TAKEN = new ArrayList<>();

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onRenderPre(RenderPlayerEvent.Pre event) {
        restore();
        Entry entry = entry(event.getEntity().getUUID());
        if (entry == null || entry.look.hidden() == 0) {
            return;
        }
        NonNullList<ItemStack> armor = event.getEntity().getInventory().armor;
        for (int i = 0; i < 4; i++) {
            // (en el inventario van de las botas al casco)
            int slot = 3 - i;
            if (entry.look.hides(i) && !armor.get(slot).isEmpty()) {
                TAKEN.add(new Hidden(event.getEntity(), slot, armor.get(slot)));
                armor.set(slot, ItemStack.EMPTY);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onRenderPost(RenderPlayerEvent.Post event) {
        restore();
    }

    // (si otro mod canceló el dibujo y no hubo "Post": antes de que nadie más mire el inventario)
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onTickStart(ClientTickEvent.Pre event) {
        restore();
    }

    private static void restore() {
        if (TAKEN.isEmpty()) {
            return;
        }
        Collections.reverse(TAKEN);
        for (Hidden one : TAKEN) {
            one.player().getInventory().armor.set(one.slot(), one.stack());
        }
        TAKEN.clear();
    }
}
