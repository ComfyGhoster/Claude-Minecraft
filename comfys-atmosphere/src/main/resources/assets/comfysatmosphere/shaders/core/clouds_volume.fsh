#version 150

// Comfy's Atmosphere: las nubes REALISTAS (de volumen). Para cada pixel (a media resolucion) se recorre el rayo dentro de la capa de las
// nubes. En cada punto:
//  - la FORMA: el mapa de nubes (suavizado y con su contorno roto por un ruido grande, para que no salgan las casillas de 8 bloques) dice
//    donde hay nube, a que altura empieza y lo alta que puede llegar. Cada nube es una CUPULA (base plana, cima redonda y mas alta en el
//    centro: nada de piramides) y un ruido 3D de varias capas la abomba como una coliflor y deshilacha sus bordes
//  - la LUZ: cuanta nube hay entre ese punto y el sol (cuatro pasos hacia el sol, sin detalle), con la luz que se cuela por dispersion
//    multiple (las nubes gruesas no se quedan negras), mas brillo a contraluz y la luz del cielo, mas oscura en la base
//  - se suma su color a lo ya visto, tapado por lo que hay delante
// Los pasos son cortos cerca y largos lejos, y por el aire vacio se avanza a saltos (solo se mira el mapa): asi caben pasos finos donde
// hay nube sin que cueste mas. El rayo se para en lo que haya en el mundo. Sale el color ya multiplicado por su opacidad. Sin ternarios
uniform sampler2D Sampler0;   // el mapa de nubes (r: grosor, g: altura de la base, b: altura de la cima)
uniform sampler2D Sampler1;   // la profundidad del mundo
uniform vec4 Proj;
uniform mat4 InvView;
uniform vec4 MapInfo;         // xy: esquina del mapa respecto a la camara; z: lo que mide; w: bloques por pixel del mapa
uniform vec4 Heights;         // x: la camara respecto a la base de las nubes; y, z: el rango de alturas del mapa; w: tiempo (s)
uniform vec3 CamField;        // la camara en el campo de nubes (x y z dan la vuelta cada 4096 bloques)
uniform vec3 SunDir;
uniform vec3 LitColor;
uniform vec3 ShadeColor;
uniform vec3 SkyColor;
uniform vec4 Fade;
uniform vec4 Steps;           // x: pasos del rayo (calidad), y: velocidad del viento (bloques por segundo)

in vec2 texCoord;

out vec4 fragColor;

float hash3(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float vnoise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(hash3(i), hash3(i + vec3(1.0, 0.0, 0.0)), f.x);
    float b = mix(hash3(i + vec3(0.0, 1.0, 0.0)), hash3(i + vec3(1.0, 1.0, 0.0)), f.x);
    float c = mix(hash3(i + vec3(0.0, 0.0, 1.0)), hash3(i + vec3(1.0, 0.0, 1.0)), f.x);
    float d = mix(hash3(i + vec3(0.0, 1.0, 1.0)), hash3(i + vec3(1.0, 1.0, 1.0)), f.x);
    return mix(mix(a, b, f.y), mix(c, d, f.y), f.z);
}

// Altura (0 base, 1 cima de la cupula) del ultimo punto con nube (para la luz del cielo)
float ca_h = 0.0;

