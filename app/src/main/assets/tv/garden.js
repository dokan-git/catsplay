'use strict';
// 1. jelenet: madáretető a kertben – cinegék, vörösbegy, veréb, mókus, pillangó.
const BIRDS = {
  greatTit: { back: '#6f7f3e', belly: ['#fbe25a', '#f2c62c', '#c99a1c'], cap: '#101216', cheek: '#f7f5ee', throat: '#14161a', wing: ['#5f7896', '#39485e'], bar: '#f4f4ee', tail: '#43566f', stripe: true },
  blueTit: { back: '#7d9140', belly: ['#fce869', '#f3cf37', '#caa01f'], cap: '#2f78c8', cheek: '#f8f7f1', throat: '#1c2a45', wing: ['#3f86d0', '#25528c'], bar: '#f2f6fa', tail: '#2d66ac', mask: true },
  robin: { back: '#7a6248', belly: ['#e9e1d2', '#d7cbb6', '#a8957a'], cap: '#75604a', cheek: '#e2742c', throat: '#e8782b', wing: ['#7d6548', '#4f3e2c'], bar: '#b89a72', tail: '#5e4a35', bib: true },
  sparrow: { back: '#86592f', belly: ['#e6dfd1', '#cfc5b3', '#9d917e'], cap: '#6e3f22', cheek: '#e9e4da', throat: '#1b1612', wing: ['#8a5a30', '#4a3019'], bar: '#e8ddc6', tail: '#5c4128', streak: true },
};
function birdSprites(sp, seed) {
  const s = BIRDS[sp], rnd = rng(seed);
  const tail = sprite(100, 50, 92, 25, g => {
    for (let i = 0; i < 5; i++) { g.save(); g.rotate((i - 2) * 0.055); g.fillStyle = lin(g, -80, 0, 0, 0, [[0, '#22262e'], [0.35, s.tail], [1, s.tail]]); g.beginPath(); g.moveTo(0, -5); g.quadraticCurveTo(-45, -10, -80 + Math.abs(i - 2) * 4, -4); g.quadraticCurveTo(-85, 0, -78 + Math.abs(i - 2) * 4, 5); g.quadraticCurveTo(-40, 9, 0, 6); g.fill(); g.strokeStyle = 'rgba(230,235,240,.22)'; g.lineWidth = 1; g.beginPath(); g.moveTo(-4, 0); g.lineTo(-74, 0); g.stroke(); g.restore(); }
  });
  const bodyPath = g => { g.beginPath(); g.moveTo(46, -22); g.bezierCurveTo(62, 6, 48, 42, 8, 46); g.bezierCurveTo(-30, 48, -52, 24, -62, 2); g.bezierCurveTo(-46, -22, -14, -40, 16, -40); g.bezierCurveTo(30, -40, 40, -34, 46, -22); g.closePath(); };
  const body = sprite(150, 120, 75, 60, g => {
    bodyPath(g); g.fillStyle = rad(g, 18, 8, 80, [[0, s.belly[0]], [0.55, s.belly[1]], [1, s.belly[2]]]); g.fill();
    g.save(); bodyPath(g); g.clip();
    g.fillStyle = s.back; g.beginPath(); g.moveTo(-70, -5); g.bezierCurveTo(-30, -8, 0, -22, 34, -32); g.lineTo(30, -55); g.lineTo(-70, -55); g.fill();
    if (s.bib) { g.fillStyle = rad(g, 36, -8, 46, [[0, '#f3903a'], [0.7, s.throat], [1, 'rgba(232,120,43,0)']]); ell(g, 34, -6, 38, 40, 0.5); g.fill(); g.strokeStyle = 'rgba(140,150,160,.7)'; g.lineWidth = 6; g.beginPath(); g.moveTo(2, -36); g.quadraticCurveTo(-8, 4, 30, 34); g.stroke(); }
    if (s.stripe) { g.fillStyle = s.throat; g.beginPath(); g.moveTo(46, -20); g.bezierCurveTo(44, 8, 26, 30, -4, 47); g.lineTo(14, 48); g.bezierCurveTo(40, 30, 56, 6, 54, -20); g.fill(); }
    if (s.streak) strokes(g, rnd, -20, -16, 40, 20, 46, 12, Math.PI * 0.93, ['#2e1c0e', '#c8a06a'], 2.6, 0.85);
    strokes(g, rnd, 4, 14, 52, 34, 420, 8, (x, y) => Math.PI * 0.82 + y * 0.008, ['rgba(255,255,255,.55)', 'rgba(70,45,10,.45)', s.belly[1]], 1.1, 0.55);
    strokes(g, rnd, -22, -22, 42, 20, 220, 9, Math.PI * 0.96, ['rgba(255,255,230,.45)', 'rgba(20,20,10,.55)', s.back], 1.2, 0.6);
    g.fillStyle = lin(g, 0, 0, 0, 50, [[0, 'rgba(0,0,0,0)'], [1, 'rgba(40,20,0,.35)']]); g.fillRect(-70, 0, 140, 55);
    g.restore();
    bodyPath(g); strokes(g, rnd, -2, 30, 40, 16, 40, 8, Math.PI * 0.75, [s.belly[1], s.belly[2]], 1, 0.8);
  });
  const head = sprite(100, 90, 45, 45, g => {
    const hp = () => { ell(g, 0, 0, 29, 27); };
    hp(); g.fillStyle = s.back; g.fill();
    g.save(); hp(); g.clip();
    g.fillStyle = s.cap; g.beginPath(); g.moveTo(-32, -2); g.bezierCurveTo(-12, -8, 8, -12, 32, -5); g.lineTo(32, -32); g.lineTo(-32, -32); g.fill();
    if (s.bib) { g.fillStyle = s.cheek; g.beginPath(); g.moveTo(34, -10); g.bezierCurveTo(10, -16, -6, -2, -4, 30); g.lineTo(34, 30); g.fill(); }
    else {
      g.fillStyle = s.cheek; ell(g, 3, 6, 19, 13, 0.18); g.fill();
      g.fillStyle = s.throat; g.beginPath(); g.moveTo(32, 2); g.bezierCurveTo(20, 16, 6, 20, -16, 20); g.lineTo(-10, 30); g.lineTo(32, 30); g.fill();
      if (s.mask) { g.strokeStyle = '#1c2a45'; g.lineWidth = 6; g.beginPath(); g.moveTo(32, -2); g.quadraticCurveTo(6, -5, -30, 8); g.stroke(); g.strokeStyle = '#f8f7f1'; g.lineWidth = 4; g.beginPath(); g.moveTo(26, -12); g.quadraticCurveTo(0, -19, -26, -6); g.stroke(); }
    }
    strokes(g, rnd, 0, 0, 29, 27, 260, 5, (x, y) => Math.PI + y * 0.02, ['rgba(255,255,255,.35)', 'rgba(0,0,0,.35)'], 0.8, 0.55);
    g.fillStyle = rad(g, 8, -12, 40, [[0, 'rgba(255,255,255,.18)'], [0.5, 'rgba(255,255,255,0)'], [1, 'rgba(0,0,0,.28)']], 0, 0); g.fillRect(-32, -32, 64, 64);
    g.restore();
  });
  const wing = sprite(130, 80, 100, 34, g => {
    const wp = () => { g.beginPath(); g.moveTo(18, -10); g.bezierCurveTo(12, 18, -34, 26, -92, 10); g.bezierCurveTo(-62, -12, -18, -26, 18, -10); };
    wp(); g.fillStyle = lin(g, 0, -20, -40, 22, [[0, s.wing[0]], [1, s.wing[1]]]); g.fill();
    g.save(); wp(); g.clip();
    for (let i = 0; i < 9; i++) { g.strokeStyle = i % 2 ? 'rgba(15,12,8,.65)' : 'rgba(240,240,225,.4)'; g.lineWidth = 2; g.beginPath(); g.moveTo(-4 - i * 3, -16 + i * 4.4); g.quadraticCurveTo(-45, -8 + i * 4, -96, 6 + i * 1.8); g.stroke(); }
    g.strokeStyle = s.bar; g.lineWidth = 6; g.beginPath(); g.moveTo(-14, -18); g.quadraticCurveTo(-28, 0, -16, 22); g.stroke();
    strokes(g, rnd, 0, -8, 24, 14, 80, 8, Math.PI * 0.95, ['rgba(255,255,255,.4)', s.wing[0], s.back], 1.3, 0.8);
    g.restore();
  });
  const flight = sprite(120, 130, 60, 115, g => {
    for (let i = 0; i < 9; i++) {
      const a = -1.95 + i * 0.13, l = 100 - Math.abs(i - 3) * 8;
      g.save(); g.rotate(a); g.fillStyle = lin(g, 0, 0, l, 0, [[0, s.wing[0]], [0.6, s.wing[1]], [1, '#1d1a16']]); ell(g, l * 0.55, 0, l * 0.48, 8, 0); g.fill(); g.strokeStyle = 'rgba(240,235,220,.3)'; g.lineWidth = 1; g.beginPath(); g.moveTo(6, 0); g.lineTo(l, 0); g.stroke(); g.restore();
    }
    g.fillStyle = s.wing[0]; ell(g, -4, -22, 17, 30, -0.25); g.fill(); g.strokeStyle = s.bar; g.lineWidth = 5; g.beginPath(); g.moveTo(-18, -34); g.quadraticCurveTo(-4, -44, 12, -38); g.stroke();
  });
  return { tail, body, head, wing, flight };
}

