// ---- Comfy's Atmosphere: la MAREJADA, la superficie del agua sube y baja despacio (ver water/Water.java) ----
// (ASCII puro y sin el operador ternario, igual que el resto de trozos)
uniform vec4 ca_WaterStill;   // donde esta la textura del agua quieta en el atlas (u0, v0, u1, v1)
uniform vec4 ca_WaterFlow;    // ... y la del agua que corre
uniform vec4 ca_WaterCam;     // xyz: la camara en el mundo (x y z dan la vuelta cada 1024 bloques)
uniform vec4 ca_Waves;        // x: fuerza de las olas, y: viento (0 a 1.5), zw: hacia donde sopla (x, z)
uniform vec4 ca_WavesInfo;    // x: lluvia, y: altura de la marejada en bloques (0 = apagada), z: 1 = hay profundidad, w: tiempo (s)
uniform vec4 ca_WavesTurn;    // xy: el rumbo al que estan cambiando, z: cuanto han cambiado ya (0 a 1)
uniform vec4 ca_WavesRun;     // x: lo que han avanzado las olas (se suma segun el viento), yz: lo que ha avanzado el aire
uniform vec4 ca_WavesAtlas;   // xy: 1 / ancho y 1 / alto del atlas de los bloques, z: 1 = estilo pixel (en bloques)

// Cuanto sube (o baja) este vertice. Solo se mueven los vertices de la SUPERFICIE del agua (los que no estan justo en el borde de un
// bloque): los de abajo de las caras de los lados se quedan quietos, asi no se abren huecos. La subida depende solo de la posicion en
// el mundo: los bloques de agua vecinos comparten esquinas y se mueven igual (sin grietas)
float ca_waterSwell(vec3 pos) {
    if (ca_SwellInfo.x <= 0.0 && ca_ShoreAt.z < 1.5) {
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
    // (solo el agua a la altura del mar: un lago en la montana no se mueve)
    if (abs(pos.y - ca_SwellInfo.y - 0.5) > 0.6) {
        return 0.0;
    }
    // (las esquinas de los cuadros de agua caen siempre en la rejilla de los pixeles: se llevan a ella justo. Cada trozo de mundo suma su posicion por su lado y el
    // ultimo decimal no salia igual: dos cuadros vecinos subian distinto y entre ellos quedaba una rendija)
    // Estilo pixel: en BLOQUES, cada cuadro sube entero, a la altura de su centro (hacia el que miran las esquinas de su textura). Las caras de los lados las
    // pone SwellSides. (El agua que corre tiene la textura girada: esa, como en el realista)
    if (ca_WavesAtlas.z > 0.5 && still > 0.5) {
        vec2 middle = pos.xz - sign(_vert_tex_diffuse_coord_bias) * 0.5;
        return ca_swellBlock(middle, ca_Waves.zw, ca_WavesTurn.xyz);
    }
    vec2 at = floor((pos.xz + ca_SwellInfo.zw) * 16.0 + 0.5) / 16.0;
    float s = ca_swell(at, at - ca_SwellInfo.zw, ca_Waves.zw, ca_WavesTurn.xyz).x;
    // (el agua que corre, la mitad)
    return s * (1.0 - 0.5 * flow);
}