// La FORMA en p (respecto a la camara), sin el detalle 3D: 0 fuera, 1 dentro de lleno
float shape(vec3 p) {
    vec2 uv = (p.xz - MapInfo.xy) / MapInfo.z;
    float o = MapInfo.w / MapInfo.z;
    // Nueve muestras en un cuadrado de 1,3 casillas, con pesos de campana (centro 4, lados 2, esquinas 1): una casilla sola sale
    // REDONDA (con cinco en cruz salia un rombo, y desde abajo las nubes se veian en pico)
    vec3 acc = vec3(0.0);
    vec2 gbAcc = vec2(0.0);
    float wr = 0.0;
    for (int yy = -1; yy <= 1; yy++) {
        for (int xx = -1; xx <= 1; xx++) {
            float wk = (2.0 - abs(float(xx))) * (2.0 - abs(float(yy)));
            vec3 mk = texture(Sampler0, uv + vec2(float(xx), float(yy)) * o * 1.3).rgb;
            acc.x += mk.r * wk;
            gbAcc += mk.gb * mk.r * wk;
            wr += mk.r * wk;
        }
    }
    float r = acc.x / 16.0;
    if (r < 0.02) {
        return 0.0;
    }
    vec2 gb = gbAcc / max(wr, 0.0001);
    float b = gb.x * Heights.z - Heights.y - Heights.x;
    float top = gb.y * Heights.z - Heights.y - Heights.x;
    float th = max(top - b, 6.0);
    // El contorno, roto por un ruido grande (nada de bordes rectos de casilla)
    vec3 wp = p + CamField;
    float edge = vnoise(vec3(wp.xz * 0.016, Heights.w * 0.004)) * 0.55 + vnoise(vec3(wp.xz * 0.045, 3.7)) * 0.3
            + vnoise(vec3(wp.xz * 0.11, 9.1)) * 0.15;
    float cov = smoothstep(0.12, 0.7, r + (edge - 0.5) * 0.55);
    if (cov <= 0.0) {
        return 0.0;
    }
    // La cupula: en el centro de la nube llega hasta arriba; hacia el borde, cada vez mas baja (redonda, como una raiz)
    float dome = sqrt(cov);
    float h = (p.y - b) / (th * 1.15);
    ca_h = clamp(h / max(dome, 0.05), 0.0, 1.0);
    return smoothstep(-0.06, 0.2, h) * smoothstep(0.0, 0.22, dome - h) * cov;
}

// Version barata (una sola muestra del mapa, sin ruido) para los pasos hacia el sol: solo hace falta saber cuanta nube hay
float shapeCheap(vec3 p) {
    vec3 m = texture(Sampler0, (p.xz - MapInfo.xy) / MapInfo.z).rgb;
    if (m.r < 0.05) {
        return 0.0;
    }
    float b = m.g * Heights.z - Heights.y - Heights.x;
    float th = max(m.b * Heights.z - Heights.y - Heights.x - b, 6.0);
    float h = (p.y - b) / (th * 1.15);
    return smoothstep(-0.06, 0.2, h) * smoothstep(0.0, 0.22, sqrt(m.r) - h) * m.r;
}

// Con el detalle 3D: la nube se abomba (mas en la cima) y se deshilacha en los bordes
// (s = la forma en p, ya calculada; ca_h es la de ese mismo punto)
float density(vec3 p, float s) {
    float hh = ca_h;
    vec3 q = (p + CamField) * 0.034 + vec3(0.0, Heights.w * 0.012, Heights.w * 0.006);
    float n = vnoise(q) * 0.55 + vnoise(q * 2.6 + 5.3) * 0.3 + vnoise(q * 6.1 + 1.7) * 0.15;
    float d = s * 1.6 - (1.0 - n) * (0.45 + 0.5 * hh);
    return clamp(d, 0.0, 1.0);
}

float phaseHG(float c, float g) {
    float g2 = g * g;
    return (1.0 - g2) / pow(1.0 + g2 - 2.0 * g * c, 1.5);
}

