#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform vec4 Sprite;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec3 tint;
in vec2 at;
in float dist;

out vec4 fragColor;

void main() {
    // (al centro de cada pixel de textura: sin colarse en el dibujo de al lado)
    vec2 uv = (floor(vec2(at.x, 1.0 - fract(at.y)) * 16.0 * 0.9999) + 0.5) / 16.0;
    vec4 water = textureLod(Sampler0, mix(Sprite.xy, Sprite.zw, uv), 0.0);
    fragColor = linear_fog(vec4(water.rgb * tint, 0.9), dist, FogStart, FogEnd, FogColor);
}
