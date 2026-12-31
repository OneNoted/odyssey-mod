#version 330
#ifdef MODERN
#extension GL_ARB_separate_shader_objects : require
#endif

#define GAS 0
#define BODY 1
#define SKY 2
#define SHARDS 3
#define DIM 4
#define LAY 5

layout(std140) uniform SkyNow { vec4 Now0; vec4 Now1; };
layout(std140) uniform SkyLook { vec4 Look0; vec4 Look1; vec4 Look2; vec4 Look3; vec4 Look4; vec4 Look5; vec4 Look6; vec4 Flight[20]; vec4 Middle[20]; uvec4 Cells[106]; };
layout(location = 0) out vec4 o;

#define T Now0.x
#define Leave Now0.y
#define Heat Now0.z
#define Radius Now0.w
#define Fade Now1.z
#define Gone Now1.w
#define Step Look0.w
#define N Look1.xy
#define B Look1.z
#define Body Look1.w
#define Done Look2.x
#define Cover Look2.y
#define Tier int(Look2.z + .5)
#define Left Look2.w
#define A0 Look3.rgb
#define Shift Look3.w
#define A1 Look4.rgb
#define Warm Look5.rgb
#define Raw Look6.z
#if PASS == BODY || PASS == SHARDS
#define R Look6.xy
#elif PASS == LAY
#define R vec2(textureSize(World, 0))
#else
#define R Look0.xy
#endif
#if PASS == LAY
#define C (Now1.xy * Look6.w)
#define D (Look0.z * Look6.w)
#else
#define C Now1.xy
#define D Look0.z
#endif

