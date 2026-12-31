#version 150

// Comfy's Atmosphere: efectos con la PROFUNDIDAD de la escena (sin ternarios: Veil los rompe). Desde 2026-12-12 en DOS pasadas: la
// oclusion, el rebote y las sombras de contacto se calculan a media resolucion en post_depth_ao (eran 11-16 ms de grafica en la 780M) y
// aqui solo se amplian; los contornos siguen aqui, a resolucion completa:
//  - Oclusion ambiental: los rincones, las junturas y los pies de los objetos se oscurecen (la luz ambiente no llega bien).
//  - Rebote de color: lo que se oscurece en un rincon toma algo del color de lo que tiene alrededor (como la luz que rebota).
//  - Sombras de contacto: se sigue un rayo desde cada punto hacia el sol; si algo lo tapa muy cerca, ahi hay sombra fina (lo que el
//    mapa de sombras no alcanza: hierba, bordes, cosas pequenas).
//  - Contorno: lineas en los bordes de los objetos (donde la distancia salta), del color elegido.
uniform sampler2D Sampler0;     // la imagen del mundo
uniform sampler2D Sampler1;     // la profundidad
uniform sampler2D Sampler2;     // oclusion + rebote + sombras de contacto, a media resolucion (post_depth_ao): cuanto multiplicar el color
uniform vec2 AoTexel;           // el tamano de un pixel de esa imagen de media resolucion
uniform vec2 TexelSize;
uniform vec4 Proj;              // x: 1/P00, y: 1/P11, z: P22, w: P32 (de la matriz de proyeccion)
uniform vec4 Fx;                // x: oclusion (fuerza), y: sombras de contacto (fuerza), z: rebote de color (fuerza), w: 1 = hay Sampler2 que aplicar
uniform vec4 Outline;           // x: fuerza (0 = nada), y: grosor en pixeles, z: distancia maxima / 64, w: 1 = solo siluetas
uniform vec3 OutlineColor;
uniform vec2 OutlineStyle;      // x: 1 = estilo suave claro (tambien aristas), y: fuerza de las aristas
uniform sampler2D Sampler3;     // mascara de entidades a media resolucion (post_entity_mask): r = cuanto es entidad, g = su distancia / 64
uniform vec4 EntityLine;        // x: fuerza del contorno de entidades (0 = nada), y: su radio en pixeles
uniform vec4 Under;             // x: 1 = la camara esta bajo el agua

uniform vec4 FogRange;          // la niebla: x inicio, y fin, z y w: 1/P00 y 1/P11 (ver caFogClear)

#moj_import <comfysatmosphere:atmosphere_common.glsl>

in vec2 texCoord;

out vec4 fragColor;

// CONTORNO DE ENTIDADES (2026-12-14, idea del aspecto de Trace, escrito desde cero): personajes y mobs llevan un borde CLARO, grueso y
// suave. Por dentro, una franja de su propio color avivado que se apaga hacia el interior; por fuera, un halo claro muy suave que se
// apaga en unos pixeles. Se mira la mascara de entidades en dos anillos alrededor del pixel: la media dice cuanto "borde" hay
vec3 entityOutline(vec3 c) {
    if (EntityLine.x <= 0.0) {
        return c;
    }
    vec4 center = texture(Sampler3, texCoord);
    float m0 = center.r;
    vec2 r = TexelSize * EntityLine.y;
    // Primero 4 muestras en el anillo de fuera: si no hay entidad ni en el centro ni cerca, no se sigue (la mayoria de la pantalla)
    float sum = 0.0;
    float dist = center.g;
    for (int i = 0; i < 4; i++) {
        float a = float(i) * 1.5708 + 0.7854;
        vec4 m = texture(Sampler3, texCoord + vec2(cos(a), sin(a)) * r);
        sum += m.r;
        dist = max(dist, m.g);
    }
    if (sum + m0 < 0.001) {
        return c;
    }
    // 8 muestras mas: 4 en el anillo de fuera (en cruz) y 4 en uno de dentro (a la mitad del radio): 12 en total
    for (int i = 0; i < 8; i++) {
        float a = float(i) * 1.5708 + step(3.5, float(i)) * 0.7854;
        float rr = mix(1.0, 0.5, step(3.5, float(i)));
        vec4 m = texture(Sampler3, texCoord + vec2(cos(a), sin(a)) * r * rr);
        sum += m.r;
        dist = max(dist, m.g);
    }
    float avg = sum / 12.0;
    // Lejos se apaga (entero hasta ~16 bloques, nada a 48)
    float fade = 1.0 - smoothstep(0.25, 0.75, dist);
    // Por DENTRO: es entidad, pero alrededor hay fondo. Curva suave (degradado, no una linea dura)
    float inner = smoothstep(0.0, 0.45, m0 * (1.0 - avg));
    // Por FUERA: no es entidad, pero hay una cerca
    float outer = smoothstep(0.0, 0.55, (1.0 - m0) * avg);
    float k = EntityLine.x * fade;
    float lum = dot(c, vec3(0.299, 0.587, 0.114));
    vec3 vivid = max(mix(vec3(lum), c, 1.35), 0.0) * 1.2;
    c += vivid * 0.7 * inner * k;
    c = mix(c, vec3(1.0, 0.99, 0.94), 0.2 * inner * k);
    c = mix(c, vec3(1.0, 0.99, 0.94), 0.28 * outer * k);
    return c;
}

