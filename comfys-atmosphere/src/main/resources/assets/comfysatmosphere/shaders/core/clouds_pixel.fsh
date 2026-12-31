#version 150

// Comfy's Atmosphere: las nubes en PIXEL ART. Se dibujan en una imagen pequena (un pixel de ella = varios de la pantalla) y luego se
// agrandan sin suavizar: salen pixeladas EN PANTALLA, como un dibujo. Para cada pixel el rayo cruza dos capas planas (las nubes del mapa
// y, mas arriba, otras grandes y finas) y se mira lo "llena" que esta la nube ahi (el mapa suavizado + ruido: formas redondas y
// organicas). Pocos tonos:
//  - el cuerpo, suave y algo lavanda (toma el color del cielo)
//  - un BORDE de luz clara en el contorno, mas ancho y brillante del lado del sol (crema, dorado al atardecer)
//  - lo mas grueso de dentro, un tono algo mas oscuro
// Sin ternarios (algunos mods reescriben los shaders y lo rompen)
uniform sampler2D Sampler0;   // el mapa de nubes: r = grosor, g = altura de la base, b = altura de la cima
uniform vec4 Proj;
uniform mat4 InvView;
uniform vec4 MapInfo;         // xy: esquina del mapa respecto a la camara (x, z); z: lo que mide (bloques); w: bloques por pixel
uniform vec4 Heights;         // x: la camara respecto a la base de las nubes; w: tiempo (s)
uniform vec3 CamField;
uniform vec3 SunDir;
uniform vec3 LitColor;
uniform vec3 ShadeColor;
uniform vec3 SkyColor;
uniform vec4 Fade;            // x: empieza a desvanecerse, y: ya no se ve (bloques); z: brillo a contraluz; w: camara dentro de una nube

in vec2 texCoord;

out vec4 fragColor;

// LOS EVENTOS DE NUBES para la capa alta (solo ruido; las demas ya vienen despejadas del campo, ver CloudField): xy = centro respecto a
// la camara, z = fuerza (0 a 1), w = tipo (1 circulo, 2 cielo despejado, 3 camino de este a oeste). ClearInfo: x = radio, y = medio ancho
uniform vec4 ClearEvent;
uniform vec4 ClearInfo;

float ca_cevHash(vec2 p) {
    p = fract(p * vec2(0.1031, 0.1030));
    p += dot(p, p.yx + 33.33);
    return fract((p.x + p.y) * p.x);
}

float ca_cevNoise(vec2 x) {
    vec2 i = floor(x);
    vec2 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(ca_cevHash(i), ca_cevHash(i + vec2(1.0, 0.0)), f.x), mix(ca_cevHash(i + vec2(0.0, 1.0)), ca_cevHash(i + vec2(1.0, 1.0)), f.x), f.y);
}

// Cuanto despeja el evento en rel (x, z respecto a la camara): 0 nada, 1 cielo limpio. Al entrar, el hueco se abre desde el centro
float ca_clearMask(vec2 rel) {
    float s = ClearEvent.z;
    if (s <= 0.0) {
        return 0.0;
    }
    vec2 d = rel - ClearEvent.xy;
    float m = 0.0;
    if (ClearEvent.w < 1.5) {
        float ang = atan(d.y, d.x);
        float rough = 1.0 + 0.09 * sin(ang * 5.0 + 1.3) + 0.06 * sin(ang * 11.0 + 4.1) + 0.12 * (ca_cevNoise(d / 40.0) - 0.5);
        float r = ClearInfo.x * (0.25 + 0.75 * s) * rough;
        m = 1.0 - smoothstep(r - ClearInfo.x * 0.3, r, length(d));
    } else if (ClearEvent.w < 2.5) {
        m = smoothstep(0.0, 1.0, s * 1.3 - ca_cevNoise(d / 150.0 + 3.0) * 0.3);
    } else {
        float wob = 7.0 * (ca_cevNoise(vec2(d.x / 60.0, 1.7)) - 0.5) + 4.0 * (ca_cevNoise(vec2(d.x / 17.0, 5.3)) - 0.5);
        float hw = ClearInfo.y * (0.25 + 0.75 * s);
        m = 1.0 - smoothstep(hw - ClearInfo.y * 0.35, hw, abs(d.y + wob));
    }
    return m * clamp(s * 4.0, 0.0, 1.0);
}

