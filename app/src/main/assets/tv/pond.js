'use strict';
// 3. jelenet: kerti tó felülről – aranyhalak és koi, szitakötő, tavirózsalevelek, hullámgyűrűk.
const KOI = [
  { base: '#ee7a18', dark: '#a8430a', light: '#ffc061', spots: [] },
  { base: '#f1ebe0', dark: '#a9a398', light: '#ffffff', spots: ['#d8451a', '#d8451a', '#d8451a'] },
  { base: '#e8c23c', dark: '#96741a', light: '#fff0a8', spots: [] },
  { base: '#d9d4c8', dark: '#8b877c', light: '#fbf8ee', spots: ['#1c1a18', '#d8451a', '#1c1a18'] },
  { base: '#d43d17', dark: '#7c1c06', light: '#ff8a50', spots: ['#f4eee2'] },
];
class Koi {
  constructor(scene, i, len) {
    this.sc = scene; this.kind = KIND.FISH; this.c = KOI[i % KOI.length]; this.len = len; this.seed = i * 7 + 1; this.t = i * 3; this.present = true;
    this.x = R(100, W - 100); this.y = R(100, H - 100); this.a = R(0, TAU); this.v = 70; this.phase = 0; this.dart = 0; this.depth = i % 2 ? 0.88 : 1;
    this.seg = Array.from({ length: 16 }, (_, k) => ({ x: this.x - Math.cos(this.a) * k * len / 16, y: this.y - Math.sin(this.a) * k * len / 16 }));
    const rnd = rng(this.seed * 13); this.patch = this.c.spots.map(col => ({ col, at: 1 + Math.floor(rnd() * 9), off: rnd() - 0.5, r: 0.5 + rnd() * 0.5 }));
  }
  get moving() { return this.v > 30; }
  width(k) { const u = k / 15; return this.len * 0.13 * (u < 0.3 ? 0.62 + Math.sin(u / 0.3 * Math.PI / 2) * 0.38 : Math.pow(1 - (u - 0.3) / 0.7, 0.85) * 0.86 + 0.14); }
  update(dt) {
    this.t += dt; this.dart -= dt;
    let turn = noise(this.t * 0.55, this.seed) * 1.3;
    const m = 130;
    if (this.x < m || this.x > W - m || this.y < m || this.y > H - m) { const ta = Math.atan2(H / 2 - this.y, W / 2 - this.x); turn += Math.atan2(Math.sin(ta - this.a), Math.cos(ta - this.a)) * 1.6; }
    const food = this.sc.food;
    if (food && this.dart <= 0) { const d = Math.hypot(food.x - this.x, food.y - this.y); if (d < 420) { const ta = Math.atan2(food.y - this.y, food.x - this.x); turn += Math.atan2(Math.sin(ta - this.a), Math.cos(ta - this.a)) * 2.4; if (d < 30) this.sc.eat(); } }
    this.a += turn * dt;
    const want = this.dart > 0 ? 430 : 45 + 75 * Math.max(0, noise(this.t * 0.4, this.seed + 2) + 0.4);
    this.v += (want - this.v) * Math.min(1, dt * (this.dart > 0 ? 9 : 1.6));
    this.x = clamp(this.x + Math.cos(this.a) * this.v * dt, 20, W - 20); this.y = clamp(this.y + Math.sin(this.a) * this.v * dt, 20, H - 20);
    this.phase += dt * (3 + this.v / 24);
    const L = this.len / 16; this.seg[0] = { x: this.x, y: this.y };
    for (let k = 1; k < 16; k++) { const p = this.seg[k], q = this.seg[k - 1]; const d = Math.hypot(p.x - q.x, p.y - q.y) || 1; p.x = q.x + (p.x - q.x) / d * L; p.y = q.y + (p.y - q.y) / d * L; }
  }
  touch(x, y) { const m = this.seg[5]; if (Math.hypot(x - m.x, y - m.y) < this.len * 0.42) { this.dart = 0.9; this.a = Math.atan2(m.y - y, m.x - x); this.sc.splash(x, y); return true; } return false; }
  outline() {
    const pts = this.seg.map((p, k) => { const q = this.seg[Math.max(0, k - 1)], r = this.seg[Math.min(15, k + 1)]; const a = Math.atan2(q.y - r.y, q.x - r.x), w = Math.sin(this.phase - k * 0.45) * this.len * 0.045 * Math.pow(k / 15, 1.6); return { x: p.x - Math.sin(a) * w, y: p.y + Math.cos(a) * w, a, w: this.width(k) }; });
    return pts;
  }
  draw(g) {
    const p = this.outline(), c = this.c, L = this.len;
    const bodyPath = () => { const h = p[0]; g.beginPath(); g.moveTo(h.x + Math.cos(h.a) * h.w * 0.9, h.y + Math.sin(h.a) * h.w * 0.9);
      for (let k = 0; k < 16; k++) g.lineTo(p[k].x - Math.sin(p[k].a) * p[k].w, p[k].y + Math.cos(p[k].a) * p[k].w);
      for (let k = 15; k >= 0; k--) g.lineTo(p[k].x + Math.sin(p[k].a) * p[k].w, p[k].y - Math.cos(p[k].a) * p[k].w);
      g.closePath(); };
    // árnyék a fenéken
    g.save(); g.translate(34, 46); g.globalAlpha = 0.28; bodyPath(); g.fillStyle = '#000'; g.fill(); g.restore();
    g.save(); g.globalAlpha = this.depth;
    const fin = (k, side, size, sweep) => { const s = p[k]; g.save(); g.translate(s.x - Math.sin(s.a) * s.w * side * 0.85, s.y + Math.cos(s.a) * s.w * side * 0.85); g.rotate(s.a + side * (sweep + Math.sin(this.phase * 0.8 + k) * 0.22)); g.fillStyle = lin(g, 0, 0, -size, 0, [[0, c.base], [1, 'rgba(255,240,220,.18)']]); g.beginPath(); g.moveTo(0, 0); g.bezierCurveTo(-size * 0.2, side * size * 0.25, -size * 0.9, side * size * 0.35, -size, side * size * 0.05); g.quadraticCurveTo(-size * 0.55, -side * size * 0.1, 0, 0); g.fill(); g.strokeStyle = 'rgba(255,255,255,.3)'; g.lineWidth = 0.9; for (let i = 0; i < 6; i++) { g.beginPath(); g.moveTo(0, 0); g.lineTo(-size * 0.92, side * size * (0.02 + i * 0.045)); g.stroke(); } g.restore(); };
    fin(4, 1, L * 0.24, 0.85); fin(4, -1, L * 0.24, 0.85); fin(9, 1, L * 0.13, 0.6); fin(9, -1, L * 0.13, 0.6);
    // farokúszó
    const e = p[15], tw = Math.sin(this.phase - 7.6) * 0.4;
    g.save(); g.translate(e.x, e.y); g.rotate(e.a + tw); g.fillStyle = lin(g, 0, 0, -L * 0.32, 0, [[0, c.base], [1, 'rgba(255,235,210,.15)']]); g.beginPath(); g.moveTo(6, 0); g.bezierCurveTo(-L * 0.08, -L * 0.03, -L * 0.2, -L * 0.17, -L * 0.32, -L * 0.13); g.quadraticCurveTo(-L * 0.2, 0, -L * 0.3, L * 0.14); g.bezierCurveTo(-L * 0.18, L * 0.15, -L * 0.08, L * 0.03, 6, 0); g.fill(); g.strokeStyle = 'rgba(255,255,255,.3)'; g.lineWidth = 0.9; for (let i = -4; i <= 4; i++) { g.beginPath(); g.moveTo(0, 0); g.quadraticCurveTo(-L * 0.14, i * L * 0.012, -L * 0.29, i * L * 0.033); g.stroke(); } g.restore();
    bodyPath(); g.fillStyle = c.base; g.fill();
    g.save(); bodyPath(); g.clip();
    for (const s of this.patch) { const q = p[s.at]; g.fillStyle = s.col; ell(g, q.x - Math.sin(q.a) * q.w * s.off, q.y + Math.cos(q.a) * q.w * s.off, L * 0.11 * s.r, L * 0.085 * s.r, q.a); g.fill(); ell(g, q.x + Math.cos(q.a) * L * 0.05, q.y + Math.sin(q.a) * L * 0.05 + 4, L * 0.05 * s.r, L * 0.06 * s.r, q.a + 1); g.fill(); }
    // pikkelyek
    g.strokeStyle = 'rgba(60,25,0,.22)'; g.lineWidth = 1;
    for (let k = 3; k < 14; k++) { const q = p[k]; for (let j = -3; j <= 3; j++) { const off = (j + (k % 2) * 0.5) * q.w * 0.27; g.beginPath(); g.arc(q.x - Math.sin(q.a) * off, q.y + Math.cos(q.a) * off, L * 0.022, q.a + Math.PI - 1.3, q.a + Math.PI + 1.3); g.stroke(); } }
    // oldalárnyék és háti csillanás
    g.lineJoin = 'round'; bodyPath(); g.strokeStyle = 'rgba(40,12,0,.34)'; g.lineWidth = L * 0.07; g.stroke(); g.lineWidth = L * 0.03; g.stroke();
    g.lineCap = 'round'; g.strokeStyle = 'rgba(255,250,230,.3)'; g.lineWidth = L * 0.05; g.beginPath(); g.moveTo(p[1].x, p[1].y); for (let k = 2; k < 12; k++) g.lineTo(p[k].x, p[k].y); g.stroke(); g.lineWidth = L * 0.015; g.stroke();
    g.restore();
    // hátúszó, fej
    g.strokeStyle = c.dark; g.globalAlpha = 0.75 * this.depth; g.lineWidth = 3; g.beginPath(); g.moveTo(p[5].x, p[5].y); for (let k = 6; k < 11; k++) g.lineTo(p[k].x, p[k].y); g.stroke(); g.globalAlpha = this.depth;
    const h = p[0];
    g.save(); g.translate(h.x, h.y); g.rotate(h.a);
    for (const s of [-1, 1]) { eye(g, -L * 0.005, s * h.w * 0.76, L * 0.021); g.strokeStyle = 'rgba(70,30,5,.35)'; g.lineWidth = 1.6; g.beginPath(); g.arc(-L * 0.085, s * h.w * 0.2, h.w * 0.78, s > 0 ? 0.3 : -1.4, s > 0 ? 1.4 : -0.3); g.stroke(); g.strokeStyle = c.dark; g.lineWidth = 2; g.beginPath(); g.moveTo(h.w * 0.8, s * h.w * 0.25); g.quadraticCurveTo(h.w * 1.25, s * h.w * 0.5, h.w * 1.05, s * h.w * 0.95 + Math.sin(this.t * 3 + s) * 3); g.stroke(); }
    g.restore();
    g.restore();
  }
}
class Dragonfly {
  constructor(scene) { this.sc = scene; this.kind = KIND.INSECT; this.x = -100; this.y = 200; this.tx = 300; this.ty = 260; this.t = 0; this.hover = 0; this.a = 0; this.present = true; this.moving = true; }
  next() { this.tx = R(80, W - 80); this.ty = R(80, H - 80); this.hover = R(0.5, 2.6); }
  update(dt) {
    this.t += dt; const dx = this.tx - this.x, dy = this.ty - this.y, d = Math.hypot(dx, dy);
    this.moving = d > 6;
    if (d > 6) { const k = Math.min(1, dt * 4.5); this.x += dx * k; this.y += dy * k; const ta = Math.atan2(dy, dx); if (d > 30) this.a += Math.atan2(Math.sin(ta - this.a), Math.cos(ta - this.a)) * Math.min(1, dt * 12); }
    else { this.hover -= dt; if (this.hover <= 0) { this.next(); if (Math.random() < 0.3) this.sc.ripple(this.x, this.y, 36); } }
    this.x += Math.sin(this.t * 21) * 0.5; this.y += Math.cos(this.t * 17) * 0.5;
  }
  touch(x, y) { if (Math.hypot(x - this.x, y - this.y) < 80) { this.next(); this.hover = 0.6; this.tx = x < W / 2 ? R(W * 0.6, W - 80) : R(80, W * 0.4); return true; } return false; }
  draw(g) {
    shadow(g, this.x + 40, this.y + 70, 55, 30, 0.35);
    g.save(); g.translate(this.x, this.y); g.rotate(this.a);
    for (const [bx, len, sw] of [[8, 58, -0.12], [-6, 52, 0.22]]) for (const s of [-1, 1]) { g.save(); g.translate(bx, s * 4); g.rotate(s * (Math.PI / 2 + sw) + Math.sin(this.t * 90 + bx) * 0.12); g.fillStyle = 'rgba(215,240,255,.45)'; ell(g, len / 2, 0, len / 2, 9); g.fill(); g.strokeStyle = 'rgba(60,90,110,.6)'; g.lineWidth = 0.7; g.stroke(); g.beginPath(); for (let i = 1; i < 6; i++) { g.moveTo(i * len / 6, -8); g.lineTo(i * len / 6 + 5, 8); } g.moveTo(2, 0); g.lineTo(len - 2, -1); g.stroke(); g.fillStyle = '#24323c'; ell(g, len * 0.84, -5, 5, 2); g.fill(); g.restore(); }
    for (let i = 0; i < 10; i++) { g.fillStyle = i % 2 ? '#0f5f86' : '#27b6d6'; ell(g, -14 - i * 7.2, Math.sin(this.t * 4 + i * 0.4) * i * 0.3, 5.4, 4.6 - i * 0.2); g.fill(); }
    g.fillStyle = rad(g, 2, -3, 16, [[0, '#8df3e4'], [0.5, '#177f8d'], [1, '#08313c']]); ell(g, 0, 0, 14, 8); g.fill();
    for (const s of [-1, 1]) { g.fillStyle = rad(g, 17, s * 5 - 2, 8, [[0, '#c9ffd8'], [0.4, '#3fae78'], [1, '#0d3a2a']]); ell(g, 16, s * 5.5, 6.5, 6); g.fill(); }
    g.restore();
  }
}
class Pond {
  constructor(audio) {
    this.audio = audio; this.name = 'Kerti tó'; this.amb = 'amb_pond'; this.t = 0; this.rings = []; this.food = null; this.foodT = 8;
    this.bg = this.background(); this.caustic = this.caustics();
    const rnd = rng(8); this.pads = [[0.1, 0.16, 82], [0.19, 0.3, 54], [0.88, 0.8, 90], [0.79, 0.9, 58], [0.93, 0.13, 60]].map(([x, y, r], i) => ({ x: W * x, y: H * y, r, a: rnd() * TAU, flower: i === 0 || i === 2, art: this.pad(r, i === 0 || i === 2, rnd) }));
    this.actors = [new Koi(this, 0, 250), new Koi(this, 1, 300), new Koi(this, 2, 185), new Koi(this, 3, 220), new Koi(this, 4, 160), new Dragonfly(this)];
  }
  background() {
    const c = canvas(W, H), g = c.getContext('2d'), rnd = rng(15);
    g.fillStyle = rad(g, W * 0.45, H * 0.4, W * 0.75, [[0, '#2f7a70'], [0.6, '#154a48'], [1, '#07272b']]); g.fillRect(0, 0, W, H);
    g.save(); g.filter = 'blur(4px)'; for (let i = 0; i < 150; i++) { const x = rnd() * W, y = rnd() * H, r = 12 + rnd() * 46, edge = Math.max(Math.abs(x / W - 0.5), Math.abs(y / H - 0.5)) * 2; g.globalAlpha = 0.16 + edge * 0.5; g.fillStyle = rad(g, x - r * 0.3, y - r * 0.35, r * 1.3, [[0, pick(['#8b9a86', '#9c8f74', '#6f8078'])], [1, '#223a36']]); ell(g, x, y, r, r * (0.6 + rnd() * 0.3), rnd() * 3); g.fill(); } g.restore();
    g.save(); g.filter = 'blur(2px)'; g.lineCap = 'round'; for (let i = 0; i < 140; i++) { const left = rnd() < 0.5, x = left ? rnd() * W * 0.16 : W - rnd() * W * 0.14, y = H - rnd() * H * 0.45; g.strokeStyle = pick(['#1f5b34', '#2f7040', '#17462c']); g.lineWidth = 3 + rnd() * 5; g.beginPath(); g.moveTo(x, y); g.quadraticCurveTo(x + rnd() * 50 - 25, y - 50, x + rnd() * 90 - 45, y - 60 - rnd() * 90); g.stroke(); } g.restore();
    return c;
  }
  caustics() {
    const S = 256, c = canvas(S, S), g = c.getContext('2d'), img = g.createImageData(S, S);
    for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) { const u = x / S * TAU, v = y / S * TAU; const n = Math.sin(3 * u + 1.7 * Math.sin(2 * v)) + Math.sin(2 * v + 1.9 * Math.sin(3 * u + v)) + Math.sin(u * 2 + v * 3 + Math.sin(u - 2 * v)); const k = Math.pow(1 - Math.min(1, Math.abs(n) / 0.9), 3); const i = (y * S + x) * 4; img.data[i] = 190; img.data[i + 1] = 255; img.data[i + 2] = 230; img.data[i + 3] = k * 255; }
    g.putImageData(img, 0, 0); return c;
  }
  pad(r, flower, rnd) {
    return sprite(r * 2.4, r * 2.4, r * 1.2, r * 1.2, g => {
      g.fillStyle = rad(g, -r * 0.2, -r * 0.2, r * 1.3, [[0, '#7fae4a'], [0.7, '#457a2c'], [1, '#24481c']]); g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, r, 0.28, TAU - 0.05); g.closePath(); g.fill(); g.strokeStyle = 'rgba(200,230,140,.4)'; g.lineWidth = 1.3; for (let a = 0.5; a < TAU - 0.2; a += 0.42) { g.beginPath(); g.moveTo(0, 0); g.quadraticCurveTo(Math.cos(a + 0.12) * r * 0.55, Math.sin(a + 0.12) * r * 0.55, Math.cos(a) * r * 0.93, Math.sin(a) * r * 0.93); g.stroke(); }
      strokes(g, rnd, 0, 0, r * 0.8, r * 0.8, 70, 3, () => rnd() * TAU, ['#8a6a28', '#a8cf6a'], 2, 0.45);
      if (flower) for (let ring = 0; ring < 3; ring++) for (let i = 0; i < 10 - ring * 2; i++) { const a = i / (10 - ring * 2) * TAU + ring * 0.4; leaf(g, 0, 0, r * (0.66 - ring * 0.17), a, ['#f2b7cf', '#f8d2e0', '#fff0f5'][ring], '#fdf4f8', 'rgba(200,110,150,.35)'); }
      if (flower) { g.fillStyle = '#f3b625'; ell(g, 0, 0, r * 0.1, r * 0.1); g.fill(); for (let i = 0; i < 26; i++) { g.fillStyle = '#ffdc5e'; ell(g, (rnd() - 0.5) * r * 0.2, (rnd() - 0.5) * r * 0.2, 2, 2); g.fill(); } }
    });
  }
  ripple(x, y, max) { this.rings.push({ x, y, r: 4, max: max || 90 }); }
  splash(x, y) { this.ripple(x, y, 150); this.ripple(x, y, 90); this.audio.plop(); }
  eat() { if (!this.food) return; this.ripple(this.food.x, this.food.y, 70); this.audio.plop(); this.food = null; this.foodT = R(7, 16); }
  update(dt) {
    this.t += dt; this.foodT -= dt;
    if (!this.food && this.foodT <= 0) { this.food = { x: R(W * 0.2, W * 0.8), y: R(H * 0.2, H * 0.8), age: 0 }; this.ripple(this.food.x, this.food.y, 80); this.audio.plop(); }
    if (this.food) { this.food.age += dt; if (this.food.age > 14) { this.food = null; this.foodT = R(5, 12); } }
    if (Math.random() < dt / 3) this.ripple(R(0, W), R(0, H), R(25, 55));
    if (Math.random() < dt / 35) this.audio.play('frog', 0.5);
    for (const r of this.rings) r.r += dt * 75; this.rings = this.rings.filter(r => r.r < r.max);
    for (const a of this.actors) a.update(dt);
  }
  tap(x, y) { this.ripple(x, y, 110); }
  draw(g) {
    g.drawImage(this.bg, 0, 0);
    g.save(); g.globalCompositeOperation = 'lighter';
    for (const [sp, al, sc] of [[14, 0.085, 1.5], [-9, 0.06, 2.1]]) { const S = 256 * sc; g.globalAlpha = al; const ox = ((this.t * sp) % S + S) % S, oy = ((this.t * sp * 0.6) % S + S) % S; for (let x = -S + ox; x < W; x += S) for (let y = -S + oy; y < H; y += S) g.drawImage(this.caustic, x, y, S + 1, S + 1); }
    g.restore();
    for (const a of this.actors) if (a.kind === KIND.FISH) a.draw(g);
    if (this.food) { g.fillStyle = 'rgba(0,0,0,.3)'; ell(g, this.food.x + 20, this.food.y + 28, 6, 5); g.fill(); g.fillStyle = '#c99247'; ell(g, this.food.x, this.food.y + Math.sin(this.t * 3) * 2, 7, 6); g.fill(); }
    g.lineWidth = 2.5; for (const r of this.rings) { const al = 1 - r.r / r.max; g.strokeStyle = 'rgba(220,250,245,' + (al * 0.55) + ')'; ell(g, r.x, r.y, r.r, r.r); g.stroke(); g.strokeStyle = 'rgba(0,30,35,' + (al * 0.35) + ')'; ell(g, r.x + 2, r.y + 3, r.r, r.r); g.stroke(); }
    for (const p of this.pads) { const dx = Math.sin(this.t * 0.35 + p.a) * 7, dy = Math.cos(this.t * 0.28 + p.a) * 5; g.save(); g.globalAlpha = 0.3; g.fillStyle = '#000'; ell(g, p.x + 28, p.y + 38, p.r, p.r); g.fill(); g.restore(); g.save(); g.translate(p.x + dx, p.y + dy); g.rotate(Math.sin(this.t * 0.2 + p.a) * 0.08); put(g, p.art); g.restore(); }
    for (const a of this.actors) if (a.kind !== KIND.FISH) a.draw(g);
    g.fillStyle = lin(g, 0, 0, W * 0.5, H * 0.6, [[0, 'rgba(210,235,255,.16)'], [1, 'rgba(210,235,255,0)']]); g.fillRect(0, 0, W, H);
    vignette(g, W, H, 0.42);
  }
}
