// ---- Comfy's Atmosphere: EL OLEAJE, la misma cuenta que water/Swell.java (si se cambia una, cambiar la otra). Va en el vertex y en el fragment ----
// (ASCII puro y sin el operador ternario, igual que el resto de trozos)
uniform sampler2D ca_WaterMap; // rg: la corriente (0.5 = quieta), b: cuanto le llega el viento (mar 1, rio, lago, pantano), a: el sitio que hay para el oleaje
uniform vec4 ca_WaterMapAt;    // xy: la camara respecto a la esquina del mapa (bloques), z: 1 / lo que mide, w: hasta donde llega el oleaje (bloques)
uniform vec4 ca_SwellInfo;     // x: altura (bloques, 0 = apagado), y: el fondo del bloque de la superficie respecto a la camara, zw: la camara respecto a la esquina
uniform vec4 ca_SwellA;        // por donde va cada tren de olas en la esquina del mapa (y w: las tandas)
uniform vec4 ca_SwellB;        // ... con el rumbo al que esta cambiando
uniform sampler2D ca_ShoreMap; // estilo realista: lo que levantan el agua las OLAS DE CHOQUE en cada esquina de bloque (ShoreWaves)
uniform vec4 ca_ShoreAt;       // xy: la camara respecto a la esquina de ese mapa, z: cuantos puntos tiene de lado (0 = no hay), w: 1 = oleaje en bloques (estilo pixel)

// Altura (x) y cuesta (yz) de los tres trenes que van hacia d
vec3 ca_swellTrain(vec2 p, vec2 d, vec4 at) {
    vec2 d1 = vec2(d.x * 0.968912 - d.y * 0.247404, d.x * 0.247404 + d.y * 0.968912) * 0.285;
    vec2 d2 = vec2(d.x * 0.877583 + d.y * 0.479426, d.y * 0.877583 - d.x * 0.479426) * 0.46;
    vec2 d3 = vec2(d.x * 0.621610 - d.y * 0.783327, d.x * 0.783327 + d.y * 0.621610) * 0.85;
    vec3 a = vec3(dot(p, d1), dot(p, d2), dot(p, d3)) + at.xyz;
    vec3 s = sin(a);
    vec3 share = vec3(0.5, 0.32, 0.18);
    float h = dot(share, s + 0.25 * s * s - 0.125);
    vec3 g = share * cos(a) * (1.0 + 0.5 * s);
    return vec3(h, d1 * g.x + d2 * g.y + d3 * g.z) * (0.8 + 0.2 * sin(dot(p, d) * 0.05 + at.w));
}

// Las olas de choque en ese punto: altura y cuesta
vec3 ca_shoreSwell(vec2 rel) {
    vec2 p = rel + ca_ShoreAt.xy;
    if (ca_ShoreAt.z < 1.5 || min(p.x, p.y) < 0.0 || max(p.x, p.y) >= ca_ShoreAt.z - 1.0) {
        return vec3(0.0);
    }
    ivec2 i = ivec2(floor(p));
    vec2 f = fract(p);
    ivec2 last = ivec2(int(ca_ShoreAt.z) - 1);
    float a = texelFetch(ca_ShoreMap, i, 0).r;
    float b = texelFetch(ca_ShoreMap, min(i + ivec2(1, 0), last), 0).r;
    float c = texelFetch(ca_ShoreMap, min(i + ivec2(0, 1), last), 0).r;
    float d = texelFetch(ca_ShoreMap, min(i + ivec2(1, 1), last), 0).r;
    return vec3(mix(mix(a, b, f.x), mix(c, d, f.x), f.y), mix(b - a, d - c, f.y), mix(c - a, d - b, f.x));
}

// p: posicion respecto a la esquina del mapa; rel: respecto a la camara
vec3 ca_swell(vec2 p, vec2 rel, vec2 from, vec3 turn) {
    vec3 w = ca_swellTrain(p, from, ca_SwellA);
    if (turn.z > 0.0) {
        w = mix(w, ca_swellTrain(p, turn.xy, ca_SwellB), turn.z);
    }
    float room = textureLod(ca_WaterMap, p * ca_WaterMapAt.z, 0.0).a * (1.0 - smoothstep(ca_WaterMapAt.w * 0.76, ca_WaterMapAt.w, length(rel)));
    return w * ca_SwellInfo.x * room + ca_shoreSwell(rel);
}

// Estilo pixel: lo que sube el cuadro de agua ENTERO que tiene ese centro (respecto a la camara), en pixeles de textura
float ca_swellBlock(vec2 middle, vec2 from, vec3 turn) {
    vec2 p = floor((middle + ca_SwellInfo.zw) * 2.0 + 0.5) / 2.0;
    return floor(ca_swell(p, middle, from, turn).x * 16.0 + 0.5) / 16.0;
}