class Bird {
  constructor(scene, sp, scale, seed) {
    this.sc = scene; this.sp = sp; this.scale = scale; this.art = birdSprites(sp, seed); this.seed = seed % 97;
    this.state = 'away'; this.t = R(0, 5); this.timer = R(0.5, 9) ; this.x = -200; this.y = 200; this.dir = 1;
    this.headA = 0; this.headT = 0; this.peck = 0; this.blink = 0; this.hop = null; this.flap = 0;
    this.kind = KIND.BIRD;
  }
  get present() { return this.state !== 'away'; }
  get moving() { return this.state === 'in' || this.state === 'out' || !!this.hop; }
  arrive() {
    const spot = this.sc.freeSpot(this); this.spot = spot;
    const fromLeft = Math.random() < 0.5; this.from = { x: fromLeft ? -120 : W + 120, y: R(40, 280) };
    this.to = { x: spot.x, y: spot.y }; this.dir = fromLeft ? 1 : -1; this.state = 'in'; this.ft = 0; this.fd = R(1.1, 1.7);
    this.x = this.from.x; this.y = this.from.y;
    if (Math.random() < 0.55) this.sc.call(this.sp);
  }
  leave(fast) {
    if (this.state === 'out' || this.state === 'away') return;
    this.from = { x: this.x, y: this.y }; const right = this.x < W / 2 ? Math.random() < 0.3 : Math.random() < 0.7;
    this.to = { x: right ? W + 160 : -160, y: R(-60, 200) }; this.dir = right ? 1 : -1; this.state = 'out'; this.ft = 0; this.fd = fast ? 0.75 : R(1.0, 1.5); this.hop = null; this.spot = null;
  }
  update(dt) {
    this.t += dt; this.blink -= dt; if (this.blink < -R(1.5, 4)) this.blink = 0.13;
    if (this.state === 'away') { this.timer -= dt; if (this.timer <= 0) this.arrive(); return; }
    if (this.state === 'in' || this.state === 'out') {
      this.ft += dt / this.fd; this.flap += dt * 62; const u = clamp(this.ft, 0, 1), k = this.state === 'in' ? 1 - Math.pow(1 - u, 2) : u * u;
      this.x = lerp(this.from.x, this.to.x, k); this.y = lerp(this.from.y, this.to.y, k) - Math.sin(u * Math.PI) * 90 + Math.sin(u * 26) * 9 * (1 - u);
      if (u >= 1) { if (this.state === 'in') { this.state = 'perch'; this.timer = R(9, 24); this.next = R(0.4, 1.4); this.sc.thud(); } else { this.state = 'away'; this.timer = R(2, 12); } }
      return;
    }
    this.timer -= dt; this.next -= dt;
    if (this.hop) { const h = this.hop; h.u += dt / 0.2; this.x = lerp(h.x0, h.x1, clamp(h.u, 0, 1)); this.y = this.spot.y - Math.sin(clamp(h.u, 0, 1) * Math.PI) * 22; if (h.u >= 1) { this.hop = null; this.y = this.spot.y; } }
    if (this.peck > 0) this.peck -= dt * 3.2;
    this.headA += (this.headT - this.headA) * Math.min(1, dt * 22);
    if (this.next <= 0) {
      const c = Math.random();
      if (c < 0.3) { this.headT = R(-0.45, 0.4); this.next = R(0.3, 1.1); }
      else if (c < 0.58) { this.peck = 1; this.next = R(0.35, 0.9); }
      else if (c < 0.83) { const d = (Math.random() < 0.5 ? -1 : 1) * R(25, 70); const nx = clamp(this.x + d, this.spot.min, this.spot.max); if (Math.abs(nx - this.x) > 8) { this.dir = nx > this.x ? 1 : -1; this.hop = { x0: this.x, x1: nx, u: 0 }; } this.next = R(0.35, 1.0); }
      else if (c < 0.9) { this.dir *= -1; this.next = R(0.5, 1.2); }
      else { this.sc.call(this.sp); this.headT = -0.35; this.next = R(0.8, 1.6); }
    }
    if (this.timer <= 0) this.leave(false);
  }
  touch(x, y) {
    if (this.state === 'away') return false;
    if (Math.hypot(x - this.x, y - (this.y - 40 * this.scale)) < 95 * this.scale) { this.leave(true); this.sc.flutter(); return true; }
    return false;
  }
  draw(g) {
    if (this.state === 'away') return;
    const a = this.art, fly = this.state !== 'perch', s = this.scale;
    g.save(); g.translate(this.x, this.y - (fly ? 40 * s : 52 * s)); g.scale(this.dir * s, s);
    if (fly) g.rotate(this.state === 'out' ? -0.22 : -0.08);
    const breathe = 1 + Math.sin(this.t * 7) * 0.012;
    if (!fly) { // lábak
      g.strokeStyle = '#5b4636'; g.lineWidth = 4.5; g.lineCap = 'round';
      for (const lx of [-8, 14]) { g.beginPath(); g.moveTo(lx, 36); g.lineTo(lx - 5, 45); g.lineTo(lx, 52); g.stroke(); g.lineWidth = 2.6; g.beginPath(); g.moveTo(lx, 52); g.quadraticCurveTo(lx + 9, 49, lx + 14, 55); g.moveTo(lx, 52); g.quadraticCurveTo(lx + 3, 55, lx + 5, 59); g.moveTo(lx, 52); g.quadraticCurveTo(lx - 7, 51, lx - 12, 56); g.stroke(); g.lineWidth = 4.5; }
    }
    const pk = this.peck > 0 ? Math.sin((1 - this.peck) * Math.PI) : 0;
    g.rotate(pk * 0.28);
    const flapS = Math.sin(this.flap);
    if (fly) { g.save(); g.translate(-2, -20); g.scale(0.9, flapS * 0.95); g.globalAlpha = 0.85; g.rotate(0.2); put(g, a.flight); g.restore(); }
    g.save(); g.translate(-48, 4); g.rotate(fly ? 0.05 : 0.12 + Math.sin(this.t * 2.3) * 0.05 - pk * 0.35); put(g, a.tail); g.restore();
    g.save(); g.scale(breathe, breathe); put(g, a.body); g.restore();
    g.save(); g.translate(30 + pk * 14, -36 + pk * 24); g.rotate(this.headA + pk * 0.55); put(g, a.head);
    // csőr és szem
    const open = this.peck <= 0 && this.sc.singing === this.sp ? Math.abs(Math.sin(this.t * 18)) * 4 : 0;
    g.fillStyle = lin(g, 24, -4, 44, 6, [[0, '#55504a'], [1, '#141210']]);
    g.beginPath(); g.moveTo(24, -5); g.quadraticCurveTo(36, -3 - open, 46, 2 - open); g.lineTo(26, 3); g.fill();
    g.fillStyle = '#2b2621'; g.beginPath(); g.moveTo(26, 3); g.lineTo(43, 3 + open); g.quadraticCurveTo(34, 9 + open, 24, 8); g.fill();
    eye(g, 11, -5, 5.6, this.blink > 0);
    g.restore();
    if (!fly) put(g, a.wing); else { g.save(); g.translate(2, -16); g.scale(1, -flapS); g.rotate(0.12); put(g, a.flight); g.restore(); }
    g.restore();
  }
}

