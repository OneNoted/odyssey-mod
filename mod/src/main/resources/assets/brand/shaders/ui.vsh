#version 330
#ifdef MODERN
#extension GL_ARB_separate_shader_objects : require
#define AT(n) layout(location = n)
#define INSTANCE gl_InstanceIndex
#define VERTEX gl_VertexIndex
#else
#define AT(n)
#define INSTANCE gl_InstanceID
#define VERTEX gl_VertexID
#endif

#ifdef BLUR
AT(0) out vec2 vUv;

void main() {
    vUv = vec2((VERTEX << 1) & 2, VERTEX & 2);
    gl_Position = vec4(vUv * 2.0 - 1.0, 0.0, 1.0);
}
#else
layout(std140) uniform UiFrame { uvec4 UiBits; vec4 UiLens; };
float seconds() { return uintBitsToFloat(UiBits.x); }
vec3 screen() { return vec3(float(UiBits.z & 16383u), float((UiBits.z >> 14) & 16383u), float(UiBits.z >> 28)); }
AT(0) in vec3 Position;
AT(1) in vec4 Color;

AT(0) out vec2 vPixel;
AT(1) flat out vec4 vRect;
AT(2) flat out vec4 vFill0;
AT(3) flat out vec4 vFill1;
AT(4) flat out vec4 vEdge0;
AT(5) flat out vec4 vEdge1;
AT(6) flat out vec4 vClip;
AT(7) flat out uvec4 vBits;
AT(8) flat out vec2 vLight;

#ifdef MODERN
uniform usamplerBuffer UiQuads;
uvec4 words(int at) { return texelFetch(UiQuads, at); }
#else
uniform samplerBuffer UiQuads;
uint word(int at) {
    uvec4 b = uvec4(texelFetch(UiQuads, at) * 255.0 + 0.5);
    return b.x | b.y << 8 | b.z << 16 | b.w << 24;
}
uvec4 words(int at) { return uvec4(word(at * 4), word(at * 4 + 1), word(at * 4 + 2), word(at * 4 + 3)); }
#endif

vec4 rgba(uint c) { return vec4(uvec4(c >> 16, c >> 8, c, c >> 24) & 255u) / 255.0; }
vec2 pair(uint v) { return vec2(float(int(v << 16) >> 16), float(int(v) >> 16)); }
vec2 upair(uint v) { return vec2(float(v & 65535u), float(v >> 16)); }

vec2 offset(uint curve, float t, float d, vec2 x, vec2 v) {
    if (curve == 4u) return x * (1.0 - fract(t / d));
    if (curve == 0u || t >= d) return vec2(0.0);
    if (curve == 2u) { float k = 1.0 - t / d; return x * k * k * k; }
    if (curve == 3u) { float k = t / d; return x * (1.0 - k * k * k); }
    return exp(-37.0 * t) * (x + (v + 37.0 * x) * t);
}

