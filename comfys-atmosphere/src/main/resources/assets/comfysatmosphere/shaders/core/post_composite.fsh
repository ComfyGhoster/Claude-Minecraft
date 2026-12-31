#version 150

// Se junta todo: la imagen del mundo + el bloom + los rayos de sol, y el COLOR (el de cine de siempre + el ESTILO VISUAL: temperatura,
// brillo, negros levantados, contraste, saturacion y un tinte para las sombras y otro para las luces) y una vineta suave en los bordes.
// (Sin el operador ternario: algunos mods reescriben los shaders y lo rompen)
uniform sampler2D Sampler0;   // la imagen del mundo
uniform sampler2D Sampler1;   // el bloom (a la mitad de tamano)
uniform sampler2D Sampler2;   // los rayos de sol (a un cuarto)
uniform vec4 Mix;             // x: fuerza del bloom, y: fuerza de los rayos, z: 1 = tocar el color, w: vineta
uniform vec3 RaysColor;       // el color de los rayos (calido al amanecer y al atardecer)
uniform vec4 Grade;           // x: contraste, y: saturacion, z: calidez de las luces, w: frio de las sombras
uniform vec4 Style;           // x: temperatura (- frio, + calido), y: brillo, z: lift (negros levantados)
uniform vec3 ShadowTint;      // tinte de las sombras del estilo (1,1,1 = ninguno)
uniform vec3 LightTint;       // tinte de las luces del estilo
uniform sampler2D Sampler3;   // la profundidad de la escena (para la luz de borde)
uniform vec4 Rim;             // x: fuerza de la luz de borde (0 = nada), y: cerca, z: lejos (los de la camara), w: radio en pixeles
uniform vec2 TexelSize;       // un pixel de la pantalla
uniform vec4 Extra;           // x: refuerzo de verdes y amarillos, y: neblina lejana (perspectiva aerea), z: curva de cine (0 = nada), w: curva neutra (ilustrado)
uniform vec4 Haze;            // rgb: color de la neblina lejana, w: distancia (bloques) a la que la neblina ya es casi total
uniform sampler2D Sampler4;   // la exposicion automatica: el brillo medio al que se ha adaptado el ojo (1 pixel, en rojo + verde)
uniform sampler2D Sampler5;   // la luz volumetrica (cuanta luz de sol hay en el aire, en rojo; a resolucion reducida)
uniform vec4 VolLight;        // rgb: color y fuerza de la luz en el aire, w: 1 = hay luz volumetrica
uniform vec4 AutoExposure;    // x: fuerza (0 = nada), y: brillo "ideal", z: lo que mas se puede oscurecer, w: lo que mas se puede aclarar

uniform vec4 FogRange;          // la niebla: x inicio, y fin, z y w: 1/P00 y 1/P11 (ver caFogClear)

#moj_import <comfysatmosphere:atmosphere_common.glsl>

// Las 8 direcciones en las que se mira alrededor de cada pixel
const vec2 DIRS[8] = vec2[8](vec2(1.0, 0.0), vec2(0.7071, 0.7071), vec2(0.0, 1.0), vec2(-0.7071, 0.7071), vec2(-1.0, 0.0),
        vec2(-0.7071, -0.7071), vec2(0.0, -1.0), vec2(0.7071, -0.7071));

// De la profundidad guardada (0 a 1, nada lineal) a bloques de distancia
float linearDepth(float d) {
    float z = d * 2.0 - 1.0;
    return 2.0 * Rim.y * Rim.z / (Rim.z + Rim.y - z * (Rim.z - Rim.y));
}