class Squirrel {
  constructor(scene) {
    this.sc = scene; this.kind = KIND.MOUSE; this.state = 'away'; this.timer = R(20, 40); this.x = -300; this.dir = 1; this.t = 0; this.hop = 0;
    const rnd = rng(77);
    this.tail = sprite(230, 260, 170, 220, g => {
      const pts = [[0, 0], [-55, -10], [-92, -55], [-90, -115], [-55, -160], [-5, -170]];
      for (let i = 0; i < pts.length - 1; i++) for (let k = 0; k < 6; k++) {
        const u = k / 6, x = lerp(pts[i][0], pts[i + 1][0], u), y = lerp(pts[i][1], pts[i + 1][1], u), p = (i + u) / 5, r = 14 + Math.sin(p * Math.PI * 0.95) * 36;
        const dirA = Math.atan2(pts[i + 1][1] - pts[i][1], pts[i + 1][0] - pts[i][0]);
        g.fillStyle = 'rgba(160,70,24,.6)'; ell(g, x, y, r * 0.88, r * 0.88); g.fill();
        strokes(g, rnd, x, y, r * 0.9, r * 0.9, 110, 16, (px, py) => dirA + ((px - x) * -Math.sin(dirA) + (py - y) * Math.cos(dirA)) * 0.022, ['#8c3612', '#b4541f', '#d9823c', '#6b2a10', '#efb071'], 1.3, 0.8);
      }
    });
    this.body = sprite(220, 200, 110, 170, g => {
      const fur = ['#8d3a14', '#b85a22', '#d58440', '#6e2c10'];
      const bp = () => { g.beginPath(); g.moveTo(-52, 0); g.bezierCurveTo(-70, -55, -28, -100, 14, -90); g.bezierCurveTo(46, -82, 56, -44, 42, -4); g.bezierCurveTo(20, 8, -20, 8, -52, 0); };
      bp(); g.fillStyle = rad(g, 0, -60, 90, [[0, '#cf7030'], [0.7, '#a94a1a'], [1, '#77300f']]); g.fill();
      g.save(); bp(); g.clip(); g.fillStyle = rad(g, 34, -40, 36, [[0, '#f8ead2'], [0.7, '#ecd5ae'], [1, 'rgba(236,213,174,0)']]); ell(g, 34, -40, 26, 46, -0.15); g.fill(); g.restore();
      strokes(g, rnd, -12, -46, 50, 48, 650, 11, (x, y) => Math.PI * 0.62 + x * 0.008, fur, 1.1, 0.75);
      strokes(g, rnd, 32, -40, 17, 34, 140, 9, Math.PI * 0.55, ['#f6e6c8', '#e6caa0'], 1, 0.8);
      g.fillStyle = rad(g, -24, -24, 34, [[0, '#c4662a'], [1, '#8a3a13']]); ell(g, -24, -24, 29, 27); g.fill();
      strokes(g, rnd, -24, -24, 30, 28, 220, 10, (x, y) => Math.PI * 0.6, fur, 1.1, 0.8);
      g.fillStyle = '#8a3a13'; ell(g, -2, -2, 30, 8, -0.05); g.fill(); ell(g, 36, -3, 15, 6); g.fill();
      g.strokeStyle = '#3b1b0c'; g.lineWidth = 2; for (let i = 0; i < 4; i++) { g.beginPath(); g.moveTo(22 + i * 3, -3 + i); g.lineTo(32 + i * 2, -1 + i); g.stroke(); }
    });
    this.head = sprite(140, 130, 60, 80, g => {
      const fur = ['#8d3a14', '#b85a22', '#d58440'];
      for (const [ex, c] of [[-14, '#8a3812'], [8, '#a84c1c']]) { g.fillStyle = c; g.beginPath(); g.moveTo(ex - 11, -18); g.quadraticCurveTo(ex - 9, -52, ex + 1, -56); g.quadraticCurveTo(ex + 13, -44, ex + 10, -16); g.fill(); g.fillStyle = '#e2a679'; ell(g, ex + 1, -32, 4.5, 12); g.fill(); strokes(g, rnd, ex, -55, 4, 5, 22, 16, -Math.PI / 2, ['#6b2a10', '#a84c1c'], 0.9, 0.9); }
      const hp = () => { g.beginPath(); g.moveTo(-32, 2); g.bezierCurveTo(-30, -30, 14, -36, 34, -14); g.bezierCurveTo(48, -4, 52, 6, 44, 14); g.bezierCurveTo(24, 30, -24, 32, -32, 2); };
      hp(); g.fillStyle = rad(g, 0, -12, 56, [[0, '#d0712f'], [1, '#8b3a13']]); g.fill();
      g.save(); hp(); g.clip(); g.fillStyle = '#f4e2c2'; ell(g, 26, 22, 28, 14, -0.15); g.fill(); g.fillStyle = 'rgba(244,226,194,.6)'; ell(g, 8, -9, 14, 11); g.fill(); g.restore();
      strokes(g, rnd, -2, -3, 33, 24, 320, 7, (x, y) => Math.PI + y * 0.02, fur, 0.9, 0.7);
      g.fillStyle = '#3a1d12'; ell(g, 47, 5, 4.5, 3.6); g.fill();
      g.strokeStyle = 'rgba(60,30,15,.6)'; g.lineWidth = 0.8; for (let i = 0; i < 6; i++) { g.beginPath(); g.moveTo(36, 10); g.quadraticCurveTo(52, 8 + i * 3, 66, -2 + i * 7); g.stroke(); }
    });
  }
  get present() { return this.state !== 'away'; }
  get moving() { return this.state === 'run' || this.state === 'leave'; }
  touch(x, y) { if (this.state !== 'away' && Math.hypot(x - this.x, y - (this.sc.floor - 60)) < 120) { this.state = 'leave'; this.dir = x < this.x ? 1 : -1; this.fast = true; this.sc.rustle(); return true; } return false; }
  update(dt) {
    this.t += dt;
    if (this.state === 'away') { this.timer -= dt; if (this.timer <= 0) { this.dir = Math.random() < 0.5 ? 1 : -1; this.x = this.dir > 0 ? -160 : W + 160; this.goal = R(W * 0.18, W * 0.82); this.state = 'run'; this.hop = 0; this.sc.rustle(); } return; }
    if (this.state === 'run' || this.state === 'leave') {
      this.hop += dt * (this.fast ? 4.6 : 2.8); const ph = this.hop % 1; this.x += this.dir * (ph < 0.72 ? (this.fast ? 720 : 370) : 40) * dt;
      if (this.state === 'run' && (this.x - this.goal) * this.dir >= 0 && ph > 0.72) { this.state = 'sit'; this.timer = R(10, 20); }
      if (this.state === 'leave' && (this.x < -220 || this.x > W + 220)) { this.state = 'away'; this.timer = R(25, 55); this.fast = false; }
    } else { this.timer -= dt; if (this.timer <= 0) { this.state = 'leave'; this.dir = Math.random() < 0.5 ? 1 : -1; this.sc.rustle(); } }
  }
  draw(g) {
    if (this.state === 'away') return;
    const run = this.state !== 'sit', ph = this.hop % 1, jump = run && ph < 0.72 ? Math.sin(ph / 0.72 * Math.PI) : 0;
    const y = this.sc.floor - jump * 70;
    shadow(g, this.x, this.sc.floor + 2, 100 - jump * 30, 16, 0.45);
    g.save(); g.translate(this.x, y); g.scale(this.dir * 1.35, 1.35);
    const eat = !run && Math.sin(this.t * 0.7) > 0;
    g.save(); g.translate(-42, -14); g.rotate(run ? -0.38 + jump * 0.3 : Math.sin(this.t * 1.6) * 0.06 + (noise(this.t * 3, 4) > 0.55 ? 0.1 : 0)); put(g, this.tail); g.restore();
    g.save(); g.rotate(run ? (ph < 0.36 ? -0.28 : 0.18) * (jump > 0 ? 1 : 0.2) + 0.22 : Math.sin(this.t * 5) * 0.006); g.scale(run ? 1.12 : 1, run ? 0.9 : 1); put(g, this.body);
    g.translate(36, -92 + (eat ? Math.sin(this.t * 14) * 1.6 : 0)); g.rotate(run ? -0.1 : (eat ? 0.18 : noise(this.t * 0.9, 2) * 0.28)); put(g, this.head); eye(g, 13, -7, 7.5, (this.t % 3.7) < 0.12); g.restore();
    if (!run) { // mancsok dióval
      const my = -52 + (eat ? Math.sin(this.t * 14) * 2 : 4);
      if (eat) { g.fillStyle = rad(g, 46, my - 6, 16, [[0, '#c8975a'], [1, '#6e4522']]); ell(g, 50, my - 2, 11, 13); g.fill(); g.strokeStyle = 'rgba(60,35,15,.7)'; g.lineWidth = 1; g.beginPath(); g.moveTo(50, my - 15); g.quadraticCurveTo(46, my - 2, 50, my + 10); g.stroke(); }
      g.strokeStyle = '#9b431a'; g.lineCap = 'round'; g.lineWidth = 10; g.beginPath(); g.moveTo(22, -56); g.quadraticCurveTo(36, my + 6, 47, my + 4); g.stroke();
      g.lineWidth = 2.2; for (let i = 0; i < 3; i++) { g.beginPath(); g.moveTo(47, my + 2 + i * 2); g.lineTo(56, my - 1 + i * 4); g.stroke(); }
    }
    g.restore();
  }
}