void main() {
    int at = (int(Color.r * 255.0 + 0.5) * 256 + int(Color.g * 255.0 + 0.5) + INSTANCE) * 5;
    uvec4 q0 = words(at), q1 = words(at + 1), q2 = words(at + 2), q3 = words(at + 3);
    uint curve = q1.y & 15u, kind = q2.z & 7u;
    bool chart = ((q2.z >> 21) & 1u) > 0u;
    vec3 view = screen();
    float t = max(seconds() - uintBitsToFloat(q1.x), 0.0), d = float((q1.y >> 4) & 4095u) * 0.001;
    float k = curve == 4u ? 1.0 : clamp(1.0 - offset(curve, t, d, vec2(1.0), vec2(0.0)).x, 0.0, 1.0);

    vec4 rect = vec4(pair(q0.x) + offset(curve, t, d, pair(q1.z) / 8.0, pair(q2.x)), pair(q0.y) + offset(curve, t, d, pair(q1.w) / 8.0, pair(q2.y)));
    if (((q2.z >> 22) & 1u) > 0u) rect.xy += floor(pair(q0.w) * UiLens.y + UiLens.zw + 0.5);
    else if (chart) {
        vec2 from = floor(rect.xy * UiLens.y + UiLens.zw + 0.5);
        rect = vec4(from, floor((rect.xy + rect.zw) * UiLens.y + UiLens.zw + 0.5) - from);
    } else {
        float factor = float(int(q2.w << 16) >> 16) / 16384.0, down = UiLens.x * factor;
        rect.y += abs(factor) == 1.0 ? down : floor(down / view.z + 0.5) * view.z;
    }
    bool shaped = chart && kind < 2u && ((q2.z >> 13) & 1u) > 0u;
    if (shaped) rect += vec4(pair(q1.z), pair(q1.w) - pair(q1.z));
    if (((q2.z >> 29) & 1u) > 0u) rect += vec4(1.0, 1.0, -2.0, -2.0) * view.z;
    rect = floor(rect + 0.5);
    float presence = mix(float((q1.y >> 16) & 255u), float(q1.y >> 24), k) / 255.0, soft = float(q2.w >> 16);
    float spread = kind == 2u ? soft : kind == 6u ? view.z : ((q2.z >> 15) & 1u) > 0u ? soft : 0.0;
    uvec2 clip = q0.zw;
    if (chart) {
        uvec4 head = words(0);
        vec2 band = pair(q0.z) / 1024.0;
        float far = log2(max(UiLens.y, 0.0001) / view.z);
        if (q2.x != q2.y) {
            vec2 at = floor(pair(q0.w) * UiLens.y + UiLens.zw + 0.5), near = at + pair(q2.x), away = at + pair(q2.y);
            vec2 from = upair(head.z) + 3.0 * view.z, to = upair(head.w) - 3.0 * view.z, over = upair(words(1).x), under = upair(words(1).y);
            if (over.x <= from.x && under.x >= to.x) from.y = max(from.y, under.y + 5.0 * view.z);
            vec2 moved = clamp(max(from - near, 0.0) - max(away - to, 0.0), pair(q1.z), pair(q1.w)), cut = max(from - near - moved, away + moved - to) / view.z;
            rect.xy += moved;
            near += moved;
            away += moved;
            presence *= 1.0 - clamp(max(cut.x, cut.y) / 6.0, 0.0, 1.0);
            for (int i = 0; i < 8; i++) {
                uvec4 two = words(1 + i / 2);
                uvec2 cover = i % 2 == 0 ? two.xy : two.zw;
                vec2 gap = max(upair(cover.x) - away, near - upair(cover.y)) / view.z;
                if (cover.y > 0u) presence *= clamp((max(gap.x, gap.y) - 1.0) / 3.0, 0.0, 1.0);
            }
        }
        vec2 fade = pair(q2.w) / 1024.0;
        if (shaped && fade.x != fade.y) presence *= 1.0 - 0.45 * smoothstep(fade.x, fade.y, far);
        presence *= clamp((far - band.x) * 25.0, 0.0, 1.0) * clamp((band.y - far) * 25.0, 0.0, 1.0);
        clip = head.zw;
    }

    vClip = vec4(upair(clip.x), upair(clip.y));
    vec2 lo = max(rect.xy - spread, vClip.xy), hi = min(rect.xy + rect.zw + spread, vClip.zw);
    vPixel = presence <= 0.0 ? vec2(-1.0) : mix(lo, max(lo, hi), Position.xy);
    vRect = rect;
    bool plain = kind < 2u || kind == 4u;
    vFill0 = rgba(q3.x);
    vFill1 = plain ? rgba(q3.y) : (q2.z >> 16 & 1u) != 0u ? rgba(q3.w) : vFill0;
    vEdge0 = plain ? rgba(q3.z) : vec4(0.0);
    vEdge1 = plain ? rgba(q3.w) : vec4(0.0);
    vBits = uvec4(q3.yzw, q2.z);
    vLight = vec2(presence, soft);
    gl_Position = vec4(vPixel.x / view.x * 2.0 - 1.0, 1.0 - vPixel.y / view.y * 2.0, 0.0, 1.0);
}
#endif
