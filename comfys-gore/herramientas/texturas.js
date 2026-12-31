// Genera las texturas de Comfy's Gore (gotas, manchas, niebla, salpicaduras de pantalla) como PNG.
// Todo se dibuja con matemáticas (ruido y círculos), nada copiado de otros mods.
// Uso (desde comfys-gore):  node herramientas/texturas.js
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const OUT = path.join(__dirname, '..', 'src', 'main', 'resources', 'assets', 'comfysgore', 'textures', 'fx');
fs.mkdirSync(OUT, { recursive: true });

// --- Escritor de PNG mínimo (RGBA de 8 bits) ---
const CRC = new Uint32Array(256).map((_, n) => {
  let c = n;
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  return c >>> 0;
});
function crc32(buf) {
  let c = 0xffffffff;
  for (const b of buf) c = CRC[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type), data]);
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
}
function savePng(name, w, h, px) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    for (let x = 0; x < w * 4; x++) raw[y * (w * 4 + 1) + 1 + x] = px[y * w * 4 + x];
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;
  const png = Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
  fs.writeFileSync(path.join(OUT, name + '.png'), png);
  console.log('creada', name + '.png', w + 'x' + h);
}

// --- Azar con semilla y ruido de valor suave ---
function rng(seed) {
  let s = seed >>> 0;
  return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; };
}
function noise2(seed) {
  const r = rng(seed); const P = 64; const g = [];
  for (let i = 0; i < P * P; i++) g.push(r());
  const at = (x, y) => g[((y % P + P) % P) * P + ((x % P + P) % P)];
  const sm = (t) => t * t * (3 - 2 * t);
  return (x, y) => {
    const xi = Math.floor(x), yi = Math.floor(y); const fx = sm(x - xi), fy = sm(y - yi);
    const a = at(xi, yi), b = at(xi + 1, yi), c = at(xi, yi + 1), d = at(xi + 1, yi + 1);
    return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
  };
}
function fbm(n, x, y, oct = 4) {
  let v = 0, amp = 0.5, f = 1;
  for (let i = 0; i < oct; i++) { v += amp * n(x * f, y * f); f *= 2; amp *= 0.5; }
  return v / (1 - Math.pow(0.5, oct));
}
const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
const smooth = (a, b, v) => { const t = clamp((v - a) / (b - a)); return t * t * (3 - 2 * t); };

// Rellena una imagen a partir de un "campo de espesor": >0 dentro de la sangre. Devuelve los píxeles
// El color es gris (se tiñe en el juego): borde algo más oscuro (sangre secándose), centro con brillo húmedo
function shade(w, h, field, opts = {}) {
  const px = new Uint8Array(w * h * 4);
  const n = noise2(opts.seed || 1);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const u = (x + 0.5) / w, v = (y + 0.5) / h;
    const t = field(u, v);
    const aa = 1.5 / w;
    const alpha = smooth(-aa, aa, t);
    if (alpha <= 0) continue;
    const depth = smooth(0, opts.depthScale || 0.08, t);
    const grain = fbm(n, u * 18, v * 18, 3);
    let val = 0.55 + depth * 0.35 + (grain - 0.5) * 0.16;
    // Anillo oscuro del borde
    val -= (1 - smooth(0, 0.025, t)) * 0.18;
    // Brillo húmedo arriba a la izquierda dentro de las zonas gruesas
    if (opts.gloss) {
      const gl = smooth(0.04, 0.12, t) * Math.pow(clamp(1 - Math.hypot(u - opts.gloss[0], v - opts.gloss[1]) / opts.gloss[2]), 2);
      val += gl * 0.35;
    }
    val = clamp(val);
    const i = (y * w + x) * 4;
    px[i] = px[i + 1] = px[i + 2] = Math.round(val * 255);
    px[i + 3] = Math.round(alpha * (opts.alpha || 0.96) * 255);
  }
  return px;
}