float lum(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

float hash2(vec2 p) {
    p = fract(p * vec2(0.1031, 0.1030));
    p += dot(p, p.yx + 33.33);
    return fract((p.x + p.y) * p.x);
}

float vnoise(vec2 x) {
    vec2 i = floor(x);
    vec2 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash2(i), hash2(i + vec2(1.0, 0.0)), f.x), mix(hash2(i + vec2(0.0, 1.0)), hash2(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fbm(vec2 x) {
    return vnoise(x) * 0.55 + vnoise(x * 2.13 + 5.2) * 0.3 + vnoise(x * 4.41 + 1.7) * 0.15;
}

// Lo llena que esta la nube en rel (x, z respecto a la camara). layer 0: las del mapa; 1: las altas (solo ruido, grandes y finas)
float fill(vec2 rel, float layer) {
    vec2 w = rel + CamField.xz;
    if (layer < 0.5) {
        vec2 uv = (rel - MapInfo.xy) / MapInfo.z;
        float o = 1.2 * MapInfo.w / MapInfo.z;
        float r = (texture(Sampler0, uv + vec2(o, o)).r + texture(Sampler0, uv + vec2(-o, o)).r + texture(Sampler0, uv + vec2(o, -o)).r
                + texture(Sampler0, uv + vec2(-o, -o)).r) * 0.25;
        float n = fbm(w / 70.0 + vec2(Heights.w * 0.004, 0.0));
        return r * 1.6 + (n - 0.5) * 0.75;
    }
    float n = fbm(w / 260.0 + vec2(17.3, Heights.w * 0.002));
    // (estas altas no vienen del campo de nubes: en un evento, su umbral sube donde despeja y el borde retrocede)
    return (n - 0.6) * 2.2 - ca_clearMask(rel) * 3.0;
}

// Dibuja (o no) la capa: devuelve el color ya multiplicado por su opacidad, y en t la distancia
vec4 layerColor(vec3 dir, float layer, out float t) {
    t = -1.0;
    float h = mix(8.0, 110.0, layer);
    if (abs(dir.y) < 0.0001) {
        return vec4(0.0);
    }
    float tt = (h - Heights.x) / dir.y;
    if (tt <= 0.0) {
        return vec4(0.0);
    }
    vec2 p = (dir * tt).xz;
    float dist = length(p);
    if (dist > Fade.y) {
        return vec4(0.0);
    }
    float th = 0.35;
    float d = fill(p, layer);
    if (d < th) {
        return vec4(0.0);
    }
    t = tt;
    // El ancho del borde: unos bloques cerca, mas lejos (asi en pantalla se ve parecido)
    // (lo que mide un pixel de la imagen pequena a esa distancia: la imagen tiene unas 216 filas; el plano visto de canto se estira)
    float pixelW = tt * (2.0 * Proj.y / 216.0) / max(abs(dir.y), 0.18);
    float rimW = clamp(pixelW * 2.2, 2.0, 160.0);
    vec2 sun2 = SunDir.xz;
    if (length(sun2) < 0.05) {
        sun2 = vec2(0.7, 0.7);
    }
    sun2 = normalize(sun2);
    float toward = fill(p + sun2 * rimW * 1.6, layer);
    float side1 = fill(p + vec2(rimW, 0.0), layer);
    float side2 = fill(p - vec2(rimW, 0.0), layer);
    float side3 = fill(p + vec2(0.0, rimW), layer);
    float side4 = fill(p - vec2(0.0, rimW), layer);
    float edge = step(min(min(side1, side2), min(side3, side4)), th);
    float sunEdge = step(toward, th);

    // Los tonos: el cuerpo toma el color del cielo (lavanda al atardecer), el borde la luz del sol
    vec3 lit = LitColor;
    float skyLum = max(lum(SkyColor), 0.001);
    vec3 skyTint = SkyColor * (lum(mix(ShadeColor, lit, 0.55)) / skyLum);
    vec3 body = mix(mix(ShadeColor, lit, 0.55), skyTint, 0.45);
    vec3 deep = mix(body, ShadeColor, 0.35);
    vec3 rim = mix(lit, vec3(1.0), 0.12) * 1.08;
    vec3 soft = mix(body, rim, 0.5);
    vec3 color = body;
    if (d > th + 0.55 && layer < 0.5) {
        color = deep;
    }
    if (edge > 0.5) {
        color = soft;
    }
    if (sunEdge > 0.5) {
        color = rim;
    }
    // A contraluz, todo se enciende un poco
    float glow = pow(max(dot(dir, SunDir), 0.0), 8.0) * Fade.z;
    color += lit * glow * 0.6;

    color = mix(color, SkyColor, smoothstep(Fade.x * 0.4, Fade.y, dist) * 0.4);
    float alpha = (1.0 - smoothstep(mix(Fade.x, Fade.y, 0.6), Fade.y, dist)) * mix(0.95, 0.75, layer);
    // (el borde, algo mas opaco que el cuerpo)
    alpha = min(1.0, alpha * mix(0.92, 1.08, max(edge, sunEdge)));
    return vec4(color * alpha, alpha);
}

void main() {
    vec3 viewDir = vec3((texCoord * 2.0 - 1.0) * Proj.xy, -1.0);
    vec3 dir = normalize((InvView * vec4(viewDir, 0.0)).xyz);
    float t0;
    float t1;
    vec4 low = layerColor(dir, 0.0, t0);
    vec4 high = layerColor(dir, 1.0, t1);
    // La mas cercana delante
    vec4 nearC = low;
    vec4 farC = high;
    if (t1 >= 0.0 && (t0 < 0.0 || t1 < t0)) {
        nearC = high;
        farC = low;
    }
    vec4 c = nearC + farC * (1.0 - nearC.a);
    c *= 1.0 - Fade.w;
    fragColor = c;
}
