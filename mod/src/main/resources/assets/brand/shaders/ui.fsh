#version 330
#ifdef MODERN
#extension GL_ARB_separate_shader_objects : require
#define AT(n) layout(location = n)
#else
#define AT(n)
#endif

uniform sampler2D Sampler0;
layout(location = 0) out vec4 fragColor;

#ifdef BLUR
AT(0) in vec2 vUv;

#if BLUR == 3
layout(std140) uniform UiFrame { uvec4 UiBits; vec4 UiLens; };
const float MOST = 0.24;

float speck(vec2 p) { vec3 q = fract(p.xyx * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float mist(vec2 p) {
    vec2 i = floor(p), f = fract(p), u = f * f * (3.0 - 2.0 * f);
    return mix(mix(speck(i), speck(i + vec2(1, 0)), u.x), mix(speck(i + vec2(0, 1)), speck(i + 1.0), u.x), u.y);
}
float cloud(vec2 p) { return mist(p) * 0.55 + mist(p * 2.1 + 7.1) * 0.28 + mist(p * 4.3 + 3.7) * 0.17; }

void main() {
    float at = 1.0 - vUv.y, now = (UiBits.w & 4u) != 0u ? 0.0 : uintBitsToFloat(UiBits.x) * 0.012;
    vec2 p = vec2(vUv.x * float(UiBits.z & 16383u) / float((UiBits.z >> 14) & 16383u), at) * 2.6, slow = vec2(now, 0.0), w = vec2(cloud(p + slow), cloud(p + 5.2 - slow));
    vec2 q = p + 1.7 * (w - 0.5);
    float f = cloud(q * vec2(1.0, 1.7) + slow), r = 1.0 - abs(2.0 * cloud(q * vec2(1.7, 3.1) + 11.0) - 1.0);
    float lane = exp(-pow((at - 0.10 - 0.10 * sin(p.x * 0.9)) / 0.30, 2.0)) + 0.55 * exp(-pow((at - 1.02 + 0.12 * sin(p.x * 0.7 + 2.0)) / 0.22, 2.0));
    float haze = (smoothstep(0.38, 0.85, f) * 0.25 + pow(r, 7.0) * 0.11) * lane, violet = smoothstep(0.35, 0.7, w.y);
    haze = haze / MOST * pow(1.0 + pow(haze / MOST, 6.0), -1.0 / 6.0);
    fragColor = vec4(haze * (1.0 - violet), haze * violet, 0.0, 1.0);
}
#else

void main() {
    vec2 px = vec2(dFdx(vUv.x), dFdy(vUv.y));
#if BLUR == 0
    px *= 0.25;
    fragColor = 0.25 * (texture(Sampler0, vUv + px) + texture(Sampler0, vUv - px) + texture(Sampler0, vUv + vec2(px.x, -px.y)) + texture(Sampler0, vUv - vec2(px.x, -px.y)));
#else
    px *= BLUR == 1 ? vec2(1.0, 0.0) : vec2(0.0, 1.0);
    fragColor = 0.1974 * texture(Sampler0, vUv) + 0.2969 * (texture(Sampler0, vUv + 1.411 * px) + texture(Sampler0, vUv - 1.411 * px))
        + 0.0924 * (texture(Sampler0, vUv + 3.294 * px) + texture(Sampler0, vUv - 3.294 * px)) + 0.0120 * (texture(Sampler0, vUv + 5.176 * px) + texture(Sampler0, vUv - 5.176 * px));
#endif
}
#endif
#else
layout(std140) uniform UiFrame { uvec4 UiBits; vec4 UiLens; };
float seconds() { return uintBitsToFloat(UiBits.x); }
vec3 screen() { return vec3(float(UiBits.z & 16383u), float((UiBits.z >> 14) & 16383u), float(UiBits.z >> 28)); }
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler4;
uniform sampler2D Sampler3;
uniform sampler2D Sampler5;
AT(0) in vec2 vPixel;
AT(1) flat in vec4 vRect;
AT(2) flat in vec4 vFill0;
AT(3) flat in vec4 vFill1;
AT(4) flat in vec4 vEdge0;
AT(5) flat in vec4 vEdge1;
AT(6) flat in vec4 vClip;
AT(7) flat in uvec4 vBits;
AT(8) flat in vec2 vLight;

float bit(int at) { return float((vBits.w >> at) & 1u); }
vec2 upair(uint v) { return vec2(float(v & 65535u), float(v >> 16)); }
vec4 over(vec4 top, vec4 under) {
    float a = top.a + under.a * (1.0 - top.a);
    return vec4((top.rgb * top.a + under.rgb * under.a * (1.0 - top.a)) / max(a, 0.001), a);
}
float reveal() {
    float opening = float(UiBits.y & 65535u) / 8.0, closing = float(int(UiBits.y) >> 16) / 8.0;
    if ((UiBits.w & 2u) != 0u && (vBits.w & 7u) == 4u && bit(30) > 0.0) return 1.0;
    float seen = (UiBits.w & 1u) == 0u ? smoothstep(0.0, 120.0, opening) : bit(30) > 0.0 ? 1.0 : min(0.5 + opening / 160.0, 1.0), left = 1.0 - smoothstep(0.0, 100.0, abs(closing));
    return closing >= 0.0 ? min(seen, left) : max(seen, left);
}

float grain() { return (fract(52.9829189 * fract(dot(floor(vPixel / screen().z), vec2(0.06711056, 0.00583715)))) - 0.5) / 255.0; }

vec4 texel(vec2 p) {
    vec2 from = upair(vBits.x), to = upair(vBits.y), scale = (to - from) / vRect.zw;
    if (min(min(p.x, p.y), min(vRect.z - p.x, vRect.w - p.y)) < 0.0) return vec4(0.0);
    vec2 uv = from + p * scale - 0.5;
    if (bit(17) == 0.0) uv = floor(uv) + 0.5 + clamp((fract(uv) - 0.5) / scale + 0.5, 0.0, 1.0);
    uv = clamp(uv, from + 0.5, to - 0.5);
    if ((vBits.w & 7u) == 2u && bit(13) > 0.0) return textureLod(Sampler4, uv / vec2(textureSize(Sampler4, 0)), 0.0);
    if ((vBits.w & 7u) == 5u) return bit(16) > 0.0 ? textureLod(Sampler3, uv / vec2(textureSize(Sampler3, 0)), 0.0) : textureLod(Sampler2, uv / vec2(textureSize(Sampler2, 0)), 0.0);
    vec4 c = bit(8) == 0.0 ? textureLod(Sampler0, uv / vec2(textureSize(Sampler0, 0)), 0.0) : textureLod(Sampler1, uv / vec2(textureSize(Sampler1, 0)), 0.0);
    return bit(7) > 0.0 ? c.rrrr : c;
}

float inked(uint kind, vec2 p, float unit) {
    if (kind == 2u) return texel(p).a;
    ivec2 at = ivec2(floor(p / unit));
    if (min(at.x, at.y) < 0 || max(at.x, at.y) > 8) return 0.0;
    uint row = at.y < 3 ? vBits.x : at.y < 6 ? vBits.y : vBits.z;
    return float((row >> (at.y % 3 * 9 + at.x)) & 1u);
}

void main() {
    if (any(lessThan(vPixel, vClip.xy)) || any(greaterThan(vPixel, vClip.zw))) discard;
    uint kind = vBits.w & 7u;
    vec2 p = vPixel - vRect.xy, size = vRect.zw;
    float own = float((vBits.w >> 23) & 31u), unit = own > 0.0 ? own : screen().z;
    vec2 lo = floor(p / unit), hi = floor((size - p) / unit);
    float edge = min(min(lo.x, lo.y), min(hi.x, hi.y));
    vec4 color;
    vec2 mid = (lo + 0.5) * unit;
    if (kind == 2u) {
        color = texel(p) * mix(vFill0, vFill1, clamp(mid.x / size.x, 0.0, 1.0));
        if (vLight.y > 0.0 && bit(15) == 0.0) color = over(color, texel(p - vLight.y) * vec4(vFill0.rgb * vec3(0.03, 0.04, 0.09), vFill0.a));
    } else if (kind == 3u) {
        color = vec4(vFill0.rgb, vFill0.a * inked(kind, p, unit));
    } else if (kind == 5u) {
        if (bit(16) > 0.0) {
            color = texel(vec2(p.x, size.y - p.y));
            color = vec4(color.rgb / max(color.a, 0.001) * vFill0.rgb, color.a * vFill0.a);
        } else color = texel(p) * vFill0;
    } else if (kind == 6u) {
        vec2 from = vec2(bit(12) * size.x, 0.0), way = vec2(size.x * (1.0 - 2.0 * bit(12)), size.y);
        float far = max(length(way), 1.0), at = (floor(clamp(dot(p - from, way) / far, 0.0, far) / (4.0 * unit)) + 0.5) * 4.0 * unit;
        if (at > far || floor(p / unit) != floor((from + way / far * at) / unit)) discard;
        color = vFill0;
    } else if (edge < 0.0) {
        discard;
    } else if (kind == 4u) {
        vec3 behind = textureLod(Sampler2, gl_FragCoord.xy / screen().xy, 0.0).rgb;
        vec4 tint = mix(vFill0, vFill1, clamp(mid.y / max(size.y, 1.0), 0.0, 1.0));
        behind = mix(behind, dot(behind, vec3(0.3, 0.5, 0.2)) * vEdge0.rgb, vEdge0.a);
        color = vec4(mix(behind, tint.rgb, tint.a), 1.0);
        if (vEdge1.a > 0.0) {
            vec2 haze = textureLod(Sampler5, gl_FragCoord.xy / screen().xy, 0.0).rg * vEdge1.a;
            color.rgb += haze.x * vEdge1.rgb + haze.y * vec3(0.62, 0.36, 0.86) + grain();
        }
    } else {
        vec2 u = clamp(mid / max(size, vec2(1.0)), 0.0, 1.0);
        color = mix(vFill0, vFill1, bit(16) > 0.0 ? u.x : u.y);
        if (edge == 0.0) color = over(mix(vEdge0, vEdge1, u.x), color);
        if (bit(14) > 0.0) color.a *= sin(3.1415927 * mid.x / size.x);
        color.rgb += grain();
    }
    if (bit(15) > 0.0) {
        float near = 0.0;
        for (int i = 0; i < 9; i++) near = max(near, inked(kind, p + vec2(i % 3 - 1, i / 3 - 1) * vLight.y, unit));
        color = over(color, vec4(0.0, 0.0, 0.0, near * vFill0.a));
    }
    color.a *= vLight.x * reveal();
    if (color.a <= 0.0) discard;
    fragColor = color;
}
#endif
