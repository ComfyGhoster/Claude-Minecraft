#version 150

// Comfy's Atmosphere: de cada bloque que brilla, solo sus pixeles luminosos (la llama de la antorcha, no el palo). En el color del
// vertice: en el rojo, desde que claridad brillan; en el alfa, la fuerza. Sin operadores ternarios (Veil, de Sable, los rompe)
uniform sampler2D Sampler0;
uniform vec4 Glow;      // x: fuerza general (la de las opciones)

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 tex = texture(Sampler0, texCoord);
    if (tex.a < 0.1) {
        discard;
    }
    float bright = max(tex.r, max(tex.g, tex.b));
    float threshold = vertexColor.r;
    float mask = smoothstep(threshold, min(threshold + 0.35, 1.0), bright);
    fragColor = vec4(tex.rgb * mask * vertexColor.a * Glow.x, 1.0);
}
