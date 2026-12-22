'use strict';
// Cica-TV vezérlés: jelenetek váltása, hang, érintés, mérések átadása az alkalmazásnak.
const cv = document.getElementById('c'), ctx = cv.getContext('2d');
const params = new URLSearchParams(location.search);
const host = window.Android || null;
const EPISODE = 240; // mp egy jelenetből
class Sound {
  constructor() { this.on = true; this.pool = {}; this.amb = null; this.ac = null; }
  play(name, vol) {
    if (!this.on) return;
    const p = this.pool[name] || (this.pool[name] = new Audio('snd/' + name + '.mp3'));
    if (!p.paused && p.currentTime > 0.05 && name !== 'rustle') return;
    p.volume = clamp(vol === undefined ? 1 : vol, 0, 1); p.currentTime = 0; const r = p.play(); if (r) r.catch(() => {});
  }
  ambient(name) {
    if (this.amb) this.amb.pause();
    this.amb = new Audio('snd/' + name + '.mp3'); this.amb.loop = true; this.amb.volume = 0.55; if (this.on) { const r = this.amb.play(); if (r) r.catch(() => {}); }
  }
  enable(on) { this.on = on; if (!on) { if (this.amb) this.amb.pause(); Object.values(this.pool).forEach(p => p.pause()); } else if (this.amb) { const r = this.amb.play(); if (r) r.catch(() => {}); } }
  tone(f0, f1, dur, vol, delay) {
    if (!this.on) return;
    try {
      const ac = this.ac || (this.ac = new AudioContext()); const t = ac.currentTime + (delay || 0);
      const o = ac.createOscillator(), gn = ac.createGain(); o.frequency.setValueAtTime(f0, t); o.frequency.exponentialRampToValueAtTime(f1, t + dur);
      gn.gain.setValueAtTime(0.0001, t); gn.gain.exponentialRampToValueAtTime(vol, t + dur * 0.3); gn.gain.exponentialRampToValueAtTime(0.0001, t + dur);
      o.connect(gn); gn.connect(ac.destination); o.start(t); o.stop(t + dur + 0.02);
    } catch (e) { /* hang nélkül tovább */ }
  }
  squeak() { this.tone(2400, 3300, 0.09, 0.16); this.tone(2900, 2300, 0.11, 0.16, 0.13); }
  tweet() { const n = 3 + Math.floor(Math.random() * 3); for (let i = 0; i < n; i++) { const f = R(3000, 4600); this.tone(f, f * R(0.8, 1.35), 0.07, 0.13, i * 0.11); } }
  plop() { this.tone(520, 190, 0.12, 0.2); }
}
const sound = new Sound();
if (params.get('sound') === '0') sound.on = false;
function size() { const a = (window.innerWidth || 1280) / (window.innerHeight || 720); W = Math.round(H * clamp(a, 1.3, 2.4)); const dpr = Math.min(window.devicePixelRatio || 1, 2); const k = Math.min(1.5, window.innerHeight * dpr / H); cv.width = Math.round(W * k); cv.height = Math.round(H * k); ctx.setTransform(k, 0, 0, k, 0, 0); }
size();
const SCENES = [Garden, Forest, Pond];
let index = Math.abs(parseInt(params.get('scene') || '0', 10)) % SCENES.length, scene = null, prev = null, fade = 0, inScene = 0, reportT = 0, seen = [0, 0, 0, 0], paused = false;
function load(i) {
  prev = scene ? canvas(W, H) : null; if (prev) scene.draw(prev.getContext('2d'));
  index = i % SCENES.length; scene = new SCENES[index](sound); fade = prev ? 1 : 0; inScene = 0; sound.ambient(scene.amb);
}
function report() { if (host) host.report(seen[0], seen[1], seen[2], seen[3]); seen = [0, 0, 0, 0]; reportT = 0; }
function step(dt) {
  inScene += dt; if (inScene > EPISODE) load(index + 1);
  scene.update(dt); if (fade > 0) fade -= dt / 1.6;
  const vis = [0, 0, 0, 0]; for (const a of scene.actors) if (a.present) vis[a.kind] = 1; for (let k = 0; k < 4; k++) seen[k] += vis[k] * dt;
  reportT += dt; if (reportT >= 5) report();
}
function render() { scene.draw(ctx); if (fade > 0 && prev) { ctx.globalAlpha = clamp(fade, 0, 1); ctx.drawImage(prev, 0, 0); ctx.globalAlpha = 1; } }
let last = 0;
function frame(now) { if (!paused) { const dt = last ? Math.min(0.05, (now - last) / 1000) : 0.016; step(dt); render(); } last = now; requestAnimationFrame(frame); }
function tap(px, py) {
  const x = px / window.innerWidth * W, y = py / window.innerHeight * H;
  if (scene.tap) scene.tap(x, y);
  for (let i = scene.actors.length - 1; i >= 0; i--) { const a = scene.actors[i]; if (a.touch(x, y)) { if (host) host.touch(a.kind, a.moving ? 1 : 0); return; } }
}
cv.addEventListener('pointerdown', e => { e.preventDefault(); tap(e.clientX, e.clientY); });
// Az alkalmazás vezérlése
window.tv = {
  next() { load(index + 1); }, sound(on) { sound.enable(!!on); }, flush() { report(); },
  pause(p) { paused = !!p; last = 0; if (p) { if (sound.amb) sound.amb.pause(); } else if (sound.on && sound.amb) { const r = sound.amb.play(); if (r) r.catch(() => {}); } },
  // képellenőrzéshez: előreléptetés rajzolás nélkül, majd egy képkocka
  advance(sec) { for (let t = 0; t < sec; t += 1 / 30) step(1 / 30); render(); },
};
load(index);
if (params.get('manual') !== '1') requestAnimationFrame(frame); else render();
