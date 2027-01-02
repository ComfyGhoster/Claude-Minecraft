import java.io.File;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;

// REVISOR DE ANIMACIONES, sin abrir el juego (se lanza con revisar-animaciones.sh). Busca por su cuenta TODAS las animaciones por fotogramas de los mods
// Comfy's (campos y métodos que devuelven KeyframeAnimation, con todas sus variantes), las reproduce con Player Animator y avisa cuando:
//   HOMBRO  un brazo o una pierna se separa demasiado de su sitio (px)          BRAZO   el antebrazo o la mano se hunden en el pecho o la cabeza (px)
//   ARMA    el arma de la mano atraviesa pecho, cabeza o piernas (px)           PIERNAS una pierna se mete en la otra (px)
//   SALTO   la pose da un tirón al empezar un ciclo o de un tick a otro (grados)
// Espacio del modelo, en píxeles: x+ = su izquierda, y+ = abajo, z+ = atrás
public class RevisarAnimaciones {
    static final Map<String, KeyframeAnimation> ALL = new LinkedHashMap<>();
    static final Set<KeyframeAnimation> SEEN = Collections.newSetFromMap(new IdentityHashMap<>());
    static final Map<String, float[]> REST = Map.of("head", new float[] { 0, 0, 0 }, "torso", new float[] { 0, 0, 0 }, "body", new float[] { 0, 0, 0 },
            "rightArm", new float[] { -5, 2, 0 }, "leftArm", new float[] { 5, 2, 0 }, "rightLeg", new float[] { -1.9f, 12, 0 }, "leftLeg",
            new float[] { 1.9f, 12, 0 }, "rightItem", new float[] { 0, 0, 0 }, "leftItem", new float[] { 0, 0, 0 });
    static final List<String> OUT = new ArrayList<>();
    static int broken;

    public static void main(String[] args) throws Exception {
        PrintStreamGuard.quiet();
        List<String> problems = new ArrayList<>();
        // (las de Movements se cargan todas desde MoveAnimations)
        Class.forName("com.comfyghoster.comfysmovements.client.MoveAnimations");
        combos();
        for (String dir : args[0].split(File.pathSeparator)) {
            Path root = Path.of(dir);
            if (!Files.isDirectory(root)) {
                continue;
            }
            List<Path> files;
            try (var walk = Files.walk(root)) {
                files = walk.filter(p -> p.toString().endsWith(".class")).sorted().toList();
            }
            for (Path p : files) {
                byte[] bytes = Files.readAllBytes(p);
                if (!new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains("KeyframeAnimation")) {
                    continue;
                }
                String name = root.relativize(p).toString().replace(File.separatorChar, '.').replaceAll("\\.class$", "");
                try {
                    collect(Class.forName(name));
                } catch (Throwable t) {
                    Throwable c = t;
                    while (c.getCause() != null) {
                        c = c.getCause();
                    }
                    problems.add(name.replaceAll(".*\\.", "") + ": " + c.getClass().getSimpleName() + " " + c.getMessage());
                }
            }
        }
        ALL.forEach((name, a) -> {
            try {
                check(name, a);
            } catch (Throwable t) {
                broken++;
                OUT.add("ERROR    999 " + name + " " + t);
            }
        });
        if (Boolean.getBoolean("hojas")) {
            blades();
        }
        OUT.sort(Comparator.comparing((String s) -> s.substring(0, 8)).thenComparing(s -> -Double.parseDouble(s.substring(8, 14).trim())));
        if (args.length > 1) {
            draw(args[1], args[2]);
        }
        PrintStreamGuard.out.println("animaciones revisadas: " + ALL.size() + " | avisos: " + OUT.size());
        OUT.forEach(PrintStreamGuard.out::println);
        problems.forEach(p -> PrintStreamGuard.out.println("SIN CARGAR " + p));
        System.exit(0);
    }

    static final class PrintStreamGuard {
        static final java.io.PrintStream out = System.out;

        static void quiet() {
            System.setOut(new java.io.PrintStream(java.io.OutputStream.nullOutputStream()));
        }
    }