// Versión PIXELADA (estilo Minecraft): cada píxel está lleno o vacío (sin bordes suaves) y solo hay unos pocos tonos:
// borde oscuro, cuerpo, zona gruesa y un par de píxeles de brillo. Se decide si un píxel se llena mirando 4x4 puntos dentro de él
function pixelShade(w, h, field, opts = {}) {
  const on = new Uint8Array(w * h); const thick = new Float32Array(w * h);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    let inside = 0, best = -1;
    for (let sy = 0; sy < 4; sy++) for (let sx = 0; sx < 4; sx++) {
      const t = field((x + (sx + 0.5) / 4) / w, (y + (sy + 0.5) / 4) / h);
      if (t > 0) inside++; best = Math.max(best, t);
    }
    on[y * w + x] = inside >= 6 ? 1 : 0; thick[y * w + x] = best;
  }
  const px = new Uint8Array(w * h * 4); const r = rng(opts.seed || 1);
  const isOn = (x, y) => x >= 0 && y >= 0 && x < w && y < h && on[y * w + x];
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    if (!on[y * w + x]) continue;
    const edge = !isOn(x - 1, y) || !isOn(x + 1, y) || !isOn(x, y - 1) || !isOn(x, y + 1);
    const t = thick[y * w + x];
    let val = edge ? 0.6 : (t > (opts.thick || 0.06) ? 0.9 : 0.76);
    // Algún píxel suelto más oscuro (textura) y brillo húmedo de 1-2 píxeles en lo grueso
    if (!edge && r() < 0.12) val -= 0.1;
    if (opts.gloss && !edge && Math.hypot((x + 0.5) / w - opts.gloss[0], (y + 0.5) / h - opts.gloss[1]) < opts.gloss[2]) val = 1.0;
    const i = (y * w + x) * 4;
    px[i] = px[i + 1] = px[i + 2] = Math.round(clamp(val) * 255); px[i + 3] = 255;
  }
  return px;
}

// --- Blanco: los cubitos de sangre son de color liso (el color y el sombreado de cada cara se ponen en el juego) ---
(function blanco() {
  const S = 4; const px = new Uint8Array(S * S * 4).fill(255);
  savePng('blanco', S, S, px);
})();

// --- Niebla de sangre (bocanada suave y deshilachada) ---
(function niebla() {
  const S = 16; const px = new Uint8Array(S * S * 4); const n = noise2(5);
  for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) {
    const u = (x + 0.5) / S * 2 - 1, v = (y + 0.5) / S * 2 - 1;
    const d = Math.hypot(u, v);
    const cloud = fbm(n, u * 3 + 10, v * 3 + 10, 4);
    const a = clamp(smooth(1.0, 0.2, d + (cloud - 0.5) * 0.6)) * (0.55 + cloud * 0.45);
    const i = (y * S + x) * 4;
    // Pixelada: solo 3 niveles de opacidad y 2 tonos
    const qa = a < 0.22 ? 0 : a < 0.45 ? 0.4 : 0.7;
    const val = cloud > 0.5 ? 0.85 : 0.65;
    px[i] = px[i + 1] = px[i + 2] = Math.round(val * 255); px[i + 3] = Math.round(qa * 255);
  }
  savePng('niebla', S, S, px);
})();

