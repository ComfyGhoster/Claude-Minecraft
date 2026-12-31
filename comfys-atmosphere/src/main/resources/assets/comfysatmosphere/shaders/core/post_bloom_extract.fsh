#version 150

// BLOOM, paso 1: de la imagen del mundo (a la mitad de tamano) solo se queda lo MUY brillante (el cielo junto al sol, la nieve al
// sol...), con una entrada suave para que no haga escalones. Y se le suma la imagen del brillo de las fuentes de luz (antorchas,
// faroles...), que ya viene solo con lo que brilla
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec2 TexelSize;     // un pixel de la imagen de origen
uniform vec4 Bloom;         // x: desde que brillo, y: suavidad de la entrada
uniform vec4 Glow;          // x: cuanto se suma del brillo de las fuentes de luz

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 a = texCoord + TexelSize * vec2(-0.5, -0.5);
    vec2 b = texCoord + TexelSize * vec2(0.5, -0.5);
    vec2 c2 = texCoord + TexelSize * vec2(-0.5, 0.5);
    vec2 d = texCoord + TexelSize * vec2(0.5, 0.5);
    vec3 c = (texture(Sampler0, a).rgb + texture(Sampler0, b).rgb + texture(Sampler0, c2).rgb + texture(Sampler0, d).rgb) * 0.25;
    float bright = max(c.r, max(c.g, c.b));
    float soft = clamp(bright - Bloom.x + Bloom.y, 0.0, 2.0 * Bloom.y);
    soft = soft * soft / (4.0 * Bloom.y + 1.0e-4);
    float keep = max(soft, bright - Bloom.x) / max(bright, 1.0e-4);
    vec3 glow = (texture(Sampler1, a).rgb + texture(Sampler1, b).rgb + texture(Sampler1, c2).rgb + texture(Sampler1, d).rgb) * 0.25;
    fragColor = vec4(c * keep + glow * Glow.x, 1.0);
}