    // ---- Encontrarlas
    // Cada golpe tal y como sale en cada combo (con su movimiento de cuerpo propio)
    static void combos() throws ReflectiveOperationException {
        String p = "com.comfyghoster.comfyscombat.";
        Class<?> strike = Class.forName(p + "Strike");
        Method sword = Class.forName(p + "client.WeaponAnimations").getDeclaredMethod("of", strike, boolean.class, int.class, int.class);
        Method fist = Class.forName(p + "client.FistAnimations").getDeclaredMethod("strike", strike, int.class, int.class);
        sword.setAccessible(true);
        fist.setAccessible(true);
        Field id = Class.forName(p + "Combo").getDeclaredField("id");
        Field hits = null;
        for (Field f : Class.forName(p + "Combo").getDeclaredFields()) {
            if (f.getType().isArray() && f.getType().getComponentType() == strike || f.getName().equals("strikes")) {
                hits = f;
            }
        }
        id.setAccessible(true);
        hits.setAccessible(true);
        for (Object combo : Class.forName(p + "Combo").getEnumConstants()) {
            Object list = hits.get(combo);
            Object[] steps = list instanceof Collection<?> c ? c.toArray() : (Object[]) list;
            for (int i = 0; i < steps.length; i++) {
                Object kind = strike.getField("kind").get(steps[i]);
                try {
                    Object a = kind.toString().equals("SWORD") ? sword.invoke(null, steps[i], false, id.getInt(combo), i) : fist.invoke(null, steps[i], id.getInt(combo), i);
                    add("combo " + combo + " " + (i + 1) + "º " + steps[i], a, 0);
                } catch (ReflectiveOperationException e) {
                    // (los del suelo llevan su propia animación)
                }
            }
        }
    }

    static void add(String name, Object value, int depth) {
        if (value == null || depth > 4) {
            return;
        }
        if (value instanceof KeyframeAnimation a) {
            if (SEEN.add(a)) {
                ALL.putIfAbsent(ALL.containsKey(name) ? name + "'" : name, a);
            }
        } else if (value instanceof Map<?, ?> map) {
            new ArrayList<>(map.entrySet()).forEach(e -> add(name + "[" + e.getKey() + "]", e.getValue(), depth + 1));
        } else if (value instanceof Collection<?> c) {
            int i = 0;
            for (Object o : new ArrayList<>(c)) {
                add(name + "[" + i++ + "]", o, depth + 1);
            }
        } else if (value instanceof Object[] array) {
            for (int i = 0; i < Array.getLength(array); i++) {
                add(name + "[" + i + "]", array[i], depth + 1);
            }
        }
    }

