#version 330
in vec2 vUv;
uniform vec2 Size;
uniform int Bright;
uniform sampler2D Sampler0;
layout(location = 0) out vec4 fragColor;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p), u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + 1.0), u.x), u.y);
}

void main() {
    vec2 p = floor(vUv * vec2(Size.x / Size.y, 1.0) * 180.0);
    float hill = 70.0 + 26.0 * noise(vec2(floor(p.x / 6.0) * 0.12, 3.0)) + 18.0 * noise(vec2(floor(p.x / 6.0) * 0.4, 9.0)), grain = hash(p) - 0.5;
    vec3 color;
    if (Bright == 1) {
        float cloud = smoothstep(0.52, 0.7, noise(floor(p / 5.0) * vec2(0.09, 0.3)));
        color = p.y > hill ? mix(mix(vec3(0.72, 0.85, 0.98), vec3(0.33, 0.58, 0.93), vUv.y), vec3(1.0), cloud) : vec3(0.93, 0.96, 1.0) + grain * 0.07;
    } else {
        color = p.y > hill ? vec3(0.05, 0.05, 0.07) + grain * 0.03 : vec3(0.13, 0.12, 0.14) + grain * 0.06;
        if (p.y < 26.0 && noise(floor(p / 9.0) * 0.5) > 0.45) color = mix(vec3(0.85, 0.28, 0.05), vec3(1.0, 0.72, 0.2), hash(floor(p / 3.0)));
    }
    fragColor = vec4(color, 1.0);
}
