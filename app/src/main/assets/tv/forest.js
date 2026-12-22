'use strict';
// 2. jelenet: erdei avar – egerek a kidőlt törzs körül, bogár, hulló levelek.
class Mouse {
  constructor(scene, seed, scale) {
    this.sc = scene; this.kind = KIND.MOUSE; this.seed = seed; this.scale = scale; this.t = seed; this.state = 'away'; this.timer = R(0.5, 5);
    this.x = 0; this.y = 0; this.a = 0; this.v = 0; this.tail = []; this.step = 0; this.alpha = 1;
    const rnd = rng(seed * 31 + 5), tone = seed % 2 ? ['#8a6a4b', '#a8855f', '#64492f'] : ['#7b7168', '#9a9088', '#544b44'];
    this.body = sprite(170, 110, 85, 55, g => {
      const bp = () => { g.beginPath(); g.moveTo(42, -14); g.bezierCurveTo(20, -34, -30, -38, -56, -18); g.bezierCurveTo(-70, -4, -68, 8, -56, 18); g.bezierCurveTo(-30, 38, 20, 34, 42, 14); g.closePath(); };
      bp(); g.fillStyle = rad(g, -10, -4, 66, [[0, tone[1]], [0.65, tone[0]], [1, tone[2]]]); g.fill();
      strokes(g, rnd, -14, 0, 54, 31, 1100, 9, (x, y) => Math.PI + y * 0.014, [tone[0], tone[1], tone[2], '#d8c4a4', '#3b2a1b'], 0.8, 0.8);
      g.strokeStyle = 'rgba(40,26,14,.28)'; g.lineWidth = 9; g.lineCap = 'round'; g.beginPath(); g.moveTo(34, 0); g.quadraticCurveTo(-10, -2, -56, 0); g.stroke();
    });
    this.head = sprite(120, 110, 40, 55, g => {
      for (const s of [-1, 1]) {
        g.save(); g.translate(0, s * 21); g.rotate(s * 0.45);
        g.fillStyle = tone[0]; ell(g, -2, 0, 15, 17); g.fill(); g.fillStyle = rad(g, 0, 0, 15, [[0, '#d79a92'], [1, '#a8706a']]); ell(g, 1, 0, 10, 12.5); g.fill();
        strokes(g, rnd, -4, 0, 14, 16, 60, 5, Math.PI, [tone[1], tone[2]], 0.7, 0.8); g.restore();
      }
      const hp = () => { g.beginPath(); g.moveTo(-18, -20); g.bezierCurveTo(10, -24, 34, -10, 48, -3); g.quadraticCurveTo(53, 0, 48, 3); g.bezierCurveTo(34, 10, 10, 24, -18, 20); g.closePath(); };
      hp(); g.fillStyle = rad(g, 4, 0, 46, [[0, tone[1]], [1, tone[0]]]); g.fill();
      strokes(g, rnd, 6, 0, 30, 18, 420, 6, (x, y) => Math.PI + y * 0.03, [tone[0], tone[1], tone[2], '#d8c4a4'], 0.7, 0.75);
      g.fillStyle = '#c98f86'; ell(g, 49, 0, 4, 3.6); g.fill();
      eye(g, 17, -12, 4.6); eye(g, 17, 12, 4.6);
    });
  }
  get present() { return this.state !== 'away'; }
  get moving() { return this.v > 20; }
  emerge() {
    const e = pick(this.sc.holes); this.x = e.x; this.y = e.y; this.a = e.a; this.state = 'peek'; this.timer = R(1.4, 3); this.alpha = 0; this.v = 0; this.life = R(14, 28); this.tail = [];
    for (let i = 0; i < 22; i++) this.tail.push({ x: this.x - Math.cos(this.a) * (50 + i * 5), y: this.y - Math.sin(this.a) * (50 + i * 5) });
  }
  run(target) { this.target = target; this.state = 'run'; this.timer = R(0.5, 1.6); this.speed = R(170, 390); if (Math.random() < 0.45) this.sc.rustle(); }
  flee(x, y) { this.state = 'flee'; this.target = pick(this.sc.holes); this.timer = 4; this.speed = 560; this.sc.squeak(); this.sc.rustle(); }
  update(dt) {
    this.t += dt;
    if (this.state === 'away') { this.timer -= dt; if (this.timer <= 0) this.emerge(); return; }
    this.alpha = Math.min(1, this.alpha + dt * 2.5); this.timer -= dt; this.life -= dt;
    let want = 0;
    if (this.state === 'run' || this.state === 'flee') {
      const dx = this.target.x - this.x, dy = this.target.y - this.y, d = Math.hypot(dx, dy);
      let ta = Math.atan2(dy, dx) + (this.state === 'flee' ? 0.25 : 0.9) * noise(this.t * 5, this.seed);
      let da = Math.atan2(Math.sin(ta - this.a), Math.cos(ta - this.a)); this.a += da * Math.min(1, dt * 9); want = this.speed;
      if (d < 45) { if (this.state === 'flee' || this.target.hole) { this.state = 'away'; this.timer = R(3, 11); return; } this.state = 'sniff'; this.timer = R(0.8, 3); }
      else if (this.timer <= 0 && this.state === 'run') { this.state = 'sniff'; this.timer = R(0.3, 2.2); }
    } else if (this.timer <= 0) {
      if (this.life <= 0) this.run(Object.assign({ hole: true }, pick(this.sc.holes)));
      else if (this.state !== 'groom' && Math.random() < 0.2) { this.state = 'groom'; this.timer = R(1.2, 2.4); }
      else { if (Math.random() < 0.15) this.sc.squeak(); this.run({ x: R(W * 0.1, W * 0.9), y: R(290, 650) }); }
    }
    this.v += (want - this.v) * Math.min(1, dt * 12);
    this.x = clamp(this.x + Math.cos(this.a) * this.v * dt, 30, W - 30); this.y = clamp(this.y + Math.sin(this.a) * this.v * dt, 190, H - 40);
    this.step += this.v * dt / 22;
    // farok: láncként követi a testet
    let px = this.x - Math.cos(this.a) * 60 * this.scale, py = this.y - Math.sin(this.a) * 60 * this.scale;
    this.tail[0] = { x: px, y: py };
    for (let i = 1; i < this.tail.length; i++) { const p = this.tail[i], q = this.tail[i - 1]; const d = Math.hypot(p.x - q.x, p.y - q.y) || 1, L = 5.6 * this.scale; p.x = q.x + (p.x - q.x) / d * L + Math.sin(this.t * 3 + i * 0.5) * 0.12; p.y = q.y + (p.y - q.y) / d * L; }
  }
  touch(x, y) { if (this.state !== 'away' && this.state !== 'flee' && Math.hypot(x - this.x, y - this.y) < 90 * this.scale) { this.flee(x, y); return true; } return false; }
  draw(g) {
    if (this.state === 'away') return;
    const s = this.scale; g.save(); g.globalAlpha = this.alpha;
    shadow(g, this.x + 6, this.y + 16, 75 * s, 40 * s, 0.5);
    g.lineCap = 'round';
    for (let i = 1; i < this.tail.length; i++) { g.strokeStyle = i % 2 ? '#a5766a' : '#966a5f'; g.lineWidth = (8 - i * 0.32) * s; g.beginPath(); g.moveTo(this.tail[i - 1].x, this.tail[i - 1].y); g.lineTo(this.tail[i].x, this.tail[i].y); g.stroke(); }
    g.translate(this.x, this.y); g.rotate(this.a); g.scale(s, s);
    const sw = this.v > 20 ? 1 : 0;
    for (const [lx, side, ph] of [[18, -1, 0], [18, 1, Math.PI], [-38, -1, Math.PI], [-38, 1, 0]]) {
      const fx = lx + Math.sin(this.step + ph) * 13 * sw, fy = side * 30;
      g.strokeStyle = '#c4928a'; g.lineWidth = 6; g.beginPath(); g.moveTo(lx, side * 18); g.lineTo(fx, fy); g.stroke();
      g.lineWidth = 2; for (let k = -1; k <= 1; k++) { g.beginPath(); g.moveTo(fx, fy); g.lineTo(fx + 8, fy + side * 2 + k * 4); g.stroke(); }
    }
    const br = 1 + Math.sin(this.t * (this.state === 'sniff' ? 11 : 6)) * 0.014;
    g.save(); g.scale(this.v > 60 ? 1.1 : 1, this.v > 60 ? 0.9 : br); put(g, this.body); g.restore();
    const groom = this.state === 'groom', sniff = this.state === 'sniff' || this.state === 'peek';
    g.translate(40 + (this.v > 60 ? 6 : 0) - (groom ? 8 : 0), 0); g.rotate(groom ? Math.sin(this.t * 13) * 0.14 : sniff ? noise(this.t * 2.4, this.seed) * 0.55 : 0);
    put(g, this.head);
    const tw = sniff ? Math.sin(this.t * 30) * 0.08 : 0;
    g.strokeStyle = 'rgba(245,235,215,.75)'; g.lineWidth = 0.9;
    for (const side of [-1, 1]) for (let i = 0; i < 5; i++) { g.beginPath(); g.moveTo(40, side * 4); g.quadraticCurveTo(52, side * (14 + i * 4), 52 - i * 4 + tw * 40, side * (30 + i * 5) + tw * 30); g.stroke(); }
    if (groom) { g.fillStyle = '#c4928a'; for (const side of [-1, 1]) { ell(g, 38 + Math.sin(this.t * 13 + side) * 7, side * 7, 7, 5); g.fill(); } }
    g.restore();
  }
}

