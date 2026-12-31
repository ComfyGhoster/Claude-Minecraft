// ---- Comfy's Atmosphere: las PLANTAS QUE SE MECEN con el viento y se apartan al tocarlas (ver wind/WindShader.java) ----
// (ASCII puro y sin el operador ternario, igual que el resto de trozos)
uniform sampler2D ca_WindMask;   // por cada trozo del atlas: 0 nada, 1 planta anclada, 2 mitad de arriba, 3 hojas, 4 lianas y canas
uniform vec4 ca_Wind;            // xy: hacia donde sopla (x, z), z: fuerza, w: tiempo en segundos
uniform vec4 ca_WindCam;         // xyz: la camara en el mundo (x y z dan la vuelta cada 4096 bloques), w: cuanto se mueven (0 = nada)
uniform vec4 ca_WindAtlas;       // zw: 1 / ancho y 1 / alto del atlas de los bloques
uniform vec4 ca_Push[16];        // los que empujan: xyz respecto a la camara, w: radio
uniform vec4 ca_PushF[16];       // x: fuerza, y: hace cuanto se fue (s; 0 = sigue ahi)
uniform vec4 ca_PushInfo;        // x: cuantos hay, y: 1 = la interaccion esta encendida

float ca_wHash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float ca_wNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = ca_wHash(i);
    float b = ca_wHash(i + vec2(1.0, 0.0));
    float c = ca_wHash(i + vec2(0.0, 1.0));
    float d = ca_wHash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

// Cuanto se desplaza este vertice (pos: respecto a la camara, en bloques)
vec3 ca_windOffset(vec3 pos) {
    if (ca_WindCam.w <= 0.0) {
        return vec3(0.0);
    }
    // El trozo del atlas de este vertice: un poco hacia dentro del sprite (el "bias" de Sodium apunta hacia FUERA del sprite: se resta)
    vec2 uv = _vert_tex_diffuse_coord - _vert_tex_diffuse_coord_bias * ca_WindAtlas.zw * 0.5;
    float m = textureLod(ca_WindMask, uv, 0.0).r;
    // (solo pruebas: z = 1 trata todo como planta, para ver si el desplazamiento funciona)
    // (pruebas: z = 1 mueve solo lo que la mascara marca, exagerado; z = 2 todo)
    m = max(m, step(1.5, ca_PushInfo.z) * 0.25);
    if (m < 0.1) {
        return vec3(0.0);
    }
    float kind = floor(m * 4.0 + 0.5);
    float isLower = 1.0 - step(0.5, abs(kind - 1.0));
    float isUpper = 1.0 - step(0.5, abs(kind - 2.0));
    float isLeaf = 1.0 - step(0.5, abs(kind - 3.0));
    float isVine = 1.0 - step(0.5, abs(kind - 4.0));
    // Vertice de arriba de la textura (su bias apunta hacia arriba, fuera del sprite: negativo en v)
    float top = 1.0 - step(0.0, _vert_tex_diffuse_coord_bias.y);
    // Cuanto se mueve por su altura: planta anclada, solo lo de arriba; mitad de arriba, abajo como el tope de la de abajo y arriba el doble
    float h = isLower * top + isUpper * (1.0 + top);

    vec3 world = pos + ca_WindCam.xyz;
    vec2 dir = ca_Wind.xy;
    float str = ca_Wind.z;
    float t = ca_Wind.w;
    // Toda la planta se mueve junta: se usa el centro de su bloque
    vec2 col = floor(world.xz) + 0.5;
    // Las rafagas: manchas que avanzan en la direccion del viento (olas en la hierba)
    float gust = ca_wNoise(vec2(dot(col, vec2(-dir.y, dir.x)) * 0.05, dot(col, dir) * 0.083 - t * (0.6 + str)));
    float flutter = sin(t * (2.2 + str * 2.5) + dot(col, vec2(1.7, 2.3)));
    float sway = str * (0.3 + 1.1 * gust) + flutter * 0.12 * (0.3 + str);
    vec2 plant = dir * sway * 0.17 * h;
    vec3 off = vec3(plant.x, -0.04 * abs(sway) * h, plant.y) * (isLower + isUpper);

    // Hojas y lianas: un temblor leve que depende solo de la posicion (los bloques vecinos se mueven igual: sin grietas)
    float lw = sin(t * 1.9 + world.x * 0.9 + world.y * 0.7) + sin(t * 2.7 + world.z * 1.3 + world.y * 0.4);
    vec3 leaf = vec3(dir.x * (0.6 + lw * 0.5), lw * 0.35, dir.y * (0.6 + lw * 0.5)) * (0.012 + 0.03 * str * (0.4 + gust));
    off += leaf * (isLeaf + isVine * 0.8);

    vec3 touch = vec3(0.0);
    // Lo que la toca: se aparta desde cada entidad y, cuando se ha ido, vuelve con REBOTE (muelle subamortiguado)
    if (ca_PushInfo.y > 0.5 && h > 0.0) {
        for (int i = 0; i < 16; i++) {
            if (float(i) >= ca_PushInfo.x) {
                break;
            }
            vec3 d = pos - ca_Push[i].xyz;
            float dist = length(d.xz);
            float w = clamp(1.0 - dist / ca_Push[i].w, 0.0, 1.0) * (1.0 - smoothstep(0.6, 2.2, abs(d.y + 0.2)));
            float age = ca_PushF[i].y;
            // 1 mientras esta encima; al irse: se pasa al otro lado y oscila 2-3 veces (exp * cos), en ~1 s
            float spring = mix(1.0, exp(-age * 3.2) * cos(age * 13.0), step(0.001, age));
            vec2 away = d.xz / max(dist, 0.05);
            float push = w * ca_PushF[i].x * spring;
            touch.xz += away * push * 0.42 * h;
            touch.y -= abs(push) * 0.14 * h;
        }
    }
    // (la fuerza de la opcion solo escala el viento; el empuje al tocarlas va aparte)
    return (off * ca_WindCam.w + touch) * (1.0 + step(0.5, ca_PushInfo.z) * 6.0);
}