// LA LUZ DE BORDE: donde algo cercano (un arbol, un mob, una pared) tiene detras un fondo CLARO (el cielo del atardecer, un fuego, una
// antorcha), su contorno se tine de ese fondo, como la luz que lo rodea. Se mira alrededor de cada pixel: los vecinos mucho mas lejanos
// son el fondo. Lo muy fino (hojas con cielo por todos lados) se suaviza, para que el bosque no centellee. Y solo cuenta como fondo si
// TAMBIEN lo es el triple de lejos en esa direccion: los huecos pequenos entre las hojas no (antes llenaban las copas de puntos
// blancos, como granulado, 2026-12-25); solo el contorno de fuera del arbol, del mob o de la pared
vec3 rimLight(vec2 uv) {
    float raw = texture(Sampler3, uv).r;
    float d0 = linearDepth(raw);
    float near = (1.0 - smoothstep(24.0, 64.0, d0)) * step(raw, 0.99999);
    // (con niebla por medio no hay borde iluminado: salia una linea blanca alrededor de los arboles que la niebla ya tapaba, 2026-12-29)
    float clear = caFogClear(uv, d0, FogRange);
    near *= clear * clear;
    if (near <= 0.001) {
        return vec3(0.0);
    }
    float gap = 0.6 + d0 * 0.08;
    vec2 r = TexelSize * Rim.w;
    vec3 sum = vec3(0.0);
    float edges = 0.0;
    for (int i = 0; i < 8; i++) {
        vec2 at = uv + DIRS[i] * r;
        float edge = smoothstep(gap, gap * 3.0, linearDepth(texture(Sampler3, at).r) - d0);
        edge *= smoothstep(gap, gap * 3.0, linearDepth(texture(Sampler3, uv + DIRS[i] * r * 3.0).r) - d0);
        vec3 bg = texture(Sampler0, at).rgb;
        float lum = dot(bg, vec3(0.2126, 0.7152, 0.0722));
        sum += bg * edge * smoothstep(0.2, 0.8, lum);
        edges += edge;
    }
    float thin = 1.0 - 0.75 * smoothstep(3.0, 6.0, edges);
    return sum * 0.125 * thin * near;
}

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 c = texture(Sampler0, texCoord).rgb;
    // EXPOSICION AUTOMATICA: si el ojo esta adaptado a algo oscuro (una cueva) la imagen se aclara un poco; si esta adaptado a algo muy
    // claro (mirar al cielo a mediodia) se oscurece un poco. Con limites, para no quitarle a Minecraft la oscuridad de las cuevas
    if (AutoExposure.x > 0.0) {
        vec4 e = texture(Sampler4, vec2(0.5));
        float adapted = max(e.r + e.g / 255.0, 0.004);
        float gain = clamp(AutoExposure.y / adapted, AutoExposure.z, AutoExposure.w);
        c *= mix(1.0, gain, AutoExposure.x);
    }
    c += texture(Sampler1, texCoord).rgb * Mix.x;
    c += texture(Sampler2, texCoord).r * RaysColor * Mix.y;
    // LUZ VOLUMETRICA: la luz del sol en el aire se suma encima (lo ya muy claro, como el cielo, recibe menos)
    if (VolLight.w > 0.5) {
        float air = texture(Sampler5, texCoord).r;
        float lumV = dot(c, vec3(0.2126, 0.7152, 0.0722));
        c += air * VolLight.rgb * 0.75 * (1.0 - 0.6 * smoothstep(0.6, 1.0, lumV));
    }
    if (Rim.x > 0.0) {
        c += rimLight(texCoord) * Rim.x;
    }
    // PERSPECTIVA AEREA: lo lejano (montanas, bosques al fondo) se funde en la neblina del color del cielo. El cielo no se toca
    if (Extra.y > 0.0) {
        float raw = texture(Sampler3, texCoord).r;
        float dist = linearDepth(raw);
        float far = smoothstep(Haze.w * 0.35, Haze.w * 1.1, dist) * step(raw, 0.99999);
        float lumC = dot(c, vec3(0.2126, 0.7152, 0.0722));
        // (lo muy claro, como las nubes, casi no se tine: se quedan blancas)
        float bright = 1.0 - 0.85 * smoothstep(0.7, 0.95, lumC);
        c = mix(c, Haze.rgb * (0.75 + 0.35 * lumC), far * Extra.y * bright);
    }
    if (Mix.z > 0.5) {
        // Brillo y temperatura (balance de blancos: calido = mas rojo y menos azul). En lo muy claro (el cielo) la temperatura pesa
        // menos: si no, un cielo azul se vuelve gris crema
        c *= 1.0 + Style.y;
        float t = Style.x * (1.0 - 0.6 * smoothstep(0.5, 0.9, dot(c, vec3(0.2126, 0.7152, 0.0722))));
        c *= vec3(1.0 + 0.10 * t, 1.0 + 0.02 * t, 1.0 - 0.12 * t);
        // Contraste suave alrededor del gris medio (curva en S; en negativo, mas suave) y saturacion
        vec3 s = clamp(c, 0.0, 1.0);
        c = mix(c, s * s * (3.0 - 2.0 * s), Grade.x);
        float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
        c = mix(vec3(l), c, max(0.0, 1.0 + Grade.y));
        // Refuerzo de verdes y amarillos (la hierba y las flores): mas saturados y algo mas calidos (hacia el dorado)
        if (Extra.x > 0.0) {
            float green = clamp((c.g - c.b) * 3.0, 0.0, 1.0) * clamp(1.5 - abs(c.r - c.g) * 3.0, 0.0, 1.0);
            float lg = dot(c, vec3(0.2126, 0.7152, 0.0722));
            c = mix(vec3(lg), c, 1.0 + Extra.x * green);
            c *= mix(vec3(1.0), vec3(1.08, 1.04, 0.84), green * Extra.x);
        }
        // En negativo (estilo ilustrado, desde 2026-12-14): los verdes CHILLONES (el verde manda sobre el rojo y el azul: hojas de selva,
        // hierba) se calman: menos saturados, algo mas oscuros y hacia el oliva. Asi la vegetacion queda en tonos armonicos, como en Trace
        if (Extra.x < 0.0) {
            float neon = clamp((c.g - max(c.r, c.b)) * 4.0, 0.0, 1.0);
            float lg = dot(c, vec3(0.2126, 0.7152, 0.0722));
            float k = -Extra.x * neon;
            c = mix(c, vec3(lg), k * 0.6);
            c *= mix(vec3(1.0), vec3(1.06, 0.9, 0.86), k);
        }
        // Las luces algo calidas y las sombras algo frias (el color de cine), y los tintes del estilo
        float light = smoothstep(0.35, 0.95, l);
        vec3 shadowTint = vec3(1.0 - Grade.w * 0.5, 1.0, 1.0 + Grade.w) * ShadowTint;
        vec3 lightTint = vec3(1.0 + Grade.z, 1.0 + Grade.z * 0.35, 1.0 - Grade.z * 0.6) * LightTint;
        c *= mix(shadowTint, lightTint, light);
        // Negros levantados (aspecto desvaido, de foto antigua o de ensueno), con el tinte de las sombras
        c = c * (1.0 - Style.z) + Style.z * ShadowTint * 0.6;
        // Curva de cine (estilo turquesa): las luces se comprimen suave (el sol y el cielo no se queman) y los medios ganan cuerpo
        if (Extra.z > 0.0) {
            vec3 x = max(c, vec3(0.0)) * 1.15;
            vec3 film = (x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14);
            c = mix(c, film, Extra.z);
        }
        // Curva NEUTRA (estilo ilustrado, desde 2026-12-12): la curva que publico el grupo Khronos para colores PBR, escrita aqui a partir de
        // su descripcion. A diferencia de la de cine, NO oscurece los tonos medios ni cambia los colores: solo comprime las luces muy
        // fuertes y, en lo comprimido, desatura un poco. Se calcula en luz lineal. Despues, una S suave sobre el brillo que da cuerpo a los
        // medios. Resultado: colores limpios y saturados
        if (Extra.w > 0.0) {
            vec3 x = pow(max(c, vec3(0.0)), vec3(2.2)) * 1.15;
            float low = min(x.r, min(x.g, x.b));
            // (desde 2026-12-15 solo una quinta parte del recorte de negros: entero hundia las sombras casi a negro)
            x -= 0.2 * mix(vec3(0.04), vec3(low - 6.25 * low * low), step(low, 0.08));
            float peak = max(x.r, max(x.g, x.b));
            float start = 0.76;
            float dd = 1.0 - start;
            float newPeak = 1.0 - dd * dd / (peak + dd - start);
            vec3 squeezed = x * (newPeak / max(peak, 0.0001));
            float g = 1.0 - 1.0 / (0.15 * (peak - newPeak) + 1.0);
            squeezed = mix(squeezed, vec3(newPeak), g);
            x = mix(x, squeezed, step(start, peak));
            vec3 film = pow(max(x, vec3(0.0)), vec3(1.0 / 2.2));
            float fl = dot(film, vec3(0.2126, 0.7152, 0.0722));
            float fs = fl + 0.12 * fl * (1.0 - fl) * (fl - 0.32);
            film *= fs / max(fl, 0.0001);
            c = mix(c, film, Extra.w);
        }
    }
    // Vineta: los bordes de la pantalla, un poco mas oscuros
    vec2 p = texCoord - 0.5;
    c *= 1.0 - Mix.w * smoothstep(0.15, 0.75, dot(p, p) * 2.0);
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