class Beetle {
  constructor(scene, seed) { this.sc = scene; this.kind = KIND.INSECT; this.seed = seed; this.t = seed; this.x = R(200, 900); this.y = R(380, 640); this.a = R(0, TAU); this.pause = 0; this.present = true; this.fast = 0; this.step = 0; this.moving = true; }
  update(dt) {
    this.t += dt; this.pause -= dt; this.fast -= dt; if (this.pause < -R(2, 7)) this.pause = R(0.4, 1.8);
    const v = this.fast > 0 ? 260 : this.pause > 0 ? 0 : 52; this.moving = v > 0;
    this.a += noise(this.t * 1.2, this.seed) * dt * 1.8; if (this.x < 60) this.a = 0; if (this.x > W - 60) this.a = Math.PI; if (this.y < 300) this.a = 1.57; if (this.y > 670) this.a = -1.57;
    this.x += Math.cos(this.a) * v * dt; this.y += Math.sin(this.a) * v * dt; this.step += v * dt / 7;
  }
  touch(x, y) { if (Math.hypot(x - this.x, y - this.y) < 62) { this.fast = 1.2; this.a = Math.atan2(this.y - y, this.x - x); return true; } return false; }
  draw(g) {
    shadow(g, this.x + 4, this.y + 8, 34, 26, 0.55);
    g.save(); g.translate(this.x, this.y); g.rotate(this.a); g.scale(1.15, 1.15);
    g.strokeStyle = '#141a14'; g.lineWidth = 2.8; g.lineCap = 'round';
    for (let i = 0; i < 3; i++) for (const s of [-1, 1]) { const sw = Math.sin(this.step + i * 2.1 + (s > 0 ? Math.PI : 0)) * 6, bx = 10 - i * 11; g.beginPath(); g.moveTo(bx, s * 10); g.lineTo(bx + (1 - i) * 7 + sw, s * 22); g.lineTo(bx + (1 - i) * 13 + sw, s * 29); g.stroke(); }
    g.lineWidth = 1.6; for (const s of [-1, 1]) { g.beginPath(); g.moveTo(27, s * 4); g.quadraticCurveTo(38, s * 8, 42, s * (17 + Math.sin(this.t * 9 + s) * 3)); g.stroke(); }
    g.fillStyle = rad(g, -4, -6, 30, [[0, '#8ff0c0'], [0.25, '#1f8a66'], [0.7, '#0d4a40'], [1, '#06201c']]); ell(g, -6, 0, 23, 16); g.fill();
    g.fillStyle = rad(g, 12, -4, 16, [[0, '#4fb68d'], [1, '#08241f']]); ell(g, 14, 0, 9, 11.5); g.fill();
    g.fillStyle = '#0b1512'; ell(g, 24, 0, 6.5, 7.5); g.fill();
    g.strokeStyle = 'rgba(0,0,0,.7)'; g.lineWidth = 1.2; g.beginPath(); g.moveTo(8, 0); g.lineTo(-29, 0); g.stroke();
    g.strokeStyle = 'rgba(255,255,255,.55)'; g.lineWidth = 2; g.beginPath(); g.ellipse(-8, -2, 16, 10, 0, Math.PI * 1.15, Math.PI * 1.65); g.stroke();
    g.restore();
  }
}

