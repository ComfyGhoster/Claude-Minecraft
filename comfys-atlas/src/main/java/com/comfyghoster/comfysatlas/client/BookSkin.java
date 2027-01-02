package com.comfyghoster.comfysatlas.client;

import java.util.concurrent.CompletableFuture;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.client.screen.AtlasArt;
import com.comfyghoster.comfysatlas.client.screen.BookArt;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

// La piel del libro de la mano, pintada por AtlasArt (en otro hilo, al arrancar el juego) y subida la primera vez que se ve
public final class BookSkin {
    public static final ResourceLocation SKIN = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "art/book_skin");
    public static final ResourceLocation PAGES = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "art/book_pages");

    // blank = las páginas sin dibujos, donde se imprime el mapa (HandMap)
    public record Painted(AtlasArt.Canvas skin, AtlasArt.Canvas pages, AtlasArt.Canvas blank) {
    }

    private static CompletableFuture<Painted> painting;
    private static boolean uploaded;

    private BookSkin() {
    }

    public static void prepare() {
        if (painting == null) {
            painting = CompletableFuture.supplyAsync(() -> new Painted(AtlasArt.skin(), AtlasArt.pages(256, 128, true), AtlasArt.pages(256, 128, false)),
                    Util.backgroundExecutor());
        }
    }

    public static Painted get() {
        prepare();
        Painted painted = painting.join();
        if (!uploaded) {
            uploaded = true;
            Minecraft.getInstance().getTextureManager().register(SKIN, new DynamicTexture(BookArt.image(painted.skin)));
            Minecraft.getInstance().getTextureManager().register(PAGES, new DynamicTexture(BookArt.image(painted.pages)));
        }
        return painted;
    }
}