    static void collect(Class<?> type) {
        String base = type.getName().replaceAll(".*\\.", "");
        // (primero los métodos, que dan nombres claros; los campos después recogen lo que falte)
        List<Method> methods = new ArrayList<>(List.of(type.getDeclaredMethods()));
        methods.sort(Comparator.comparing(Method::getName).thenComparing(Method::getParameterCount));
        for (Method m : methods) {
            if (!Modifier.isStatic(m.getModifiers()) || m.isSynthetic() || !KeyframeAnimation.class.isAssignableFrom(m.getReturnType())) {
                continue;
            }
            m.setAccessible(true);
            List<Object[]> options = new ArrayList<>();
            boolean usable = true;
            Class<?>[] params = m.getParameterTypes();
            for (Class<?> p : params) {
                if (p == boolean.class) {
                    options.add(new Object[] { false, true });
                } else if (p.isEnum()) {
                    options.add(p.getEnumConstants());
                } else {
                    usable = false;
                }
            }
            if (usable) {
                call(m, base, options, new Object[params.length], 0);
            }
        }
        for (Field f : type.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && !f.getType().isPrimitive()) {
                try {
                    f.setAccessible(true);
                    add(base + "." + f.getName(), f.get(null), 0);
                } catch (IllegalAccessException | RuntimeException e) {
                    // (no es de animaciones)
                }
            }
        }
    }

    static void call(Method m, String base, List<Object[]> options, Object[] args, int i) {
        if (i == args.length) {
            try {
                add(base + "." + m.getName() + Arrays.toString(args).replace(" ", ""), m.invoke(null, args), 0);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (esa combinación no existe)
            }
            return;
        }
        for (Object o : options.get(i)) {
            args[i] = o;
            call(m, base, options, args, i + 1);
        }
    }

    // ---- HACIA DÓNDE VA LA HOJA (-Dhojas=true): en cada impacto de cada golpe con arma, con el giro del cuerpo entero: cuánto apunta hacia arriba y hacia un
    // lado (grados; 0 = al frente), lo que se aparta de la línea del antebrazo y hacia dónde se mueve la punta
    static void blades() throws ReflectiveOperationException {
        Class<?> type = Class.forName("com.comfyghoster.comfyscombat.Strike");
        for (Object strike : type.getEnumConstants()) {
            boolean ground = (boolean) call(Class.forName("com.comfyghoster.comfyscombat.client.GroundAnimations"), "handles", type, strike);
            KeyframeAnimation a = ALL.containsKey("ShakeAnimations.of[" + strike + ",false]") && strike.toString().startsWith("SHAKE_")
                    ? ALL.get("ShakeAnimations.of[" + strike + ",false]") : ALL.get(ground ? "GroundAnimations.of[" + strike + ",false,true]" : "WeaponAnimations.of[" + strike + ",false]");
            if (a == null) {
                continue;
            }
            int count = (int) type.getMethod("impactCount").invoke(strike);
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < count; i++) {
                int hit = (int) type.getMethod("impactTick", int.class).invoke(strike, i);
                KeyframeAnimationPlayer p = new KeyframeAnimationPlayer(a);
                Vector3f before = null;
                Vector3f from = null;
                for (int t = 0; t <= hit + 1; t++) {
                    Vector3f[] b = blade(p);
                    if (t >= hit - 1) {
                        double up = Math.toDegrees(Math.asin(-b[0].y));
                        double side = Math.toDegrees(Math.atan2(b[0].x, -b[0].z));
                        line.append(String.format(Locale.ROOT, "%s[%3.0f arriba %4.0f lado %3.0f brazo] ", t == hit ? "*" : " ", up, side, Math.toDegrees(b[0].angle(b[1]))));
                    }
                    // (hacia dónde va la punta al pasar por el impacto: izquierda, arriba, al frente)
                    if (t == hit - 1) {
                        from = b[2];
                    } else if (t == hit + 1) {
                        Vector3f v = new Vector3f(b[2]).sub(from).normalize();
                        line.append(String.format(Locale.ROOT, "VA %.2f %.2f %.2f ", v.x, -v.y, -v.z));
                    }
                    before = b[2];
                    p.tick();
                }
            }
            PrintStreamGuard.out.printf("HOJA %-18s %s%n", strike, line);
        }
        // Las demás animaciones que mueven el arma: los ticks en los que la punta mira hacia el propio hombro
        ALL.forEach((name, a) -> {
            var state = a.getBodyParts().get("rightItem");
            if (name.startsWith("WeaponAnimations.of") || name.startsWith("combo") || state == null || !state.pitch.isEnabled()) {
                return;
            }
            KeyframeAnimationPlayer p = new KeyframeAnimationPlayer(a);
            StringBuilder back = new StringBuilder();
            for (int t = 0; t <= Math.min(a.endTick, 200); t++) {
                Vector3f[] b = blade(p);
                if (Math.toDegrees(b[0].angle(b[1])) > 135) {
                    back.append(t).append(" ");
                }
                p.tick();
            }
            if (!back.isEmpty()) {
                PrintStreamGuard.out.println("HOMBRO_HOJA " + name + " ticks " + back + "de " + a.endTick);
            }
        });
    }

    static Object call(Class<?> owner, String name, Class<?> type, Object arg) throws ReflectiveOperationException {
        Method m = owner.getDeclaredMethod(name, type);
        m.setAccessible(true);
        return m.invoke(null, arg);
    }

    // { hacia dónde apunta, hacia dónde va el antebrazo, dónde está la punta } en el mundo del modelo, con el cuerpo girado
    static Vector3f[] blade(KeyframeAnimationPlayer p) {
        Vec3f body = get(p, "body", TransformType.ROTATION);
        Quaternionf whole = new Quaternionf().rotationZYX(body.getZ(), -body.getY(), -body.getX());
        Quaternionf hand = turn(armTurn(p, "rightArm")).mul(bend(get(p, "rightArm", TransformType.BEND)));
        Vector3f dir = new Quaternionf(whole).mul(hand).rotateX((float) (-Math.PI / 2)).rotateY((float) Math.PI).mul(turn(itemTurn(p, "rightArm"))).transform(new Vector3f(0, 1, 0));
        return new Vector3f[] { dir, new Quaternionf(whole).mul(hand).transform(new Vector3f(0, 1, 0)), new Vector3f(dir).mul(14).add(whole.transform(turn(armTurn(p, "rightArm")).transform(new Vector3f(0, 4, 0))))
                .add(new Quaternionf(whole).mul(hand).transform(new Vector3f(0, 6, 0))) };
    }

    // ---- Comprobarlas
    // v = el peor valor, t = cuándo, n = cuántos ticks seguidos o sueltos pasó del límite
    record Worst(double[] v, double[] t, Set<Double> n) {
        Worst() {
            this(new double[] { -99 }, new double[1], new HashSet<>());
        }

        void see(double value, double at) {
            if (value > 0.8) {
                n.add(at);
            }
            if (value > v[0]) {
                v[0] = value;
                t[0] = at;
            }
        }
    }

    static Vec3f get(KeyframeAnimationPlayer p, String part, TransformType type) {
        float[] r = REST.get(part);
        return p.get3DTransform(part, type, 0.0f, type == TransformType.POSITION ? new Vec3f(r[0], r[1], r[2]) : Vec3f.ZERO);
    }

    // Con la corrección de Comfy's Core (ArmClear), como en el juego. -Dcruda=true: la animación tal cual está escrita
    static final boolean RAW = Boolean.getBoolean("cruda");

    static Vec3f armTurn(KeyframeAnimationPlayer p, String arm) {
        Vec3f r = get(p, arm, TransformType.ROTATION);
        if (RAW) {
            return r;
        }
        Vec3f b = get(p, arm, TransformType.BEND);
        Vector3f c = com.comfyghoster.comfyscore.api.client.ArmClear.clear(vec(get(p, arm, TransformType.POSITION)), vec(r), b.getX(), b.getY(), arm.equals("leftArm") ? 1 : -1,
                vec(get(p, "head", TransformType.POSITION)), vec(get(p, "head", TransformType.ROTATION)), vec(get(p, "torso", TransformType.ROTATION)));
        return c == null ? r : new Vec3f(c.x, c.y, c.z);
    }

    static Vec3f itemTurn(KeyframeAnimationPlayer p, String arm) {
        String item = arm.replace("Arm", "Item");
        Vec3f r = get(p, item, TransformType.ROTATION);
        if (RAW) {
            return r;
        }
        Vec3f b = get(p, arm, TransformType.BEND);
        Vector3f c = com.comfyghoster.comfyscore.api.client.ArmClear.blade(vec(get(p, arm, TransformType.POSITION)), vec(armTurn(p, arm)), b.getX(), b.getY(),
                arm.equals("leftArm") ? 1 : -1, vec(get(p, item, TransformType.POSITION)), vec(r), vec(get(p, "head", TransformType.POSITION)),
                vec(get(p, "head", TransformType.ROTATION)), vec(get(p, "torso", TransformType.ROTATION)));
        return c == null ? r : new Vec3f(c.x, c.y, c.z);
    }

    static Vector3f vec(Vec3f v) {
        return new Vector3f(v.getX(), v.getY(), v.getZ());
    }

    static Quaternionf turn(Vec3f v) {
        return new Quaternionf().rotationZYX(v.getZ(), v.getY(), v.getX());
    }

    static Quaternionf bend(Vec3f b) {
        return new Quaternionf().rotateAxis(b.getY(), (float) Math.cos(b.getX()), 0.0f, (float) Math.sin(b.getX()));
    }

    // Cuánto está un punto dentro de una caja (negativo = fuera)
    static double depth(Vector3f p, double hx, double y0, double y1, double hz) {
        return Math.min(Math.min(hx - Math.abs(p.x), hz - Math.abs(p.z)), Math.min(p.y - y0, y1 - p.y));
    }

    static void check(String name, KeyframeAnimation a) {
        KeyframeAnimationPlayer p = new KeyframeAnimationPlayer(a);
        Map<String, Worst> worst = new TreeMap<>();
        Map<String, Vector3f> lastDir = new HashMap<>();
        int end = Math.min(a.endTick, 400);
        for (int t = 0; t <= end; t++) {
            Vec3f torso = get(p, "torso", TransformType.ROTATION);
            Quaternionf toTorso = turn(torso).conjugate();
            Quaternionf toHead = turn(get(p, "head", TransformType.ROTATION)).conjugate();
            Vec3f headAt = get(p, "head", TransformType.POSITION);
            Map<String, Quaternionf> legTurn = new HashMap<>();
            Map<String, Vector3f> legAt = new HashMap<>();
            Map<String, Vector3f[]> legLine = new HashMap<>();
            for (String leg : new String[] { "rightLeg", "leftLeg" }) {
                Vec3f at = get(p, leg, TransformType.POSITION);
                float[] r = REST.get(leg);
                worst.computeIfAbsent("HOMBRO " + leg, k -> new Worst()).see(Math.sqrt(sq(at.getX() - r[0]) + sq(at.getY() - r[1]) + sq(at.getZ() - r[2])), t);
                Quaternionf q = turn(get(p, leg, TransformType.ROTATION));
                Quaternionf knee = bend(get(p, leg, TransformType.BEND));
                legTurn.put(leg, q);
                legAt.put(leg, new Vector3f(at.getX(), at.getY(), at.getZ()));
                Vector3f[] line = new Vector3f[13];
                for (int i = 0; i < 13; i++) {
                    Vector3f v = i <= 6 ? new Vector3f(0, i, 0) : knee.transform(new Vector3f(0, i - 6, 0)).add(0, 6, 0);
                    line[i] = q.transform(v).add(at.getX(), at.getY(), at.getZ());
                }
                legLine.put(leg, line);
                jump(worst, lastDir, leg, new Vector3f(line[12]).sub(line[7]), t);
            }
            double close = 99;
            for (int i = 3; i < 13; i++) {
                for (int j = 3; j < 13; j++) {
                    close = Math.min(close, legLine.get("rightLeg")[i].distance(legLine.get("leftLeg")[j]));
                }
            }
            worst.computeIfAbsent("PIERNAS", k -> new Worst()).see(3.8 - close, t);
            for (String arm : new String[] { "rightArm", "leftArm" }) {
                float side = arm.equals("leftArm") ? 1 : -1;
                Vec3f at = get(p, arm, TransformType.POSITION);
                float[] r = REST.get(arm);
                worst.computeIfAbsent("HOMBRO " + arm, k -> new Worst()).see(Math.sqrt(sq(at.getX() - r[0]) + sq(at.getY() - r[1]) + sq(at.getZ() - r[2])), t);
                Quaternionf q = turn(armTurn(p, arm));
                Quaternionf elbow = bend(get(p, arm, TransformType.BEND));
                Vector3f elbowAt = null;
                Vector3f hand = null;
                for (double s = 0; s <= 6.01; s += 0.5) {
                    Vector3f v = q.transform(elbow.transform(new Vector3f(side, (float) s, 0)).add(0, 4, 0)).add(at.getX(), at.getY(), at.getZ());
                    Vector3f inTorso = toTorso.transform(new Vector3f(v));
                    Vector3f inHead = toHead.transform(new Vector3f(v).sub(headAt.getX(), headAt.getY(), headAt.getZ()));
                    // (el codo pegado al costado es normal: cuenta de medio antebrazo a la mano)
                    if (s >= 2.0) {
                        worst.computeIfAbsent("BRAZO " + arm + " pecho", k -> new Worst()).see(depth(inTorso, 4, 0, 12, 2), t);
                        worst.computeIfAbsent("BRAZO " + arm + " cabeza", k -> new Worst()).see(depth(inHead, 4, -8, 0, 4), t);
                    }
                    if (s == 0) {
                        elbowAt = v;
                    }
                    hand = v;
                }
                jump(worst, lastDir, arm, new Vector3f(hand).sub(elbowAt), t);
                // El arma: una línea desde la mano (solo si la animación mueve el objeto: los golpes a mano no llevan)
                String item = arm.replace("Arm", "Item");
                var state = a.getBodyParts().get(item);
                if (state == null || !(state.pitch.isEnabled() || state.yaw.isEnabled() || state.roll.isEnabled())) {
                    continue;
                }
                Quaternionf orient = new Quaternionf(q).mul(elbow).rotateX((float) (-Math.PI / 2)).rotateY((float) Math.PI)
                        .mul(turn(itemTurn(p, arm)));
                Vector3f dir = orient.transform(new Vector3f(0, 1, 0));
                Vector3f grip = q.transform(elbow.transform(new Vector3f(side, 6, -2)).add(0, 4, 0)).add(at.getX(), at.getY(), at.getZ());
                for (double s = 3; s <= 15; s += 0.5) {
                    Vector3f v = new Vector3f(dir).mul((float) s).add(grip);
                    worst.computeIfAbsent("ARMA " + arm + " pecho", k -> new Worst()).see(depth(toTorso.transform(new Vector3f(v)), 4, 0, 12, 2), t);
                    worst.computeIfAbsent("ARMA " + arm + " cabeza", k -> new Worst()).see(
                            depth(toHead.transform(new Vector3f(v).sub(headAt.getX(), headAt.getY(), headAt.getZ())), 4, -8, 0, 4), t);
                    for (String leg : legAt.keySet()) {
                        Vector3f in = new Quaternionf(legTurn.get(leg)).conjugate().transform(new Vector3f(v).sub(legAt.get(leg)));
                        worst.computeIfAbsent("ARMA " + arm + " " + leg, k -> new Worst()).see(depth(in, 2, 0, 6, 2), t);
                    }
                }
            }
            p.tick();
        }
        worst.forEach((what, w) -> {
            double limit = what.startsWith("HOMBRO") ? what.endsWith("Arm") ? 3.5 : 4.5 : what.startsWith("PIERNAS") ? 2.4 : what.startsWith("SALTO") ? 120
                    : what.startsWith("ARMA") ? 0.8 : what.endsWith("cabeza") ? 0.8 : 0.6;
            if (w.v[0] > limit) {
                String kind = what.split(" ")[0];
                OUT.add(String.format(Locale.ROOT, "%-8s%6.1f %-60s %s (tick %.0f de %d; dura %d)", kind, w.v[0], name, what.substring(kind.length()).trim(), w.t[0], a.endTick, w.n.size()));
            }
        });
    }

    // ---- Dibujarlas: "archivo.png" y una lista "nombre@tick;nombre@tick..." (el nombre, o un trozo). De frente y de lado, con el cuerpo entero sin girar
    record Face(double z, int[] x, int[] y, java.awt.Color color) {
    }

    static void draw(String file, String list) throws java.io.IOException {
        String[] wanted = list.split(";");
        int cols = 6, w = 260, h = 190;
        var img = new java.awt.image.BufferedImage(cols * w, (wanted.length + cols - 1) / cols * h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setColor(new java.awt.Color(0x88AACC));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        for (int i = 0; i < wanted.length; i++) {
            String[] q = wanted[i].split("@");
            int tick = Integer.parseInt(q[1]);
            String name = ALL.keySet().stream().filter(n -> n.equals(q[0])).findFirst().orElse(ALL.keySet().stream().filter(n -> n.contains(q[0])).findFirst().orElse(null));
            int ox = i % cols * w, oy = i / cols * h;
            g.setColor(java.awt.Color.BLACK);
            g.drawString(wanted[i].replaceAll("^.*\\.", ""), ox + 4, oy + 12);
            if (name == null) {
                continue;
            }
            KeyframeAnimationPlayer p = new KeyframeAnimationPlayer(ALL.get(name));
            for (int t = 0; t < tick; t++) {
                p.tick();
            }
            for (int view = 0; view < 2; view++) {
                figure(g, p, ALL.get(name), ox + 65 + view * 130, oy + 62, view == 0 ? 0.35f : (float) Math.PI / 2 + 0.2f);
            }
        }
        javax.imageio.ImageIO.write(img, "png", new File(file));
    }

    static void figure(java.awt.Graphics2D g, KeyframeAnimationPlayer p, KeyframeAnimation a, int cx, int cy, float view) {
        List<Face> faces = new ArrayList<>();
        Quaternionf eye = new Quaternionf().rotationX(0.15f).rotateY(view);
        box(faces, p, eye, "head", -4, 4, -8, 0, 4, false, 0xC68A68);
        box(faces, p, eye, "torso", -4, 4, 0, 12, 2, false, 0x2AA6A6);
        for (boolean lower : new boolean[] { false, true }) {
            box(faces, p, eye, "rightArm", -3, 1, lower ? 4 : -2, lower ? 10 : 4, 2, lower, lower ? 0xE04040 : 0xB03030);
            box(faces, p, eye, "leftArm", -1, 3, lower ? 4 : -2, lower ? 10 : 4, 2, lower, lower ? 0xF0C040 : 0xB08A20);
            box(faces, p, eye, "rightLeg", -2, 2, lower ? 6 : 0, lower ? 12 : 6, 2, lower, lower ? 0x5050C0 : 0x404098);
            box(faces, p, eye, "leftLeg", -2, 2, lower ? 6 : 0, lower ? 12 : 6, 2, lower, lower ? 0x70A050 : 0x507838);
        }
        for (String arm : new String[] { "rightArm", "leftArm" }) {
            var state = a.getBodyParts().get(arm.replace("Arm", "Item"));
            if (state != null && (state.pitch.isEnabled() || state.yaw.isEnabled() || state.roll.isEnabled())) {
                float side = arm.equals("leftArm") ? 1 : -1;
                Vec3f at = get(p, arm, TransformType.POSITION);
                Quaternionf q = turn(armTurn(p, arm));
                Quaternionf elbow = bend(get(p, arm, TransformType.BEND));
                Vector3f dir = new Quaternionf(q).mul(elbow).rotateX((float) (-Math.PI / 2)).rotateY((float) Math.PI)
                        .mul(turn(itemTurn(p, arm))).transform(new Vector3f(0, 1, 0));
                Vector3f grip = q.transform(elbow.transform(new Vector3f(side, 6, -2)).add(0, 4, 0)).add(at.getX(), at.getY(), at.getZ());
                for (double s = -3; s < 15; s += 0.5) {
                    Vector3f v = eye.transform(new Vector3f(dir).mul((float) s).add(grip));
                    int x = Math.round(v.x * 4), y = Math.round(v.y * 4);
                    faces.add(new Face(v.z, new int[] { x - 2, x + 3, x + 3, x - 2 }, new int[] { y - 2, y - 2, y + 3, y + 3 }, s < 0 ? java.awt.Color.DARK_GRAY : java.awt.Color.WHITE));
                }
            }
        }
        // (lo de atrás primero: en el modelo, z+ es atrás)
        faces.sort(Comparator.comparingDouble(f -> -f.z));
        for (Face f : faces) {
            int[] x = Arrays.stream(f.x).map(v -> v + cx).toArray();
            int[] y = Arrays.stream(f.y).map(v -> v + cy).toArray();
            g.setColor(f.color);
            g.fillPolygon(x, y, 4);
        }
    }

    // Una caja de la pieza, en trocitos de 1 px (así las que se atraviesan se ordenan bien)
    static void box(List<Face> faces, KeyframeAnimationPlayer p, Quaternionf eye, String part, int x0, int x1, int y0, int y1, int hz, boolean bent, int rgb) {
        Vec3f at = get(p, part, TransformType.POSITION);
        Quaternionf q = turn(part.endsWith("Arm") ? armTurn(p, part) : get(p, part, TransformType.ROTATION));
        Quaternionf joint = bend(get(p, part, TransformType.BEND));
        int pivot = part.endsWith("Arm") ? 4 : 6;
        int[][] sides = { { 0, x0 }, { 0, x1 }, { 1, y0 }, { 1, y1 }, { 2, -hz }, { 2, hz } };
        int[] lo = { x0, y0, -hz }, hi = { x1, y1, hz };
        for (int[] s : sides) {
            int u = (s[0] + 1) % 3, v = (s[0] + 2) % 3;
            for (int i = lo[u]; i < hi[u]; i++) {
                for (int j = lo[v]; j < hi[v]; j++) {
                    int[] xs = new int[4], ys = new int[4];
                    double z = 0;
                    for (int c = 0; c < 4; c++) {
                        float[] o = new float[3];
                        o[s[0]] = s[1];
                        o[u] = i + (c == 1 || c == 2 ? 1 : 0);
                        o[v] = j + (c > 1 ? 1 : 0);
                        Vector3f m = new Vector3f(o[0], o[1], o[2]);
                        if (bent) {
                            joint.transform(m.sub(0, pivot, 0)).add(0, pivot, 0);
                        }
                        eye.transform(q.transform(m).add(at.getX(), at.getY(), at.getZ()));
                        xs[c] = Math.round(m.x * 4);
                        ys[c] = Math.round(m.y * 4);
                        z += m.z / 4;
                    }
                    double k = s[0] == 1 ? 1.0 : s[0] == 2 ? 0.88 : 0.72;
                    faces.add(new Face(z, xs, ys, new java.awt.Color((int) ((rgb >> 16 & 255) * k), (int) ((rgb >> 8 & 255) * k), (int) ((rgb & 255) * k))));
                }
            }
        }
    }

    static void jump(Map<String, Worst> worst, Map<String, Vector3f> last, String part, Vector3f dir, int t) {
        Vector3f before = last.put(part, dir);
        if (before != null) {
            worst.computeIfAbsent("SALTO " + part, k -> new Worst()).see(Math.toDegrees(before.angle(dir)), t);
        }
    }

    static double sq(double v) {
        return v * v;
    }
}
