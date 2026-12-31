package com.comfyghoster.comfystales;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// LA FORMA de cada prenda: sus cajas (en qué pieza del cuerpo va cada una, dónde, de qué tamaño y en qué parte de su textura está su
// dibujo). Es Java puro (sin nada de Minecraft) para que lo use también el generador de texturas (herramientas/GenerarRopa.java): así
// el modelo y el dibujo usan siempre las mismas medidas.
// - Coordenadas en píxeles del modelo (16 = un bloque), en el espacio de cada pieza, como en Minecraft: la cabeza va de y=-8 (arriba) a 0
//   (cuello) y el cuerpo de 0 a 12; el personaje mira hacia -Z (delante) y su derecha está en -X
// - grow: cuánto se agranda la caja por cada lado (para ir por encima del cuerpo y de otras prendas)
// - (u, v): dónde empieza el dibujo de la caja en la textura (64x64), con la distribución de siempre de Minecraft
// - RELIEVE (como la segunda capa de las skins): si la caja tiene (ru, rv), esa otra parte de la textura es su "capa de relieve": cada
//   píxel pintado ahí sale del modelo como un cubito de "depth" píxeles de alto (cuellos, puños, hebillas, botones, el pompón...)
// - Las piezas giradas (sombreros con la punta doblada, alas curvadas...) cuelgan de una pieza del cuerpo o de otra pieza girada
// - Las mangas largas y los pantalones largos son la caja ENTERA del brazo o la pierna (para que el doblez de bendy-lib cuadre), pero su
//   textura deja al aire la mano y el pie: lo hace herramientas/AcortarRopa.java, que hay que pasar después de los generadores de ropa
public final class GarmentShapes {
    public enum Part {
        HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG
    }

    public record Box(Part part, float x, float y, float z, int w, int h, int d, float grow, int u, int v, int ru, int rv, float depth) {
        public boolean hasRelief() {
            return ru >= 0;
        }
    }

    // Una pieza girada: cuelga de "part" (o de la pieza "parent", si no es null), con su pivote (px, py, pz) y giro (grados); sus cajas
    // usan coordenadas relativas al pivote. Sus cajas no llevan relieve
    public record Piece(String name, Part part, String parent, float px, float py, float pz, float rx, float ry, float rz, List<Box> boxes) {
    }

    public record Shape(List<Box> boxes, List<Piece> pieces) {
    }

    private static final Map<String, Shape> SHAPES = new LinkedHashMap<>();

    private GarmentShapes() {
    }

    public static Shape of(String id) {
        return SHAPES.get(id);
    }

    public static Map<String, Shape> all() {
        return SHAPES;
    }

    // ---- Cajas de siempre (las de una skin: dibujo en su sitio y relieve donde va la segunda capa)

    static Box head(float grow, float depth) {
        return new Box(Part.HEAD, -4, -8, -4, 8, 8, 8, grow, 0, 0, 32, 0, depth);
    }

    static Box body(float grow, float depth) {
        return new Box(Part.BODY, -4, 0, -2, 8, 12, 4, grow, 16, 16, 16, 32, depth);
    }

    static Box rightArm(float grow, float depth) {
        return new Box(Part.RIGHT_ARM, -3, -2, -2, 4, 12, 4, grow, 40, 16, 40, 32, depth);
    }

    static Box leftArm(float grow, float depth) {
        return new Box(Part.LEFT_ARM, -1, -2, -2, 4, 12, 4, grow, 32, 48, 48, 48, depth);
    }

    // Piernas (de top a 12): toda la pierna es top = 0; las botas y zapatillas solo la parte de abajo
    static Box rightLeg(float top, float grow, float depth) {
        return new Box(Part.RIGHT_LEG, -2, top, -2, 4, Math.round(12 - top), 4, grow, 0, 16, 0, 32, depth);
    }

    static Box leftLeg(float top, float grow, float depth) {
        return new Box(Part.LEFT_LEG, -2, top, -2, 4, Math.round(12 - top), 4, grow, 16, 48, 0, 48, depth);
    }

