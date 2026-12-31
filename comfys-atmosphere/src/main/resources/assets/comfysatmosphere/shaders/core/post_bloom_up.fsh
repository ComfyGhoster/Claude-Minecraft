#version 150

// BLOOM, paso 3: se vuelve a agrandar, suave, y se suma al nivel de encima
uniform sampler2D Sampler0;
uniform vec2 TexelSize;     // un pixel de la imagen de origen (la pequena)

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 h = TexelSize;
    vec3 sum = texture(Sampler0, texCoord + vec2(-2.0 * h.x, 0.0)).rgb;
    sum += texture(Sampler0, texCoord + vec2(2.0 * h.x, 0.0)).rgb;
    sum += texture(Sampler0, texCoord + vec2(0.0, -2.0 * h.y)).rgb;
    sum += texture(Sampler0, texCoord + vec2(0.0, 2.0 * h.y)).rgb;
    sum += texture(Sampler0, texCoord + vec2(-h.x, -h.y)).rgb * 2.0;
    sum += texture(Sampler0, texCoord + vec2(h.x, -h.y)).rgb * 2.0;
    sum += texture(Sampler0, texCoord + vec2(-h.x, h.y)).rgb * 2.0;
    sum += texture(Sampler0, texCoord + vec2(h.x, h.y)).rgb * 2.0;
    fragColor = vec4(sum / 12.0, 1.0);
}
