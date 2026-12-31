package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.PlayerRaces;
import com.comfyghoster.comfystales.Race;
import com.comfyghoster.comfystales.RacePayloads;
import com.comfyghoster.comfystales.Races;
import com.mojang.authlib.GameProfile;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

// La pantalla de creación de personaje (sustituye a la antigua de elegir raza): un salón oscuro, como el de un MMORPG, con el personaje
// en el centro bajo un foco y, alrededor, todo lo que se elige: raza, cuerpo (género, brazos, altura, músculo, piel), rostro (ojos),
// cabello (peinado y color), barba y un probador de armaduras. Solo se abre al empezar el mundo (o con /raza, para los administradores).
// El personaje de la vista previa es un jugador "de mentira" (no está en el mundo) con su propio identificador: se dibuja con el MISMO
// dibujado que los jugadores (CharacterLayer, NakedLayer, ElfLayer, la armadura...), así que se ve exactamente como quedará
public final class CharacterScreen extends Screen {
    private static final int GOLD = 0xFFD9B865;
    private static final int GOLD_DIM = 0xFF8C7440;
    private static final int TEXT = 0xFFE8E2D6;
    private static final int TEXT_DIM = 0xFF9C9488;
    private static final int PANEL = 0xD0120E14;
    private static final String KEY = "screen." + ComfysTales.MODID + ".creator.";

    private enum Tab { RACE, BODY, FACE, HAIR, BEARD, TATTOO, GEAR }

    // Las armaduras del probador (solo para ver cómo queda: no se dan): TODAS las del juego, también las de otros mods. Cada conjunto son
    // las piezas de un mismo mod y material (casco, peto, perneras y botas; puede faltar alguna). La primera, "ninguna"
    private record ArmorSet(Component name, String mod, ItemStack[] pieces) {
    }

    private final List<ArmorSet> armorSets = armorSets();

    private final boolean firstTime;
    private Appearance draft;
    private com.comfyghoster.comfystales.Face face;
    private com.comfyghoster.comfystales.Tattoos tattoos;
    // Pestaña Tatuajes: la zona y la categoría que se están viendo
    private int tattooZone;
    private int tattooCategory;
    private Race race;
    private Tab tab = Tab.RACE;
    private int armor;

    private final UUID previewId = UUID.randomUUID();
    private RemotePlayer preview;
    private float yaw = 200.0f;
    private float targetYaw = 200.0f;
    private boolean draggingModel;
    private double dragStartX;
    private float dragStartYaw;
    private String draggingSlider;
    private int ticks;
    private SoundInstance music;

    // Lo que se puede pulsar este fotograma (se rellena al dibujar)
    private record Hit(int x, int y, int w, int h, Runnable action, String slider) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Hit> hits = new ArrayList<>();

