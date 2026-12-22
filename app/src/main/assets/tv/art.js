'use strict';
// Közös rajz- és mozgássegédek.
const TAU = Math.PI * 2;
const H = 720;            // logikai magasság; a szélesség a képaránytól függ
let W = 1280;
function rng(seed) { let s = seed >>> 0 || 1; return () => { s ^= s << 13; s >>>= 0; s ^= s >> 17; s ^= s << 5; s >>>= 0; return s / 4294967296; }; }
const R = (a, b) => a + Math.random() * (b - a);
const pick = a => a[Math.floor(Math.random() * a.length)];
const clamp = (v, a, b) => v < a ? a : v > b ? b : v;
const lerp = (a, b, t) => a + (b - a) * t;
const ease = t => t * t * (3 - 2 * t);
// Sima, ismétlődésmentes zaj (-1..1)
function noise(t, seed) { return (Math.sin(t * 1.3 + seed) + Math.sin(t * 2.17 + seed * 2.7) * 0.6 + Math.sin(t * 4.71 + seed * 5.1) * 0.3) / 1.9; }
function canvas(w, h) { const c = document.createElement('canvas'); c.width = Math.ceil(w); c.height = Math.ceil(h); return c; }
// Előre megrajzolt elem: origó a (ox,oy) pontban, kétszeres felbontás.
function sprite(w, h, ox, oy, draw) { const c = canvas(w * 2, h * 2); const g = c.getContext('2d'); g.scale(2, 2); g.translate(ox, oy); draw(g); return { c, w, h, ox, oy }; }
function put(g, s) { g.drawImage(s.c, -s.ox, -s.oy, s.w, s.h); }
function ell(g, x, y, rx, ry, a) { g.beginPath(); g.ellipse(x, y, rx, ry, a || 0, 0, TAU); }
function rad(g, x, y, r, stops, x2, y2) { const gr = g.createRadialGradient(x, y, 0, x2 === undefined ? x : x2, y2 === undefined ? y : y2, r); stops.forEach(s => gr.addColorStop(s[0], s[1])); return gr; }
function lin(g, x0, y0, x1, y1, stops) { const gr = g.createLinearGradient(x0, y0, x1, y1); stops.forEach(s => gr.addColorStop(s[0], s[1])); return gr; }
// Szőr / toll vonások egy ellipszisen belül, adott irányba
function strokes(g, rnd, x, y, rx, ry, n, len, ang, colors, width, alpha) {
  g.save(); g.globalAlpha = alpha; g.lineCap = 'round';
  for (let i = 0; i < n; i++) {
    const r = Math.sqrt(rnd()), a = rnd() * TAU, px = x + Math.cos(a) * r * rx, py = y + Math.sin(a) * r * ry;
    const d = (typeof ang === 'function' ? ang(px, py) : ang) + (rnd() - 0.5) * 0.35, l = len * (0.6 + rnd() * 0.8);
    g.strokeStyle = colors[Math.floor(rnd() * colors.length)]; g.lineWidth = width * (0.6 + rnd() * 0.8);
    g.beginPath(); g.moveTo(px, py); g.quadraticCurveTo(px + Math.cos(d) * l * 0.5, py + Math.sin(d) * l * 0.5 - 0.6, px + Math.cos(d) * l, py + Math.sin(d) * l); g.stroke();
  }
  g.restore();
}
function eye(g, x, y, r, blink) {
  if (blink) { g.strokeStyle = '#1a120c'; g.lineWidth = r * 0.5; g.beginPath(); g.moveTo(x - r, y); g.quadraticCurveTo(x, y + r * 0.6, x + r, y); g.stroke(); return; }
  g.fillStyle = 'rgba(245,235,215,.55)'; ell(g, x, y, r * 1.32, r * 1.32); g.fill();
  g.fillStyle = rad(g, x - r * 0.2, y - r * 0.2, r * 1.3, [[0, '#3a2416'], [0.55, '#120a06'], [1, '#000']]); ell(g, x, y, r, r); g.fill();
  g.fillStyle = '#fff'; ell(g, x + r * 0.32, y - r * 0.38, r * 0.27, r * 0.27); g.fill();
  g.fillStyle = 'rgba(190,215,255,.6)'; ell(g, x - r * 0.3, y + r * 0.38, r * 0.16, r * 0.13); g.fill();
}
// Levél, erezettel
function leaf(g, x, y, len, ang, c1, c2, vein) {
  g.save(); g.translate(x, y); g.rotate(ang);
  g.fillStyle = lin(g, 0, -len * 0.3, 0, len * 0.3, [[0, c1], [0.5, c2], [1, c1]]);
  g.beginPath(); g.moveTo(0, 0); g.bezierCurveTo(len * 0.25, -len * 0.38, len * 0.72, -len * 0.3, len, 0); g.bezierCurveTo(len * 0.72, len * 0.3, len * 0.25, len * 0.38, 0, 0); g.fill();
  g.strokeStyle = vein || 'rgba(255,255,220,.28)'; g.lineWidth = Math.max(0.6, len * 0.018);
  g.beginPath(); g.moveTo(-len * 0.08, 0); g.lineTo(len * 0.9, 0);
  for (let i = 1; i < 5; i++) { const px = len * i * 0.17; g.moveTo(px, 0); g.lineTo(px + len * 0.14, -len * 0.14 * (1 - i * 0.1)); g.moveTo(px, 0); g.lineTo(px + len * 0.14, len * 0.14 * (1 - i * 0.1)); }
  g.stroke(); g.restore();
}
function vignette(g, w, h, a) { g.fillStyle = rad(g, w / 2, h * 0.46, Math.max(w, h) * 0.75, [[0.45, 'rgba(0,0,0,0)'], [1, 'rgba(0,0,0,' + a + ')']]); g.fillRect(0, 0, w, h); }
function shadow(g, x, y, rx, ry, a) { g.save(); g.translate(x, y); g.scale(1, ry / rx); g.fillStyle = rad(g, 0, 0, rx, [[0, 'rgba(20,12,4,' + a + ')'], [1, 'rgba(20,12,4,0)']]); ell(g, 0, 0, rx, rx); g.fill(); g.restore(); }
// Zsákmányfajták indexe (azonos a Kotlin PreyKind sorrendjével)
const KIND = { MOUSE: 0, INSECT: 1, FISH: 2, BIRD: 3 };