    static Box box(Part part, float x, float y, float z, int w, int h, int d, float grow, int u, int v) {
        return new Box(part, x, y, z, w, h, d, grow, u, v, -1, -1, 0);
    }

    static Box box(Part part, float x, float y, float z, int w, int h, int d, float grow, int u, int v, int ru, int rv, float depth) {
        return new Box(part, x, y, z, w, h, d, grow, u, v, ru, rv, depth);
    }

    static Piece piece(String name, Part part, String parent, float px, float py, float pz, float rx, float ry, float rz, Box... boxes) {
        return new Piece(name, part, parent, px, py, pz, rx, ry, rz, List.of(boxes));
    }

    private static void add(String id, List<Box> boxes, List<Piece> pieces) {
        SHAPES.put(id, new Shape(boxes, pieces));
    }

    private static void add(String id, Box... boxes) {
        add(id, List.of(boxes), List.of());
    }

    static {
        // ---- Cabeza

        // Sombrero de paja: copa, ala ancha (con paja suelta en relieve) y la cinta azul pintada en la copa
        add("straw_hat", List.of(
                box(Part.HEAD, -4.5f, -11.5f, -4.5f, 9, 4, 9, 0.0f, 0, 0),
                box(Part.HEAD, -8.0f, -7.8f, -8.0f, 16, 1, 16, 0.0f, 0, 16, 0, 40, 0.6f)), List.of());
        // Gorro de lana: cubre la mitad de arriba, con la vuelta doblada y un pompón mullido (relieve)
        add("wool_cap",
                box(Part.HEAD, -4.0f, -8.8f, -4.0f, 8, 5, 8, 0.3f, 0, 0),
                box(Part.HEAD, -4.0f, -5.0f, -4.0f, 8, 2, 8, 0.45f, 0, 16, 0, 32, 0.3f),
                box(Part.HEAD, -1.5f, -11.6f, -1.5f, 3, 3, 3, 0.0f, 40, 0, 40, 8, 0.5f));
        // Sombrero de vaquero: copa con la cinta, ala central y los dos lados del ala doblados hacia arriba
        add("cowboy_hat", List.of(
                box(Part.HEAD, -4.5f, -12.0f, -4.5f, 9, 4, 9, 0.0f, 0, 0, 36, 0, 0.5f),
                box(Part.HEAD, -6.0f, -8.4f, -8.0f, 12, 1, 16, 0.0f, 0, 16)), List.of(
                piece("brim_right", Part.HEAD, null, -6.0f, -7.9f, 0.0f, 0, 0, 32, box(Part.HEAD, -3.0f, -0.5f, -7.0f, 3, 1, 14, 0.0f, 0, 40)),
                piece("brim_left", Part.HEAD, null, 6.0f, -7.9f, 0.0f, 0, 0, -32, box(Part.HEAD, 0.0f, -0.5f, -7.0f, 3, 1, 14, 0.0f, 0, 40))));
        // Sombrero de mago: ala ancha y un cono alto que se dobla hacia atrás, por tramos
        add("wizard_hat", List.of(
                box(Part.HEAD, -7.0f, -8.4f, -7.0f, 14, 1, 14, 0.0f, 0, 0),
                box(Part.HEAD, -4.5f, -12.0f, -4.5f, 9, 4, 9, 0.0f, 0, 16, 0, 40, 0.5f)), List.of(
                piece("cone1", Part.HEAD, null, 0.0f, -12.0f, 0.0f, -10, 0, 0, box(Part.HEAD, -3.5f, -4.0f, -3.5f, 7, 4, 7, 0.0f, 36, 16)),
                piece("cone2", Part.HEAD, "cone1", 0.0f, -4.0f, 0.0f, -18, 0, 0, box(Part.HEAD, -2.5f, -4.0f, -2.5f, 5, 4, 5, 0.0f, 0, 30)),
                piece("cone3", Part.HEAD, "cone2", 0.0f, -4.0f, 0.0f, -26, 0, 0, box(Part.HEAD, -1.5f, -3.0f, -1.5f, 3, 3, 3, 0.0f, 20, 30)),
                piece("cone4", Part.HEAD, "cone3", 0.0f, -3.0f, 0.0f, -30, 0, 0, box(Part.HEAD, -0.5f, -3.0f, -0.5f, 1, 3, 1, 0.0f, 32, 30))));
        // Gorro puntiagudo de aventurero (verde): cubre la cabeza y su punta larga cae hacia atrás, sobre la nuca
        add("adventurer_cap", List.of(
                box(Part.HEAD, -4.0f, -9.0f, -4.0f, 8, 4, 8, 0.3f, 0, 0),
                box(Part.HEAD, -4.0f, -6.0f, -4.0f, 8, 1, 8, 0.45f, 0, 12, 0, 40, 0.25f)), List.of(
                piece("tail1", Part.HEAD, null, 0.0f, -9.0f, 1.0f, -50, 0, 0, box(Part.HEAD, -3.0f, -4.0f, -3.0f, 6, 4, 6, 0.0f, 32, 0)),
                piece("tail2", Part.HEAD, "tail1", 0.0f, -4.0f, 0.0f, -45, 0, 0, box(Part.HEAD, -2.0f, -4.0f, -2.0f, 4, 4, 4, 0.0f, 32, 10)),
                piece("tail3", Part.HEAD, "tail2", 0.0f, -4.0f, 0.0f, -40, 0, 0, box(Part.HEAD, -1.0f, -4.0f, -1.0f, 2, 4, 2, 0.0f, 48, 10)),
                piece("tail4", Part.HEAD, "tail3", 0.0f, -4.0f, 0.0f, -30, 0, 0, box(Part.HEAD, -0.5f, -2.0f, -0.5f, 1, 2, 1, 0.0f, 56, 10))));
        // Boina de bardo con pluma: un disco blando ladeado y una pluma clavada atrás
        add("bard_beret", List.of(), List.of(
                piece("beret", Part.HEAD, null, 0.0f, -8.0f, 0.0f, 4, 0, 12,
                        box(Part.HEAD, -5.0f, -2.0f, -5.5f, 10, 2, 11, 0.0f, 0, 0),
                        box(Part.HEAD, -1.0f, -2.6f, -1.0f, 2, 1, 2, 0.0f, 44, 0)),
                piece("feather", Part.HEAD, "beret", 3.5f, -1.5f, 2.5f, -35, 15, -28, box(Part.HEAD, 0.0f, -10.0f, -1.5f, 1, 10, 3, 0.0f, 0, 16))));
        // Gorrito de arquero (verde): la copa con la punta hacia atrás, el ala de delante en pico, la de atrás doblada hacia arriba y una pluma
        // roja clavada a un lado
        add("archer_cap", List.of(
                box(Part.HEAD, -4.0f, -9.5f, -4.0f, 8, 3, 8, 0.3f, 0, 0)), List.of(
                piece("peak", Part.HEAD, null, 0.0f, -7.0f, -4.4f, -22, 0, 0, box(Part.HEAD, -3.0f, -0.5f, -4.0f, 6, 1, 4, 0.0f, 0, 12)),
                piece("brim_back", Part.HEAD, null, 0.0f, -6.8f, 4.4f, 38, 0, 0, box(Part.HEAD, -4.5f, -0.5f, 0.0f, 9, 1, 3, 0.0f, 20, 12)),
                piece("tip", Part.HEAD, null, 0.0f, -9.5f, 1.5f, -38, 0, 0, box(Part.HEAD, -2.0f, -2.5f, -2.5f, 4, 3, 5, 0.0f, 0, 20)),
                piece("feather", Part.HEAD, null, 4.0f, -8.5f, 1.0f, -55, 0, -22, box(Part.HEAD, 0.0f, -9.0f, -1.5f, 1, 9, 3, 0.0f, 0, 30))));
        // Gorra: la copa y la visera, un poco caída hacia delante
        add("baseball_cap", List.of(
                box(Part.HEAD, -4.0f, -9.0f, -4.0f, 8, 4, 8, 0.3f, 0, 0),
                box(Part.HEAD, -0.5f, -9.9f, -0.5f, 1, 1, 1, 0.0f, 32, 0)), List.of(
                piece("visor", Part.HEAD, null, 0.0f, -5.3f, -4.4f, 12, 0, 0, box(Part.HEAD, -4.0f, -0.5f, -4.8f, 8, 1, 5, 0.0f, 0, 16))));

        // ---- Cuello

        // Bufanda: la vuelta gruesa al cuello (con el nudo en relieve). Las dos puntas son tela simulada (GarmentLayer, con su dibujo en
        // la textura en (32, 0) y (40, 0))
        add("wool_scarf", box(Part.BODY, -4.0f, -1.0f, -2.0f, 8, 3, 4, 0.65f, 0, 0, 0, 8, 0.6f));

        // ---- Torso

        // Camisa de lino: torso y mangas, con el cuello y los puños en relieve
        add("linen_shirt", body(0.32f, 0.5f), rightArm(0.32f, 0.45f), leftArm(0.32f, 0.45f));
        // Túnica medieval: torso, mangas y el faldón hasta medio muslo; cinturón con bolsa y cordones del cuello en relieve
        add("tunic", body(0.34f, 0.6f), rightArm(0.34f, 0.45f), leftArm(0.34f, 0.45f),
                box(Part.RIGHT_LEG, -2.0f, 0.0f, -2.0f, 4, 5, 4, 0.48f, 0, 16), box(Part.LEFT_LEG, -2.0f, 0.0f, -2.0f, 4, 5, 4, 0.48f, 16, 48));
        // Gambesón acolchado: grueso, con el acolchado en relieve, el cuello alto y su faldón
        add("gambeson", body(0.55f, 0.5f), rightArm(0.55f, 0.4f), leftArm(0.55f, 0.4f),
                box(Part.RIGHT_LEG, -2.0f, 0.0f, -2.0f, 4, 4, 4, 0.62f, 0, 16), box(Part.LEFT_LEG, -2.0f, 0.0f, -2.0f, 4, 4, 4, 0.62f, 16, 48));
        // Sudadera con capucha: la capucha cae sobre la espalda (una caja propia); bolsillo, cordones y puños en relieve
        add("hoodie", body(0.4f, 0.5f), rightArm(0.4f, 0.4f), leftArm(0.4f, 0.4f),
                box(Part.BODY, -3.5f, -0.6f, 1.7f, 7, 4, 2, 0.25f, 0, 0, 0, 8, 0.6f));
        // Chaqueta de cuero: solapas, cremallera y hombreras en relieve
        add("leather_jacket", body(0.44f, 0.6f), rightArm(0.44f, 0.4f), leftArm(0.44f, 0.4f));
        // Camisa de franela a cuadros: cuello y mangas remangadas en relieve
        add("flannel_shirt", body(0.32f, 0.5f), rightArm(0.32f, 0.6f), leftArm(0.32f, 0.6f));

        // ---- Piernas

        // Pantalones de tela: la cintura (por encima de la camisa, con la hebilla en relieve) y las perneras
        add("cloth_trousers", box(Part.BODY, -4.0f, 8.0f, -2.0f, 8, 4, 4, 0.36f, 16, 16, 16, 32, 0.5f),
                rightLeg(0, 0.28f, 0.4f), leftLeg(0, 0.28f, 0.4f));
        // Vaqueros: cintura con trabillas y hebilla, bolsillos en relieve
        add("jeans", box(Part.BODY, -4.0f, 8.0f, -2.0f, 8, 4, 4, 0.36f, 16, 16, 16, 32, 0.5f),
                rightLeg(0, 0.28f, 0.4f), leftLeg(0, 0.28f, 0.4f));
        // Peto vaquero: las perneras y el peto con sus tirantes (lo demás del torso es transparente: se ve la camisa); bolsillo y botones
        // en relieve
        add("overalls", body(0.46f, 0.5f), rightLeg(0, 0.3f, 0.4f), leftLeg(0, 0.3f, 0.4f));

        // ---- Pies

        // Botas de cuero: media pierna, con la vuelta doblada arriba en relieve
        add("leather_boots", rightLeg(5, 0.42f, 0.6f), leftLeg(5, 0.42f, 0.6f));
        // Botas altas: hasta la rodilla, con la vuelta y las hebillas en relieve
        add("tall_boots", rightLeg(2, 0.42f, 0.6f), leftLeg(2, 0.42f, 0.6f));
        // Zapatillas: suela gruesa y cordones en relieve
        add("sneakers", rightLeg(8, 0.45f, 0.6f), leftLeg(8, 0.45f, 0.6f));

        // ---- La ropa de los personajes de siempre (inspirada en las skins oficiales: Steve, Alex y los siete nuevos). Sus texturas las
        // pinta comfys-tales/herramientas/GenerarRopaSkins.java. Las cajas son las de siempre; lo que cambia es el dibujo y el relieve

        // -- Torso
        // Camisetas de manga corta (Steve, Sunny, Zuri) y blusas (Ari, Efe): el cuello y el borde de las mangas en relieve. Las mangas
        // cortas son la misma caja del brazo, pero pintada solo arriba: lo de abajo es transparente y se ve el brazo
        add("steve_tshirt", body(0.32f, 0.45f), rightArm(0.32f, 0.45f), leftArm(0.32f, 0.45f));
        add("sunny_tshirt", body(0.32f, 0.45f), rightArm(0.32f, 0.55f), leftArm(0.32f, 0.55f));
        add("zuri_tshirt", body(0.32f, 0.45f), rightArm(0.32f, 0.45f), leftArm(0.32f, 0.45f));
        add("ari_top", body(0.32f, 0.45f), rightArm(0.32f, 0.5f), leftArm(0.32f, 0.5f));
        // Blusa de Efe: el lazo del cuello en relieve (y la pulsera de oro pintada en la muñeca izquierda)
        add("efe_blouse", body(0.32f, 0.6f), rightArm(0.32f, 0.45f), leftArm(0.32f, 0.45f));
        // Camisas con cuello (Alex, Makena): el cuello de picos y las mangas remangadas en relieve
        add("alex_shirt", body(0.34f, 0.55f), rightArm(0.34f, 0.5f), leftArm(0.34f, 0.5f));
        add("makena_shirt", body(0.34f, 0.5f), rightArm(0.34f, 0.45f), leftArm(0.34f, 0.45f));
        // Chaqueta de Noor (abierta, con la camiseta negra debajo): las solapas, el cuello y la cinturilla en relieve
        add("noor_jacket", body(0.44f, 0.55f), rightArm(0.44f, 0.4f), leftArm(0.44f, 0.4f));
        // Túnica de Kai: larga (con su faldón en las piernas, por encima de los pantalones), la capucha caída sobre la espalda (una
        // caja propia, como la de la sudadera) y el fajín ancho en relieve. Va más hinchada que los pantalones (0,36) para taparlos
        add("kai_robe", body(0.44f, 0.6f), rightArm(0.44f, 0.45f), leftArm(0.44f, 0.45f),
                box(Part.RIGHT_LEG, -2.0f, 0.0f, -2.0f, 4, 6, 4, 0.58f, 0, 16), box(Part.LEFT_LEG, -2.0f, 0.0f, -2.0f, 4, 6, 4, 0.58f, 16, 48),
                box(Part.BODY, -3.5f, -0.6f, 1.9f, 7, 4, 2, 0.3f, 0, 0, 0, 8, 0.6f));

        // -- Piernas
        // Vaqueros de Steve: la cintura es más baja (solo las 2 últimas filas del torso, como en su skin) y sin cinturón
        add("steve_jeans", box(Part.BODY, -4.0f, 10.0f, -2.0f, 8, 2, 4, 0.36f, 16, 16, 16, 32, 0.4f),
                rightLeg(0, 0.28f, 0.4f), leftLeg(0, 0.28f, 0.4f));
        // Pantalones con cinturón (Alex, Zuri, los morados de Kai y Efe, Noor): cintura con su hebilla en relieve y las perneras
        add("alex_trousers", box(Part.BODY, -4.0f, 8.0f, -2.0f, 8, 4, 4, 0.36f, 16, 16, 16, 32, 0.5f),
                rightLeg(0, 0.28f, 0.4f), leftLeg(0, 0.28f, 0.4f));
        add("zuri_khakis", box(Part.BODY, -4.0f, 8.0f, -2.0f, 8, 4, 4, 0.36f, 16, 16, 16, 32, 0.5f),
                rightLeg(0, 0.28f, 0.4f), leftLeg(0, 0.28f, 0.4f));
        add("purple_trousers", box(Part.BODY, -4.0f, 8.0f, -2.0f, 8, 4, 4, 0.36f, 16, 16, 16, 32, 0.5f),
                rightLeg(0, 0.28f, 0.4f), leftLeg(0, 0.28f, 0.4f));
        add("noor_trousers", box(Part.BODY, -4.0f, 8.0f, -2.0f, 8, 4, 4, 0.36f, 16, 16, 16, 32, 0.45f),
                rightLeg(0, 0.28f, 0.4f), leftLeg(0, 0.28f, 0.4f));
        // Pantalones remangados de Makena: los bajos doblados (gruesos, en relieve) por encima del tobillo
        add("makena_trousers", box(Part.BODY, -4.0f, 8.0f, -2.0f, 8, 4, 4, 0.36f, 16, 16, 16, 32, 0.45f),
                rightLeg(0, 0.28f, 0.6f), leftLeg(0, 0.28f, 0.6f));
        // Peto de Sunny: como el peto vaquero, pero con un tirante desabrochado que cuelga por detrás; bajos remangados
        add("sunny_overalls", body(0.46f, 0.5f), rightLeg(0, 0.3f, 0.5f), leftLeg(0, 0.3f, 0.5f));

        // -- Pies
        // Zapatos bajos (Steve, Efe): tres filas, con la suela (o el ribete dorado de Efe) en relieve
        add("steve_shoes", rightLeg(9, 0.45f, 0.5f), leftLeg(9, 0.45f, 0.5f));
        add("efe_shoes", rightLeg(9, 0.45f, 0.45f), leftLeg(9, 0.45f, 0.45f));
        // Botas altas grises de Alex: casi hasta la rodilla, con la vuelta de arriba en relieve
        add("alex_boots", rightLeg(4, 0.42f, 0.6f), leftLeg(4, 0.42f, 0.6f));
        // Zapatillas (negras, las de Makena y las de Kai): como las otras, suela gruesa en relieve
        add("black_sneakers", rightLeg(8, 0.45f, 0.55f), leftLeg(8, 0.45f, 0.55f));
        add("makena_sneakers", rightLeg(8, 0.45f, 0.55f), leftLeg(8, 0.45f, 0.55f));
        add("kai_shoes", rightLeg(8, 0.45f, 0.55f), leftLeg(8, 0.45f, 0.55f));

        // ---- ROPA DE CAMINO (atuendos rústicos de época: vagabundo, cazador de páramos, farolero, peregrino y marinero de puerto) y
        // CAMISAS DE MANGA CORTA. Texturas: herramientas/GenerarRopaCamino.java. Los sombreros van AJUSTADOS a la cabeza (poca holgura)

        // -- Cabeza
        // Gorra plana de vagabundo: la banda ajustada, la copa blanda echada hacia delante, una visera corta y una pluma roja a un lado
        add("tramp_cap", List.of(
                box(Part.HEAD, -4.0f, -8.6f, -4.0f, 8, 2, 8, 0.3f, 0, 0)), List.of(
                piece("puff", Part.HEAD, null, 0.0f, -8.5f, -0.6f, -7, 0, 0, box(Part.HEAD, -4.6f, -1.2f, -4.6f, 9, 1, 9, 0.0f, 0, 16)),
                piece("visor", Part.HEAD, null, 0.0f, -6.7f, -4.3f, 14, 0, 0, box(Part.HEAD, -3.5f, -0.5f, -2.6f, 7, 1, 3, 0.0f, 0, 28)),
                piece("feather", Part.HEAD, null, 4.3f, -7.6f, 0.8f, -38, 0, -16, box(Part.HEAD, 0.0f, -6.0f, -1.0f, 1, 6, 2, 0.0f, 40, 0))));
        // Sombrero de ala ancha del cazador de páramos: copa baja ajustada y ala fina (solo 2,5 píxeles más que la cabeza por cada lado)
        add("moor_hat",
                box(Part.HEAD, -4.0f, -10.2f, -4.0f, 8, 3, 8, 0.32f, 0, 0),
                box(Part.HEAD, -6.5f, -7.6f, -6.5f, 13, 1, 13, 0.0f, 0, 16));
        // Bombín del farolero: copa redonda baja, la cinta en relieve y un ala corta
        add("bowler_hat",
                box(Part.HEAD, -4.0f, -10.2f, -4.0f, 8, 3, 8, 0.32f, 0, 0, 32, 0, 0.35f),
                box(Part.HEAD, -5.2f, -7.5f, -5.2f, 10, 1, 10, 0.0f, 0, 16));
        // Capucha del peregrino: cubre la cabeza (deja la cara al aire), con su punta caída hacia atrás y el faldón sobre la nuca
        add("pilgrim_hood", List.of(
                box(Part.HEAD, -4.0f, -8.0f, -4.0f, 8, 8, 8, 0.45f, 0, 0),
                box(Part.HEAD, -3.5f, -3.0f, 3.8f, 7, 5, 2, 0.2f, 32, 0)), List.of(
                piece("tip", Part.HEAD, null, 0.0f, -8.2f, 2.5f, -35, 0, 0, box(Part.HEAD, -2.0f, -2.5f, -2.0f, 4, 3, 4, 0.0f, 0, 16))));
        // Gorro de lana del marinero (sin pompón), con la vuelta doblada en relieve
        add("sailor_beanie",
                box(Part.HEAD, -4.0f, -8.8f, -4.0f, 8, 4, 8, 0.32f, 0, 0),
                box(Part.HEAD, -4.0f, -5.2f, -4.0f, 8, 2, 8, 0.45f, 0, 16, 0, 32, 0.3f));

        // -- Torso: abrigos con faldones (los largos tienen además un tramo bajo la rodilla, que se dobla con ella: GarmentBend)
        add("wayfarer_coat", body(0.46f, 0.55f), rightArm(0.46f, 0.4f), leftArm(0.46f, 0.4f),
                box(Part.RIGHT_LEG, -2.0f, 0.0f, -2.0f, 4, 6, 4, 0.6f, 0, 16), box(Part.LEFT_LEG, -2.0f, 0.0f, -2.0f, 4, 6, 4, 0.6f, 16, 48),
                box(Part.RIGHT_LEG, -2.0f, 6.0f, -2.0f, 4, 2, 4, 1.05f, 0, 0), box(Part.LEFT_LEG, -2.0f, 6.0f, -2.0f, 4, 2, 4, 1.05f, 16, 0));
        add("pilgrim_cloak", body(0.5f, 0.55f), rightArm(0.5f, 0.4f), leftArm(0.5f, 0.4f),
                box(Part.RIGHT_LEG, -2.0f, 0.0f, -2.0f, 4, 6, 4, 0.64f, 0, 16), box(Part.LEFT_LEG, -2.0f, 0.0f, -2.0f, 4, 6, 4, 0.64f, 16, 48),
                box(Part.RIGHT_LEG, -2.0f, 6.0f, -2.0f, 4, 3, 4, 1.05f, 0, 0), box(Part.LEFT_LEG, -2.0f, 6.0f, -2.0f, 4, 3, 4, 1.05f, 16, 0));
        add("lamplighter_coat", body(0.46f, 0.55f), rightArm(0.46f, 0.4f), leftArm(0.46f, 0.4f),
                box(Part.RIGHT_LEG, -2.0f, 0.0f, -2.0f, 4, 3, 4, 0.58f, 0, 16), box(Part.LEFT_LEG, -2.0f, 0.0f, -2.0f, 4, 3, 4, 0.58f, 16, 48));
        add("pea_coat", body(0.48f, 0.6f), rightArm(0.48f, 0.4f), leftArm(0.48f, 0.4f),
                box(Part.RIGHT_LEG, -2.0f, 0.0f, -2.0f, 4, 3, 4, 0.6f, 0, 16), box(Part.LEFT_LEG, -2.0f, 0.0f, -2.0f, 4, 3, 4, 0.6f, 16, 48));
        // Poncho: ancho sobre los hombros (solo cubre el brazo hasta el codo) y con flecos abajo
        add("moor_poncho", body(0.62f, 0.5f), rightArm(0.62f, 0.4f), leftArm(0.62f, 0.4f),
                box(Part.RIGHT_LEG, -2.0f, 0.0f, -2.0f, 4, 2, 4, 0.66f, 0, 16), box(Part.LEFT_LEG, -2.0f, 0.0f, -2.0f, 4, 2, 4, 0.66f, 16, 48));

        // -- Camisas de manga corta (las mangas acaban por encima del codo: el resto del brazo es transparente)
        add("button_shirt", body(0.32f, 0.5f), rightArm(0.32f, 0.45f), leftArm(0.32f, 0.45f));
        add("striped_tee", body(0.32f, 0.45f), rightArm(0.32f, 0.45f), leftArm(0.32f, 0.45f));
        add("peasant_blouse", body(0.32f, 0.55f), rightArm(0.32f, 0.5f), leftArm(0.32f, 0.5f));
        add("lumberjack_shirt", body(0.32f, 0.5f), rightArm(0.32f, 0.5f), leftArm(0.32f, 0.5f));
        add("work_shirt", body(0.32f, 0.5f), rightArm(0.32f, 0.6f), leftArm(0.32f, 0.6f));
        add("short_tunic", body(0.34f, 0.55f), rightArm(0.34f, 0.45f), leftArm(0.34f, 0.45f),
                box(Part.RIGHT_LEG, -2.0f, 0.0f, -2.0f, 4, 3, 4, 0.48f, 0, 16), box(Part.LEFT_LEG, -2.0f, 0.0f, -2.0f, 4, 3, 4, 0.48f, 16, 48));

        // -- Piernas y pies
        add("patched_trousers", box(Part.BODY, -4.0f, 8.0f, -2.0f, 8, 4, 4, 0.36f, 16, 16, 16, 32, 0.5f),
                rightLeg(0, 0.28f, 0.45f), leftLeg(0, 0.28f, 0.45f));
        add("worn_boots", rightLeg(5, 0.42f, 0.6f), leftLeg(5, 0.42f, 0.6f));
    }

    // (para el generador: todas las cajas de una prenda, también las de sus piezas giradas)
    public static List<Box> allBoxes(String id) {
        Shape shape = of(id);
        List<Box> boxes = new ArrayList<>(shape.boxes());
        for (Piece piece : shape.pieces()) {
            boxes.addAll(piece.boxes());
        }
        return boxes;
    }
}