// La distancia real (en bloques) de un valor de profundidad, con los numeros de la propia matriz de la camara (z = P22, w = P32): asi
// vale aunque otro mod cambie los planos cercano y lejano
float depthAt(vec2 uv) {
    return caLinearDepth(texture(Sampler1, uv).r, Proj);
}

vec3 viewPos(vec2 uv, float dist) {
    return vec3((uv * 2.0 - 1.0) * Proj.xy * dist, -dist);
}

// (todo el pixel va en una funcion que devuelve un numero, sin "return;" vacios: el procesador de GLSL de Veil (Sable) falla
// con un "return;" vacio en los shaders que usan #moj_import, y se los salta con un error en el registro)
int shadePixel() {
    vec3 color = texture(Sampler0, texCoord).rgb;
    float raw = texture(Sampler1, texCoord).r;
    if (raw >= 0.99999) {
        // Aura sobre el cielo (estilo brillo): el cielo pegado al borde de algo cercano se aclara un poco, como un resplandor
        if (Outline.x > 0.0 && OutlineStyle.x > 0.5 && Under.x < 0.5) {
            float aura = 0.0;
            for (int i = 0; i < 8; i++) {
                float a = float(i) * 2.39996;
                float r = 1.0 + float(i) * 0.55;
                vec2 off = vec2(cos(a), sin(a)) * TexelSize * Outline.y * r;
                float rs = texture(Sampler1, texCoord + off).r;
                float ds = caLinearDepth(min(rs, 0.9999), Proj);
                float near = (1.0 - step(0.99999, rs)) * min(1.0, 8.0 / ds) * caFogClear(texCoord + off, ds, FogRange)
                        * (1.0 - smoothstep(Outline.z * 24.0, Outline.z * 64.0, ds));
                aura = max(aura, near * (1.0 - float(i) * 0.1));
            }
            float lum = dot(color, vec3(0.299, 0.587, 0.114));
            vec3 vivid = max(mix(vec3(lum), color, 1.6), 0.0) * 1.25;
            // (mas flojo desde 2026-12-14: 0,3 -> 0,16; el usuario los veia demasiado marcados)
            color += vivid * 0.16 * aura * Outline.x;
        }
        // (el halo de un personaje contra el cielo)
        color = entityOutline(color);
        fragColor = vec4(color, 1.0);
        return 0;
    }
    float d0 = caLinearDepth(raw, Proj);
    vec3 result = color;

    // ---- Oclusion, rebote de color y sombras de contacto: vienen YA CALCULADAS a media resolucion (post_depth_ao, Sampler2) y aqui se
    // amplian. Se mezclan los 4 puntos de media resolucion de alrededor (como un filtro lineal), pero cada uno cuenta menos cuanto mas
    // distinta es su distancia de la de este punto: asi la sombra de una hoja no se "mancha" sobre el cielo o el fondo de detras
    if (Fx.w > 0.5) {
        // (cada punto de media resolucion, ya alisado, es la media de los pixeles de alrededor del 2i + 1. Todo en pixeles enteros: ver
        // las rayas de televisor en post_depth_ao)
        vec2 f = (floor(gl_FragCoord.xy) - 1.0) * 0.5;
        vec2 base = floor(f);
        vec2 fr = f - base;
        vec3 sum = vec3(0.0);
        float weights = 0.0;
        for (int i = 0; i < 4; i++) {
            vec2 o = vec2(mod(float(i), 2.0), floor(float(i) * 0.5));
            ivec2 q = clamp(ivec2(base + o), ivec2(0), textureSize(Sampler2, 0) - 1);
            float bil = mix(1.0 - fr.x, fr.x, o.x) * mix(1.0 - fr.y, fr.y, o.y);
            float di = caLinearDepth(texelFetch(Sampler1, q * 2, 0).r, Proj);
            float w = bil / (abs(di - d0) + 0.02 + d0 * 0.01) + 0.0001;
            sum += texelFetch(Sampler2, q, 0).rgb * w;
            weights += w;
        }
        result *= (sum / weights) * 2.0;
    }

    // ---- Contorno de los objetos
    // (rendimiento: lo que queda mas alla del alcance de los contornos no lee la profundidad ni una vez)
    // Bajo el agua (2026-12-14) llegan a la cuarta parte de lejos y con un quinto de fuerza: antes las algas y el fondo se llenaban de
    // lineas blancas, por encima de la niebla
    float oz = Outline.z * mix(1.0, 0.25, Under.x);
    float outlineReach = oz * 64.0;
    if (Outline.x > 0.0 && d0 < outlineReach) {
        float w = Outline.y;
        float edge = 0.0;
        float reach = 1.0;
        if (OutlineStyle.x < 0.5) {
            float e = 0.0;
            for (int i = 0; i < 4; i++) {
                float horizontal = step(float(i), 1.5);
                float sgn = 1.0 - 2.0 * mod(float(i), 2.0);
                vec2 off = vec2(horizontal, 1.0 - horizontal) * sgn * TexelSize * w;
                float ds = depthAt(texCoord + off);
                e = max(e, (ds - d0) / (0.12 + d0 * 0.05));
            }
            edge = smoothstep(0.6, 1.2, e);
            if (Outline.w > 0.5) {
                edge = smoothstep(2.0, 4.0, e);
            }
            reach = (1.0 - smoothstep(oz * 40.0, oz * 64.0, d0)) * caFogClear(texCoord, d0, FogRange);
        }
        // ESTILO BRILLO (desde 2026-12-12; idea tomada del aspecto de Trace, escrito desde cero): en vez de pintar una linea blanca plana,
        // el borde de cada cosa se ILUMINA con su propio color, mas vivo y mas claro (sobre lo claro acaba casi blanco), y alrededor de lo
        // cercano (personajes, mobs, arboles) queda un RESPLANDOR SUAVE que se apaga en unos pixeles, por dentro y por fuera
        if (OutlineStyle.x > 0.5) {
            // 1) Senal de arista CON SIGNO: en un plano, 1/distancia cambia en linea recta por la pantalla, asi que d0/a + d0/b = 2 con
            //    dos vecinos opuestos. Si sale MENOS, lo de alrededor esta mas lejos: una arista que sale hacia la camara o una silueta
            //    (se marca). Si sale mas, es un rincon hacia dentro (no se marca). 4 parejas: horizontal, vertical y las 2 diagonales
            float s = 0.0;
            float thinPairs = 0.0;
            float busy = 0.0;
            float outside = 0.0;
            float farJump = 0.0;
            vec2 nearOff = vec2(0.0);
            for (int i = 0; i < 4; i++) {
                float a = float(i) * 0.7854;
                vec2 off = vec2(cos(a), sin(a)) * TexelSize * w;
                float da = depthAt(texCoord + off);
                float db = depthAt(texCoord - off);
                s = max(s, 2.0 - d0 / da - d0 / db);
                // Follaje: el salto de distancia a los DOS lados a la vez (una hoja o una brizna, finas). El borde de un personaje solo
                // salta hacia un lado: no cuenta como follaje (antes contaba y su brillo se quedaba en un cuarto)
                float jump = 0.25 + d0 * 0.03;
                thinPairs += step(jump, abs(da - d0)) * step(jump, abs(db - d0));
                busy += step(jump, abs(da - d0)) + step(jump, abs(db - d0));
                // Lado de FUERA: un vecino bastante mas cerca que este pixel = estoy en el fondo, justo al lado de algo cercano
                float dn = min(da, db);
                float o1 = smoothstep(0.6, 2.0, d0 - dn) * min(1.0, 10.0 / dn);
                nearOff = mix(nearOff, off * (1.0 - 2.0 * step(db, da)), step(outside, o1 - 0.0001));
                outside = max(outside, o1);
                farJump = max(farJump, max(da, db) - d0);
            }
            // (y tambien: saltos en MAS DE LA MITAD de los 8 vecinos = hojas con agujeros; el borde recto de un personaje salta en 3, una
            // esquina en 5)
            float foliage = max(smoothstep(0.5, 2.0, thinPairs), smoothstep(4.5, 6.0, busy));
            // (y una pista de COLOR: un borde verde (hojas, hierba, enredaderas) con algun salto de distancia se trata como follaje. Sin
            // Iris no se sabe que bloque es cada pixel: esto lo suple bastante bien, y un personaje casi nunca es verde)
            float greenish = smoothstep(0.015, 0.06, color.g - max(color.r, color.b));
            foliage = max(foliage, greenish * step(0.5, busy));
            float ramp = smoothstep(0.014, 0.076, s);
            // Silueta: lo de detras MUCHO mas lejos (un personaje contra el suelo lejano o el cielo); ahi el brillo es mas fuerte
            float silhouette = max(smoothstep(0.4, 0.8, s), smoothstep(0.6, 2.0, farJump));
            // 2) Resplandor por DENTRO: la misma senal a 2 y 3 pixeles, cada vez mas flojo (un degradado suave, no una linea)
            float inner = 0.0;
            for (int i = 0; i < 4; i++) {
                float r = 2.0 + float(i / 2);
                vec2 off = vec2(1.0, 1.0 - 2.0 * float(i - (i / 2) * 2)) * TexelSize * w * r;
                float si = 2.0 - d0 / depthAt(texCoord + off) - d0 / depthAt(texCoord - off);
                inner = max(inner, pow(smoothstep(0.014, 0.076, si), 0.55) * (1.0 - (r - 1.0) * 0.28));
            }
            // (mas flojo desde 2026-12-14: el resplandor grueso queda para las entidades; en el mundo, un borde fino y sutil)
            inner *= min(1.0, 10.0 / d0) * mix(0.2, 0.6, silhouette);
            // 3) Resplandor por FUERA: el fondo pegado a algo cercano se aclara, a 1, 2 y 3 pixeles cada vez menos
            for (int i = 0; i < 4; i++) {
                float r = 2.0 + float(i / 2);
                vec2 off = vec2(1.0 - 2.0 * float(i - (i / 2) * 2), 0.0) * TexelSize * w * r;
                vec2 offY = vec2(0.0, 1.0 - 2.0 * float(i - (i / 2) * 2)) * TexelSize * w * r;
                float dx = depthAt(texCoord + off);
                float dy = depthAt(texCoord + offY);
                float dn = min(dx, dy);
                float o2 = smoothstep(0.6, 2.0, d0 - dn) * min(1.0, 10.0 / dn) * (1.0 - (r - 1.0) * 0.3);
                nearOff = mix(nearOff, mix(off, offY, step(dy, dx)), step(outside, o2 - 0.0001));
                outside = max(outside, o2);
            }
            // (en una entidad no se aplica la pista del follaje: un personaje vestido de verde perdia el contorno)
            float entityHere = texture(Sampler3, texCoord).r * step(0.0001, EntityLine.x);
            foliage *= 1.0 - entityHere;
            edge = max(ramp * mix(1.0, 1.35, silhouette), inner) * (1.0 - 0.92 * foliage);
            // (por fuera, el que manda es el color de LO CERCANO: si es verde (una hoja), no hay resplandor)
            vec3 nearColor = texture(Sampler0, texCoord + nearOff).rgb;
            outside *= (1.0 - 0.85 * foliage) * (1.0 - 0.9 * smoothstep(0.015, 0.06, nearColor.g - max(nearColor.r, nearColor.b)));
            // Solo siluetas: hace falta un salto grande (lo de detras mucho mas lejos)
            edge *= mix(silhouette, 1.0, step(0.1, OutlineStyle.y));
            // 4) Se desvanece con la distancia: entero hasta ~24 bloques, nada en el alcance maximo
            reach = (1.0 - smoothstep(oz * 24.0, oz * 64.0, d0)) * caFogClear(texCoord, d0, FogRange);
            // 5) El brillo: el propio color con 1,6 veces mas saturacion y 1,25 veces mas claro, SUMADO (no mezclado hacia blanco). Por
            //    fuera, una luz blanquecina suave (el fondo se aclara hacia el blanco)
            float lum = dot(result, vec3(0.299, 0.587, 0.114));
            vec3 vivid = max(mix(vec3(lum), result, 1.6), 0.0) * 1.25;
            // (2026-12-14: 0,45 -> 0,28 y 0,3 -> 0,14, mas sutil, como en Trace. Bajo el agua, un quinto y sin halo por fuera)
            float wet = mix(1.0, 0.2, Under.x);
            result += vivid * 0.28 * edge * Outline.x * reach * wet;
            result = mix(result, vec3(1.0), 0.14 * outside * (1.0 - edge) * Outline.x * reach * (1.0 - Under.x));
            edge = 0.0;
        }
        result = mix(result, OutlineColor, edge * Outline.x * reach * mix(1.0, 0.2, Under.x));
    }
    // El contorno grueso y suave de personajes y mobs (encima del de los bloques)
    result = entityOutline(result);
    // (pruebas: la mascara de entidades en rojo)
    if (EntityLine.z > 0.5) {
        vec4 dm = texture(Sampler3, texCoord);
        result = vec3(dm.r, dm.b, dm.a);
    }
    fragColor = vec4(result, 1.0);
    return 0;
}

void main() {
    shadePixel();
}
