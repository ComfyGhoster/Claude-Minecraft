package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.Musics;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;

// Engancha el menú de historia en el juego:
// - cuando Minecraft va a abrir su menú principal, se abre el nuestro (StoryTitleScreen) en su lugar
// - mientras no hay mundo cargado (menús), suena la música del menú de Comfy's Tales si el archivo existe; si no, sigue la de
//   Minecraft. El archivo es assets/comfystales/sounds/music/menu_theme.ogg (se declara en sounds.json)
public final class TitleScreenHook {
    private static final ResourceLocation MENU_SOUND = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "menu_theme");
    private static final ResourceLocation MENU_FILE = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "sounds/music/menu_theme.ogg");
    // Entre una repetición y otra, de 1,5 a 5 s de silencio (20 ticks = 1 s)
    private static final Music MENU_MUSIC = new Music(Holder.direct(SoundEvent.createVariableRangeEvent(MENU_SOUND)), 30, 100, true);

    // Se mira una vez si el archivo de música está (hay que reiniciar el juego tras añadirlo)
    private static Boolean trackPresent;

    private TitleScreenHook() {
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (!TalesClientConfig.storyMenu()) {
            return;
        }
        // Solo las pantallas de Minecraft tal cual (no las de otro mod que las amplíe)
        Screen opening = event.getNewScreen();
        if (opening == null) {
            return;
        }
        if (opening.getClass() == TitleScreen.class) {
            event.setNewScreen(new StoryTitleScreen());
        } else if (opening.getClass() == OptionsScreen.class && !StoryTitleScreen.consumeVanillaOptionsFlag()) {
            // Los ajustes con el estilo del menú. Vuelven a la pantalla que los abrió (la actual, antes del cambio)
            event.setNewScreen(new StoryTitleScreen(StoryTitleScreen.Mode.OPTIONS, Minecraft.getInstance().screen));
        }
    }

    @SubscribeEvent
    public static void onSelectMusic(SelectMusicEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null || !TalesClientConfig.storyMenu() || !trackPresent(minecraft)) {
            return;
        }
        // Solo sustituye a la música de menú de Minecraft, no a la de los créditos ni a otras
        if (event.getOriginalMusic() == Musics.MENU || event.getMusic() == Musics.MENU) {
            event.overrideMusic(MENU_MUSIC);
        }
    }

    private static boolean trackPresent(Minecraft minecraft) {
        if (trackPresent == null) {
            trackPresent = minecraft.getResourceManager().getResource(MENU_FILE).isPresent();
            ComfysTales.LOGGER.info("Main menu music {}", trackPresent ? "found: it will play on the menu" : "not found (sounds/music/menu_theme.ogg): Minecraft's menu music stays");
        }
        return trackPresent;
    }
}
