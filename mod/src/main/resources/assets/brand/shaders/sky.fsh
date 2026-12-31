#version 330
#ifdef MODERN
#extension GL_ARB_separate_shader_objects : require
#endif

#define GAS 0
#define BODY 1
#define SKY 2
#define DIM 3
#define LAY 4
#define CLOUDS 5
#define SPECKS 6
#define FALL 7

layout(location = 0) out vec4 o;

float h1(vec2 p) { vec3 q = fract(vec3(p.xyx) * .1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
vec2 h2(vec2 p) { vec3 q = fract(vec3(p.xyx) * vec3(.1031, .1030, .0973)); q += dot(q, q.yzx + 33.33); return fract((q.xx + q.yz) * q.zy); }
float vn(vec2 p) { vec2 i = floor(p), f = fract(p), u = f * f * f * (f * (f * 6. - 15.) + 10.); return mix(mix(h1(i), h1(i + vec2(1, 0)), u.x), mix(h1(i + vec2(0, 1)), h1(i + 1.), u.x), u.y); }
const mat2 M = mat2(.8, .6, -.6, .8);
float fbm(vec2 p) { float s = 0., a = .5; for (int i = 0; i < 5; i++) { s += a * vn(p); p = M * p * 2.03 + 7.1; a *= .5; } return s / .97; }
float fbm3(vec2 p) { return (vn(p) * .57 + vn(M * p * 2.03 + 7.1) * .29 + vn(p * 4.1 + 3.7) * .14); }
vec3 lin(vec3 c) { return pow(c, vec3(2.2)); }
float ease(float t) { t = clamp(t, 0., 1.); return 1. - pow(1. - t, 3.); }
float gas(vec2 p, float t) {
  vec2 w = vec2(fbm3(p * 1.3 + vec2(0., t * .02)), fbm3(p * 1.3 + vec2(5.2, 1.3 - t * .017)));
  vec2 q = p + 1.5 * (w - .5);
  float f = fbm(q * vec2(1.15, 1.9) + vec2(t * .012, 0.));
  float r = 1. - abs(2. * fbm3(q * vec2(2.1, 3.6) + 11.) - 1.);
  return f * .92 + r * r * r * r * .13;
}

#if PASS >= CLOUDS
const int MOST = 14, BARS = 3;
const float DENSE = .94, FADE = .64, TAIL = .60, LINGER = .24;

layout(std140) uniform Fall { vec4 Look0; vec4 Look1; vec4 Half; vec4 Look3; vec4 Look4; vec4 Calm; vec4 Look6; vec4 Comet[MOST * 3]; vec4 Bar[BARS * 2]; };

#define R Look0.xy
#define D Look0.z
#define T Look0.w
#define C Look1.xy
#define Come Look1.z
#define Many int(Look1.w + .5)
#define A0 Look3.rgb
#define Bars int(Look3.w + .5)
#define A1 Look4.rgb
#define From(c) Comet[(c) * 3].xy
#define Over(c) Comet[(c) * 3].zw
#define Tip(c) Comet[(c) * 3 + 1].xy
#define Born(c) Comet[(c) * 3 + 1].z
#define Flight(c) Comet[(c) * 3 + 1].w
#define Force(c) Comet[(c) * 3 + 2].x
#define Crystal(c) (Comet[(c) * 3 + 2].y > .5)
#define Step Look4.w
#define Contrast Look6.x

vec2 way(int c, float u) { return mix(mix(From(c), Over(c), u), mix(Over(c), Tip(c), u), u); }
float flown(int c) { return pow(clamp(1. + Born(c) / Flight(c), 0., 1.), 1.9); }

#if PASS == CLOUDS
void main() {
  vec2 px = vec2(gl_FragCoord.x, floor(R.y / Step) - gl_FragCoord.y) * Step, d = px - C, q = vec2(d.x < 0. ? -d.x / Half.x : d.x / Half.y, d.y < 0. ? -d.y / Half.z : d.y / Half.w) / (.55 + .45 * Come);
  float calm = exp(-pow(length(max(max(Calm.xy - px, px - Calm.zw) + .02 * R.y, 0.)) / (.085 * R.y), 2.));
  float far = pow(pow(q.x, 3.) + pow(q.y, 2.6), 1. / 2.8); if (far > 1.) { o = vec4(0.); return; }
  vec2 g = px / R.y; float rough = (fbm3(g * vec2(5., 7.) + vec2(T * .05, 0.)) - .5) * .30 + (fbm3(g * vec2(13., 17.) - T * .04) - .5) * .12, dome = smoothstep(0., FADE, 1. - far - max(rough, -.02) * clamp((1. - far) * 3., 0., 1.)) * Come;
  dome = max(dome, .88 * calm * Come * smoothstep(1., .66, far));
  if (dome <= .001) { o = vec4(0.); return; }
  bool low = C.y > R.y * .5; vec2 bent = vec2(d.x, low ? -d.y : d.y) / R.y + vec2(1.6, .13 - (low ? R.y - Calm.y : Calm.w) / R.y); float shock = 0., lamp = 0.;
  for (int c = 0; c < Many; c++) {
    vec2 off = (px - (Born(c) < 0. ? way(c, flown(c)) : Tip(c))) / R.y; float r = length(off);
    if (Born(c) < 0.) lamp += (Crystal(c) ? .30 : .55) * Force(c) * smoothstep(0., .3, Flight(c) + Born(c)) / (1. + pow(r / .045, 2.));
    else {
      float ring = .15 * (1. - exp(-Born(c) * 5.)), kick = exp(-Born(c) * 3.8) * Force(c), edge = exp(-pow((r - ring) / .03, 2.)); if (low) off.y = -off.y;
      bent -= off / max(r, 1e-4) * .055 * kick * edge; shock += kick * edge; lamp += .10 * Force(c) * exp(-Born(c) * .9) / (1. + pow(r / .045, 2.)) + 1.6 * exp(-Born(c) * 2.8) * Force(c) / (1. + pow(r / (.045 + .05 * exp(-Born(c) * 3.)), 2.));
    }
  }
  float f = gas(bent * 5.2 + 2.7, T * 1.5), lift = f - gas((bent + normalize(bent - vec2(1.7, .06) + 1e-4) * .02) * 5.2 + 2.7, T * 1.5), lane = exp(-pow((bent.y * 5.2 - .75 + .45 * sin(bent.x * 7.)) / .60, 2.)), dust = smoothstep(.46, .74, fbm(bent * vec2(9., 15.) + 21.));
  vec3 blue = lin(A0), cyan = lin(A1), rose = lin(mix(vec3(.66, .30, .90), A0, .3)), deep = lin(vec3(.040, .048, .125));
  float body = smoothstep(.34, .80, f) * (.30 + .85 * lane);
  vec3 neb = deep * (.5 + .9 * f) + mix(blue, rose, smoothstep(.32, .70, fbm3(bent * 8. + 31.)) * .75) * body * .26 + cyan * smoothstep(.55, .95, f) * lane * .22;
  neb *= 1. - .7 * dust * (.35 + .65 * lane); neb *= .35 + .7 * clamp(1. + lift * 8., 0., 2.4);
  neb = mix(neb, deep * (.55 + .7 * f) + blue * .022 * body, (.80 + .20 * Contrast) * calm); lamp *= 1. - (.45 + .55 * Contrast) * calm; shock *= 1. - .5 * calm;
  neb += mix(rose, cyan, .45) * lamp * (.10 + 1.5 * body) + blue * lamp * .14 + mix(rose, cyan, .5) * shock * (.10 + .8 * body);
  float most = max(neb.r, max(neb.g, neb.b)); o = vec4(sqrt(clamp(neb / max(most, 1.), 0., 1.)), mix(DENSE, 1., Contrast) * smoothstep(0., mix(1., .55, Contrast), dome));
}

#elif PASS == SPECKS
void main() {
  vec2 cell = floor(vec2(gl_FragCoord.x, ceil(R.y / D) - gl_FragCoord.y)), px = (cell + .5) * D; vec3 add = vec3(0.), cyan = lin(A1), rose = lin(mix(vec3(.66, .30, .90), A0, .3));
  for (int c = 0; c < Many; c++) {
    float u = Born(c) < 0. ? flown(c) : 1., P = Force(c), old0 = Flight(c) + Born(c);
    if (Born(c) < .5) for (int i = 0; i < (Crystal(c) ? 7 : int(26. * P)); i++) {
      float at = (float(i) + h1(vec2(i, 2. + float(c)))) / (Crystal(c) ? 7. : 26.), old = old0 - Flight(c) * pow(at, 1. / 1.9); if (old < .02 || old > .5) continue;
      vec2 p = way(c, at) + (h2(vec2(i, 5.)) - .5) * vec2(.14, .083) * R.y * old + vec2(0., .176 * R.y) * old * old, k = abs(cell - floor(p / D)); float big = h1(vec2(i, 9.)) > .7 && old < .16 ? 1. : 0.;
      if (max(k.x, k.y) <= big) add += mix(cyan + .4, rose * 1.6, old / .5) * (1. - old / .5) * 1.5;
    }
    if (Born(c) <= 0. || Born(c) > 1.1 || length(px - Tip(c)) > .32 * R.y) continue;
    for (int i = 0; i < (Crystal(c) ? P > .5 ? 26 : 9 : int(44. * P)); i++) {
      float turn = 3.1416 * (1.02 + 1.05 * h1(vec2(i, 1. + float(c)))), speed = (.18 + .54 * pow(h1(vec2(i, 3.)), 1.6)) * R.y * (.6 + .4 * P), life = .36 + .6 * h1(vec2(i, 4.)), old = Born(c) - .05 * h1(vec2(i, 8.)); if (old < 0. || old > life) continue;
      float k = old / life, big = h1(vec2(i, 9.)) > .6 && k < .45 ? 1. : 0.; vec2 p = Tip(c) + vec2(cos(turn), sin(turn) * .8) * speed * (1. - exp(-old * 3.6)) / 3.6 + vec2(0., .36 * R.y) * old * old, m = abs(cell - floor(p / D));
      if (max(m.x, m.y) <= big) add += mix(vec3(1.4), mix(cyan * 1.5, rose * 1.8, h1(vec2(i, 6.))), smoothstep(.05, .5, k)) * (1. - k * k);
    }
  }
  o = vec4(sqrt(clamp(add * .25, 0., 1.)), 1.);
}

#else
uniform sampler2D Gas;
uniform sampler2D Body;

void main() {
  vec2 px = vec2(gl_FragCoord.x, R.y - gl_FragCoord.y), cell = floor(px / D); vec4 low = textureLod(Gas, gl_FragCoord.xy / R, 0.); vec3 blue = lin(A0), cyan = lin(A1), rose = lin(mix(vec3(.66, .30, .90), A0, .3)), stars = vec3(0.);
  if (low.a > .2) for (int l = 0; l < 2; l++) {
    float cs = l == 0 ? 8. : 17.; vec2 c = floor(cell / cs), hh = h2(c + float(l) * 37.), at = floor(hh * cs), dd = cell - c * cs - at; float m = h1(c + 91. + float(l) * 13.);
    if (dd == vec2(0.) && m > .45) stars += mix(vec3(1., .88, .78), cyan + .3, hh.y) * pow(m, 4.) * (l == 0 ? .5 : 1.2) * (.65 + .35 * sin(T * (1.5 + 3. * hh.x) + hh.y * 40.));
  }
  vec4 sum = vec4(pow(clamp(low.rgb * low.rgb + stars * smoothstep(.25, .75, low.a) * (1. - (.75 + .25 * Contrast) * (1. - smoothstep(0., .03 * R.y, length(max(max(Calm.xy - px, px - Calm.zw), 0.))))), 0., 1.), vec3(1. / 2.2)), 1.) * low.a;
  vec3 add = texelFetch(Body, ivec2(cell.x, textureSize(Body, 0).y - 1 - int(cell.y)), 0).rgb; add *= add * 4.;
  for (int c = 0; c < Many; c++) {
    float born = Born(c), P = Force(c), old = Flight(c) + born; if (old <= 0. || born > 1.4) continue;
    if (Crystal(c) && born < 0.) { float d = length(px - way(c, flown(c))) / R.y; add += mix(rose, blue, .35) * exp(-d / .013) * .34 * smoothstep(0., .15, old); }
    if (!Crystal(c) && born < LINGER) {
      float u = flown(c), tail = min(u, TAIL * smoothstep(0., .35, old / Flight(c))), gone = clamp(born / LINGER, 0., 1.), last = u - tail * (1. - gone), room = .10 * R.y; vec2 lo = min(min(From(c), Over(c)), Tip(c)) - room, hi = max(max(From(c), Over(c)), Tip(c)) + room;
      if (all(greaterThan(px, lo)) && all(lessThan(px, hi))) {
        float at = u, best = 1e9; for (int i = 0; i < 9; i++) { float one = mix(last, u, float(i) / 8.); vec2 e = px - way(c, one); float d = dot(e, e); if (d < best) { best = d; at = one; } }
        vec2 bow = From(c) - 2. * Over(c) + Tip(c), run = Over(c) - From(c); for (int i = 0; i < 3; i++) { vec2 e = way(c, at) - px, v = 2. * (run + bow * at); at = clamp(at - dot(e, v) / max(dot(v, v) + 2. * dot(e, bow), 1.), last, u); }
        vec2 v = normalize(run + bow * at + 1e-4), n = vec2(-v.y, v.x), e = px - way(c, at); float unit = R.y / 1080., b = clamp((u - at) / max(tail, 1e-3), 0., 1.), beyond = dot(e, v) / unit, wob = (fbm3(vec2(at * 26. - T * 7., 3.)) - .5) * 26. * b;
        float side = dot(e, n) / unit - wob * .5, wide = mix(10., 2.4, pow(b, .6)) * (.45 + .6 * P), s = pow(1. - b, 1.7) * (1. - gone) * exp(-pow(beyond / 9., 2.)) * smoothstep(0., .06, u - last), grit = .35 + 1.3 * fbm3(vec2(side * .16 + 9., at * 60. - T * 22.));
        add += (mix(mix(rose, blue, .45), cyan, pow(1. - b, 2.)) * 1.5 + pow(1. - b, 7.) * 1.6) * exp(-pow(side / wide, 2.)) * s * grit * 1.8 + mix(rose, blue, .4) * exp(-pow(side / (wide * 3.2), 2.)) * s * .32;
      }
      if (born < 0.) { vec2 e = (px - way(c, u)) / R.y; float d = length(e), tw = .8 + .2 * sin(T * 60.), near = smoothstep(.20, .10, d); add += near * (3. * tw * exp(-d / (.0044 * P)) + cyan * exp(-d / (.016 * P)) + rose * exp(-d / (.036 * P)) * .3) * smoothstep(0., .12, old) + near * (exp(-abs(e.y) / .0011) * exp(-abs(e.x) / (.02 * P)) + exp(-abs(e.x) / .0011) * exp(-abs(e.y) / (.015 * P))) * vec3(.9, .95, 1.) * tw; }
    }
    if (born > 0.) {
      vec2 off = (px - Tip(c)) / R.y; float r = length(off), near = smoothstep(.29, .05, r), held = max(born - .035, 0.), flash = exp(-held * 10.) * P, slow = exp(-held * 5.) * P, ring = .15 * (1. - exp(-born * 5.));
      add += near * (exp(-r / .014) * 4.2 * flash + cyan * exp(-r / .038) * 1.7 * flash + mix(blue, rose, .5) * exp(-r / .062) * slow * .9);
      add += near * (exp(-abs(off.y) / .0014) * exp(-abs(off.x) / (.022 + .13 * slow)) * 2.4 + exp(-abs(off.x) / .0013) * exp(-abs(off.y) / (.014 + .04 * slow)) * 1.5) * mix(cyan, vec3(1.), .6) * slow;
      add += near * mix(cyan, vec3(1.), .5) * exp(-pow((r - ring) / .0026, 2.)) * exp(-born * 5.4) * P * step(.5, P) * 1.2;
    }
  }
  for (int i = 0; i < Bars; i++) {
    vec4 bar = Bar[i * 2], run = Bar[i * 2 + 1]; float seen = Bar[i * 2 + 1].w, born = run.z, done = step(.999, run.y); if (abs(px.y - (bar.y + bar.w) * .5) > .06 * R.y) continue;
    vec2 a = floor(bar.xy / D + .5), b = floor(bar.zw / D + .5); bool in_ = all(greaterThanEqual(cell, a)) && all(lessThan(cell, b));
    float grown = born > 0. ? 1. - exp(-born * 8.) * cos(born * 13.) : 0., share = clamp(mix(run.x, run.y, grown), 0., 1.), edge = a.x + share * (b.x - a.x), over_ = max(max(a.x - cell.x, cell.x - b.x + 1.), max(a.y - cell.y, cell.y - b.y + 1.)), hot = born > 0. ? exp(-born * 5.) : 0.;
    if (over_ == 1.) sum = mix(sum, vec4(mix(vec3(.012, .016, .05), vec3(.55, .62, 1.), hot * .8), 1.), .8 * seen);
    if (in_) {
      float v = (cell.x - a.x + .5) / (b.x - a.x); vec3 fill = mix(mix(blue * .9, rose, .35), cyan, pow(clamp(v / max(share, .01), 0., 1.), 2.2)); fill = mix(fill, vec3(1.), clamp((cell.y == a.y ? .30 : 0.) + .85 * hot * smoothstep(run.x - .04, run.y, v), 0., 1.));
      fill = mix(fill, vec3(1.), .8 * done * (born > 0. ? exp(-pow((v - (born - .25) * 1.6) / .10, 2.)) : 0.)); sum = mix(sum, vec4(pow(clamp(mix(lin(vec3(.13, .16, .34)), fill, step(cell.x + .5, edge)), 0., 1.), vec3(1. / 2.2)), 1.), seen);
    }
    float mid = (bar.y + bar.w) * .5; add += cyan * exp(-length((px - vec2(edge * D, mid)) / vec2(1.3, 1.)) / R.y / .007) * (.40 + 1.3 * hot) * seen * step(.001, share) + mix(blue, rose, .3 + .3 * done) * exp(-abs(px.y - mid) / R.y / .007) * smoothstep(bar.x - 8., bar.x + 20., px.x) * step(px.x, edge * D) * (.22 + .25 * done * step(0., born)) * seen;
  }
  float amount = max(add.r, max(add.g, add.b)); vec3 glow = pow(clamp(add / (1. + max(0., amount - .85) * .75), 0., 1.), vec3(1. / 2.2)); float ga = clamp(max(glow.r, max(glow.g, glow.b)) * 1.05 - .05, 0., 1.);
  sum.rgb = sum.rgb * (1. - ga * .75) + glow * ga * .95; sum.a = max(sum.a, ga * ga * ga * .92); o = vec4(min(sum.rgb + (h1(gl_FragCoord.xy + fract(T) * 61.) - .5) / 255. * sum.a, vec3(1.)), sum.a);
}
#endif
#else
const vec2 EDGE = vec2(.57, .80), CURVE = vec2(2.3, 2.1);
const float DENSE = .92, FADE = .60;

layout(std140) uniform SkyNow { vec4 Now0; vec4 Now1; };
layout(std140) uniform SkyLook { vec4 Look0; vec4 Look1; vec4 Look2; vec4 Look3; vec4 Look4; };

#define T Now0.x
#define Leave Now0.y
#define Fade Now0.z
#define Scale Now0.w
#define C Now1.xy
#define R Look0.xy
#define D Look0.z
#define Step Look0.w
#define Tier int(Look1.x + .5)
#define Left Look1.y
#define Done Look1.z
#define Size ivec2(Look2.xy)
#define Shrink Look2.z
#define Lift Look2.w
#define A0 Look3.rgb
#define A1 Look4.rgb

#if PASS == GAS
void main() {
  vec2 px = vec2(gl_FragCoord.x, floor(R.y / Step) - gl_FragCoord.y) * Step, p = (px - C) / R.y; float t = T, born = t - Done, open = ease(t / .8), come = open * (1. - Leave);
  vec2 q = vec2(abs(px.x / R.x - .5) / (EDGE.x * (.72 + .28 * come)), px.y / R.y / EDGE.y + 1. - come); float far = pow(pow(q.x, CURVE.x) + pow(q.y, CURVE.y), 1. / CURVE.x);
  float rough = (fbm3(vec2(p.x * 2.2 + 4., p.y * 3. - t * .02)) - .5) * .26 + (fbm3(vec2(p.x * 6. - t * .02, p.y * 8.)) - .5) * .10, dome = smoothstep(0., FADE, 1. - far - rough * clamp((1. - far) * 3., 0., 1.) * smoothstep(-.1, .5, q.y + q.x));
  if (dome <= .001) { o = vec4(0.); return; }
  float r = length(p), ring = born > 0. ? .62 * (1. - exp(-born * 2.6)) : -1., kick = born > 0. ? exp(-born * 2.4)  : 0.; vec2 dir = p / max(r, 1e-4), g = p - dir * .055 * kick * exp(-pow((r - ring) / .06, 2.));
  mat2 rot = mat2(.94, -.34, .34, .94); vec2 at = rot * g * 2.6 + vec2(3.1, 1.7);
  float f = gas(at, t), lift = f - gas(at + rot * (-dir) * .16, t), lane = exp(-pow((rot * g).y / .15 + .3 * sin(g.x * 4.5 + .6), 2.)), dust = smoothstep(.44, .72, fbm(rot * g * vec2(4.2, 7.5) + 21.));
  float body = smoothstep(.36, .80, f) * (.20 + .95 * lane), light = 1. / (1. + pow(r / .135, 2.)), hot = smoothstep(.55, .98, f) * lane;
  vec3 deep = lin(mix(vec3(.030, .040, .150), A0, .09)), blue = lin(A0), cyan = lin(A1), rose = lin(mix(vec3(.62, .30, .86), A0, .35));
  vec3 neb = deep * (.35 + .9 * f) + mix(blue, rose, smoothstep(.35, .75, fbm3(g * 4. + 31.)) * .55) * body * .40 + cyan * hot * .42;
  neb *= 1. - .78 * dust * (.35 + .65 * lane); neb *= .30 + .72 * clamp(1. + lift * 9., 0., 2.6); neb *= .40 + 2.1 * light;
  neb *= 1.15 * (1. - .62 * smoothstep(0., .6, born) * (1. - smoothstep(0., .5, Leave)) * exp(-pow(r / .21, 2.)));
  neb += (cyan * exp(-pow((r - ring) / .010, 2.)) * .7 + blue * exp(-pow((r - ring) / .06, 2.)) * .5) * kick * (.35 + 1.1 * body);
  float most = max(neb.r, max(neb.g, neb.b)); if (most > .45) neb = mix(neb / most, vec3(.74, .81, 1.), .62 * (1. - exp((.45 - most) * .42))) * (1. - .55 * exp((.45 - most) / .55));
  o = vec4(sqrt(clamp(mix(neb, lin(mix(vec3(.13, .20, .56), A0, .25)), .55 * (1. - dome)), 0., 1.)), DENSE * dome);
}

#elif PASS == BODY
uniform sampler2D Peaks;
const vec2 CELL = vec2(144., 96.);

vec4 peak(vec2 p) {
  vec2 at = floor(p / Scale + CELL * .5); if (any(lessThan(at, vec2(0.))) || any(greaterThanEqual(at, CELL))) return vec4(0.); vec3 s = texelFetch(Peaks, ivec2(at) + ivec2(CELL) * ivec2(Tier % 3, Tier / 3), 0).rgb;
  float cover = floor(clamp(s.g + (fbm3(at / vec2(17., 7.) + vec2(T * .22, 0.)) - .5) * 2.2 * s.g * (1. - s.g), 0., 1.) * 9. + .5) / 9.;
  vec3 dark = mix(vec3(.030, .045, .11), A0, .07), mid = mix(vec3(.30, .42, .68), A0, .14), high = mix(vec3(.96, .985, 1.), A1, .10), c = pow(mix(mix(lin(dark), lin(mid), smoothstep(0., .55, s.r)), lin(high), smoothstep(.42, .95, s.r)), vec3(1. / 2.2));
  c = mix(mix(vec3(.22, .29, .62), A0, .3), c, smoothstep(0., .9, cover)); return vec4(c * cover + mix(A0, A1, .45) * s.b * .42 * (1. - cover), max(cover, s.b * .42));
}

void main() {
  vec2 f = floor(vec2(gl_FragCoord.x - Left, Shrink > 0. ? float(Size.y) - gl_FragCoord.y : gl_FragCoord.y)); if (any(lessThan(f, vec2(0.))) || any(greaterThanEqual(f, vec2(Size)))) discard;
  int many = Scale < 1. ? 4 : 1; vec4 s = vec4(0.); for (int i = 0; i < many * many; i++) s += peak(f + (vec2(i % many, i / many) + .5) / float(many) - vec2(Size) * .5 + vec2(0., Lift * Scale)); s /= float(many * many);
  o = Shrink > 0. ? s : vec4(s.rgb / max(s.a, 1e-4), s.a);
}

#elif PASS == LAY
uniform sampler2D Gas;

void main() { o = textureLod(Gas, gl_FragCoord.xy / (R * Shrink), 0.); }

#else
uniform sampler2D Gas;
uniform sampler2D Body;
const int BURSTS = 9;
const float FIRST = 1.5, EACH = .42;

void main() {
  vec2 px = vec2(gl_FragCoord.x, R.y - gl_FragCoord.y), p = (px - C) / R.y; float t = T, born = t - Done, r = length(p); vec4 low = textureLod(Gas, gl_FragCoord.xy / R, 0.); float night = low.a; if (night <= 0.) { o = vec4(0.); return; }
  vec3 neb = low.rgb * low.rgb, blue = lin(A0), cyan = lin(A1), stars = vec3(0.); float thick = smoothstep(.02, .30, max(neb.r, max(neb.g, neb.b))); vec2 dot_ = floor((px - C) / D);
  if (night > .12) {
  for (int l = 0; l < 2; l++) {
    float cs = l == 0 ? 7. : 15.; vec2 c = floor(dot_ / cs), hh = h2(c + float(l) * 37.), at = floor(hh * cs), dd = dot_ - c * cs - at; float m = h1(c + 91. + float(l) * 13.);
    if (dd.x == 0. && dd.y == 0. && m > (l == 0 ? .52 : .35)) { float tw = .72 + .28 * sin(t * (1.2 + 2.5 * hh.x) + hh.y * 40.); stars += mix(vec3(1., .86, .72), mix(vec3(1.), cyan + .35, .5), hh.y) * pow(m, l == 0 ? 7. : 3.) * (l == 0 ? .55 : 1.1) * tw * (1. - .45 * thick); }
  }
  vec2 c3 = floor(dot_ / 46.), h3 = h2(c3 + 5.); float m3 = h1(c3 + 63.);
  if (m3 > .60) { vec2 v = abs(dot_ - (c3 * 46. + 6. + floor(h3 * 34.))); stars += (max(v.x, v.y) == 0. ? 1.5 : 0.) * (.75 + .25 * sin(t * (.8 + h3.x) + h3.y * 30.)) * mix(vec3(1.), cyan + .3, .45); }
  const vec3 GLINT[3] = vec3[3](vec3(-.60, -.135, 0.), vec3(.43, -.175, 2.1), vec3(.70, -.005, 4.2));
  for (int i = 0; i < 3; i++) { vec2 ce = floor(GLINT[i].xy * R.y / D), v = abs(dot_ - ce); float tw = .5 + .5 * sin(t * .9 + GLINT[i].z), len = 3.6 + 2. * tw, arm = max(v.y == 0. ? 1. - v.x / len : 0., v.x == 0. ? 1. - v.y / len : 0.); stars += (arm * arm * 1.4 + .09 * exp(-dot(v, v) / 20.)) * (.65 + .35 * tw) * mix(vec3(1.), cyan + .3, .45); }
  }

  vec3 fire = vec3(0.);
  if (t < Done) for (int i = 0; i < 3; i++) {
    float late = .10 + .09 * float(i), u = pow(clamp((t - late) / (Done - late), 0., 1.), 1.8), a = i == 0 ? -2.62 : i == 1 ? -.40 : -1.15; if (u <= 0.) continue;
    vec2 dir = vec2(cos(a), sin(a)), e = p - dir * .95 * (1. - u); float along = dot(e, dir), side = abs(e.x * dir.y - e.y * dir.x), wide = .0022 + .0075 * clamp(along / .10, 0., 1.);
    fire += (exp(-length(e) / .0075) * 3.4 + mix(cyan, rose, .35) * smoothstep(-.002, .004, along) * exp(-along / (.05 + .16 * u)) * exp(-pow(side / wide, 2.)) * 2.4) * smoothstep(0., .10, u);
  }
  for (int i = 0; i < BURSTS; i++) {
    float age = t - FIRST - EACH * float(i); if (age < -.34 || age > 1.7) continue;
    vec2 h = h2(vec2(float(i) * 5.7 + 1., Look1.x + 3.)), mid = vec2((i % 2 == 0 ? -1. : 1.) * (.27 + .40 * h.x), -.11 + .25 * h.y); vec3 tint = i % 3 == 0 ? cyan * 1.2 + .15 : i % 3 == 1 ? blue * 2.4 + .10 : rose * 2.2 + .12;
    if (age < 0.) { for (int s = 0; s < 4; s++) if (dot_ == floor((mid + vec2(0., .22 * pow((-age + .018 * float(s)) / .34, 2.))) * R.y / D)) fire += tint * (1.8 - .45 * float(s)); continue; }
    float size = .085 + .055 * h1(h * 31.), far = length(p - mid); if (far > size * 1.6) continue; fire += (tint + .4) * (exp(-far / .022) * 2.2 + exp(-far / .06) * .7) * exp(-age * 8.);
    for (int k = 0; k < 20; k++) {
      float a = 6.2832 * (float(k) + h.x) / 20., reach = size * (k % 2 == 0 ? 1. : .62), dim = (1. - smoothstep(.65, 1.7, age)) * (k % 4 == 0 ? .55 + .45 * sin(t * 34. + float(k)) : 1.);
      for (int s = 0; s < 4; s++) { float old = max(age - .045 * float(s), 0.); if (dot_ == floor((mid + vec2(cos(a), sin(a)) * reach * (1. - exp(-old * 4.4)) + vec2(0., .045 * old * old)) * R.y / D)) fire += (s == 0 ? tint * 1.6 + .5 : tint * (1.1 - .3 * float(s))) * dim; }
    }
  }

  vec3 sky = neb + stars * 1.15 * smoothstep(.12, .62, night) + fire * smoothstep(.08, .45, night);
  float seed = smoothstep(.15, .9, t) * (1. - smoothstep(.95, 1.25, t)), pulse = born > 0. ? exp(-born * 6.5)  : 0., spike = exp(-abs(p.y) / .0016) * exp(-abs(p.x) / (.05 + .25 * pulse)) + exp(-abs(p.x) / .0016) * exp(-abs(p.y) / (.03 + .12 * pulse));
  vec3 white = mix(cyan, vec3(1.), .6), near = mix(white, blue * 1.3, smoothstep(.015, .10, r)); sky += (exp(-r / (.006 + .030 * seed)) * 2.2 * near + spike * .9 * white) * seed + pulse * (exp(-r / .055) * 2.4 * near + exp(-r / .20) * .9 * blue + spike * 1.6);
  float most = max(sky.r, max(sky.g, sky.b)); sky /= max(most, 1. + max(0., most - .7) * .5);
  vec4 sum = vec4(pow(clamp(sky, 0., 1.), vec3(1. / 2.2)) + (h1(gl_FragCoord.xy + fract(t) * 61.) - .5) / 255., 1.) * night; ivec2 n = textureSize(Body, 0), f = ivec2(dot_) + n / 2;
  if (sum.a > 0. && f.x >= 0 && f.y >= 0 && f.x < n.x && f.y < n.y && Scale > 0.) { vec4 m = texelFetch(Body, ivec2(f.x, n.y - 1 - f.y), 0); m.rgb = min(m.rgb + pulse * .6 * m.a, vec3(m.a)); m *= smoothstep(0., .25, night); sum = sum * (1. - m.a) + m; }
  o = sum * Fade;
}
#endif
#endif
