package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.intro.IntroScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.Musics;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;

// Engancha el menú de historia en el juego:
// - cuando Minecraft va a abrir su menú principal, se abre el nuestro (StoryTitleScreen) en su lugar; la primera vez, con la
//   intro delante (IntroScreen)
// - cuando va a abrir sus Opciones, se abren los ajustes de Tales (TalesOptionsScreen)
// - mientras no hay mundo cargado (menús), suena la música del menú de Comfy's Tales si el archivo existe; si no, sigue la de
//   Minecraft. El archivo es assets/comfystales/sounds/music/menu_theme.ogg (se declara en sounds.json)
public final class TitleScreenHook {
    private static final ResourceLocation MENU_SOUND = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "menu_theme");
    private static final ResourceLocation MENU_FILE = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "sounds/music/menu_theme.ogg");
    // Empieza casi enseguida y entre una repetición y otra apenas hay silencio (0 a 1 s; 20 ticks = 1 s)
    private static final Music MENU_MUSIC = new Music(Holder.direct(SoundEvent.createVariableRangeEvent(MENU_SOUND)), 0, 20, true);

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
        if (opening == StoryTitleScreen.classicTitle()) {
            return;
        }
        if (opening.getClass() == TitleScreen.class) {
            // La primera vez en cada partida, la intro (que acaba en el menú); después, el menú directamente
            event.setNewScreen(IntroScreen.claimStartup() ? new IntroScreen(false) : new StoryTitleScreen());
        } else if (opening.getClass() == OptionsScreen.class && opening != StoryTitleScreen.classicOptions()) {
            // Los ajustes con el estilo del menú. Vuelven a la pantalla que los abrió (la actual, antes del cambio)
            event.setNewScreen(new TalesOptionsScreen(Minecraft.getInstance().screen));
        }
    }

    // En el menú clásico (abierto desde Más opciones) hay un botón para volver al de Tales
    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() == StoryTitleScreen.classicTitle()) {
            event.addListener(Button.builder(Component.translatable("menu.comfystales.classic_title_back"),
                    b -> Minecraft.getInstance().setScreen(new StoryTitleScreen())).bounds(6, 6, 130, 20).build());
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