void main() {
    vec3 viewDir = vec3((texCoord * 2.0 - 1.0) * Proj.xy, -1.0);
    float lenV = length(viewDir);
    vec3 dir = normalize((InvView * vec4(viewDir, 0.0)).xyz);
    float camH = Heights.x;

    // El tramo del rayo dentro de la capa de las nubes (de 10 bajo la base a 215 sobre ella)
    float lo = -10.0 - camH;
    float hi = 215.0 - camH;
    float t0 = 0.0;
    float t1 = 0.0;
    if (abs(dir.y) > 0.0001) {
        float ta = lo / dir.y;
        float tb = hi / dir.y;
        t0 = max(min(ta, tb), 0.0);
        t1 = max(ta, tb);
    } else {
        if (lo < 0.0 && hi > 0.0) {
            t1 = 100000.0;
        }
    }
    // ... hasta donde se dibujan las nubes, y hasta lo que haya en el mundo
    t1 = min(t1, Fade.y / max(length(dir.xz), 0.05));
    float raw = texture(Sampler1, texCoord).r;
    if (raw < 0.99999) {
        float scene = Proj.w / (raw * 2.0 - 1.0 + Proj.z) * lenV;
        t1 = min(t1, scene);
    }
    t1 = min(t1, t0 + 3000.0);
    if (t1 <= t0) {
        fragColor = vec4(0.0);
        return;
    }

    // Paso base: corto cerca, largo lejos; la calidad (Steps.x, 32 por defecto) lo acorta o lo alarga
    float quality = 32.0 / max(Steps.x, 8.0);
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float cosA = dot(dir, SunDir);
    float phase = phaseHG(cosA, 0.65) * 0.6 + phaseHG(cosA, -0.25) * 0.4;
    float trans = 1.0;
    vec3 col = vec3(0.0);
    float t = t0;
    float first = 1.0;
    for (int i = 0; i < 200; i++) {
        float dt = clamp(1.5 + t * 0.012, 1.5, 36.0) * quality;
        // (el primer paso empieza desplazado una fraccion distinta en cada pixel: un granulado fino en vez de rayas)
        float tt = t + dt * jitter * first;
        first = 0.0;
        if (tt >= t1) {
            break;
        }
        vec3 p = dir * tt;
        float s = shape(p);
        if (s <= 0.0) {
            // Aire: se salta deprisa
            t = tt + dt * 1.8;
            continue;
        }
        float d = density(p, s);
        float hh = ca_h;
        t = tt + dt;
        if (d <= 0.003) {
            continue;
        }
        // La luz del sol que llega (cuanta nube hay hacia el sol)
        float od = shapeCheap(p + SunDir * 5.0) * 5.0 + shapeCheap(p + SunDir * 14.0) * 9.0 + shapeCheap(p + SunDir * 32.0) * 18.0
                + shapeCheap(p + SunDir * 70.0) * 38.0;
        float sunT = exp(-od * 0.05);
        // (dispersion multiple: algo de luz siempre atraviesa; asi el interior es gris claro y no negro)
        float light = sunT + exp(-od * 0.012) * 0.28 * (1.0 - sunT);
        float powder = 1.0 - exp(-d * 7.0);
        vec3 sunLight = LitColor * light * (0.45 + phase * 1.05) * mix(0.55, 1.0, powder);
        // La luz del cielo: azulada arriba, mas apagada en la base
        vec3 amb = mix(ShadeColor * 0.85 + SkyColor * 0.15, SkyColor * 0.55 + LitColor * 0.45, smoothstep(0.0, 1.0, hh));
        vec3 c = sunLight + amb * (0.45 + 0.35 * hh);
        // La neblina de la distancia (lo lejano se funde con el cielo)
        c = mix(c, SkyColor, smoothstep(Fade.x * 0.25, Fade.y, length(p.xz)) * 0.6);
        float alpha = 1.0 - exp(-d * 0.12 * dt);
        col += trans * alpha * c;
        trans *= 1.0 - alpha;
        if (trans < 0.015) {
            break;
        }
    }
    float coverage = 1.0 - trans;
    // El borde lejano se desvanece, y dentro de una nube (Fade.w) se aclara (la niebla de dentro ya lo cubre)
    float far = 1.0 - smoothstep(mix(Fade.x, Fade.y, 0.7), Fade.y, length((dir * t0).xz));
    float k = far * (1.0 - Fade.w * 0.5);
    fragColor = vec4(col * k, coverage * k);
}