class Forest {
  constructor(audio) {
    this.audio = audio; this.name = 'Erdei avar'; this.amb = 'amb_forest'; this.t = 0; this.squeakT = 0;
    this.holes = [{ x: W * 0.19, y: 262, a: 1.2 }, { x: W * 0.55, y: 258, a: 1.6 }, { x: 40, y: 600, a: 0 }, { x: W - 40, y: 520, a: Math.PI }];
    this.bg = this.background();
    this.actors = [new Mouse(this, 3, 1.3), new Mouse(this, 8, 1.08), new Mouse(this, 13, 1.18), new Beetle(this, 2)];
    this.actors[0].timer = 0.1; this.actors[1].timer = 2;
    const rnd = rng(44); this.falling = Array.from({ length: 5 }, () => ({ x: rnd() * W, y: rnd() * H * 1.6 - H, p: rnd() * TAU, s: 26 + rnd() * 22, c: pick([['#a4551c', '#d98a2b'], ['#8c6a1e', '#c8a234'], ['#7d3316', '#b35524']]) }));
  }
  background() {
    const c = canvas(W, H), g = c.getContext('2d'), rnd = rng(21);
    g.fillStyle = lin(g, 0, 0, 0, H, [[0, '#1d2616'], [0.3, '#3a2b18'], [1, '#2b1c0f']]); g.fillRect(0, 0, W, H);
    strokes(g, rnd, W / 2, H * 0.6, W * 0.75, H * 0.6, 2600, 9, () => rnd() * TAU, ['#5a4026', '#7a5a35', '#21150a', '#94774b'], 3, 0.7);
    // háttér: elmosódott zöld
    g.save(); g.filter = 'blur(14px)'; for (let i = 0; i < 90; i++) { g.fillStyle = pick(['#27401c', '#3f5f28', '#55762f', '#1b2a12', '#7f9a45']); ell(g, rnd() * W, rnd() * 190, 24 + rnd() * 60, 18 + rnd() * 40, rnd() * 3); g.fill(); } g.filter = 'blur(3px)'; for (let i = 0; i < 40; i++) { g.fillStyle = 'rgba(230,240,170,.35)'; ell(g, rnd() * W, rnd() * 150, 3 + rnd() * 8, 3 + rnd() * 8); g.fill(); } g.restore();
    // lehullott levelek
    const cols = [['#8a4a1c', '#b86f27'], ['#6f4a18', '#a37a2a'], ['#5e2c12', '#8f4a1f'], ['#7a6322', '#ab8f38'], ['#4d341c', '#7b5a30']];
    for (let i = 0; i < 430; i++) { const y = 190 + Math.pow(rnd(), 0.9) * (H - 160), x = rnd() * (W + 80) - 40, k = cols[Math.floor(rnd() * cols.length)], len = 34 + rnd() * 60 * (0.5 + y / H); const a = rnd() * TAU; g.save(); g.translate(5, 7); g.globalAlpha = 0.35; leaf(g, x, y, len, a, '#000', '#000', 'rgba(0,0,0,0)'); g.restore(); leaf(g, x, y, len, a, k[0], k[1], 'rgba(250,220,160,.3)'); }
    // kidőlt törzs
    shadow(g, W * 0.38, 282, W * 0.45, 40, 0.75);
    const x0 = W * 0.06, x1 = W * 0.72, y0 = 150, y1 = 262;
    g.fillStyle = lin(g, 0, y0, 0, y1 + 8, [[0, '#8a6a48'], [0.45, '#5b4029'], [1, '#22150b']]); g.beginPath(); g.moveTo(x0, y0 + 14); g.quadraticCurveTo(W * 0.4, y0 - 16, x1, y0 + 8); g.lineTo(x1, y1); g.quadraticCurveTo(W * 0.4, y1 + 22, x0, y1 - 4); g.fill();
    for (let i = 0; i < 340; i++) { const x = x0 + rnd() * (x1 - x0), y = y0 + 4 + rnd() * (y1 - y0); g.strokeStyle = rnd() < 0.6 ? 'rgba(25,14,6,.55)' : 'rgba(190,155,110,.35)'; g.lineWidth = 1 + rnd() * 3; g.beginPath(); g.moveTo(x, y); g.quadraticCurveTo(x + 24, y + rnd() * 8 - 4, x + 20 + rnd() * 50, y + rnd() * 6 - 3); g.stroke(); }
    g.fillStyle = rad(g, x1, (y0 + y1) / 2, 60, [[0, '#d2ab72'], [0.8, '#a87d4b'], [1, '#5b4029']]); ell(g, x1, (y0 + y1) / 2 + 3, 34, (y1 - y0) / 2 - 1); g.fill();
    g.strokeStyle = 'rgba(90,55,25,.55)'; g.lineWidth = 1.5; for (let r = 6; r < 30; r += 5) { ell(g, x1 - 2, (y0 + y1) / 2 + 3, r * 0.65, r * 1.65); g.stroke(); }
    for (let i = 0; i < 26; i++) { const x = x0 + rnd() * (x1 - x0 - 60), y = y0 + rnd() * 24; strokes(g, rnd, x, y, 20 + rnd() * 30, 10 + rnd() * 8, 170, 6, () => -1.57 + rnd() - 0.5, ['#3f6d1f', '#6b9a2c', '#8dbb42', '#2c4d17'], 2, 0.95); }
    for (const h of [this.holes[0], this.holes[1]]) { g.fillStyle = rad(g, h.x, h.y - 8, 48, [[0, '#050302'], [0.65, '#120a04'], [1, 'rgba(20,12,5,0)']]); ell(g, h.x, h.y - 6, 50, 30); g.fill(); }
    // gombák
    const mush = (x, y, s) => { shadow(g, x + 8, y + 4, 30 * s, 10 * s, 0.6); g.fillStyle = lin(g, x - 8 * s, 0, x + 8 * s, 0, [[0, '#cbb89a'], [0.4, '#f3e8d0'], [1, '#9c876a']]); g.beginPath(); g.moveTo(x - 6 * s, y - 34 * s); g.quadraticCurveTo(x - 12 * s, y - 8 * s, x - 9 * s, y); g.lineTo(x + 9 * s, y); g.quadraticCurveTo(x + 6 * s, y - 10 * s, x + 6 * s, y - 34 * s); g.fill(); g.fillStyle = rad(g, x - 9 * s, y - 50 * s, 40 * s, [[0, '#f08c4a'], [0.6, '#c0461c'], [1, '#6e220c']]); g.beginPath(); g.moveTo(x - 30 * s, y - 32 * s); g.bezierCurveTo(x - 28 * s, y - 68 * s, x + 28 * s, y - 68 * s, x + 30 * s, y - 32 * s); g.quadraticCurveTo(x, y - 24 * s, x - 30 * s, y - 32 * s); g.fill(); g.fillStyle = 'rgba(255,245,225,.8)'; for (let i = 0; i < 9; i++) { ell(g, x + (rnd() - 0.5) * 40 * s, y - (38 + rnd() * 18) * s, 2.4 * s, 1.8 * s); g.fill(); } };
    mush(W * 0.82, 300, 1.25); mush(W * 0.86, 318, 0.85); mush(W * 0.09, 330, 0.9);
    // páfrányok
    for (const [bx, by, dir] of [[W + 10, 330, -1], [-10, 250, 1], [W * 0.9, 230, -1]]) for (let f = 0; f < 4; f++) { const a = dir > 0 ? -0.9 + f * 0.38 : Math.PI + 0.9 - f * 0.38, L = 150 + rnd() * 90; for (let i = 1; i < 16; i++) { const u = i / 16, x = bx + Math.cos(a) * L * u, y = by + Math.sin(a) * L * u + u * u * 70; for (const s of [-1, 1]) leaf(g, x, y, 38 * (1 - u * 0.75), a + s * 1.1, '#2b5220', '#5c8c32'); } }
    g.save(); g.globalCompositeOperation = 'lighter'; for (let i = 0; i < 4; i++) { const x = W * (0.15 + i * 0.24); g.fillStyle = lin(g, x, 0, x + 190, H * 0.8, [[0, 'rgba(255,225,140,.12)'], [1, 'rgba(255,225,140,0)']]); g.beginPath(); g.moveTo(x, 0); g.lineTo(x + 70, 0); g.lineTo(x + 330, H); g.lineTo(x + 130, H); g.fill(); } g.restore();
    return c;
  }
  squeak() { if (this.squeakT > 0) return; this.squeakT = 1.2; this.audio.squeak(); }
  rustle() { this.audio.play('rustle', 0.6); }
  update(dt) { this.t += dt; this.squeakT -= dt; if (Math.random() < dt / 30) this.audio.play(pick(['wren', 'pecker']), 0.3); for (const a of this.actors) a.update(dt); for (const f of this.falling) { f.y += 42 * dt; f.x += Math.sin(this.t + f.p) * 30 * dt; if (f.y > H + 60) { f.y = -60 - Math.random() * 500; f.x = Math.random() * W; } } }
  draw(g) {
    g.drawImage(this.bg, 0, 0);
    for (const a of this.actors) a.draw(g);
    for (const f of this.falling) { g.save(); g.translate(f.x, f.y); g.rotate(Math.sin(this.t * 0.9 + f.p)); g.scale(1, 0.45 + 0.55 * Math.abs(Math.cos(this.t * 1.7 + f.p))); leaf(g, -f.s / 2, 0, f.s, 0, f.c[0], f.c[1]); g.restore(); }
    vignette(g, W, H, 0.45);
  }
}