class Butterfly {
  constructor(scene, seed) { this.sc = scene; this.kind = KIND.INSECT; this.seed = seed; this.t = seed; this.x = R(100, 900); this.y = R(100, 400); this.v = 90; this.a = R(0, TAU); this.present = true; this.scare = 0; this.moving = true; }
  update(dt) {
    this.t += dt; this.scare = Math.max(0, this.scare - dt);
    this.a += noise(this.t * 1.4, this.seed) * dt * 3.2; if (this.x < 60) this.a = 0; if (this.x > W - 60) this.a = Math.PI; if (this.y < 70) this.a = 1.4; if (this.y > 470) this.a = -1.4;
    const v = this.scare > 0 ? 360 : 80 + 50 * Math.abs(noise(this.t, this.seed + 3));
    this.x += Math.cos(this.a) * v * dt; this.y += Math.sin(this.a) * v * dt + Math.sin(this.t * 11) * 60 * dt;
  }
  touch(x, y) { if (Math.hypot(x - this.x, y - this.y) < 70) { this.scare = 1.4; this.a = Math.atan2(this.y - y, this.x - x); return true; } return false; }
  draw(g) {
    const f = Math.abs(Math.sin(this.t * 13));
    g.save(); g.translate(this.x, this.y); g.rotate(Math.cos(this.a) * 0.3); g.scale(1.1, 1.1);
    for (const side of [-1, 1]) {
      g.save(); g.scale(side * (0.18 + 0.82 * f), 1);
      g.fillStyle = rad(g, 6, -6, 46, [[0, '#ffd35a'], [0.55, '#f07f16'], [1, '#8d2f06']]);
      g.beginPath(); g.moveTo(1, -3); g.bezierCurveTo(14, -40, 46, -42, 42, -18); g.bezierCurveTo(40, -4, 18, 0, 1, 1); g.fill(); g.strokeStyle = '#1b0f08'; g.lineWidth = 2.5; g.stroke();
      g.beginPath(); g.moveTo(1, 1); g.bezierCurveTo(30, 2, 36, 22, 20, 30); g.bezierCurveTo(8, 34, 2, 18, 1, 4); g.fill(); g.stroke();
      g.lineWidth = 0.8; for (let i = 0; i < 4; i++) { g.beginPath(); g.moveTo(2, -1); g.quadraticCurveTo(20, -18 + i * 5, 38, -28 + i * 9); g.stroke(); }
      g.fillStyle = '#fff'; for (let i = 0; i < 4; i++) { ell(g, 37 - i * 2, -28 + i * 6, 1.8, 1.8); g.fill(); }
      g.restore();
    }
    g.fillStyle = '#23150c'; ell(g, 0, 0, 3.4, 17); g.fill(); ell(g, 0, -18, 4, 4); g.fill();
    g.strokeStyle = '#23150c'; g.lineWidth = 1.2; g.beginPath(); g.moveTo(-1, -20); g.quadraticCurveTo(-8, -34, -13, -34); g.moveTo(1, -20); g.quadraticCurveTo(8, -34, 13, -34); g.stroke();
    g.restore();
  }
}