float h1(vec2 p) { vec3 q = fract(vec3(p.xyx) * .1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
vec2 h2(vec2 p) { vec3 q = fract(vec3(p.xyx) * vec3(.1031, .1030, .0973)); q += dot(q, q.yzx + 33.33); return fract((q.xx + q.yz) * q.zy); }
float vn(vec2 p) { vec2 i = floor(p), f = fract(p), u = f * f * f * (f * (f * 6. - 15.) + 10.); return mix(mix(h1(i), h1(i + vec2(1, 0)), u.x), mix(h1(i + vec2(0, 1)), h1(i + 1.), u.x), u.y); }
const mat2 M = mat2(.8, .6, -.6, .8);
float fbm(vec2 p) { float s = 0., a = .5; for (int i = 0; i < 5; i++) { s += a * vn(p); p = M * p * 2.03 + 7.1; a *= .5; } return s / .97; }
float fbm3(vec2 p) { return (vn(p) * .57 + vn(M * p * 2.03 + 7.1) * .29 + vn(p * 4.1 + 3.7) * .14); }
vec3 lin(vec3 c) { return pow(c, vec3(2.2)); }
float ease(float t) { t = clamp(t, 0., 1.); return 1. - pow(1. - t, 3.); }
float spring(float t) { if (t <= 0.) return 0.; float w = 22., z = .5, d = w * sqrt(1. - z * z); return 1. - exp(-z * w * t) * (cos(d * t) + z * w / d * sin(d * t)); }


#if PASS == GAS
float gas(vec2 p, float t) {
  vec2 w = vec2(fbm3(p * 1.3 + vec2(0., t * .02)), fbm3(p * 1.3 + vec2(5.2, 1.3 - t * .017)));
  vec2 q = p + 1.5 * (w - .5);
  float f = fbm(q * vec2(1.15, 1.9) + vec2(t * .012, 0.));
  float r = 1. - abs(2. * fbm3(q * vec2(2.1, 3.6) + 11.) - 1.);
  return f * .92 + r * r * r * r * .13;
}

void main() {
  vec2 px = vec2(gl_FragCoord.x, floor(R.y / Step) - gl_FragCoord.y) * Step, p = (px - C) / R.y; float t = T;
  float born = Body > .5 ? t - .95 : t - Done, r = length(p), rb = B * D / R.y, ring = born > 0. ? .62 * (1. - exp(-born * 2.6)) : -1., kick = born > 0. ? exp(-born * 2.4) * (Body > .5 ? 1. : .55) : 0.;
  vec2 dir = p / max(r, 1e-4), g = p - dir * .055 * kick * exp(-pow((r - ring) / .06, 2.));
  float edge = (fbm3(vec2(p.x * 1.6, p.y * 3.2) + 2.) - .5) * .22 + (fbm3(p * vec2(4., 9.) + 9.) - .5) * .07, open = ease(t / .8);
  float floor_ = C.y / R.y + p.y + edge * N.y * 1.05 + (Body > .5 ? .10 : .22) * p.x * p.x, night = 1. - smoothstep(N.x, N.y, floor_ + (N.y + .1) * (1. - open) + (N.y + .15) * Leave); 
  if (night <= .001) { o = vec4(0.); return; }
  mat2 rot = mat2(.94, -.34, .34, .94); vec2 q = rot * g * 2.6 + vec2(3.1, 1.7);
  float f = gas(q, t), lift = f - gas(q + rot * (-dir) * .16, t);
  float lane = exp(-pow((rot * g).y / .15 + .3 * sin(g.x * 4.5 + .6), 2.)), dust = smoothstep(.44, .72, fbm(rot * g * vec2(4.2, 7.5) + 21.));
  float body = smoothstep(.36, .80, f) * (.20 + .95 * lane), light = 1. / (1. + pow(r / (Body > .5 ? .135 : .10), 2.));
  float hot = smoothstep(.55, .98, f) * lane;
  vec3 deep = lin(mix(vec3(.030, .040, .150), A0, .09)), blue = lin(A0), cyan = lin(A1), rose = lin(mix(vec3(.62, .30, .86), A0, .35));
  vec3 neb = deep * (.35 + .9 * f) + mix(blue, rose, smoothstep(.35, .75, fbm3(g * 4. + 31.)) * .55) * body * .40 + cyan * hot * .42;
  neb *= 1. - .78 * dust * (.35 + .65 * lane); neb *= .30 + .72 * clamp(1. + lift * 9., 0., 2.6); neb *= .40 + 2.1 * light;
  vec3 gold = lin(Warm); if (Body < .5) neb *= .62; float glow = Heat / (1. + pow(r / .15, 2.)); neb = mix(neb, gold * dot(neb, vec3(.5, .9, .5)) * 1.5, min(1., glow * 1.6)) + gold * glow * (body * .55 + .05 * f) * clamp(.4 + lift * 7., 0., 2.); if (Body < .5) { cyan = gold; blue = gold * .5; }
  neb += (cyan * exp(-pow((r - ring) / .010, 2.)) * .7 + blue * exp(-pow((r - ring) / .06, 2.)) * .5) * kick * (.35 + 1.1 * body);

  o = vec4(sqrt(clamp(neb, 0., 1.)), night);
}
#elif PASS == BODY
vec3 moon(vec2 p, float t, out float cover) {
  float d2 = dot(p, p); cover = step(d2, 1.); if (d2 > 1.) return vec3(0.);
  float z = sqrt(1. - d2); vec3 n = vec3(p, z); float spin = t * .05, cs = cos(spin), sn = sin(spin);
  vec3 s = vec3(n.x * cs + n.z * sn, n.y, -n.x * sn + n.z * cs), bump = vec3(0.); float al = 1.;
  for (int i = 0; i < 34; i++) {
    float fi = float(i), a = fi * 2.39996 + .5 * h1(vec2(fi, 9.)), y = 1. - 2. * (fi + .5) / 34.; vec3 c = vec3(sqrt(1. - y * y) * cos(a), y, sqrt(1. - y * y) * sin(a));
    float r = .06 + .19 * pow(h1(vec2(fi, 7.)), 2.6), k = length(s - c) / r;
    if (k < 1.4) { vec3 dir = normalize(s - c + 1e-4); float big = smoothstep(.05, .16, r); bump += dir * (.95 * smoothstep(.25, .85, k) * (1. - smoothstep(.85, 1., k)) - .30 * smoothstep(.95, 1.05, k) * (1. - smoothstep(1.05, 1.4, k))) * (.7 + .1 * big); al *= 1. - .30 * smoothstep(1., .55, k); }
  }
  vec3 b = vec3(bump.x * cs - bump.z * sn, bump.y, bump.x * sn + bump.z * cs);
  float maria = smoothstep(.46, .62, fbm3(s.xy * 2.1 + s.z * 1.3 + 4.));
  vec3 nn = normalize(n + b), L = normalize(vec3(-.62, -.55, .56));
  float lit = clamp(dot(nn, L) * 1.25 + .04, 0., 1.) * al * (1. - .24 * maria) ;
  float q = floor(lit * 11. + .5) / 11., rim = pow(1. - z, 3.);
  vec3 dark = lin(mix(vec3(.030, .045, .11), A0, .07)), mid = lin(mix(vec3(.30, .42, .68), A0, .14)), hi = lin(mix(vec3(.96, .985, 1.), A1, .10));
  vec3 c = mix(dark, mid, smoothstep(0., .55, q)); c = mix(c, hi, smoothstep(.42, .95, q));
  return c + lin(A0) * rim * .30 * smoothstep(.1, -.6, dot(n, L)) + lin(A1) * rim * .35 * smoothstep(.0, .7, dot(n, L));
}

float steps(float v, float n) { float g = floor(sqrt(clamp(v, 0., 1.)) * n + .5) / n; return g * g; }
vec3 tone(vec3 c, float k) { return lin(mix(c, A0, k)); }

vec4 comet(vec2 p, float t) {
  vec2 o = p - vec2(0., .44); float u = -o.y, r = length(o), down = max(u, 0.); vec3 blue = lin(A0), cyan = lin(A1), warm = vec3(1., .92, .80); o.x += .05 * down * sin(u * 3.2 - t * 1.6); float v = abs(o.x);
  float tail = smoothstep(1.62, .35, u), wide = .33 * sqrt(max(u + .31, 0.) * 1.05) + .02, k = v / wide;
  float a = vn(vec2(o.x / wide * 3.1 + 30., u * 1.5 - t * 1.5)), b = vn(vec2(o.x / wide * 7. + 11., u * 2.6 - t * 2.4)), st = a * .6 + b * .4, body = exp(-pow(k, 2.6) * 1.1) * step(-.31, u);
  float dust = body * tail * mix(1.05, .18 + 1.35 * smoothstep(.30, .72, st), smoothstep(.0, .45, down)) * mix(1.25, .75, smoothstep(0., 1.1, down)), core = exp(-pow(v / (.050 + .05 * down), 2.)) * exp(-down * 1.5) * step(0., u) * 1.1 * tail * tail, shell = exp(-pow((k - .98) / .16, 2.)) * smoothstep(1.0, -.1, u) * step(-.30, u) * .75;
  vec3 c = mix(blue, mix(blue, cyan, .85), clamp(dust * 1.1 - .15, 0., 1.)) * steps(dust * .78, 13.) * 1.25 + mix(cyan, warm, .35) * steps(core * .8, 9.) * 1.1 + cyan * steps(shell * .8, 8.) * .75 + mix(cyan, vec3(1.), .5) * exp(-r / .10) * 1.2 + blue * exp(-r / .24) * .50;
  float nr = r / .205 + (vn(o * 23. + 2.) - .5) * .26; if (nr < 1.) { float l = clamp(dot(normalize(vec3(o / .205, sqrt(max(.02, 1. - nr * nr)))), normalize(vec3(-.40, .30, .72))), 0., 1.); return vec4(mix(tone(vec3(.30, .42, .70), .15), vec3(1.), steps(.05 + l * 1.05, 6.)), 1.); }
  vec2 g = vec2(o.x / wide, u); vec2 cell = floor(vec2(g.x * 3., u * 5. - t * 1.3)), hh = h2(cell + 7.); if (h1(cell + 41.) > .70 && u > .25 && u < 1.5) { vec2 at = vec2((cell.x + .2 + .6 * hh.x) / 3. * wide * 1.25, (cell.y + hh.y + t * 1.3) / 5.); c += mix(cyan, vec3(1.), .5) * step(length(vec2(o.x, u) - at), .020) * tail * .9; }
  return vec4(c, clamp(dust * .45 + exp(-r / .16) * .5, 0., .85));
}

vec4 forge(vec2 p, float t) {
  vec3 blue = lin(A0), cyan = lin(A1), low = tone(vec3(.05, .065, .125), .08), mid = tone(vec3(.27, .32, .46), .10), high = tone(vec3(.74, .80, .94), .08), L = normalize(vec3(-.46, -.62, .62)); float R0 = .72, d = length(p) / R0; vec4 rock = vec4(0.); float front = 0.;
  if (abs(p.y) < .50) for (int i = 0; i < 26; i++) {
    float fi = float(i), a = fi * 2.39996 + t * .24, rad = 1.12 + .42 * h1(vec2(fi, 5.)); vec2 c = vec2(cos(a) * rad, sin(a) * rad * .27 + (h1(vec2(fi, 8.)) - .5) * .06), v = (p - c) / (.030 + .058 * pow(h1(vec2(fi, 2.)), 2.)); if (dot(v, v) > 2.2) continue;
    float k = length(v) * (.78 + .44 * vn(v * 1.5 + fi * 9.)); if (k < 1.) { float l = clamp(dot(normalize(vec3(v, sqrt(1. - k * k))), L) * 1.15 + .05, 0., 1.); l = steps(l, 5.); rock = vec4(mix(mix(low, mid, smoothstep(0., .5, l)), high, smoothstep(.45, 1., l)) + blue * .30 * clamp(dot(normalize(v), -normalize(c)), 0., 1.), 1.); front = step(0., sin(a)); }
  }
  if (rock.a > 0. && (front > 0. || d > 1.)) return rock;
  if (d < 1.) {
    float z = sqrt(1. - d * d), sp = t * .07, f1 = 9., f2 = 9., id = 0.; vec3 n = vec3(p / R0, z), s = vec3(n.x * cos(sp) + n.z * sin(sp), n.y, n.z * cos(sp) - n.x * sin(sp)); s += (vec3(vn(s.xy * 5.), vn(s.yz * 5. + 9.), vn(s.zx * 5. + 4.)) - .5) * .20;
    for (int i = 0; i < 22; i++) { float fi = float(i), a = fi * 2.39996 + h1(vec2(fi, 3.)) * .9, y = 1. - 2. * (fi + .5) / 22.; vec3 c = vec3(sqrt(1. - y * y) * cos(a), y, sqrt(1. - y * y) * sin(a)); float k = length(s - c); if (k < f1) { f2 = f1; f1 = k; id = fi; } else if (k < f2) f2 = k; }
    float e = f2 - f1, crack = 1. - smoothstep(.045, .115, e), heat = .55 + .65 * vn(s.xy * 3.2 + vec2(t * .35, s.z * 2.)), lit = clamp(dot(n, L) * 1.12 + .03, 0., 1.) * (.78 + .34 * h1(vec2(id, 6.))) * (.80 + .36 * vn(s.xy * 9. + s.z * 6.)); lit = steps(lit, 9.);
    vec3 c = mix(mix(low, mid, smoothstep(0., .5, lit)), high, smoothstep(.45, 1., lit)) * (1. - .35 * smoothstep(.20, .11, e)) + blue * exp(-e / .11) * .42 * heat;
    c = mix(c, mix(mix(blue, cyan, .55), vec3(1.), smoothstep(.45, 1., crack * heat)) * (.7 + .5 * heat), steps(crack, 4.)); return vec4(c + cyan * pow(1. - z, 4.) * .28, 1.);
  }
  float h = exp(-(d - 1.) / .20) * .50; return vec4(mix(blue, cyan, .35) * h, h * .3);
}

vec4 eclipse(vec2 p, float t) {
  float d = length(p), R0 = .66, an = atan(p.y, p.x); vec2 e = p / max(d, 1e-3); vec3 blue = lin(A0), cyan = lin(A1);
  float k = d / R0; if (k < 1.) { float z = sqrt(1. - k * k), rl = pow(1. - z, 5.) * .20; return vec4(tone(vec3(.012, .014, .035), .02) + blue * steps(rl, 5.) * .8, 1.); }
  float h = k - 1.; vec2 a = e * 3.1 + vec2(7.), b = e * 8.5 + vec2(3.), w = e * 19.; float slow = t * .10;
  float ray = vn(a + slow * .5) * .50 + vn(b - vec2(h * .8 - slow, h * .5)) * .32 + vn(w + vec2(h * 1.6 - slow * 2., 5.)) * .18, reach = .30 + 1.15 * smoothstep(.34, .72, vn(e * 1.7 + 21.));
  float corona = exp(-h / (.22 * reach + .08)) * (.35 + 1.5 * smoothstep(.30, .78, ray)), fila = pow(smoothstep(.45, .85, vn(e * 27. + vec2(h * 2.4, -slow))), 2.) * exp(-h / (.40 * reach + .05)) * .55, inner = exp(-h / .035) * 1.5;
  float pr = 0.; for (int i = 0; i < 3; i++) { float q = 1.1 + float(i) * 2.25; vec2 c = vec2(cos(q), sin(q)) * R0 * 1.02; float m = length(p - c) / (.085 + .02 * float(i)); pr += exp(-pow((m - .8) / .24, 2.)); }
  vec2 g = p - normalize(vec2(.62, -.70)) * R0 * 1.01; float gr = length(g), gem = exp(-gr / .05) * 3. + exp(-gr / .16) * .34 + exp(-abs(g.y) / .013) * exp(-abs(g.x) / .24) * .8 + exp(-abs(g.x) / .013) * exp(-abs(g.y) / .18) * .6;
  vec3 c = mix(blue, cyan, smoothstep(.1, .9, corona)) * steps(corona * .62, 15.) * 1.8 + cyan * steps(fila, 8.) + mix(cyan, vec3(1.), .75) * steps(inner * .66, 9.) * 1.5 + mix(vec3(1., .32, .44), blue, .25) * steps(pr * .8, 6.) * .9 + mix(cyan, vec3(1.), .8) * gem;
  float fade = smoothstep(2.3, 1.5, d); return vec4(c * fade, clamp(corona * .55 + inner, 0., .9) * fade);
}

vec4 singularity(vec2 p, float t) {
  mat2 M2 = mat2(.966, .259, -.259, .966); vec2 q = M2 * p; float d = length(q), rs = .45, beam = 1.12; vec3 blue = lin(A0), cyan = lin(A1), violet = lin(mix(vec3(.58, .26, .98), A0, .3)), hot = vec3(1., .94, .84);
  vec2 g = vec2(q.x, q.y / .185); float r = length(g), th = atan(g.y, g.x); vec2 turn = vec2(cos(th + t * .55), sin(th + t * .55));
  float lines = .55 * vn(vec2(r * 24., 3.)) + .45 * vn(vec2(r * 9., 11.)), clump = vn(turn * r * 3.2 + 5.) * .6 + vn(turn * r * 7. + 19.) * .4, disk = smoothstep(.56, .68, r) * exp(-(r - .64) / .50) * smoothstep(1.85, 1.30, r) * (.32 + lines) * (.72 + .52 * clump) * beam * 2.3;
  float up = smoothstep(.30, -.30, q.y), wide = mix(.055, .15, up), arc = smoothstep(rs + .015, rs + .06, d) * exp(-pow(max(0., d - rs - .06) / wide, 1.5)) * (.70 + .45 * vn(vec2(d * 26., 7.))) * (.82 + .30 * vn(vec2(abs(atan(q.x, -q.y)) * 2.4 - t * .4, d * 5.))) * beam * mix(.55, 1.45, up);
  float ring = exp(-pow((d - rs - .010) / .016, 2.)) * (.75 + .35 * beam), hole = 1. - smoothstep(rs - .012, rs + .012, d), front = smoothstep(-.012, .022, q.y);
  vec3 fire = mix(mix(violet, blue, smoothstep(1.7, 1.15, r)), mix(cyan, hot, smoothstep(.98, .68, r)), smoothstep(1.25, .80, r)) * steps(disk * .55, 15.) * 1.9;
  vec3 bent = mix(mix(blue, cyan, smoothstep(.05, .5, arc)), hot, smoothstep(.45, 1.1, arc)) * steps(arc * .62, 13.) * 1.7, c = fire * mix(1., front * smoothstep(1.20, .85, r), hole) + (bent + mix(cyan, vec3(1.), .75) * ring) * (1. - clamp(disk * front, 0., .9)) * (1. - hole);
  c += blue * exp(-max(0., d - rs) / .30) * .13 * (1. - hole);
  float fade = smoothstep(2.1, 1.45, length(p)); return vec4(c * fade, clamp(max(hole, disk * .75 + arc * .7 + ring), 0., 1.) * fade);
}

vec4 pulsar(vec2 p, float t) {
  vec3 S = normalize(vec3(0., -1., .24)), U = normalize(cross(S, vec3(0., 0., 1.))), V = cross(S, U), ax = normalize(S + .11 * (cos(t * 1.15) * U + sin(t * 1.15) * V)); vec3 blue = lin(A0), cyan = lin(A1), violet = lin(mix(vec3(.60, .28, 1.), A0, .28));
  float r = length(p), L = length(ax.xy), rs = .17; vec2 A = ax.xy / L; float u = dot(p, A), v = dot(p, vec2(-A.y, A.x)), au = abs(u), face = 1.05;
  float w = .030 + .125 * au, thin = .014 + .034 * au, flow = .62 + .62 * vn(vec2(au * 5. - t * 4.5, v / w * 1.6)), beam = (exp(-pow(v / w, 2.)) * .75 * flow + exp(-pow(v / thin, 2.)) * 1.1) * smoothstep(1.32, .42, au) * smoothstep(.10, .24, au) * face * 1.1;
  float s2 = v * v / max(r * r, 1e-4), sc = 2. * abs(u * v) / max(r * r, 1e-4), loop_ = 0.; float line = Raw > .5 ? .017 : .011; for (int k = 0; k < (Raw > .5 ? 4 : 2); k++) { float fk = float(k), R0 = Raw > .5 ? .46 + .29 * fk : .62 + .52 * fk, off = abs(r - R0 * s2) / sqrt(1. + R0 * R0 * sc * sc), move = pow(.5 + .5 * cos(atan(u, abs(v)) * 5. - t * 2.6 + fk * 2.1), 5.); loop_ += exp(-pow(off / line, 2.)) * (.30 + 1.1 * move) * (1. - .17 * fk); } loop_ *= smoothstep(rs, rs + .10, r);
  vec2 S2 = normalize(S.xy), g = vec2(dot(p, vec2(-S2.y, S2.x)), dot(p, S2) / .30); float rr = length(g), wind = 0.; for (int k = 0; k < 3; k++) { float e = fract(t * .20 + float(k) / 3.); wind += exp(-pow((rr - .34 - 1.25 * e) / (.030 + .05 * e), 2.)) * (1. - e) * smoothstep(0., .15, e); }
  float gasp = exp(-pow((rr - .82) / .34, 2.)) * smoothstep(.34, .80, fbm(vec2(abs(g.x), g.y) * 2.6 + vec2(4. - t * .10, 4.))) * .55, hid = 1. - step(r, rs);
  vec3 c = violet * steps(gasp, 9.) * (Raw > .5 ? .8 : .35) + mix(violet, cyan, .45) * steps(wind * .8, 8.) * .85 + mix(blue, cyan, .55) * steps(loop_ * .7, 9.) * .95 + mix(mix(blue, cyan, .7), vec3(1.), smoothstep(.55, 1.5, beam)) * steps(beam * .6, Raw > .5 ? 14. : 90.) * 1.7;
  float flash = pow(abs(ax.z), 3.); c += (mix(cyan, vec3(1.), .6) * exp(-max(0., r - rs) / .055) * 1.1 + (Raw > .5 ? mix(cyan, vec3(1.), .6) : blue * .8) * exp(-max(0., r - rs) / .20) * (.34 + .5 * flash)) * hid;
  if (r < rs) { float z = sqrt(1. - r * r / (rs * rs)), cell = vn(p * 34. + vec2(t * 1.4, 0.)); c = mix(mix(cyan, vec3(1.), .35), vec3(1.), steps(z * 1.05 + (cell - .5) * .35, 5.)); return vec4(c, 1.); }
  float fade = smoothstep(2.15, 1.35, r); return vec4(c * fade, clamp(gasp * .4 + wind * .3 + loop_ * .4 + beam * .7 + exp(-(r - rs) / .06), 0., .95) * fade);
}

vec4 celestial(int tier, vec2 p, float t) {
  if (tier == 0) return comet(p, t); if (tier == 1) return forge(p, t); if (tier == 3) return eclipse(p, t); if (tier == 4) return pulsar(p, t); if (tier == 5) return singularity(p, t);
  float cover; vec3 m = moon(p, t, cover); if (cover > .5) return vec4(m, 1.); float h = exp(-(length(p) - 1.) / .16) * .42; return vec4(mix(lin(A0), lin(A1), .45) * h, 0.);
}

void main() {
  vec2 f = floor(vec2(gl_FragCoord.x - Left, Raw > .5 ? R.y - gl_FragCoord.y : gl_FragCoord.y)); vec4 s = vec4(0.); float solid = 0.; if (min(f.x, f.y) < 0. || max(f.x, f.y) >= R.x) discard;
  for (int i = 0; i < 4; i++) { vec4 one = celestial(Tier, (f + (Tier == 2 ? vec2(.5) : vec2(i & 1, i >> 1) * .5 + .25) - R * .5) / Radius, T); s += .25 * one; solid += .25 * step(.99, one.a); if (Tier == 2) { s = one; solid = step(.99, one.a); break; } }
  if (Raw < .5) { float out_ = length(f + .5 - R * .5) / (R.x * .5), near = smoothstep(1., min(.75, Radius / (R.x * .5)), out_), faint = max(0., 1. - .035 * out_ * out_ / max(max(s.r, max(s.g, s.b)), 1e-4)); s *= near * near * mix(faint * faint * faint, 1., solid); }
  vec3 c = min(s.rgb, 1.); if (Raw > .5) { o = vec4(sqrt(max(c, 0.)), clamp(s.a, 0., 1.)); return; }
  vec3 v = pow(max(c, 0.), vec3(1. / 2.2)); float a = max(solid, max(v.r, max(v.g, v.b))); o = vec4(v / max(a, 1e-4), a);
}

#elif PASS == SHARDS
const vec3 INK[4] = vec3[4](vec3(1.), vec3(.8627, .7961, 1.), vec3(.6471, .5216, 1.), vec3(.4510, .3137, .9333));

int cell(ivec2 at) {
  if (min(at.x, at.y) < 0 || max(at.x, at.y) > 40) return 0;
  int i = at.y * 41 + at.x;
  return int((Cells[i >> 4][(i >> 2) & 3] >> uint((i & 3) * 8)) & 255u);
}
bool landed(int cell) { return cell > 0 && T >= Flight[(cell & 31) - 1].x + .46; }
void over(inout vec4 under, vec3 ink, float a) { under = vec4(ink * a, a) + under * (1. - a); }

void main() {
  vec2 dot_ = floor(vec2(gl_FragCoord.x, R.y - gl_FragCoord.y)) - floor(R * .5);
  ivec2 at = ivec2(dot_) + 20; int here = cell(at); float t = T, since = t - Done; vec4 c = vec4(0.);
  if (here == 0 && (landed(cell(at + ivec2(1, 0))) || landed(cell(at - ivec2(1, 0))) || landed(cell(at + ivec2(0, 1))) || landed(cell(at - ivec2(0, 1))) || landed(cell(at - ivec2(1, 1))))) over(c, vec3(.0275, .0431, .1216), 1.);
  for (int i = 0; i < 20 && since < 0.; i++) {
    vec4 f = Flight[i]; vec2 mid = Middle[i].xy - 20.; float now = (t - f.x) / .46; if (now < 0. || now >= 1.) continue;
    for (int k = 6; k >= 0; k--) {
      float u = clamp((t - float(k) * .014 - f.x) / .46, 0., 1.); if (k > 0 && u <= 0.) continue;
      float far = 1. - u * u * u * .35 - u * .65, turn = f.w * far, cs = cos(turn), sn = sin(turn);
      vec2 q = dot_ - floor(vec2(f.y * far, (f.z - 26. * sin(u * 3.14159265)) * far) + .5) - mid; if (dot(q, q) > 150.) continue;
      int found = cell(ivec2(floor(vec2(q.x * cs + q.y * sn, q.y * cs - q.x * sn) + mid + 20.5))); if ((found & 31) != i + 1) continue;
      vec3 ink = INK[found >> 5]; if (k > 0) { over(c, ink, .30 * (1. - float(k) / 7.)); continue; }
      float lit = pow(.5 + .5 * cos(turn * 2. + float(found >> 5) * 1.571), 2.); over(c, mix(ink, vec3(1.), max(lit, smoothstep(.55, .95, u))), clamp(u * 6., 0., 1.));
    }
  }
  if (landed(here)) {
    over(c, INK[here >> 5], 1.); over(c, vec3(1.), max(exp(-(t - Flight[(here & 31) - 1].x - .46) * 9.), since >= 0. ? exp(-since * 6.) : 0.));
    if (since > .9 && abs(float(at.x + at.y) / 82. - mod((since - .9) * .8, 2.2)) < .03) over(c, vec3(1.), .9);
  }
  for (int i = 0; i < 18 && since > 0. && since < .7; i++) {
    float u = since / (.4 + .3 * Middle[i].z), a = float(i) * 2.39996, r = 16. + (22. + 26. * Middle[i].w) * ease(u);
    if (u < 1. && dot_ == floor(vec2(cos(a) * r * 1.2, sin(a) * r) + vec2(-Shift, .5))) over(c, INK[i % 3], 1. - u);
  }
  o = c * (1. - Gone);
}

#else
#if PASS == DIM
uniform sampler2D Gas;
uniform sampler2D BodyTex;
#define CLEAR 1.
#else
#define CLEAR open_sky()
uniform sampler2D World;
uniform sampler2D Depth;
uniform sampler2D Gas;
uniform sampler2D BodyTex;
#ifdef MODERN
uniform sampler2D Clouds;
float open_sky() { ivec2 at = ivec2(gl_FragCoord.xy); float d = texelFetch(Depth, at, 0).r; return max(Cover, max(step(d, 1e-6), step(abs(d - texelFetch(Clouds, at, 0).r), 1e-7))); }
#else
float open_sky() { return max(Cover, step(1. - texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r, 1e-6)); }
#endif

vec3 moonlit(vec2 px, float born) {
  vec2 p = (px - C) / R.y; float dusk = ease(T / .8) * (1. - .15 * smoothstep(.4, 1., length(p))) * (Body > .5 ? 1. : .30) * (1. - Leave), fall = exp(-abs(p.x) * 1.5) * smoothstep(0., .5, born) * .75;
  return lin(texelFetch(World, ivec2(gl_FragCoord.xy), 0).rgb) * mix(vec3(1.), vec3(.075, .125, .27) + lin(A1) * vec3(.10, .12, .14) * fall, dusk);
}

vec4 finish(vec3 col, vec2 px) {
  col = pow(clamp(col, 0., 1.), vec3(1. / 2.2));
  if (Body < .5) { ivec2 n = textureSize(BodyTex, 0), f = ivec2(floor((px - C) / D - vec2(Shift, Body * .5 - .5))) + n / 2; if (all(greaterThanEqual(f, ivec2(0))) && all(lessThan(f, n))) { vec4 m = texelFetch(BodyTex, ivec2(f.x, n.y - 1 - f.y), 0); col = col * (1. - m.a) + m.rgb; } }
  col = mix(texelFetch(World, ivec2(gl_FragCoord.xy), 0).rgb, col, Fade);
  return vec4(col + (h1(gl_FragCoord.xy + fract(T) * 61.) - .5) / 255., 1.);
}
#endif

#if PASS == LAY
void main() {
  vec2 px = vec2(gl_FragCoord.x, R.y - gl_FragCoord.y); vec4 low = textureLod(Gas, gl_FragCoord.xy / R, 0.); float clear = open_sky();
  o = finish(moonlit(px, Body > .5 ? T - .95 : -1.) * (1. - low.a * clear) + low.rgb * low.rgb * clear, px);
}
#else
float unlit(int tier, vec2 p) { return tier == 5 ? step(length(p), .45) : tier == 3 ? step(length(p), .66) : 0.; }

void main() {
  vec2 px = vec2(gl_FragCoord.x, R.y - gl_FragCoord.y), p = (px - C) / R.y; float t = T, born = Body > .5 ? t - .95 : -1., r = length(p), rb = B * D / R.y;
  vec4 low = textureLod(Gas, gl_FragCoord.xy / R, 0.); float clear = CLEAR, night = low.a * clear;
  vec2 dir = p / max(r, 1e-4); vec3 neb = low.rgb * low.rgb * (Body > .5 && Tier != 2 ? 1. - (Tier == 1 ? .60 : .82) * smoothstep(0., .6, born) * exp(-pow(r / (rb * 2.1), 2.)) : 1.), blue = lin(A0), cyan = lin(A1); float thick = smoothstep(.02, .30, max(neb.r, max(neb.g, neb.b)));
  vec2 dot_ = floor((px - C) / D - vec2(Shift, Body * .5 - .5)); vec3 stars = vec3(0.);
  if (night > .35) {
  for (int l = 0; l < 2; l++) {
    float cs = l == 0 ? 7. : 15.; vec2 c = floor(dot_ / cs), hh = h2(c + float(l) * 37.), at = floor(hh * cs), dd = dot_ - c * cs - at; float m = h1(c + 91. + float(l) * 13.);
    if (dd.x == 0. && dd.y == 0. && m > (l == 0 ? .52 : .35)) { float tw = .72 + .28 * sin(t * (1.2 + 2.5 * hh.x) + hh.y * 40.); stars += mix(vec3(1., .86, .72), mix(vec3(1.), cyan + .35, .5), hh.y) * pow(m, l == 0 ? 7. : 3.) * (l == 0 ? .55 : 1.1) * tw * (1. - .45 * thick); }
  }
  vec2 c3 = floor(dot_ / 46.), h3 = h2(c3 + 5.); float m3 = h1(c3 + 63.);
  if (m3 > .60) { vec2 v = abs(dot_ - (c3 * 46. + 6. + floor(h3 * 34.))); stars += (max(v.x, v.y) == 0. ? 1.5 : 0.) * (.75 + .25 * sin(t * (.8 + h3.x) + h3.y * 30.)) * mix(vec3(1.), cyan + .3, .45); }
  const vec3 GLINT[3] = vec3[3](vec3(-.60, -.135, 0.), vec3(.43, -.175, 2.1), vec3(.70, -.005, 4.2));
  for (int i = 0; i < 3; i++) { vec2 ce = floor(GLINT[i].xy * R.y / D), v = abs(dot_ - ce); float tw = .5 + .5 * sin(t * .9 + GLINT[i].z), len = 3.6 + 2. * tw, arm = max(v.y == 0. ? 1. - v.x / len : 0., v.x == 0. ? 1. - v.y / len : 0.); stars += (arm * arm * 1.4 + .09 * exp(-dot(v, v) / 20.)) * (.65 + .35 * tw) * mix(vec3(1.), cyan + .3, .45); }
  }
  float seen = smoothstep(.35, .95, night) * smoothstep(rb * 1.02, rb * 1.5, r + (born > 0. ? 0. : 1.));

  vec3 sky = neb + stars * seen; float shut = smoothstep(0., .5, Leave), grow = born > 0. ? (.12 + .88 * spring(born)) * (1. - shut) + .001 : 0.;
  float seed = Body * smoothstep(.15, .9, t) * (1. - smoothstep(.95, 1.25, t)), pulse = born > 0. ? exp(-born * 6.5) : 0.;
  float rr = max(0., r - rb * grow), halo = exp(-rr / (rb * .22)) * .42, wide = exp(-rr / (rb * 1.1)) * .22 * smoothstep(0., .25, born) * (1. - shut); halo *= (1. - shut) * smoothstep(0., .25, born) * (1. + .8 * dot(dir, vec2(-.75, -.66)) * .55);
  sky += mix(cyan, vec3(1.), .3) * halo * (Tier == 2 ? 1. : 0.) + mix(blue, cyan, .25) * wide * (Tier == 2 ? 1. : .25);
  float spike = exp(-abs(p.y) / .0016) * exp(-abs(p.x) / (.05 + .25 * pulse)) + exp(-abs(p.x) / .0016) * exp(-abs(p.y) / (.03 + .12 * pulse));
  sky += lin(Warm) * Heat * (1. - Leave) * (exp(-r / .020) * .40 + exp(-r / .07) * .10);
  sky += (exp(-r / (.006 + .030 * seed)) * 2.2 + spike * .9) * seed * mix(cyan, vec3(1.), .6) + pulse * (exp(-r / .055) * 2.4 * mix(cyan, vec3(1.), .6) + exp(-r / .20) * .9 * blue + spike * 1.6);

  sky = sky / (1. + max(0., max(sky.r, max(sky.g, sky.b)) - .7) * .5);
#if PASS == DIM
  float all_ = night; sky *= night;
#else
  vec3 col = mix(moonlit(px, born), sky, night);
#endif
  if (born > 0. && Radius > .5) { ivec2 n = textureSize(BodyTex, 0), f = ivec2(floor((px - C) / D)) + n / 2; if (all(greaterThanEqual(f, ivec2(0))) && all(lessThan(f, n))) { vec4 m = texelFetch(BodyTex, ivec2(f.x, n.y - 1 - f.y), 0) * clear; m.rgb *= m.rgb; if (clear > 0.) m.rgb /= clear; m.rgb += pulse * (.25 + cyan * .9) * m.a * (1. - unlit(Tier, (vec2(f - n / 2) + .5) / Radius)); 
#if PASS == DIM
    sky = sky * (1. - m.a) + m.rgb; all_ = 1. - (1. - night) * (1. - m.a);
#else
    col = col * (1. - m.a) + m.rgb;
#endif
  } }
#if PASS == DIM
  o = vec4(sqrt(clamp(sky, 0., 1.)), all_);
#else
  o = finish(col, px);
#endif
}
#endif
#endif