// --- Manchas del suelo: charco irregular, gotas satélite y salpicones alargados ---
function splatField(seed, opts) {
  const r = rng(seed); const n = noise2(seed * 13 + 3);
  const R = opts.radius;
  const blobs = [];
  // Lóbulos del charco central
  for (let i = 0; i < opts.lobes; i++) {
    const ang = r() * Math.PI * 2, dist = r() * R * 0.85;
    blobs.push({ x: 0.5 + Math.cos(ang) * dist, y: 0.5 + Math.sin(ang) * dist, r: R * (0.35 + r() * 0.45) });
  }
  // Gotitas alrededor y salpicones en línea (como si la sangre hubiera caído con fuerza)
  const sats = [];
  for (let i = 0; i < opts.sats; i++) {
    const ang = r() * Math.PI * 2, dist = R * (1.05 + r() * 0.9);
    const big = r();
    sats.push({ x: 0.5 + Math.cos(ang) * dist, y: 0.5 + Math.sin(ang) * dist, r: 0.016 + big * big * 0.03 });
  }
  const streaks = [];
  for (let i = 0; i < opts.streaks; i++) {
    const ang = r() * Math.PI * 2; const len = R * (0.7 + r() * 0.8);
    streaks.push({ ang, len, w: 0.02 + r() * 0.018 });
  }
  return (u, v) => {
    let best = -1;
    // Unión suave de los lóbulos (metabolas)
    let sum = 0;
    for (const b of blobs) { const d2 = ((u - b.x) ** 2 + (v - b.y) ** 2) / (b.r * b.r); sum += Math.exp(-d2 * 2.2); }
    const wob = (fbm(n, u * 7, v * 7, 5) - 0.5) * 1.1;
    best = Math.max(best, (sum + wob - 0.45) * 0.18);
    for (const s of sats) best = Math.max(best, s.r - Math.hypot(u - s.x, v - s.y));
    for (const s of streaks) {
      const dx = u - 0.5, dy = v - 0.5;
      const along = dx * Math.cos(s.ang) + dy * Math.sin(s.ang);
      const across = -dx * Math.sin(s.ang) + dy * Math.cos(s.ang);
      if (along > R * 0.5 && along < R * 0.5 + s.len) {
        const k = (along - R * 0.5) / s.len; // se afina hacia la punta y acaba en gotita
        const width = s.w * (1 - k * 0.85);
        best = Math.max(best, width - Math.abs(across));
      }
      const tipX = 0.5 + Math.cos(s.ang) * (R * 0.5 + s.len + 0.02), tipY = 0.5 + Math.sin(s.ang) * (R * 0.5 + s.len + 0.02);
      best = Math.max(best, s.w * 0.8 - Math.hypot(u - tipX, v - tipY));
    }
    // Margen para que nada toque el borde de la textura
    const edge = Math.min(u, v, 1 - u, 1 - v) - 0.02;
    return Math.min(best, edge);
  };
}
const SPLATS = [
  { seed: 11, radius: 0.22, lobes: 6, sats: 14, streaks: 4 },
  { seed: 23, radius: 0.18, lobes: 5, sats: 22, streaks: 7 },
  { seed: 37, radius: 0.26, lobes: 8, sats: 9, streaks: 2 },
  { seed: 51, radius: 0.15, lobes: 4, sats: 26, streaks: 9 },
];
SPLATS.forEach((o, i) => {
  savePng('mancha_' + i, 32, 32, pixelShade(32, 32, splatField(o.seed, o), { seed: o.seed, thick: 0.05, gloss: [0.44, 0.42, 0.045] }));
});

// --- Salpicaduras de pantalla: gota grande con regueros que escurren hacia abajo ---
function screenField(seed) {
  const base = splatField(seed, { radius: 0.17, lobes: 5, sats: 12, streaks: 3 });
  const r = rng(seed + 999);
  const drips = [];
  const count = 2 + Math.floor(r() * 3);
  for (let i = 0; i < count; i++) {
    drips.push({ x: 0.5 + (r() - 0.5) * 0.28, len: 0.18 + r() * 0.28, w: 0.02 + r() * 0.016 });
  }
  return (u, v) => {
    let best = base(u, v);
    for (const d of drips) {
      const top = 0.5, bottom = 0.5 + d.len;
      if (v > top && v < bottom) {
        const wav = Math.sin(v * 40 + d.x * 30) * 0.003;
        best = Math.max(best, d.w * (1 - (v - top) / d.len * 0.35) - Math.abs(u - d.x - wav));
      }
      // Gota gorda al final del reguero
      best = Math.max(best, d.w * 1.6 - Math.hypot(u - d.x, (v - bottom) * 0.8));
    }
    return Math.min(best, Math.min(u, v, 1 - u, 1 - v) - 0.02);
  };
}
[61, 73, 89, 97].forEach((seed, i) => {
  savePng('pantalla_' + i, 32, 32, pixelShade(32, 32, screenField(seed), { seed, thick: 0.05, gloss: [0.44, 0.42, 0.045] }));
});