    public CharacterScreen(boolean firstTime) {
        super(Component.translatable(KEY + "title"));
        this.firstTime = firstTime;
        Minecraft mc = Minecraft.getInstance();
        Appearance current = mc.player != null ? ClientAppearance.of(mc.player) : null;
        this.draft = current != null ? current : Appearance.DEFAULT.withCustom(true);
        this.face = mc.player != null ? ClientFaces.of(mc.player) : com.comfyghoster.comfystales.Face.DEFAULT;
        this.tattoos = mc.player != null ? ClientTattoos.of(mc.player).sanitized() : com.comfyghoster.comfystales.Tattoos.NONE.sanitized();
        int firstDesign = com.comfyghoster.comfystales.Tattoos.design(this.tattoos.at(0));
        this.tattooCategory = firstDesign != 0 ? com.comfyghoster.comfystales.Tattoos.CATEGORY[firstDesign] : 0;
        Race known = Races.byId(ClientRaces.race());
        this.race = known != null ? known : Races.ALL.get(0);
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        if (preview == null && mc.level != null) {
            // (con TU skin; si se elige una cara de Minecraft, con esa cabeza)
            preview = new RemotePlayer(mc.level, new GameProfile(previewId, "Preview")) {
                @Override
                public net.minecraft.client.resources.PlayerSkin getSkin() {
                    return mc.player != null ? skinWith(face.preset()) : super.getSkin();
                }

                // La segunda capa de la skin (pelo en relieve, chaqueta, mangas...): las mismas partes que tienes activadas tú. Este
                // jugador de mentira las tenía todas apagadas, y la cabeza se veía cuadrada, sin el pelo de la skin
                @Override
                public boolean isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart part) {
                    return mc.player == null || mc.player.isModelPartShown(part);
                }
            };
            syncPreview();
        }
        // (al cambiar el tamaño de la ventana durante la introducción, la música ya acabada no vuelve)
        if (music == null && introStart < 0L) {
            startMusic();
        }
    }

    // La música del salón: la propia de esta pantalla si ya está en el mod (sounds.json: music.character_creation) o, si no, la del menú
    private void startMusic() {
        Minecraft mc = Minecraft.getInstance();
        mc.getMusicManager().stopPlaying();
        ResourceLocation own = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "music.character_creation");
        ResourceLocation menu = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "menu_theme");
        ResourceLocation id = mc.getSoundManager().getSoundEvent(own) != null ? own : menu;
        if (mc.getSoundManager().getSoundEvent(id) == null) {
            return;
        }
        music = new SimpleSoundInstance(id, SoundSource.MUSIC, 0.8f, 1.0f, RandomSource.create(), true, 0,
                SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true);
        mc.getSoundManager().play(music);
    }

    @Override
    public void removed() {
        if (music != null) {
            Minecraft.getInstance().getSoundManager().stop(music);
            music = null;
        }
        ClientAppearance.clearPreview(previewId);
        ClientFaces.clearPreview(previewId);
        ClientTattoos.clearPreview(previewId);
        ClientFaces.forceExpression(previewId, null);
        PlayerRaces.setKnown(previewId, "");
        ClientRaces.creatorClosed();
        // (las texturas de todo lo que se probó)
        ClientAppearance.clearPainted();
        super.removed();
    }

    // El maniquí con lo elegido: apariencia, raza, altura y la armadura del probador
    private void syncPreview() {
        if (preview == null) {
            return;
        }
        if (draft.female() && tab == Tab.BEARD) {
            tab = Tab.HAIR;
        }
        ClientAppearance.setPreview(previewId, draft);
        ClientFaces.setPreview(previewId, face);
        ClientTattoos.setPreview(previewId, tattoos);
        PlayerRaces.setKnown(previewId, race.id());
        var scale = preview.getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.setBaseValue(draft.height());
        }
        EquipmentSlot[] slots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
        ArmorSet set = armorSets.get(Mth.clamp(armor, 0, armorSets.size() - 1));
        for (int i = 0; i < slots.length; i++) {
            ItemStack piece = set.pieces()[i];
            preview.setItemSlot(slots[i], piece == null ? ItemStack.EMPTY : piece.copy());
        }
    }

    // Todas las armaduras del juego, agrupadas por mod y material: primero las de Minecraft y luego las de cada mod (por su nombre)
    private static List<ArmorSet> armorSets() {
        java.util.Map<String, ItemStack[]> groups = new java.util.LinkedHashMap<>();
        for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (!(item instanceof net.minecraft.world.item.ArmorItem armorItem)) {
                continue;
            }
            int index = switch (armorItem.getEquipmentSlot()) {
                case HEAD -> 0;
                case CHEST -> 1;
                case LEGS -> 2;
                case FEET -> 3;
                // (las de los caballos y los lobos no van en una persona)
                default -> -1;
            };
            if (index < 0) {
                continue;
            }
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            String material = armorItem.getMaterial().unwrapKey().map(key -> key.location().toString()).orElse("?");
            ItemStack[] pieces = groups.computeIfAbsent(id.getNamespace() + "|" + material, key -> new ItemStack[4]);
            if (pieces[index] == null) {
                pieces[index] = new ItemStack(item);
            }
        }
        List<ArmorSet> sets = new ArrayList<>();
        for (java.util.Map.Entry<String, ItemStack[]> entry : groups.entrySet()) {
            String namespace = entry.getKey().substring(0, entry.getKey().indexOf('|'));
            ItemStack[] pieces = entry.getValue();
            // Solo los conjuntos completos (casco, peto, perneras y botas)
            if (java.util.Arrays.stream(pieces).anyMatch(java.util.Objects::isNull)) {
                continue;
            }
            ItemStack named = pieces[1] != null ? pieces[1] : java.util.Arrays.stream(pieces).filter(java.util.Objects::nonNull).findFirst()
                    .orElse(ItemStack.EMPTY);
            String mod = net.neoforged.fml.ModList.get().getModContainerById(namespace).map(c -> c.getModInfo().getDisplayName())
                    .orElse(namespace);
            sets.add(new ArmorSet(named.getHoverName(), mod, pieces));
        }
        sets.sort(java.util.Comparator.comparing((ArmorSet set) -> !set.mod().equals("Minecraft")).thenComparing(ArmorSet::mod,
                String.CASE_INSENSITIVE_ORDER));
        sets.add(0, new ArmorSet(Component.translatable(KEY + "armor.none"), "", new ItemStack[4]));
        return sets;
    }

    @Override
    public void tick() {
        ticks++;
        if (introStart >= 0L && introElapsed() >= INTRO_END) {
            finishIntro();
        }
        if (preview != null) {
            preview.tickCount++;
        }
        if (!draggingModel) {
            yaw += (targetYaw - yaw) * 0.25f;
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        // La primera vez hay que crear el personaje (si se cerrara, se volvería a preguntar al entrar)
        return !firstTime;
    }

    // ¿Es la creación del personaje de la primera vez? (CreatorHold: entonces el mundo espera)
    boolean isFirstTime() {
        return firstTime;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ================================================================ dibujo
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // (el salón se dibuja en render: sin el desenfoque ni el oscurecido de siempre)
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // La introducción (tras "Comenzar aventura"): primero el salón se funde a negro; luego, solo el fondo negro y las letras
        long intro = introElapsed();
        if (intro >= INTRO_FADE) {
            renderIntro(g, intro);
            return;
        }
        renderSalon(g, mouseX, mouseY, partialTick);
        if (intro >= 0L) {
            int a = Math.round(255 * Mth.clamp(intro / (float) INTRO_FADE, 0.0f, 1.0f));
            g.pose().pushPose();
            g.pose().translate(0.0f, 0.0f, 500.0f);
            g.fill(0, 0, width, height, a << 24);
            g.pose().popPose();
        }
    }

    private void renderSalon(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        float time = ticks + partialTick;
        CharacterSalon.render(g, width, height, time);
        // Título
        g.pose().pushPose();
        g.pose().translate(width / 2.0f, 10.0f, 0.0f);
        g.pose().scale(1.5f, 1.5f, 1.0f);
        Component title = Component.translatable(KEY + "title").withStyle(ChatFormatting.BOLD);
        g.drawString(font, title, -font.width(title) / 2, 0, GOLD, true);
        g.pose().popPose();
        int lineW = 140;
        g.fill(width / 2 - lineW / 2, 26, width / 2 + lineW / 2, 27, GOLD_DIM);
        // El personaje
        renderModel(g, time);
        renderTabs(g, mouseX, mouseY);
        renderOptions(g, mouseX, mouseY);
        renderBottom(g, mouseX, mouseY);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private int panelTop() {
        return 36;
    }

    private int panelBottom() {
        return height - 40;
    }

    private void renderModel(GuiGraphics g, float time) {
        // (recién entrado al mundo, antes del primer fotograma, Minecraft aún no tiene cámara y dibujar a alguien cerraba el juego)
        if (preview == null || Minecraft.getInstance().getEntityRenderDispatcher().camera == null) {
            return;
        }
        int cx = width / 2;
        int floor = panelBottom() - 6;
        float size = Math.min(height * 0.29f, (width - 330) * 0.42f);
        size = Math.max(size, 40.0f);
        preview.yBodyRot = yaw;
        preview.yBodyRotO = yaw;
        preview.setYRot(yaw);
        preview.yRotO = yaw;
        preview.yHeadRot = yaw;
        preview.yHeadRotO = yaw;
        preview.setXRot(0.0f);
        preview.xRotO = 0.0f;
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf().rotateX(-8.0f * Mth.DEG_TO_RAD);
        pose.mul(camera);
        // (sin el nombre flotante encima: Minecraft no dibuja nombres con la interfaz oculta)
        Minecraft mc = Minecraft.getInstance();
        boolean hideGui = mc.options.hideGui;
        mc.options.hideGui = true;
        try {
            InventoryScreen.renderEntityInInventory(g, cx, floor, size, new Vector3f(0.0f, 0.0f, 0.0f), pose, camera, preview);
        } finally {
            mc.options.hideGui = hideGui;
        }
        // La pista de girar
        Component hint = Component.translatable(KEY + "rotate");
        g.drawString(font, hint, cx - font.width(hint) / 2, floor + 6, TEXT_DIM, false);
    }

    // ---- las pestañas de la izquierda
    private void renderTabs(GuiGraphics g, int mouseX, int mouseY) {
        int x = 12;
        int y = panelTop();
        int w = 110;
        panel(g, x, y, w, Tab.values().length * 22 + 10);
        int row = y + 6;
        for (Tab t : Tab.values()) {
            if (t == Tab.BEARD && draft.female()) {
                continue;
            }
            boolean selected = t == tab;
            boolean hover = mouseX >= x + 4 && mouseX < x + w - 4 && mouseY >= row && mouseY < row + 18;
            if (selected) {
                g.fill(x + 4, row, x + w - 4, row + 18, 0x55D9B865);
                g.fill(x + 4, row, x + 6, row + 18, GOLD);
            } else if (hover) {
                g.fill(x + 4, row, x + w - 4, row + 18, 0x22FFFFFF);
            }
            g.drawString(font, Component.translatable(KEY + "tab." + t.name().toLowerCase(java.util.Locale.ROOT)), x + 12, row + 5, selected ? GOLD : TEXT, false);
            Tab target = t;
            hits.add(new Hit(x + 4, row, w - 8, 18, () -> {
                tab = target;
                click();
            }, null));
            row += 22;
        }
    }

    // ---- las opciones de la derecha
    private int optionsX() {
        return width - 12 - optionsW();
    }

    private int optionsW() {
        return Math.min(170, Math.max(140, width / 4));
    }

    private void renderOptions(GuiGraphics g, int mouseX, int mouseY) {
        int x = optionsX();
        int w = optionsW();
        int top = panelTop();
        panel(g, x, top, w, panelBottom() - top);
        g.drawString(font, Component.translatable(KEY + "tab." + tab.name().toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.BOLD), x + 8, top + 7,
                GOLD, false);
        g.fill(x + 8, top + 18, x + w - 8, top + 19, GOLD_DIM);
        int y = top + 25;
        int inner = w - 16;
        switch (tab) {
            case RACE -> {
                // Una tarjeta por raza (con su icono): se elige pulsándola
                g.drawString(font, Component.translatable(KEY + "race_pick"), x + 8, y, TEXT_DIM, false);
                y += 12;
                for (Race option : Races.ALL) {
                    boolean selected = option == race;
                    boolean hover = mouseX >= x + 8 && mouseX < x + 8 + inner && mouseY >= y && mouseY < y + 22;
                    g.fill(x + 8, y, x + 8 + inner, y + 22, selected ? 0x66D9B865 : hover ? 0x33FFFFFF : 0x40000000);
                    if (selected) {
                        g.fill(x + 8, y, x + 10, y + 22, GOLD);
                    }
                    g.renderItem(new ItemStack(option.icon()), x + 13, y + 3);
                    g.drawString(font, Component.translatable(option.nameKey()), x + 34, y + 7, selected ? GOLD : TEXT, false);
                    Race target = option;
                    hits.add(new Hit(x + 8, y, inner, 22, () -> {
                        race = target;
                        click();
                        syncPreview();
                    }, null));
                    y += 25;
                }
                y += 4;
                // Primero sus rasgos (siempre caben) y después su historia
                for (int i = 0; i < race.traits(); i++) {
                    y = paragraph(g, x + 8, y, inner, Component.literal("• ").append(Component.translatable(race.nameKey() + ".trait." + i)),
                            TEXT);
                }
                y += 4;
                y = paragraph(g, x + 8, y, inner, Component.translatable(race.nameKey() + ".lore"), TEXT_DIM);
            }
            case BODY -> {
                y = choice(g, x + 8, y, inner, Component.translatable(KEY + "gender"),
                        Component.translatable(KEY + (draft.female() ? "female" : "male")), () -> set(draft.withFemale(!draft.female())),
                        () -> set(draft.withFemale(!draft.female())));
                y = choice(g, x + 8, y, inner, Component.translatable(KEY + "arms"),
                        Component.translatable(KEY + (draft.slimArms() ? "arms_slim" : "arms_wide")),
                        () -> set(draft.withSlimArms(!draft.slimArms())), () -> set(draft.withSlimArms(!draft.slimArms())));
                float metres = draft.height() * 1.8f;
                y = slider(g, x + 8, y, inner, "height", Component.translatable(KEY + "height"),
                        Component.literal(String.format("%.2f m", metres)),
                        (draft.height() - Appearance.MIN_HEIGHT) / (Appearance.MAX_HEIGHT - Appearance.MIN_HEIGHT), mouseX, mouseY);
                y = slider(g, x + 8, y, inner, "muscle", Component.translatable(KEY + "muscle"),
                        Component.translatable(KEY + "muscle." + Math.min(3, (int) (draft.muscle() * 4.0f))), draft.muscle(), mouseX, mouseY);
                // Tono de piel: el primero es el de su skin (el de su cara), y luego los demás
                int[] tones = new int[Appearance.SKIN_TONES.length + 1];
                tones[0] = Minecraft.getInstance().player != null ? NakedSkins.skinToneOf(FaceSkins.with(FaceSkins.raw(Minecraft.getInstance().player), face.preset(), -1).texture())
                        : Appearance.SKIN_TONES[2];
                System.arraycopy(Appearance.SKIN_TONES, 0, tones, 1, Appearance.SKIN_TONES.length);
                Component toneLabel = Component.translatable(KEY + "skin").append(draft.skinTone() < 0
                        ? Component.literal(": ").append(Component.translatable(KEY + (face.preset() > 0 ? "skin_face" : "skin_own"))) : Component.empty());
                y = swatches(g, x + 8, y, inner, toneLabel, tones, draft.skinTone() + 1, i -> set(draft.withSkinTone(i - 1)));
                y = paragraph(g, x + 8, y - 2, inner, Component.translatable(KEY + (face.preset() > 0 ? "skin_note_face" : "skin_note")), TEXT_DIM);
            }
            case FACE -> {
                y = faceOptions(g, x + 8, y, inner, mouseX, mouseY);
            }
            case HAIR -> {
                y = choice(g, x + 8, y, inner, Component.translatable(KEY + "hair"),
                        hairName(draft.hairStyle()), () -> stepHair(-1),
                        () -> stepHair(1));
                // El muestrario ocupa lo que sobra entre el nombre y lo de abajo (los colores y las orejas)
                int perRow = Math.max(1, (inner + 3) / 15);
                int below = (Appearance.HAIR_COLORS.length + perRow - 1) / perRow * 15 + (compact() ? 13 : 18) + (compact() ? 28 : 33);
                y = hairGrid(g, x + 8, y - 3, inner, panelBottom() - below - y, mouseX, mouseY);
                y = swatches(g, x + 8, y, inner, Component.translatable(KEY + "hair_color"), Appearance.HAIR_COLORS, draft.hairColor(),
                        i -> set(draft.withHairColor(i)));
                // Las orejas planas (del tono de su piel)
                int ears = Appearance.EAR_STYLES.length;
                y = choice(g, x + 8, y, inner, Component.translatable(KEY + "ears"),
                        Component.translatable(KEY + "ears." + Appearance.EAR_STYLES[draft.earStyle()]),
                        () -> set(draft.withEarStyle((draft.earStyle() + ears - 1) % ears)),
                        () -> set(draft.withEarStyle((draft.earStyle() + 1) % ears)));
            }
            case BEARD -> {
                int count = Appearance.BEARD_STYLES.length;
                y = choice(g, x + 8, y, inner, Component.translatable(KEY + "beard"),
                        Component.translatable(KEY + "beard." + Appearance.BEARD_STYLES[draft.beardStyle()]),
                        () -> set(draft.withBeardStyle((draft.beardStyle() + count - 1) % count)),
                        () -> set(draft.withBeardStyle((draft.beardStyle() + 1) % count)));
                y = paragraph(g, x + 8, y, inner, Component.translatable(KEY + "beard_note"), TEXT_DIM);
            }
            case TATTOO -> y = tattooOptions(g, x + 8, y, inner);
            case GEAR -> {
                int count = armorSets.size();
                ArmorSet set = armorSets.get(Mth.clamp(armor, 0, count - 1));
                // (el nombre, recortado si no cabe entre las flechas)
                String name = font.plainSubstrByWidth(set.name().getString(), inner - 34);
                y = choice(g, x + 8, y, inner, Component.translatable(KEY + "armor"), Component.literal(name), () -> {
                    armor = (armor + count - 1) % count;
                    syncPreview();
                }, () -> {
                    armor = (armor + 1) % count;
                    syncPreview();
                });
                // (si el nombre no cabía, entero debajo)
                if (!name.equals(set.name().getString())) {
                    y = paragraph(g, x + 8, y - 2, inner, set.name(), TEXT);
                }
                if (!set.mod().isEmpty()) {
                    y = paragraph(g, x + 8, y - 2, inner, Component.translatable(KEY + "armor_mod", set.mod()), GOLD_DIM);
                }
                y = paragraph(g, x + 8, y, inner, Component.translatable(KEY + "armor_count", armor + 1, count), TEXT_DIM);
                y += 2;
                y = paragraph(g, x + 8, y, inner, Component.translatable(KEY + "armor_note"), TEXT_DIM);
            }
        }
    }

    // ---- abajo: aleatorio y comenzar
    private void renderBottom(GuiGraphics g, int mouseX, int mouseY) {
        int y = height - 30;
        int cx = width / 2;
        button(g, cx - 152, y, 100, 20, Component.translatable(KEY + "random"), false, mouseX, mouseY, this::randomize);
        button(g, cx - 44, y, 196, 20, Component.translatable(KEY + "start"), true, mouseX, mouseY, this::confirm);
    }

    // ================================================================ controles
    private void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + 1, GOLD_DIM);
        g.fill(x, y + h - 1, x + w, y + h, GOLD_DIM);
        g.fill(x, y, x + 1, y + h, GOLD_DIM);
        g.fill(x + w - 1, y, x + w, y + h, GOLD_DIM);
        // Esquinas doradas
        for (int[] c : new int[][] { { x, y }, { x + w - 3, y }, { x, y + h - 3 }, { x + w - 3, y + h - 3 } }) {
            g.fill(c[0], c[1], c[0] + 3, c[1] + 3, GOLD);
        }
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component label, boolean primary, int mouseX, int mouseY,
            Runnable action) {
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        g.fill(x, y, x + w, y + h, primary ? (hover ? 0xF07A5A22 : 0xE05A4218) : (hover ? 0xE02A2430 : 0xD0181420));
        int border = primary ? GOLD : GOLD_DIM;
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2, primary ? 0xFFFFF0C8 : TEXT, true);
        hits.add(new Hit(x, y, w, h, action, null));
    }

    // "Etiqueta" arriba y "‹ valor ›" debajo
    // ---- La pestaña "Cara": la de la skin o una propia (ojos, color, pestañas, cejas, boca, labios, expresiones) y botones para probar
    private ClientFaces.Expression testExpression = ClientFaces.Expression.NEUTRAL;
    private int facePart;

    private void setFace(com.comfyghoster.comfystales.Face next) {
        face = next;
        syncPreview();
    }

    // ---- de dónde sale la cara: 0 = la de tu skin, 1 a 9 = las de Minecraft, 10 = la propia
    private static final int FACES = com.comfyghoster.comfystales.Face.MINECRAFT.length + 2;

    // Tu skin, con esa cara de Minecraft (0 = tal cual) y el tono de piel elegido
    private net.minecraft.client.resources.PlayerSkin skinWith(int preset) {
        return FaceSkins.with(FaceSkins.raw(Minecraft.getInstance().player), preset, draft.skinRgb());
    }

    private static Component faceName(int source) {
        return Component.translatable(KEY + (source == 0 ? "face.skin" : source == FACES - 1 ? "face.custom"
                : "face." + com.comfyghoster.comfystales.Face.MINECRAFT[source - 1]));
    }

    // Las caras, en miniatura (con su segunda capa: el flequillo, el pelo en relieve). Con poco sitio, todas en una fila y más pequeñas
    private int faceGrid(GuiGraphics g, int x, int y, int w, boolean small, int mouseX, int mouseY) {
        if (Minecraft.getInstance().player == null) {
            return y;
        }
        int current = face.custom() ? FACES - 1 : face.preset();
        int columns = small ? FACES : 6;
        int cell = w / columns;
        int size = small ? 8 : 16;
        int gap = small ? 1 : 2;
        int hovered = -1;
        for (int i = 0; i < FACES; i++) {
            int cx = x + i % columns * cell;
            int cy = y + i / columns * cell;
            boolean selected = i == current;
            boolean over = mouseX >= cx && mouseX < cx + cell - gap && mouseY >= cy && mouseY < cy + cell - gap;
            g.fill(cx, cy, cx + cell - gap, cy + cell - gap, selected ? GOLD : over ? 0x60FFFFFF : 0x40000000);
            if (over) {
                hovered = i;
            }
            int fx = cx + (cell - gap - size) / 2;
            int fy = cy + (cell - gap - size) / 2;
            int source = i;
            boolean own = i == FACES - 1;
            net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, skinWith(own ? 0 : i).texture(), fx, fy, size, !own, false);
            if (own) {
                // (la propia, como se ve puesta: pintada encima de la de tu skin)
                int tone = draft.skinRgb() >= 0 ? draft.skinRgb() : NakedSkins.skinToneOf(skinWith(0).texture());
                int brow = draft.ownHair() ? 0x3A281C : FacePainter.shade(0xFF000000 | draft.hairRgb(), 0.8) & 0xFFFFFF;
                int[] pixels = FacePainter.paint(face.withCustom(true), tone & 0xFFFFFF, brow, ClientFaces.Expression.NEUTRAL, false,
                        ClientFaces.MouthPose.CLOSED);
                int dot = size / 8;
                for (int p = 0; p < 64; p++) {
                    if (pixels[p] != 0) {
                        g.fill(fx + p % 8 * dot, fy + p / 8 * dot, fx + p % 8 * dot + dot, fy + p / 8 * dot + dot, pixels[p]);
                    }
                }
            }
            hits.add(new Hit(cx, cy, cell - gap, cell - gap, () -> {
                setFace(own ? face.withCustom(true) : face.withPreset(source));
                click();
            }, null));
        }
        if (hovered >= 0 && hovered != current) {
            g.renderTooltip(font, faceName(hovered), mouseX, mouseY);
        }
        return y + (FACES + columns - 1) / columns * cell + 3;
    }

    private int faceOptions(GuiGraphics g, int x, int y, int inner, int mouseX, int mouseY) {
        com.comfyghoster.comfystales.Face f = face;
        // (la cara propia tiene muchas opciones debajo: si la ventana es baja, el muestrario va en pequeño)
        boolean small = f.custom() && height < 300;
        g.drawString(font, Component.translatable(KEY + "face").append(": ").withColor(TEXT_DIM)
                .append(faceName(f.custom() ? FACES - 1 : f.preset()).copy().withColor(TEXT)), x, y, TEXT, false);
        y = faceGrid(g, x, y + 11, inner, small, mouseX, mouseY);
        if (f.preset() > 0) {
            y = paragraph(g, x, y, inner, Component.translatable(KEY + "face.minecraft_note"), TEXT_DIM);
        } else if (!f.custom()) {
            y = paragraph(g, x, y, inner, Component.translatable(KEY + "face.skin_note"), TEXT_DIM);
        } else {
            // (en partes, para que quepa también en una ventana pequeña: ojos, cejas y pestañas, boca, y probarla)
            y = choice(g, x, y, inner, Component.translatable(KEY + "face.part"), Component.translatable(KEY + "face.part." + (facePart == 0 ? "eyes" : facePart == 1 ? "brows" : facePart == 2 ? "mouth" : "try")),
                    () -> facePart = (facePart + 3) % 4, () -> facePart = (facePart + 1) % 4);
        }
        if (f.custom() && facePart == 0) {
            int eyes = com.comfyghoster.comfystales.Face.EYE_STYLES.length;
            y = choice(g, x, y, inner, Component.translatable(KEY + "face.eyes"),
                    Component.translatable(KEY + "face.eyes." + com.comfyghoster.comfystales.Face.EYE_STYLES[f.eyeStyle()]),
                    () -> setFace(f.withEyeStyle((f.eyeStyle() + eyes - 1) % eyes)), () -> setFace(f.withEyeStyle((f.eyeStyle() + 1) % eyes)));
            y = swatches(g, x, y, inner, Component.translatable(KEY + "face.eye_color"), com.comfyghoster.comfystales.Face.EYE_COLORS,
                    f.eyeColor(), i -> setFace(face.withEyeColor(i)));
        }
        if (f.custom() && facePart == 1) {
            y = choice(g, x, y, inner, Component.translatable(KEY + "face.lashes"), Component.translatable(KEY + (f.lashes() ? "yes" : "no")),
                    () -> setFace(f.withLashes(!f.lashes())), () -> setFace(f.withLashes(!f.lashes())));
            int brows = com.comfyghoster.comfystales.Face.BROW_STYLES.length;
            y = choice(g, x, y, inner, Component.translatable(KEY + "face.brows"),
                    Component.translatable(KEY + "face.brows." + com.comfyghoster.comfystales.Face.BROW_STYLES[f.brows()]),
                    () -> setFace(f.withBrows((f.brows() + brows - 1) % brows)), () -> setFace(f.withBrows((f.brows() + 1) % brows)));
        }
        if (f.custom() && facePart == 2) {
            int mouths = com.comfyghoster.comfystales.Face.MOUTH_STYLES.length;
            y = choice(g, x, y, inner, Component.translatable(KEY + "face.mouth"),
                    Component.translatable(KEY + "face.mouth." + com.comfyghoster.comfystales.Face.MOUTH_STYLES[f.mouthStyle()]),
                    () -> setFace(f.withMouthStyle((f.mouthStyle() + mouths - 1) % mouths)),
                    () -> setFace(f.withMouthStyle((f.mouthStyle() + 1) % mouths)));
            int[] lips = com.comfyghoster.comfystales.Face.LIP_COLORS.clone();
            lips[0] = 0xB0706A;
            y = swatches(g, x, y, inner, Component.translatable(KEY + "face.lips"), lips, f.lipColor(), i -> setFace(face.withLipColor(i)));
            y = choice(g, x, y, inner, Component.translatable(KEY + "face.expressions"),
                    Component.translatable(KEY + (f.expressions() ? "yes" : "no")), () -> setFace(f.withExpressions(!f.expressions())),
                    () -> setFace(f.withExpressions(!f.expressions())));
        }
        if (f.custom() && facePart == 3) {
            int count = ClientFaces.Expression.values().length;
            y = choice(g, x, y, inner, Component.translatable(KEY + "face.try"),
                    Component.translatable(KEY + "face.expr." + testExpression.name().toLowerCase(java.util.Locale.ROOT)),
                    () -> setTestExpression(ClientFaces.Expression.values()[(testExpression.ordinal() + count - 1) % count]),
                    () -> setTestExpression(ClientFaces.Expression.values()[(testExpression.ordinal() + 1) % count]));
        }
        if (!f.custom() || facePart == 3) {
            y = choice(g, x, y, inner, Component.translatable(KEY + "face.talk"), Component.translatable(KEY + "face.talk_go"),
                this::testTalk, this::testTalk);
        }
        return y;
    }

    // ---- Pestaña TATUAJES: zona, categoría, diseño de esa categoría, tinta, desvaído y espejo (y quitar todos)
    private void setTattoos(com.comfyghoster.comfystales.Tattoos next) {
        tattoos = next;
        syncPreview();
    }

    private int tattooOptions(GuiGraphics g, int x, int y, int inner) {
        String[] zones = com.comfyghoster.comfystales.Tattoos.ZONES;
        String[] designs = com.comfyghoster.comfystales.Tattoos.DESIGNS;
        String[] categories = com.comfyghoster.comfystales.Tattoos.CATEGORIES;
        int[] categoryOf = com.comfyghoster.comfystales.Tattoos.CATEGORY;
        int zones_n = zones.length;
        y = choice(g, x, y, inner, Component.translatable(KEY + "tattoo.zone"), Component.translatable(KEY + "tattoo.zone." + zones[tattooZone]),
                () -> pickZone((tattooZone + zones_n - 1) % zones_n), () -> pickZone((tattooZone + 1) % zones_n));
        int packed = tattoos.at(tattooZone);
        int design = com.comfyghoster.comfystales.Tattoos.design(packed);
        int cats = categories.length;
        y = choice(g, x, y, inner, Component.translatable(KEY + "tattoo.category"),
                Component.translatable(KEY + "tattoo.category." + categories[tattooCategory]),
                () -> tattooCategory = (tattooCategory + cats - 1) % cats, () -> tattooCategory = (tattooCategory + 1) % cats);
        // Los diseños de esta categoría (más "ninguno")
        java.util.List<Integer> list = new java.util.ArrayList<>();
        list.add(0);
        for (int i = 1; i < designs.length; i++) {
            if (categoryOf[i] == tattooCategory) {
                list.add(i);
            }
        }
        int pos = Math.max(0, list.indexOf(design));
        int n = list.size();
        Component name = list.contains(design) ? Component.translatable(KEY + "tattoo.design." + designs[design])
                : Component.translatable(KEY + "tattoo.other", Component.translatable(KEY + "tattoo.design." + designs[design]));
        // (recortado si no cabe entre las flechas)
        Component shown = Component.literal(font.plainSubstrByWidth(name.getString(), inner - 34));
        y = choice(g, x, y, inner, Component.translatable(KEY + "tattoo.design"), shown,
                () -> setDesign(list.get((pos + n - 1) % n)), () -> setDesign(list.get((pos + 1) % n)));
        if (design != 0) {
            y = swatches(g, x, y, inner, Component.translatable(KEY + "tattoo.ink"), com.comfyghoster.comfystales.Tattoos.INKS,
                    com.comfyghoster.comfystales.Tattoos.ink(packed), i -> setTattooPart(i, -1, -1));
            // Acabado: nuevo o desvaído, normal o en espejo (cuatro opciones en una fila)
            boolean faded = com.comfyghoster.comfystales.Tattoos.faded(packed);
            boolean mirror = com.comfyghoster.comfystales.Tattoos.mirror(packed);
            int finish = (faded ? 1 : 0) + (mirror ? 2 : 0);
            Component finishText = Component.translatable(KEY + (faded ? "tattoo.faded.old" : "tattoo.faded.new"))
                    .append(mirror ? Component.literal(" · ").append(Component.translatable(KEY + "tattoo.mirror")) : Component.empty());
            y = choice(g, x, y, inner, Component.translatable(KEY + "tattoo.faded"), finishText,
                    () -> setFinish((finish + 3) % 4), () -> setFinish((finish + 1) % 4));
        }
        if (tattoos.any() && y + 33 <= panelBottom()) {
            y = choice(g, x, y, inner, Component.translatable(KEY + "tattoo.clear"), Component.translatable(KEY + "tattoo.clear_go"),
                    () -> setTattoos(com.comfyghoster.comfystales.Tattoos.NONE.sanitized()),
                    () -> setTattoos(com.comfyghoster.comfystales.Tattoos.NONE.sanitized()));
        }
        return y;
    }

    private void setFinish(int finish) {
        setTattooPart(-1, finish % 2, finish / 2);
    }

    // Cambia de zona: la categoría pasa a la del tatuaje que ya tenga, y el maniquí se gira para enseñar la espalda o el frente
    private void pickZone(int zone) {
        tattooZone = zone;
        int design = com.comfyghoster.comfystales.Tattoos.design(tattoos.at(zone));
        if (design != 0) {
            tattooCategory = com.comfyghoster.comfystales.Tattoos.CATEGORY[design];
        }
        boolean back = zone == com.comfyghoster.comfystales.Tattoos.BACK || zone == com.comfyghoster.comfystales.Tattoos.NECK;
        targetYaw = back ? 20.0f : 200.0f;
    }

    private void setDesign(int design) {
        int packed = tattoos.at(tattooZone);
        setTattoos(tattoos.with(tattooZone, com.comfyghoster.comfystales.Tattoos.pack(design, com.comfyghoster.comfystales.Tattoos.ink(packed),
                com.comfyghoster.comfystales.Tattoos.faded(packed), com.comfyghoster.comfystales.Tattoos.mirror(packed))));
    }

    // ink, faded (0/1), mirror (0/1): -1 = no cambiar
    private void setTattooPart(int ink, int faded, int mirror) {
        int packed = tattoos.at(tattooZone);
        setTattoos(tattoos.with(tattooZone, com.comfyghoster.comfystales.Tattoos.pack(com.comfyghoster.comfystales.Tattoos.design(packed),
                ink >= 0 ? ink : com.comfyghoster.comfystales.Tattoos.ink(packed),
                faded >= 0 ? faded == 1 : com.comfyghoster.comfystales.Tattoos.faded(packed),
                mirror >= 0 ? mirror == 1 : com.comfyghoster.comfystales.Tattoos.mirror(packed))));
    }

    // (para las pruebas)
    void devTattoos(com.comfyghoster.comfystales.Tattoos t, int zone, float viewYaw) {
        tattoos = t.sanitized();
        tattooZone = zone;
        pickZone(zone);
        tab = Tab.TATTOO;
        yaw = viewYaw;
        targetYaw = viewYaw;
        syncPreview();
    }

    private void setTestExpression(ClientFaces.Expression e) {
        testExpression = e;
        ClientFaces.forceExpression(previewId, e == ClientFaces.Expression.NEUTRAL ? null : e);
    }

    private void testTalk() {
        if (preview != null) {
            ClientFaces.say(preview, Component.translatable(KEY + "face.talk_line").getString(), 2600);
        }
    }

    // ---- el muestrario de peinados: cabezas en miniatura con cada uno, del color elegido. Se recorre con la rueda
    private static final int HAIR_COLUMNS = 5;
    private int hairScroll;
    private int hairRowsShown = 1;
    private boolean hairReveal = true;
    // Dónde está (para la rueda)
    private int hairTop;
    private int hairBottom;

    private static int hairRows() {
        return (Appearance.HAIR_ORDER.length + HAIR_COLUMNS - 1) / HAIR_COLUMNS;
    }

    private static int hairIndex(String name) {
        return Math.max(0, java.util.Arrays.asList(Appearance.HAIR_STYLES).indexOf(name));
    }

    // (el "de tu skin", con una cara de Minecraft, es el de esa cara)
    private Component hairName(int style) {
        return Component.translatable(KEY + (style == 0 && face.preset() > 0 ? "hair.face" : "hair." + Appearance.HAIR_STYLES[style]));
    }

    private int hairPlace() {
        return Math.max(0, java.util.Arrays.asList(Appearance.HAIR_ORDER).indexOf(Appearance.HAIR_STYLES[draft.hairStyle()]));
    }

    private void stepHair(int step) {
        int n = Appearance.HAIR_ORDER.length;
        set(draft.withHairStyle(hairIndex(Appearance.HAIR_ORDER[(hairPlace() + step + n) % n])));
        hairReveal = true;
    }

    private int hairGrid(GuiGraphics g, int x, int y, int w, int available, int mouseX, int mouseY) {
        int cell = (w - 5) / HAIR_COLUMNS;
        int rows = Mth.clamp(available / cell, 1, hairRows());
        hairRowsShown = rows;
        hairTop = y;
        hairBottom = y + rows * cell;
        if (hairReveal) {
            // (que se vea el elegido)
            hairReveal = false;
            int row = hairPlace() / HAIR_COLUMNS;
            hairScroll = Mth.clamp(hairScroll, row - rows + 1, row);
        }
        hairScroll = Mth.clamp(hairScroll, 0, hairRows() - rows);
        ResourceLocation skin = preview != null ? preview.getSkin().texture() : null;
        int tone = preview != null ? NakedSkins.toneOf(preview) : Appearance.SKIN_TONES[2];
        int hovered = -1;
        for (int i = hairScroll * HAIR_COLUMNS; i < Math.min(Appearance.HAIR_ORDER.length, (hairScroll + rows) * HAIR_COLUMNS); i++) {
            int cx = x + i % HAIR_COLUMNS * cell;
            int cy = y + (i / HAIR_COLUMNS - hairScroll) * cell;
            int style = hairIndex(Appearance.HAIR_ORDER[i]);
            boolean selected = style == draft.hairStyle();
            boolean over = mouseX >= cx && mouseX < cx + cell - 2 && mouseY >= cy && mouseY < cy + cell - 2;
            g.fill(cx, cy, cx + cell - 2, cy + cell - 2, selected ? 0x66D9B865 : over ? 0x40FFFFFF : 0x40000000);
            if (selected) {
                g.fill(cx, cy + cell - 4, cx + cell - 2, cy + cell - 2, GOLD);
            }
            if (over) {
                hovered = style;
            }
            if (skin != null) {
                g.enableScissor(cx, cy, cx + cell - 2, cy + cell - 2);
                CharacterThumbnail.draw(g, cx + (cell - 2) / 2.0f, cy + (cell - 2) * 0.68f, cell * 0.46f, over ? 70.0f : 32.0f, skin,
                        draft.withHairStyle(style), tone);
                g.disableScissor();
            }
            hits.add(new Hit(cx, cy, cell - 2, cell - 2, () -> {
                set(draft.withHairStyle(style));
                click();
            }, null));
        }
        // La barrita de por dónde va
        if (rows < hairRows()) {
            int h = rows * cell - 2;
            int bar = Math.max(8, h * rows / hairRows());
            int top = y + (h - bar) * hairScroll / (hairRows() - rows);
            g.fill(x + w - 3, y, x + w, y + h, 0x40000000);
            g.fill(x + w - 3, top, x + w, top + bar, GOLD_DIM);
        }
        if (hovered >= 0 && hovered != draft.hairStyle()) {
            g.renderTooltip(font, hairName(hovered), mouseX, mouseY);
        }
        return y + rows * cell + 2;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (introStart < 0L && tab == Tab.HAIR && mouseX >= optionsX() && mouseY >= hairTop && mouseY < hairBottom && scrollY != 0.0) {
            hairScroll = Mth.clamp(hairScroll - (int) Math.signum(scrollY), 0, Math.max(0, hairRows() - hairRowsShown));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // En una ventana muy baja (o con la interfaz muy grande) las opciones se juntan un poco: si no, las últimas quedaban debajo de los botones
    private boolean compact() {
        return height < 270;
    }

    private int choice(GuiGraphics g, int x, int y, int w, Component label, Component value, Runnable prev, Runnable next) {
        g.drawString(font, label, x, y, TEXT_DIM, false);
        int row = y + (compact() ? 9 : 11);
        g.fill(x, row, x + w, row + 16, 0x40000000);
        arrow(g, x, row, "‹", prev);
        arrow(g, x + w - 14, row, "›", next);
        g.drawString(font, value, x + (w - font.width(value)) / 2, row + 4, TEXT, false);
        return row + (compact() ? 19 : 22);
    }

    private void arrow(GuiGraphics g, int x, int y, String symbol, Runnable action) {
        g.fill(x, y, x + 14, y + 16, 0x60D9B865);
        g.drawString(font, symbol, x + 5, y + 4, GOLD, false);
        hits.add(new Hit(x, y, 14, 16, () -> {
            action.run();
            click();
        }, null));
    }

    private int slider(GuiGraphics g, int x, int y, int w, String id, Component label, Component valueText, float value, int mouseX,
            int mouseY) {
        g.drawString(font, label, x, y, TEXT_DIM, false);
        g.drawString(font, valueText, x + w - font.width(valueText), y, TEXT, false);
        int track = y + (compact() ? 12 : 15);
        g.fill(x, track, x + w, track + 3, 0xFF2A2430);
        int filled = (int) (w * Mth.clamp(value, 0.0f, 1.0f));
        g.fill(x, track, x + filled, track + 3, GOLD_DIM);
        int knob = x + filled;
        g.fill(knob - 3, track - 3, knob + 3, track + 6, GOLD);
        hits.add(new Hit(x - 3, track - 5, w + 6, 13, null, id));
        return track + (compact() ? 10 : 14);
    }

    private interface IntAction {
        void run(int value);
    }

    private int swatches(GuiGraphics g, int x, int y, int w, Component label, int[] colors, int selected, IntAction pick) {
        g.drawString(font, label, x, y, TEXT_DIM, false);
        int size = 12;
        int gap = 3;
        int perRow = Math.max(1, (w + gap) / (size + gap));
        int row = y + (compact() ? 10 : 12);
        for (int i = 0; i < colors.length; i++) {
            int sx = x + (i % perRow) * (size + gap);
            int sy = row + (i / perRow) * (size + gap);
            if (i == selected) {
                g.fill(sx - 2, sy - 2, sx + size + 2, sy + size + 2, 0xFFFFFFFF);
            }
            g.fill(sx, sy, sx + size, sy + size, 0xFF000000 | colors[i]);
            g.fill(sx, sy, sx + size, sy + 1, 0x40FFFFFF);
            int index = i;
            hits.add(new Hit(sx, sy, size, size, () -> {
                pick.run(index);
                click();
            }, null));
        }
        int rows = (colors.length + perRow - 1) / perRow;
        return row + rows * (size + gap) + (compact() ? 3 : 6);
    }

    private int paragraph(GuiGraphics g, int x, int y, int w, Component text, int color) {
        for (FormattedCharSequence line : font.split(text, w)) {
            if (y > panelBottom() - 12) {
                break;
            }
            g.drawString(font, line, x, y, color, false);
            y += 10;
        }
        return y + 2;
    }

    // ================================================================ acciones
    private void set(Appearance next) {
        draft = next;
        syncPreview();
    }

    private void stepRace(int step) {
        int index = Math.max(0, Races.ALL.indexOf(race));
        race = Races.ALL.get((index + step + Races.ALL.size()) % Races.ALL.size());
        syncPreview();
    }

    private void randomize() {
        draft = Appearance.random(RandomSource.create());
        face = com.comfyghoster.comfystales.Face.random(RandomSource.create(), face.expressions());
        hairReveal = true;
        click();
        syncPreview();
    }

    // "Comenzar aventura": primero la introducción (fondo negro, "Tu historia comienza aquí" y tu raza), y al acabar se crea el personaje
    private void confirm() {
        if (introStart >= 0L) {
            return;
        }
        introStart = net.minecraft.Util.getMillis();
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.0f));
        // Se acaba la música del salón y empieza la del juego (la de tu bioma, o la de siempre)
        if (music != null) {
            mc.getSoundManager().stop(music);
            music = null;
        }
        mc.getMusicManager().stopPlaying();
        mc.getMusicManager().startPlaying(mc.getSituationalMusic());
    }

    // En la introducción, Esc, Espacio o Intro la saltan (pasado un momento); el resto de teclas no hacen nada
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (introStart >= 0L) {
            if ((keyCode == 256 || keyCode == 32 || keyCode == 257) && introElapsed() > 800L) {
                finishIntro();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // Fin de la introducción: se crea el personaje (el servidor) y se cierra (luego, Comfy's Cinematics: la caída desde el cielo)
    private void finishIntro() {
        if (introSent) {
            return;
        }
        introSent = true;
        PacketDistributor.sendToServer(new RacePayloads.CreateCharacter(race.id(), draft.withCustom(true)));
        PacketDistributor.sendToServer(new com.comfyghoster.comfystales.FacePayloads.Set(face));
        PacketDistributor.sendToServer(new com.comfyghoster.comfystales.TattooPayloads.Set(tattoos));
        onClose();
    }

    // ================================================================ la introducción
    // Tiempos (milisegundos): el salón se funde a negro, luego el título y luego tu raza, cada uno entrando y saliendo despacio
    private static final long INTRO_FADE = 700L;
    private static final long INTRO_PART = 3200L;
    // (el logo dura más: sale despacio desde el fondo)
    private static final long LOGO_PART = 5200L;
    private static final long INTRO_END = INTRO_FADE + 2 * INTRO_PART + LOGO_PART + 300L;
    // El logo de Comfy's Tales (pixel art de madera y hojas; lo genera herramientas/GenerarTitulo.java), tras la raza: la madera y,
    // aparte, sus hojas (para que se agiten con el viento)
    private static final ResourceLocation LOGO = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "textures/gui/title_comfys_tales.png");
    private static final ResourceLocation LOGO_LEAVES = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID,
            "textures/gui/title_comfys_tales_hojas.png");
    private static final int LOGO_W = 170;
    private static final int LOGO_H = 71;
    private long introStart = -1L;
    private boolean introSent;
    private int introSounds;

    private long introElapsed() {
        return introStart < 0L ? -1L : net.minecraft.Util.getMillis() - introStart;
    }

    // Fondo negro y las letras: el título (blanco) y luego tu raza (dorada), grandes, con las letras que se juntan al aparecer
    private void renderIntro(GuiGraphics g, long elapsed) {
        g.fill(0, 0, width, height, 0xFF000000);
        long t = elapsed - INTRO_FADE;
        int part = t >= 2 * INTRO_PART ? 2 : (int) (t / INTRO_PART);
        float local = part == 2 ? (t - 2 * INTRO_PART) / (float) LOGO_PART : (t - part * INTRO_PART) / (float) INTRO_PART;
        if (t < 0 || local > 1.0f) {
            return;
        }
        // Un sonido suave al aparecer cada uno
        if (introSounds <= part) {
            introSounds = part + 1;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(part == 0 ? SoundEvents.NOTE_BLOCK_BELL.value()
                    : part == 1 ? SoundEvents.AMETHYST_BLOCK_RESONATE : SoundEvents.AZALEA_LEAVES_PLACE, part == 0 ? 0.6f : 0.9f,
                    part == 2 ? 0.8f : 0.9f));
        }
        Component skip = Component.translatable(KEY + "intro_skip");
        if (part == 2) {
            renderLogo(g, local);
            g.drawString(font, skip, width - font.width(skip) - 8, height - 16, 0x50FFFFFF, false);
            return;
        }
        float in = Mth.clamp(local / 0.2f, 0.0f, 1.0f);
        float out = Mth.clamp((1.0f - local) / 0.18f, 0.0f, 1.0f);
        float alpha = Math.min(in, out);
        float eased = 1.0f - (1.0f - in) * (1.0f - in) * (1.0f - in);
        String big = part == 0 ? Component.translatable(KEY + "intro_title").getString() : Component.translatable(race.nameKey()).getString();
        String small = Component.translatable(part == 0 ? KEY + "intro_sub" : KEY + "intro_lineage").getString();
        float spacing = Mth.lerp(eased, 4.0f, 1.5f);
        // Grande, pero que quepa siempre en el 88 % del ancho (también al aparecer, con las letras más separadas)
        String upper = big.toUpperCase(java.util.Locale.ROOT);
        float natural = font.width(upper) + 4.0f * Math.max(0, upper.length() - 1);
        float scale = Math.min(Mth.clamp(width / 160.0f, 2.0f, 4.0f) * (part == 1 ? 1.25f : 1.0f), width * 0.88f / Math.max(1.0f, natural));
        int color = part == 0 ? 0xFFFFFF : 0xF2D27A;
        spaced(g, big.toUpperCase(java.util.Locale.ROOT), width / 2.0f, height / 2.0f - 12.0f * scale / 2.0f - 6.0f, scale, spacing, color, alpha);
        // Una línea fina que se abre bajo las letras, y el subtítulo
        int line = Math.round(width * 0.22f * eased);
        int a = Math.round(alpha * 160);
        if (a > 4) {
            g.fill(width / 2 - line, Math.round(height / 2.0f + 2), width / 2 + line, Math.round(height / 2.0f + 3), (a << 24) | (color & 0xFFFFFF));
        }
        float subAlpha = Math.min(alpha, Mth.clamp((local - 0.1f) / 0.2f, 0.0f, 1.0f));
        int sa = Math.round(subAlpha * 255);
        if (sa > 4) {
            g.pose().pushPose();
            g.pose().translate(width / 2.0f, height / 2.0f + 10.0f, 0.0f);
            g.pose().scale(1.4f, 1.4f, 1.0f);
            g.drawString(font, small, -font.width(small) / 2, 0, (sa << 24) | 0xBDB6A6, false);
            g.pose().popPose();
        }
        // Para saltarla
        g.drawString(font, skip, width - font.width(skip) - 8, height - 16, 0x50FFFFFF, false);
    }

    // Las rachas de viento del logo: altura (parte del alto del logo), cuándo empieza y cuánto tarda en cruzar (parte de la intro),
    // largo y ondulación (en píxeles del logo), si acaba en remolino y si pasa por detrás de las letras
    private record Gust(float y, float start, float duration, int length, float wave, boolean curl, boolean behind) {
    }

    private static final Gust[] GUSTS = { new Gust(0.12f, 0.34f, 0.34f, 46, 2.0f, true, false), new Gust(0.48f, 0.37f, 0.32f, 64, 2.5f, false, true),
            new Gust(0.80f, 0.41f, 0.34f, 40, 1.6f, true, false), new Gust(0.30f, 0.64f, 0.27f, 36, 1.8f, false, false),
            new Gust(0.96f, 0.68f, 0.26f, 52, 2.0f, true, true) };
    private static final int[] FLYING_LEAF_COLORS = { 0x84C653, 0x4E9A3A, 0x6DB443, 0xE0A040, 0x4E9A3A, 0x84C653, 0xC8642E, 0x6DB443, 0x84C653,
            0x4E9A3A, 0xE0A040, 0x6DB443 };
    // Las hojas que vuelan, en dos dibujos que se alternan (como si giraran): "L" clara, "M" media, "D" oscura
    private static final String[][] FLYING_LEAF = { { ".LL", "LMD", "D.." }, { "L.", "LM", "MD", ".D" } };

    // El logo de Comfy's Tales (letras de madera con enredadera): sube un poco al aparecer y lo cruza una ráfaga de viento, con remolinos
    // de aire por delante y por detrás, hojas que vuelan y las hojas del logo que se agitan al pasar el aire. Todo a píxeles del logo
    // enteros (sin que unos píxeles salgan más gordos que otros)
    private void renderLogo(GuiGraphics g, float local) {
        // Sale despacio desde el fondo: de la oscuridad a su color, y de lejos (pequeño) a cerca, frenando al llegar; luego sigue
        // acercándose muy poco a poco (como un plano de cine) hasta que se funde a negro
        float in = Mth.clamp(local / 0.42f, 0.0f, 1.0f);
        float out = Mth.clamp((1.0f - local) / 0.12f, 0.0f, 1.0f);
        float alpha = Math.min(Mth.clamp(local / 0.22f, 0.0f, 1.0f), out);
        if (alpha <= 0.02f) {
            return;
        }
        float bright = in * in * (3.0f - 2.0f * in) * out;
        float zoom = 0.5f + 0.5f * (1.0f - (1.0f - in) * (1.0f - in) * (1.0f - in)) + 0.06f * local;
        Minecraft mc = Minecraft.getInstance();
        // Los sonidos: la brisa al llegar cada ráfaga, con hojas
        if (introSounds == 3 && local >= 0.34f) {
            introSounds = 4;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BREEZE_IDLE_AIR, 0.9f, 0.8f));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AZALEA_LEAVES_STEP, 0.8f, 0.7f));
        } else if (introSounds == 4 && local >= 0.64f) {
            introSounds = 5;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BREEZE_IDLE_AIR, 1.1f, 0.5f));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.CHERRY_LEAVES_STEP, 0.9f, 0.5f));
        }
        double guiScale = mc.getWindow().getGuiScale();
        int pixels = Math.max(1, (int) Math.floor(width * guiScale * 0.58 / LOGO_W));
        float unit = (float) (pixels / guiScale);
        int rise = 0;
        long ms = introElapsed();
        g.pose().pushPose();
        g.pose().translate(width / 2.0f, height / 2.0f - 6.0f, 0.0f);
        g.pose().scale(unit * zoom, unit * zoom, 1.0f);
        g.pose().translate(-LOGO_W / 2.0f, -LOGO_H / 2.0f, 0.0f);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        // Las rachas que pasan por detrás
        for (Gust gust : GUSTS) {
            if (gust.behind()) {
                gust(g, gust, local, alpha * 0.5f);
            }
        }
        // El logo; sus hojas se agitan (un píxel) mientras la ráfaga pasa por encima
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(bright, bright, bright, alpha);
        g.blit(LOGO, 0, rise, 0.0f, 0.0f, LOGO_W, LOGO_H, LOGO_W, LOGO_H);
        float rustle = 0.0f;
        for (Gust gust : GUSTS) {
            float front = gustFront(gust, local);
            rustle = Math.max(rustle, 1.0f - Math.abs(front - LOGO_W * 0.5f) / (LOGO_W * 0.65f));
        }
        int shakeX = rustle > 0.2f && (ms / 90L) % 2L == 0L ? 1 : 0;
        int shakeY = rustle > 0.55f && (ms / 140L) % 2L == 0L ? -1 : 0;
        g.blit(LOGO_LEAVES, shakeX, rise + shakeY, 0.0f, 0.0f, LOGO_W, LOGO_H, LOGO_W, LOGO_H);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        // Las rachas de delante y las hojas que vuelan con ellas
        for (Gust gust : GUSTS) {
            if (!gust.behind()) {
                gust(g, gust, local, alpha * 0.75f);
            }
        }
        for (int i = 0; i < FLYING_LEAF_COLORS.length; i++) {
            float start = 0.32f + i * 0.035f;
            float p = (local - start) / 0.34f;
            if (p <= 0.0f || p >= 1.0f) {
                continue;
            }
            int lx = Math.round(-30.0f + (LOGO_W + 64.0f) * p);
            int ly = Math.round(LOGO_H * (-0.1f + 1.1f * ((i * 0.37f) % 1.0f)) + 6.0f * (float) Math.sin(p * Math.PI * 2.0 + i) - 10.0f * p);
            float a = alpha * Math.min(1.0f, Math.min(p, 1.0f - p) * 6.0f);
            int c = FLYING_LEAF_COLORS[i];
            int a8 = Math.round(a * 255) << 24;
            String[] shape = FLYING_LEAF[(int) ((ms / 120L + i) % 2L)];
            for (int row = 0; row < shape.length; row++) {
                for (int col = 0; col < shape[row].length(); col++) {
                    char k = shape[row].charAt(col);
                    int color = k == 'L' ? c : k == 'M' ? ((c >> 1) & 0x7F7F7F) + ((c >> 2) & 0x3F3F3F) : k == 'D' ? (c >> 1) & 0x7F7F7F : -1;
                    if (color >= 0) {
                        g.fill(lx + col, ly + row, lx + col + 1, ly + row + 1, a8 | color);
                    }
                }
            }
        }
        g.pose().popPose();
    }

    // Dónde va la cabeza de una racha (en píxeles del logo): entra por la izquierda y sale por la derecha
    private static float gustFront(Gust gust, float local) {
        float p = (local - gust.start()) / gust.duration();
        return -70.0f + (LOGO_W + 140.0f) * p;
    }

    // Una racha de viento: una línea ondulada que se afina hacia la cola (sigue un camino fijo, así parece que el aire corre por él) y,
    // si toca, se enrolla en un remolino en la cabeza
    private void gust(GuiGraphics g, Gust gust, float local, float alpha) {
        float p = (local - gust.start()) / gust.duration();
        if (p <= 0.0f || p >= 1.0f) {
            return;
        }
        float fade = alpha * Math.min(1.0f, Math.min(p, 1.0f - p) * 5.0f);
        int head = Math.round(gustFront(gust, local));
        float baseY = LOGO_H * gust.y();
        float seed = gust.y() * 13.0f;
        int headY = 0;
        for (int k = 0; k < gust.length(); k++) {
            int px = head - k;
            int py = Math.round(baseY + gust.wave() * (float) Math.sin(px * 0.085f + seed));
            if (k == 0) {
                headY = py;
            }
            float taper = 1.0f - k / (float) gust.length();
            int a = Math.round(fade * taper * 235);
            if (a > 6) {
                // Gruesa (2 píxeles) en la primera mitad, fina en la cola
                g.fill(px, py, px + 1, py + (k < gust.length() / 2 ? 2 : 1), (a << 24) | 0xEAF6F0);
            }
            // Una línea paralela más corta y tenue debajo, como un haz de aire
            int b = Math.round(fade * taper * 110);
            if (k > 6 && k < gust.length() * 0.7f && b > 6) {
                g.fill(px, py + 4, px + 1, py + 5, (b << 24) | 0xDCEFE6);
            }
        }
        if (gust.curl()) {
            // El remolino: una espiral que sube desde la cabeza y se cierra hacia atrás
            int a = Math.round(fade * 235);
            for (int deg = 0; deg <= 400; deg += 8) {
                double angle = Math.toRadians(deg);
                double r = 5.5 - deg / 400.0 * 3.5;
                int cx = Math.round((float) (head + Math.sin(angle) * r));
                int cy = Math.round((float) (headY - 5.5 + Math.cos(angle) * r));
                g.fill(cx, cy, cx + 1, cy + 1, (a << 24) | 0xEAF6F0);
            }
        }
    }

    // Texto grande letra a letra (con separación "spacing", en píxeles del texto) y sombra, centrado en (cx, y)
    private void spaced(GuiGraphics g, String text, float cx, float y, float scale, float spacing, int rgb, float alpha) {
        int a = Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255);
        if (a <= 4) {
            return;
        }
        float total = 0.0f;
        for (int k = 0; k < text.length(); k++) {
            total += font.width(String.valueOf(text.charAt(k))) + (k < text.length() - 1 ? spacing : 0.0f);
        }
        g.pose().pushPose();
        g.pose().translate(cx - total * scale / 2.0f, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        float x = 0.0f;
        for (int k = 0; k < text.length(); k++) {
            String ch = String.valueOf(text.charAt(k));
            g.pose().pushPose();
            g.pose().translate(x, 0.0f, 0.0f);
            g.drawString(font, ch, 1, 1, (a / 2 << 24) | 0x2A2418, false);
            g.drawString(font, ch, 0, 0, (a << 24) | rgb, false);
            g.pose().popPose();
            x += font.width(ch) + spacing;
        }
        g.pose().popPose();
    }

    private void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.6f));
    }

    // ================================================================ ratón
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // En la introducción, un clic la salta (pasado un momento)
        if (introStart >= 0L) {
            if (introElapsed() > 1200L) {
                finishIntro();
            }
            return true;
        }
        if (button == 0) {
            for (Hit hit : new ArrayList<>(hits)) {
                if (hit.contains(mouseX, mouseY)) {
                    if (hit.slider() != null) {
                        draggingSlider = hit.slider();
                        dragSlider(hit, mouseX);
                    } else {
                        hit.action().run();
                    }
                    return true;
                }
            }
            // Arrastrar en el centro gira el personaje
            if (mouseX > 130 && mouseX < optionsX() - 4) {
                draggingModel = true;
                dragStartX = mouseX;
                dragStartYaw = yaw;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingSlider != null) {
            for (Hit hit : hits) {
                if (draggingSlider.equals(hit.slider())) {
                    dragSlider(hit, mouseX);
                }
            }
            return true;
        }
        if (draggingModel) {
            yaw = dragStartYaw - (float) (mouseX - dragStartX) * 1.4f;
            targetYaw = yaw;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingSlider = null;
        draggingModel = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void dragSlider(Hit hit, double mouseX) {
        float value = Mth.clamp((float) ((mouseX - (hit.x() + 3)) / (hit.w() - 6)), 0.0f, 1.0f);
        if (hit.slider().equals("height")) {
            float height = Appearance.MIN_HEIGHT + value * (Appearance.MAX_HEIGHT - Appearance.MIN_HEIGHT);
            set(draft.withHeight(Math.round(height * 100.0f) / 100.0f));
        } else if (hit.slider().equals("muscle")) {
            set(draft.withMuscle(Math.round(value * 20.0f) / 20.0f));
        }
    }

    // ---- para la herramienta de pruebas
    void devFacePart(int v) {
        facePart = v;
    }

    void devSetFace(com.comfyghoster.comfystales.Face f) {
        face = f;
        syncPreview();
    }

    void devConfirm() {
        confirm();
    }

    void devSet(Appearance appearance, Race chosenRace, String tabName, int armorIndex, float viewYaw) {
        draft = appearance.withCustom(true);
        race = chosenRace;
        tab = Tab.valueOf(tabName);
        armor = armorIndex;
        hairReveal = true;
        yaw = viewYaw;
        targetYaw = viewYaw;
        syncPreview();
    }
}