class Garden {
  constructor(audio) {
    this.audio = audio; this.name = 'Madáretető'; this.amb = 'amb_garden'; this.singing = null; this.singT = 0; this.t = 0;
    this.floor = 596;
    this.bg = this.background(); this.fg = this.foreground();
    this.birds = [new Bird(this, 'greatTit', 1.5, 11), new Bird(this, 'robin', 1.4, 23), new Bird(this, 'blueTit', 1.3, 37), new Bird(this, 'sparrow', 1.36, 51)];
    this.birds[0].timer = 0.1; this.birds[1].timer = 2.5; this.birds[2].timer = 6;
    this.actors = [new Squirrel(this), ...this.birds, new Butterfly(this, 5)];
    const rnd = rng(9); this.blades = Array.from({ length: 150 }, () => ({ x: rnd() * W, h: 30 + rnd() * 75, w: 3 + rnd() * 5, p: rnd() * TAU, c: ['#35561f', '#4d7429', '#6b9136', '#86a844'][Math.floor(rnd() * 4)] }));
  }
  background() {
    const c = canvas(W, H), g = c.getContext('2d'), rnd = rng(3);
    g.fillStyle = lin(g, 0, 0, 0, H, [[0, '#9fc3d8'], [0.4, '#cfe0c8'], [0.7, '#86a558'], [1, '#3e5a28']]); g.fillRect(0, 0, W, H);
    const blob = (n, y0, y1, r0, r1, cols, blur, alpha) => { g.save(); g.filter = 'blur(' + blur + 'px)'; g.globalAlpha = alpha; for (let i = 0; i < n; i++) { g.fillStyle = cols[Math.floor(rnd() * cols.length)]; ell(g, rnd() * W, y0 + rnd() * (y1 - y0), r0 + rnd() * (r1 - r0), (r0 + rnd() * (r1 - r0)) * 0.8, rnd() * 3); g.fill(); } g.restore(); };
    blob(90, 60, 430, 30, 90, ['#5f7f48', '#79995a', '#8fae66', '#4c6b3c'], 24, 0.85);
    blob(70, 0, 260, 14, 45, ['#476636', '#64864a', '#96b670'], 12, 0.85);
    blob(120, 40, 440, 5, 17, ['#f3f6d2', '#e2efb6', '#ffffff', '#cfe09a'], 4, 0.5);
    blob(60, 380, 520, 25, 70, ['#4b6a30', '#6c8c3d', '#39531f'], 14, 0.9);
    blob(14, 420, 500, 6, 11, ['#e8748c', '#f2c94c', '#f6f1e8'], 5, 0.85);
    g.fillStyle = lin(g, 0, 0, W * 0.6, H * 0.7, [[0, 'rgba(255,240,180,.32)'], [1, 'rgba(255,240,180,0)']]); g.fillRect(0, 0, W, H);
    return c;
  }
  foreground() {
    const c = canvas(W, H), g = c.getContext('2d'), rnd = rng(12), f = this.floor;
    // vastag ág bal oldalt fent
    const branch = (pts, w0, w1) => { g.lineCap = 'round'; for (let i = 0; i < 40; i++) { const u = i / 40, v = (i + 1) / 40; const at = t => [0, 1].map(k => (1 - t) * (1 - t) * pts[0][k] + 2 * (1 - t) * t * pts[1][k] + t * t * pts[2][k]); const a = at(u), b = at(v); g.strokeStyle = '#4a3526'; g.lineWidth = lerp(w0, w1, u); g.beginPath(); g.moveTo(a[0], a[1]); g.lineTo(b[0], b[1]); g.stroke(); g.strokeStyle = 'rgba(170,135,98,.55)'; g.lineWidth = lerp(w0, w1, u) * 0.3; g.beginPath(); g.moveTo(a[0], a[1] - lerp(w0, w1, u) * 0.28); g.lineTo(b[0], b[1] - lerp(w0, w1, v) * 0.28); g.stroke(); strokes(g, rnd, a[0], a[1], lerp(w0, w1, u) * 0.6, lerp(w0, w1, u) * 0.4, 9, 9, 0.05, ['#2b1d12', '#7a5b40', '#9a9f84'], 1.2, 0.7); } };
    branch([[-30, 300], [190, 345], [W * 0.36, 322]], 40, 12); branch([[130, 330], [190, 250], [290, 215]], 15, 4);
    branch([[W + 30, 245], [W - 190, 300], [W * 0.68, 286]], 34, 11);
    for (const [lx, ly] of [[40, 285], [292, 214], [260, 225], [120, 320], [W - 40, 240], [W - 150, 275], [W * 0.36, 320], [W * 0.68, 285]]) for (let i = 0; i < 6; i++) leaf(g, lx + rnd() * 30 - 15, ly + rnd() * 12 - 6, 40 + rnd() * 32, -2.6 + rnd() * 5.2 * 0.6 + (i % 2 ? 2.4 : 0), '#3f6a25', '#7aa340');
    // etetődeszka
    shadow(g, W / 2, 706, W * 0.5, 40, 0.5);
    g.fillStyle = '#5a3d27'; g.fillRect(W * 0.2, f + 40, 46, H - f); g.fillRect(W * 0.8 - 46, f + 40, 46, H - f);
    g.fillStyle = lin(g, 0, f - 22, 0, f + 22, [[0, '#c49a68'], [1, '#98704a']]); g.beginPath(); g.moveTo(W * 0.09, f - 22); g.lineTo(W * 0.91, f - 22); g.lineTo(W * 0.945, f + 22); g.lineTo(W * 0.055, f + 22); g.fill();
    g.fillStyle = lin(g, 0, f + 22, 0, f + 62, [[0, '#8a623e'], [1, '#543721']]); g.fillRect(W * 0.055, f + 22, W * 0.89, 40);
    g.save(); g.beginPath(); g.rect(W * 0.06, f - 22, W * 0.88, 84); g.clip();
    for (let i = 0; i < 520; i++) { const x = rnd() * W, y = f - 22 + rnd() * 84; g.strokeStyle = rnd() < 0.5 ? 'rgba(75,45,22,.35)' : 'rgba(240,210,165,.25)'; g.lineWidth = 0.6 + rnd() * 1.4; g.beginPath(); g.moveTo(x, y); g.bezierCurveTo(x + 30, y + rnd() * 3 - 1.5, x + 60, y + rnd() * 3 - 1.5, x + 40 + rnd() * 90, y); g.stroke(); }
    g.restore();
    // magvak
    for (let i = 0; i < 230; i++) { const x = W / 2 + (rnd() + rnd() - 1) * W * 0.36, y = f - 14 + rnd() * 30, sun = rnd() < 0.45; g.save(); g.translate(x, y); g.rotate(rnd() * 3); g.fillStyle = 'rgba(40,20,5,.35)'; ell(g, 1, 2, 6, 3.4); g.fill(); g.fillStyle = sun ? '#2e2a26' : pick(['#e3c27a', '#d7a95b', '#c98c45']); ell(g, 0, 0, sun ? 6.5 : 4.5, sun ? 3.6 : 3.2); g.fill(); if (sun) { g.strokeStyle = 'rgba(235,230,215,.75)'; g.lineWidth = 0.9; g.beginPath(); g.moveTo(-5, 0); g.lineTo(5, 0); g.stroke(); } g.restore(); }
    return c;
  }
  freeSpot(bird) {
    const spots = [{ x: W * 0.3, y: this.floor - 2, min: W * 0.14, max: W * 0.44 }, { x: W * 0.68, y: this.floor, min: W * 0.56, max: W * 0.86 }, { x: W * 0.49, y: this.floor + 6, min: W * 0.4, max: W * 0.6 }, { x: W * 0.17, y: 330, min: W * 0.12, max: W * 0.3 }, { x: W * 0.81, y: 285, min: W * 0.73, max: W * 0.9 }];
    const free = spots.filter(s => !this.birds.some(b => b !== bird && b.spot && Math.abs(b.spot.x - s.x) < 40));
    return pick(free.length ? free : spots);
  }
  call(sp) { const snd = sp === 'robin' ? 'wren' : sp === 'sparrow' ? null : 'thrush'; if (this.singT > 0) return; this.singing = sp; this.singT = 2.6; if (snd && Math.random() < 0.65) this.audio.play(snd, 0.8); else this.audio.tweet(); }
  thud() { this.audio.play('rustle', 0.25); }
  flutter() { this.audio.play('rustle', 0.9); }
  rustle() { this.audio.play('rustle', 0.8); }
  update(dt) { this.t += dt; this.singT -= dt; if (this.singT <= 0) this.singing = null; if (Math.random() < dt / 45) this.audio.play('pecker', 0.35); for (const a of this.actors) a.update(dt); }
  draw(g) {
    g.drawImage(this.bg, 0, 0);
    // lebegő fényfoltok
    g.save(); g.globalCompositeOperation = 'lighter'; for (let i = 0; i < 14; i++) { const x = (i * 197 + this.t * 6 * (1 + i % 3)) % (W + 80) - 40, y = 60 + (i * 83) % 380 + Math.sin(this.t * 0.5 + i) * 18; g.fillStyle = rad(g, x, y, 9 + i % 5 * 3, [[0, 'rgba(255,245,200,.22)'], [1, 'rgba(255,245,200,0)']]); ell(g, x, y, 24, 24); g.fill(); } g.restore();
    g.drawImage(this.fg, 0, 0);
    for (const a of this.actors) a.draw(g);
    g.lineCap = 'round';
    for (const b of this.blades) { const sway = Math.sin(this.t * 1.3 + b.p + b.x * 0.006) * b.h * 0.18; g.strokeStyle = b.c; g.lineWidth = b.w; g.beginPath(); g.moveTo(b.x, H + 8); g.quadraticCurveTo(b.x + sway * 0.3, H - b.h * 0.55, b.x + sway, H - b.h); g.stroke(); }
    vignette(g, W, H, 0.34);
  }
}
