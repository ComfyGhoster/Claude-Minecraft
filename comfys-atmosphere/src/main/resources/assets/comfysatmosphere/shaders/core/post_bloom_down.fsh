#version 150

// BLOOM, paso 2: se encoge a la mitad mezclando los vecinos (cada vez mas borroso)
uniform sampler2D Sampler0;
uniform vec2 TexelSize;     // un pixel de la imagen de origen

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 sum = texture(Sampler0, texCoord).rgb * 4.0;
    sum += texture(Sampler0, texCoord + TexelSize * vec2(-1.0, -1.0)).rgb;
    sum += texture(Sampler0, texCoord + TexelSize * vec2(1.0, -1.0)).rgb;
    sum += texture(Sampler0, texCoord + TexelSize * vec2(-1.0, 1.0)).rgb;
    sum += texture(Sampler0, texCoord + TexelSize * vec2(1.0, 1.0)).rgb;
    fragColor = vec4(sum / 8.0, 1.0);
}
