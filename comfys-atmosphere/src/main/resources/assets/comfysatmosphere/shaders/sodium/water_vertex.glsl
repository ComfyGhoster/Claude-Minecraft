// ---- Comfy's Atmosphere: la MAREJADA, la superficie del agua sube y baja despacio (ver water/Water.java) ----
// (ASCII puro y sin el operador ternario, igual que el resto de trozos)
uniform vec4 ca_WaterStill;   // donde esta la textura del agua quieta en el atlas (u0, v0, u1, v1)
uniform vec4 ca_WaterFlow;    // ... y la del agua que corre
uniform vec4 ca_WaterCam;     // xyz: la camara en el mundo (x y z dan la vuelta cada 1024 bloques)
uniform vec4 ca_Waves;        // x: fuerza de las olas, y: viento (0 a 1.5), zw: hacia donde sopla (x, z)
uniform vec4 ca_WavesInfo;    // x: lluvia, y: altura de la marejada en bloques (0 = apagada), z: 1 = hay profundidad, w: tiempo (s)
uniform vec4 ca_WavesAtlas;   // xy: 1 / ancho y 1 / alto del atlas de los bloques, z: 1 = estilo pixel

// Cuanto sube (o baja) este vertice. Solo se mueven los vertices de la SUPERFICIE del agua (los que no estan justo en el borde de un
// bloque): los de abajo de las caras de los lados se quedan quietos, asi no se abren huecos. La subida depende solo de la posicion en
// el mundo: los bloques de agua vecinos comparten esquinas y se mueven igual (sin grietas)
float ca_waterSwell(vec3 pos) {
    if (ca_WavesInfo.y <= 0.0) {
        return 0.0;
    }
    // Un poco hacia dentro del sprite (el "bias" de Sodium apunta hacia FUERA), para no confundirlo con la textura de al lado
    vec2 uv = _vert_tex_diffuse_coord - _vert_tex_diffuse_coord_bias * ca_WavesAtlas.xy * 0.5;
    float still = step(ca_WaterStill.x, uv.x) * step(uv.x, ca_WaterStill.z) * step(ca_WaterStill.y, uv.y) * step(uv.y, ca_WaterStill.w);
    float flow = step(ca_WaterFlow.x, uv.x) * step(uv.x, ca_WaterFlow.z) * step(ca_WaterFlow.y, uv.y) * step(uv.y, ca_WaterFlow.w);
    if (still + flow < 0.5) {
        return 0.0;
    }
    vec3 world = pos + ca_WaterCam.xyz;
    float fy = fract(world.y);
    if (fy < 0.02 || fy > 0.98) {
        return 0.0;
    }
    vec2 d1 = ca_Waves.zw;
    vec2 d2 = vec2(d1.x * 0.8 - d1.y * 0.6, d1.x * 0.6 + d1.y * 0.8);
    // Velocidad de la marejada: al 45 % (el usuario la veia demasiado rapida)
    float t = ca_WavesInfo.w * 0.45;
    // Dos ondas largas (de ~11 y ~7 bloques) que avanzan con el viento
    float s = sin(dot(world.xz, d1) * 0.55 - t * 1.1) * 0.6 + sin(dot(world.xz, d2) * 0.9 - t * 1.5 + 2.0) * 0.4;
    // (el agua que corre, la mitad)
    float lift = s * ca_WavesInfo.y * (1.0 - 0.5 * flow);
    // Estilo pixel: sube y baja a escalones de medio pixel de textura (1/32 de bloque)
    if (ca_WavesAtlas.z > 0.5) {
        lift = floor(lift * 32.0 + 0.5) / 32.0;
    }
    return lift;
}
