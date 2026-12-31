package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.GarmentShapes;
import com.comfyghoster.comfystales.Garments;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;

// DIBUJA EL PELO Y LA BARBA (HairStyles). El casco va pegado a la cabeza; los mechones sueltos se calculan en cada fotograma por tramos,
// como una cuerda corta: el primero sale hacia donde dice el peinado y los demás caen con la gravedad, y si un tramo se mete en el cuerpo se
// apoya en él. Así la melena descansa en la espalda al agacharse, al mirar arriba o al girar la cabeza, en vez de atravesarla.
// Con algo en la cabeza no desaparece: con un casco queda la capa fina de debajo y lo que cuelga por la nuca, y con un sombrero, lo que asoma
// por debajo de él.
// El color sale de una paleta de 15 tonos calculada del color elegido: las sombras se oscurecen y se saturan, y los brillos se aclaran, también
// en el pelo negro (que si no se vería como una mancha) y en el blanco
final class HairRenderer {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "textures/misc/face_white.png");
    // Cada cuántos medios píxeles se puede doblar un mechón
    private static final int SEGMENT = 5;
    private static final int TIE_COLOR = 0x6E3B2A;

    // Lo que hay puesto en la cabeza. cut: desde qué altura (medios píxeles) se ve el pelo; thin: solo la capa de debajo (casco); locks: si se
    // ven los mechones que cuelgan
    record Cover(int cut, boolean thin, boolean locks) {
        static final Cover NONE = new Cover(-100, false, true);
    }

    // Dónde está el cuerpo respecto a la cabeza y lo que mueve a los mechones
    static final class Body {
        // Del espacio de la cabeza al del modelo, y del modelo al del torso y al revés (en píxeles)
        final Matrix4f head = new Matrix4f();
        final Matrix4f torso = new Matrix4f();
        final Matrix4f toTorso = new Matrix4f();
        final Matrix4f toHead = new Matrix4f();
        // Los mechones largos se mueven (null: en reposo)
        HairPhysics physics;
        // Hasta dónde sobresale la ropa por la espalda y por el pecho
        float back = 2.35f;
        float front = 2.35f;
        // Lo que se abre hacia abajo lo que lleva a la espalda (la capa que se levanta al correr, los élitros)
        float slope;
        // El aire: hacia atrás al moverse, hacia arriba al caer y el vaivén
        float wind;
        float lift;
        float time;

        static Body still() {
            return new Body();
        }

        static Body of(HumanoidModel<?> model, AbstractClientPlayer player, PoseStack pose, float limbSwingAmount, float partialTicks,
                float age, boolean female) {
            Body b = new Body();
            place(b.head, model.head);
            b.toHead.set(b.head).invert();
            // (el pecho, con lo que se dobla la cintura)
            PoseStack chest = new PoseStack();
            model.body.translateAndRotate(chest);
            GarmentBend.followChest(chest, model.body);
            b.torso.scaling(16.0f).mul(chest.last().pose()).scale(1.0f / 16.0f);
            b.toTorso.set(b.torso).invert();
            b.back = bulge(player, true);
            b.slope = slope(player, partialTicks);
            b.front = Math.max(bulge(player, false), female ? 4.4f : 0.0f);
            b.wind = Math.min(1.0f, limbSwingAmount) * 0.4f;
            b.lift = Mth.clamp((float) -player.getDeltaMovement().y - 0.25f, 0.0f, 1.2f);
            b.time = age;
            b.physics = HairPhysics.of(player, pose, partialTicks, b.wind, b.lift);
            return b;
        }

        // Saca un punto (píxeles, espacio del modelo) de la cabeza y del torso, hacia el lado del que cuelga su mechón. true: lo ha movido
        boolean push(HairStyles.Lock lock, Vector3f p, float radius) {
            boolean moved = false;
            double facing = Math.toRadians(lock.facing());
            float ox = (float) Math.sin(facing);
            float oz = (float) Math.cos(facing);
            toHead.transformPosition(p);
            float out = p.x * ox + p.z * oz;
            float across = p.x * oz - p.z * ox;
            if (p.y > -8.0f && p.y < 0.2f && Math.abs(across) < 4.4f && out < 4.05f + radius) {
                p.x += ox * (4.05f + radius - out);
                p.z += oz * (4.05f + radius - out);
                moved = true;
            }
            head.transformPosition(p);
            if (lock.rest() != HairStyles.Rest.NONE) {
                boolean behind = lock.rest() == HairStyles.Rest.BACK;
                toTorso.transformPosition(p);
                float limit = (behind ? back + slope * Mth.clamp(p.y, 0.0f, 16.0f) : front) + radius;
                float depth = behind ? p.z : -p.z;
                if (p.y > -0.8f && p.y < 16.0f && Math.abs(p.x) < 8.4f && depth < limit) {
                    p.z = behind ? limit : -limit;
                    moved = true;
                }
                torso.transformPosition(p);
            }
            return moved;
        }

        private static void place(Matrix4f m, ModelPart part) {
            m.translation(part.x, part.y, part.z).rotateZYX(part.zRot, part.yRot, part.xRot).scale(part.xScale, part.yScale, part.zScale);
        }
    }

    // (radius: lo que sobresale por dentro, hacia el cuerpo; loose: cuelga de verdad, así que tiene física)
    private record Rope(HairStyles.Lock lock, List<HairVoxels.Face> faces, float radius, boolean loose) {
    }

    private record Mesh(List<HairVoxels.Face> cap, List<Rope> ropes) {
    }

    private static final Map<Integer, HairStyles.Style> STYLES = new HashMap<>();
    private static final Map<Long, Mesh> MESHES = new HashMap<>();
    private static final Map<Integer, int[]> PALETTES = new HashMap<>();

    private HairRenderer() {
    }

    static RenderType renderType() {
        return RenderType.entityCutoutNoCull(WHITE);
    }

    static void hair(PoseStack pose, VertexConsumer buffer, int light, int overlay, int style, int rgb, boolean ears, Cover cover, Body body) {
        draw(pose, buffer, light, overlay, style, rgb, ears, cover, body);
    }

    static void beard(PoseStack pose, VertexConsumer buffer, int light, int overlay, int style, int rgb, Body body) {
        draw(pose, buffer, light, overlay, 100 + style, rgb, false, Cover.NONE, body);
    }

    // "pose": en el espacio del modelo entero (la cabeza la coloca "body")
    private static void draw(PoseStack pose, VertexConsumer buffer, int light, int overlay, int key, int rgb, boolean ears, Cover cover, Body body) {
        Mesh mesh = MESHES.computeIfAbsent(key | (ears ? 1L << 8 : 0L) | (cover.thin() ? 1L << 9 : 0L) | (long) (cover.cut() + 100) << 10,
                k -> mesh(key, ears, cover));
        int[] palette = PALETTES.computeIfAbsent(rgb, HairRenderer::palette);
        PoseStack.Pose last = pose.last();
        Vector3f p = new Vector3f();
        Vector3f n = new Vector3f();
        for (HairVoxels.Face face : mesh.cap()) {
            int[] dir = HairVoxels.DIRS[face.dir()];
            body.head.transformDirection(n.set(dir[0], dir[1], dir[2])).normalize();
            float[] c = face.corners();
            for (int i = 0; i < 4; i++) {
                body.head.transformPosition(p.set(c[i * 3], c[i * 3 + 1], c[i * 3 + 2]));
                vertex(buffer, last, p, n, palette[face.tone()], light, overlay);
            }
        }
        if (cover.locks()) {
            for (Rope rope : mesh.ropes()) {
                rope(rope, buffer, last, palette, light, overlay, cover, body);
            }
        }
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vector3f p, Vector3f n, int color, int light, int overlay) {
        buffer.addVertex(pose, p.x / 16.0f, p.y / 16.0f, p.z / 16.0f).setColor(color).setUv(0.5f, 0.5f).setOverlay(overlay).setLight(light)
                .setNormal(pose, n.x, n.y, n.z);
    }

    // ================================================================ la malla de cada peinado
    private static Mesh mesh(int key, boolean ears, Cover cover) {
        HairStyles.Style style = STYLES.computeIfAbsent(key, k -> k >= 100 ? HairStyles.beard(k - 100) : HairStyles.hair(k));
        HairVoxels cap = style.cap();
        if (ears || cover != Cover.NONE) {
            cap = cap.filter((x, y, z) -> {
                if (y < cover.cut()) {
                    return false;
                }
                // (cuántos cubitos se aleja de la cabeza)
                int out = Math.max(Math.max(x < -8 ? -8 - x : x - 7, z < -8 ? -8 - z : z - 7), y < -16 ? -16 - y : 0);
                // Las orejas elegidas (CharacterEars) asoman: ahí solo queda la capa de debajo
                boolean ear = ears && (x < -8 || x >= 8) && y >= -14 && y < -2 && z >= -2 && z < 6;
                return out <= 1 || !(cover.thin() || ear);
            });
        }
        List<Rope> ropes = new ArrayList<>();
        for (HairStyles.Lock lock : style.locks()) {
            // (con algo en la cabeza, solo lo que cuelga desde debajo de ello)
            if (cover == Cover.NONE || (lock.rest() != HairStyles.Rest.NONE && lock.y() > -5.0f && lock.y() * 2.0f >= cover.cut() - 3)) {
                List<HairVoxels.Face> faces = lock.voxels().faces(SEGMENT);
                float inner = 0.0f;
                for (HairVoxels.Face face : faces) {
                    for (int i = 2; i < 12; i += 3) {
                        inner = Math.max(inner, -face.corners()[i]);
                    }
                }
                ropes.add(new Rope(lock, faces, inner, lock.keep() < 1.0f && lock.length() >= 9));
            }
        }
        return new Mesh(cap.faces(0), ropes);
    }

    // ================================================================ los mechones
    private static final int MAX = 16;
    private static final Vector3f[] POINTS = vectors();
    private static final Vector3f[] OUT = vectors();
    private static final Vector3f[] ACROSS = vectors();
    private static final Vector3f[] DOWN = vectors();

    private static Vector3f[] vectors() {
        Vector3f[] v = new Vector3f[MAX + 1];
        for (int i = 0; i <= MAX; i++) {
            v[i] = new Vector3f();
        }
        return v;
    }

    private static void rope(Rope rope, VertexConsumer buffer, PoseStack.Pose pose, int[] palette, int light, int overlay, Cover cover, Body body) {
        HairStyles.Lock lock = rope.lock();
        int count = Math.min(MAX, (lock.length() + SEGMENT - 1) / SEGMENT);
        float step = SEGMENT * 0.5f;
        Vector3f wanted = body.head.transformDirection(new Vector3f(lock.dx(), lock.dy(), lock.dz())).normalize();
        double facing = Math.toRadians(lock.facing());
        Vector3f out = body.head.transformDirection(new Vector3f((float) Math.sin(facing), 0.0f, (float) Math.cos(facing))).normalize();
        Vector3f up = body.head.transformDirection(new Vector3f(0.0f, -1.0f, 0.0f)).normalize();
        // (dentro de un casco salen de más adentro)
        float in = cover.thin() ? 0.91f : 1.0f;
        body.head.transformPosition(POINTS[0].set(lock.x() * in, lock.y(), lock.z() * in));
        float hold = lock.hold();
        float phase = lock.x() * 1.7f + lock.z();
        Vector3f q = new Vector3f();
        boolean moving = rope.loose() && body.physics != null;
        // (con física, el aire lo pone ella: aquí solo la forma en reposo)
        float air = moving ? 0.0f : 1.0f;
        // Con la cabeza inclinada, "abajo" puede ser hacia dentro de ella: ahí el pelo resbala por encima, hacia el cuello
        Vector3f slide = new Vector3f(0.0f, 1.0f, 0.0f);
        if (out.y < 0.0f) {
            slide.sub(new Vector3f(out).mul(out.y)).sub(new Vector3f(up).mul(-out.y * 0.4f)).normalize();
        }
        for (int k = 0; k < count; k++) {
            // Hacia dónde va este tramo: el peinado, la gravedad (abajo) y el aire
            Vector3f d = DOWN[k];
            float free = 1.0f - hold;
            float fall = free * (1.0f - Math.min(1.0f, body.lift) * 0.9f * air) + 0.001f;
            boolean over = out.y < 0.0f && body.toHead.transformPosition(q.set(POINTS[k])).y < 0.0f;
            d.set(wanted).mul(hold).add(over ? slide.x * fall : 0.0f, over ? slide.y * fall : fall, over ? slide.z * fall : 0.0f);
            d.add(Mth.sin(body.time * 0.07f + phase) * 0.03f * free * k * air, 0.0f,
                    (body.wind + Mth.sin(body.time * 0.5f + phase + k) * 0.18f * body.wind + body.lift * 0.35f) * free * air);
            d.normalize();
            POINTS[k + 1].set(d).mul(step).add(POINTS[k]);
            if (lock.rest() != HairStyles.Rest.NONE) {
                // En el espacio del torso: si acaba dentro del cuerpo (o de los hombros), se saca por su lado
                body.toTorso.transformPosition(q.set(POINTS[k + 1]));
                boolean back = lock.rest() == HairStyles.Rest.BACK;
                float limit = (back ? body.back + body.slope * Mth.clamp(q.y, 0.0f, 16.0f) : body.front) + rope.radius();
                float depth = back ? q.z : -q.z;
                if (q.y > -0.8f && q.y < 14.0f && Math.abs(q.x) < 8.4f && depth < limit) {
                    q.z = back ? limit : -limit;
                    body.torso.transformPosition(q);
                    d.set(q).sub(POINTS[k]).normalize();
                    POINTS[k + 1].set(d).mul(step).add(POINTS[k]);
                }
            }
            hold *= lock.keep();
        }
        if (moving) {
            body.physics.move(lock, POINTS, count, rope.radius(), body);
        }
        for (int k = 0; k < count; k++) {
            Vector3f d = DOWN[k];
            d.set(POINTS[k + 1]).sub(POINTS[k]);
            if (d.lengthSquared() < 1.0e-6f) {
                d.set(0.0f, 1.0f, 0.0f);
            }
            d.normalize();
            // La cara de fuera del tramo: la del tramo anterior, enderezada (así el mechón no se retuerce)
            Vector3f o = OUT[k];
            o.set(k == 0 ? (Math.abs(out.dot(d)) > 0.8f ? up : out) : OUT[k - 1]);
            o.sub(new Vector3f(d).mul(o.dot(d)));
            if (o.lengthSquared() < 1.0e-4f) {
                o.set(up).sub(new Vector3f(d).mul(up.dot(d)));
            }
            o.normalize();
            d.cross(o, ACROSS[k]).normalize();
        }
        OUT[count].set(OUT[count - 1]);
        ACROSS[count].set(ACROSS[count - 1]);
        DOWN[count].set(DOWN[count - 1]);
        // (dentro de un casco, los mechones van aplastados)
        float squash = cover.thin() ? 0.55f : 1.0f;
        Vector3f p = new Vector3f();
        Vector3f n = new Vector3f();
        for (HairVoxels.Face face : rope.faces()) {
            float[] c = face.corners();
            int[] dir = HairVoxels.DIRS[face.dir()];
            float middle = (c[1] + c[4] + c[7] + c[10]) / 4.0f / step;
            int s = Mth.clamp((int) middle, 0, count - 1);
            n.set(ACROSS[s]).mul(dir[0]).add(DOWN[s].x * dir[1] + OUT[s].x * dir[2], DOWN[s].y * dir[1] + OUT[s].y * dir[2],
                    DOWN[s].z * dir[1] + OUT[s].z * dir[2]);
            for (int i = 0; i < 4; i++) {
                float x = c[i * 3];
                float z = c[i * 3 + 2] * squash;
                float at = Mth.clamp(c[i * 3 + 1] / step, 0.0f, count);
                int k = Math.min(count - 1, (int) at);
                float t = at - k;
                // Entre dos puntos de la cuerda; en cada punto, la orientación es la media de los tramos que se juntan ahí
                POINTS[k].lerp(POINTS[k + 1], t, p);
                add(p, ACROSS, k, t, x);
                add(p, OUT, k, t, z);
                vertex(buffer, pose, p, n, palette[face.tone()], light, overlay);
            }
        }
    }

    private static void add(Vector3f p, Vector3f[] axes, int k, float t, float amount) {
        Vector3f before = axes[Math.max(0, k - 1)];
        Vector3f here = axes[k];
        Vector3f after = axes[k + 1];
        float a = (1.0f - t) * 0.5f;
        float b = 0.5f;
        float c = t * 0.5f;
        p.add((before.x * a + here.x * b + after.x * c) * amount, (before.y * a + here.y * b + after.y * c) * amount,
                (before.z * a + here.z * b + after.z * c) * amount);
    }

    // ================================================================ lo que lleva puesto
    static Cover coverOf(AbstractClientPlayer player) {
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        if (!helmet.isEmpty()) {
            return new Cover(-16, true, helmet.getItem() instanceof ArmorItem);
        }
        int cut = -100;
        for (Garments.Garment garment : Garments.ALL) {
            if (garment.slot() == Garments.Slot.HEAD && ClientWardrobe.wears(player, garment)) {
                cut = Math.max(cut, hatBottom(garment.id()));
            }
        }
        return cut == -100 ? Cover.NONE : new Cover(cut, false, cut < 0);
    }

    // Hasta dónde baja un sombrero (medios píxeles): el borde más bajo de las cajas que rodean la cabeza. Los que van ladeados
    // encima (boina) no tapan más que lo de arriba
    private static final Map<String, Integer> HATS = new HashMap<>();

    private static int hatBottom(String id) {
        return HATS.computeIfAbsent(id, key -> {
            GarmentShapes.Shape shape = GarmentShapes.of(key);
            float bottom = -8.0f;
            if (shape != null) {
                for (GarmentShapes.Box box : shape.boxes()) {
                    if (box.part() == GarmentShapes.Part.HEAD && box.w() >= 8 && box.d() >= 8) {
                        bottom = Math.max(bottom, box.y() + box.h() + box.grow());
                    }
                }
            }
            return Mth.ceil(bottom * 2.0f - 0.1f);
        });
    }

    // Hasta dónde sobresale lo que lleva en el torso, por la espalda o por el pecho (píxeles desde el centro del cuerpo)
    private static float bulge(AbstractClientPlayer player, boolean back) {
        float out = 2.35f;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.getItem() instanceof ArmorItem) {
            out = 3.15f;
        } else if (chest.getItem() instanceof ElytraItem && back) {
            out = 4.2f;
        }
        for (Garments.Garment garment : Garments.ALL) {
            if (garment.slot() == Garments.Slot.HEAD || garment.slot() == Garments.Slot.LEGS || garment.slot() == Garments.Slot.FEET
                    || !ClientWardrobe.wears(player, garment)) {
                continue;
            }
            GarmentShapes.Shape shape = garment == Garments.ELF_MANTLE ? null : GarmentShapes.of(garment.id());
            if (shape == null) {
                out = Math.max(out, 3.6f);
                continue;
            }
            for (GarmentShapes.Box box : shape.boxes()) {
                if (box.part() == GarmentShapes.Part.BODY && box.y() < 5.0f) {
                    float edge = back ? box.z() + box.d() + box.grow() : -(box.z() - box.grow());
                    out = Math.max(out, edge + (box.hasRelief() ? box.depth() : 0.0f) + 0.1f);
                }
            }
        }
        // La capa (la de la cuenta del jugador)
        if (back && player.getSkin().capeTexture() != null && player.isModelPartShown(PlayerModelPart.CAPE)) {
            out = Math.max(out, 3.6f);
        }
        return out;
    }

    // Cuánto se separa de la espalda, por píxel hacia abajo, la capa (con la misma cuenta con la que la inclina Minecraft) o los élitros
    private static float slope(AbstractClientPlayer player, float partialTicks) {
        float degrees;
        if (player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ElytraItem) {
            // (agachado, el torso ya va inclinado: solo cuenta lo que se abren de más)
            degrees = player.elytraRotX * Mth.RAD_TO_DEG - (player.isCrouching() ? 28.0f : 0.0f);
        } else if (player.getSkin().capeTexture() != null && player.isModelPartShown(PlayerModelPart.CAPE)) {
            double x = Mth.lerp(partialTicks, player.xCloakO, player.xCloak) - Mth.lerp(partialTicks, player.xo, player.getX());
            double y = Mth.lerp(partialTicks, player.yCloakO, player.yCloak) - Mth.lerp(partialTicks, player.yo, player.getY());
            double z = Mth.lerp(partialTicks, player.zCloakO, player.zCloak) - Mth.lerp(partialTicks, player.zo, player.getZ());
            float yaw = Mth.rotLerp(partialTicks, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            float behind = Mth.clamp((float) (x * Mth.sin(yaw) - z * Mth.cos(yaw)) * 100.0f, 0.0f, 150.0f);
            float bob = Mth.sin(Mth.lerp(partialTicks, player.walkDistO, player.walkDist) * 6.0f) * 32.0f * Mth.lerp(partialTicks, player.oBob, player.bob);
            degrees = 6.0f + behind / 2.0f + Mth.clamp((float) y * 10.0f, -6.0f, 32.0f) + bob;
        } else {
            return 0.0f;
        }
        return (float) Math.tan(Mth.clamp(degrees, 0.0f, 55.0f) * Mth.DEG_TO_RAD);
    }

    // ================================================================ los colores
    // Los 15 tonos (y el de la goma) de un color de pelo. El elegido es el 9
    static int[] palette(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        float luma = 0.3f * r + 0.59f * g + 0.11f * b;
        int[] out = new int[HairVoxels.TIE + 1];
        for (int tone = 1; tone <= HairVoxels.TONES; tone++) {
            float t = tone - 9.0f;
            // El pelo oscuro necesita brillos más marcados; el claro, sombras más suaves
            float f = t < 0.0f ? (float) Math.pow(luma > 0.75f ? 0.935 : 0.895, -t) : 1.0f + t * 0.075f;
            float glow = t > 0.0f ? t * 0.022f * (1.0f - luma) * (1.0f - luma) : 0.0f;
            // (en la sombra se apaga antes el color que menos tiene: más viva, sin irse al gris ni al verde)
            float top = Math.max(r, Math.max(g, b)) + 0.001f;
            float deep = t < 0.0f ? -t * 0.022f : 0.0f;
            out[tone] = 0xFF000000 | channel(r * f * (1.0f - deep * (1.0f - r / top)) + glow) << 16
                    | channel(g * f * (1.0f - deep * (1.0f - g / top) - (r > b ? deep * 0.3f : 0.0f)) + glow * 0.94f) << 8
                    | channel(b * f * (1.0f - deep * (1.0f - b / top)) + glow * 0.9f);
        }
        out[HairVoxels.TIE] = 0xFF000000 | TIE_COLOR;
        return out;
    }

    private static int channel(float v) {
        return Mth.clamp(Math.round(v * 255.0f), 0, 255);
    }
}
