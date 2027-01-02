// Dibuja los iconos animados de los menús de Comfy's Tales (pixel art propio, hecho por código: nada copiado).
// Uso: node herramientas/iconos-tales.js [hoja de muestra.png]
// Sale comfys-tales/.../textures/gui/menu_icons.png: una fila por icono (el orden es el de client/ui/MenuIcon.java) y FRAMES columnas de N x N.
// El fotograma 0 es el icono en reposo; los demás, lo que hace al pasar el ratón (y vuelve al 0)
const zlib = require('zlib'), fs = require('fs'), path = require('path');
const N = 24, FRAMES = 12, TAU = Math.PI * 2;

// ---- El lienzo de un fotograma
let px;
const hex = h => [h >> 16 & 255, h >> 8 & 255, h & 255];
const set = (x, y, c, a = 255) => { x = Math.round(x); y = Math.round(y); if (c == null || x < 0 || y < 0 || x >= N || y >= N) return; const i = (y * N + x) * 4, k = a / 255, q = hex(c); for (let j = 0; j < 3; j++) px[i + j] = px[i + 3] ? px[i + j] * (1 - k) + q[j] * k : q[j]; px[i + 3] = Math.max(px[i + 3], a); };
const clear = (x, y) => { if (x >= 0 && y >= 0 && x < N && y < N) px[(y * N + x) * 4 + 3] = 0; };
const rect = (x, y, w, h, c) => { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) set(x + i, y + j, typeof c === 'function' ? c(i / Math.max(1, w - 1), j / Math.max(1, h - 1), i, j) : c); };
const each = f => { for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) { const c = f(x, y); if (c != null) set(x, y, c); } };
// Una rampa (oscuro → claro) por lo iluminado (0..1)
const tone = (ramp, k) => ramp[Math.max(0, Math.min(ramp.length - 1, Math.floor(k * ramp.length)))];
// Una bola iluminada desde arriba a la izquierda
const ball = (cx, cy, r, ramp, sx = 1, sy = 1) => each((x, y) => { const dx = (x - cx) / sx, dy = (y - cy) / sy, d = Math.hypot(dx, dy); if (d > r) return null; const z = Math.sqrt(Math.max(0, r * r - d * d)) / r; return tone(ramp, 0.12 + 0.5 * z + 0.42 * (-dx * 0.6 - dy * 0.8) / r); });
const inside = (p, x, y) => { let c = false; for (let i = 0, j = p.length - 1; i < p.length; j = i++) if ((p[i][1] > y) !== (p[j][1] > y) && x < (p[j][0] - p[i][0]) * (y - p[i][1]) / (p[j][1] - p[i][1]) + p[i][0]) c = !c; return c; };
const poly = (p, c) => each((x, y) => inside(p, x + 0.01, y + 0.01) ? typeof c === 'function' ? c(x, y) : c : null);
const line = (x0, y0, x1, y1, c, w = 1) => { const n = Math.ceil(Math.hypot(x1 - x0, y1 - y0) * 2) + 1; for (let i = 0; i <= n; i++) { const x = x0 + (x1 - x0) * i / n, y = y0 + (y1 - y0) * i / n; if (w === 1) set(x, y, c); else rect(Math.round(x - (w - 1) / 2), Math.round(y - (w - 1) / 2), w, w, c); } };
const arc = (cx, cy, r, a0, a1, c, w = 0.55) => each((x, y) => { const d = Math.hypot(x - cx, y - cy); if (Math.abs(d - r) > w) return null; let a = Math.atan2(y - cy, x - cx); while (a < a0) a += TAU; return a <= a1 ? c : null; });
const spark = (x, y, k, c = 0xFFFBE0) => { if (k <= 0.05) return; set(x, y, 0xFFFFFF); if (k > 0.35) [[1, 0], [-1, 0], [0, 1], [0, -1]].forEach(d => set(x + d[0], y + d[1], c)); if (k > 0.75) [[2, 0], [-2, 0], [0, 2], [0, -2]].forEach(d => set(x + d[0], y + d[1], c, 170)); };
// El contorno: un píxel oscuro alrededor, del color de lo que toca
const outline = () => { const src = px.slice(); for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) { const i = (y * N + x) * 4; if (src[i + 3] > 20) continue; let best = null; for (const [dx, dy] of [[0, 1], [1, 0], [-1, 0], [0, -1]]) { const a = x + dx, b = y + dy; if (a < 0 || b < 0 || a >= N || b >= N) continue; const j = (b * N + a) * 4; if (src[j + 3] >= 250) best = j; } if (best != null) { for (let k = 0; k < 3; k++) px[i + k] = Math.round(src[best + k] * 0.22 + (k === 2 ? 10 : 4)); px[i + 3] = 235; } } };

const WOOD = [0x4A2F1B, 0x6B4426, 0x8A5A32, 0xA87443, 0xC79259], GOLDS = [0x7A4A12, 0xB0751F, 0xDBA136, 0xF6CB5C, 0xFFF0A8], IRON = [0x4C5563, 0x707C8C, 0x98A5B3, 0xC3CDD6, 0xEEF3F6];
const LEAF = [0x1F4A24, 0x2F6B30, 0x47913F, 0x6BB84F, 0x9BDB6A], RED = [0x6B1420, 0x9E2230, 0xCF3B41, 0xEE6A5C, 0xFFB09A], BLUE = [0x1C2F66, 0x2B4F9B, 0x3D7BCB, 0x63AEEB, 0xB4E2FF], PAPER = [0xA88A5E, 0xCDB283, 0xE9D5A8, 0xF7EBC8, 0xFFFBEA], VIOLET = [0x3A1D5E, 0x5B2F8C, 0x8449BE, 0xB07BE6, 0xDDBBFF], SKIN = [0x8A5A3C, 0xB57D55, 0xD79F74, 0xEFC29A, 0xFFDDBB];
const wave = t => 0.5 - 0.5 * Math.cos(t * TAU);

const ICONS = {
  // Volver al juego: un bloque de hierba que da un saltito y le brota una flor
  return(t) {
    const up = Math.round(Math.abs(Math.sin(t * TAU)) * 3), cx = 12, top = 9 - up, k = wave(t);
    if (k > 0.15) { const h = Math.round(k * 5); line(12, top + 2, 12, top + 2 - h, 0x3E8A3A); if (k > 0.55) { const fy = top + 1 - h; [[1, 0], [-1, 0], [0, 1], [0, -1]].forEach(d => set(12 + d[0], fy + d[1], 0xFF8FB5)); set(12, fy, 0xFFE27A); } }
    poly([[cx, top - 1], [cx + 10, top + 4], [cx, top + 9.2], [cx - 10, top + 4]], (x, y) => tone([0x4E9E3E, 0x63B84C, 0x7ED05C, 0x9BE572], ((x * 7 + y * 13) % 11) / 11));
    poly([[cx - 9.6, top + 4.4], [cx, top + 9.2], [cx, top + 18.6], [cx - 9.6, top + 13.6]], (x, y) => { const e = y - (top + 4.4 + (x - cx + 9.6) * 0.5); return e < 2 + (x % 3 === 0 ? 1.2 : 0) ? 0x57A544 : tone([0x6E4A2C, 0x82593A, 0x966A45], ((x * 5 + y * 3) % 7) / 7); });
    poly([[cx, top + 9.2], [cx + 9.6, top + 4.4], [cx + 9.6, top + 13.6], [cx, top + 18.6]], (x, y) => { const e = y - (top + 9.2 - (x - cx) * 0.5); return e < 2 + (x % 3 === 1 ? 1.2 : 0) ? 0x3F8434 : tone([0x4E3320, 0x5E4029, 0x6C4B31], ((x * 3 + y * 5) % 7) / 7); });
  },
  // Ajustes: un engranaje de latón que gira, con una gema en el eje
  options(t) {
    const a = t * TAU / 4;
    each((x, y) => { const dx = x - 11.5, dy = y - 11.5, d = Math.hypot(dx, dy), g = Math.atan2(dy, dx) - a, tooth = Math.cos(g * 8) > -0.05 ? 10.6 : 8; if (d > tooth || d < 3.4) return null; if (d > 5.6 && d < 7.2 && Math.cos(g * 4) < -0.75) return null; return tone(GOLDS, 0.5 + 0.42 * (-dx * 0.6 - dy * 0.8) / 10.6 + (d > 8 ? 0.06 : d < 5 ? -0.14 : 0)); });
    ball(11.5, 11.5, 3.1, t ? [0x176B52, 0x2BA67A, 0x58DDA6, 0xC4FFE4] : [0x14503F, 0x237F5E, 0x3FB586, 0x9BEBC6]);
  },
  // Más opciones: un cofre que se abre y suelta luz y chispas
  more(t) {
    const k = wave(t), lift = Math.round(k * 5);
    if (k > 0.1) for (let i = 0; i < 9; i++) for (let y = 0; y < 7 * k + 2; y++) set(7 + i + Math.round((i - 4) * y * 0.12), 11 - y, 0xFFE58A, Math.round(210 * (1 - y / 10) * k));
    rect(3, 12, 18, 9, (u, v, i, j) => i < 2 || i > 15 ? tone(GOLDS, 0.62 - v * 0.5) : tone(WOOD, 0.8 - v * 0.6 - (j % 4 === 3 ? 0.25 : 0)));
    rect(3, 12, 18, 1, 0x3A2413);
    rect(3, 6 - lift, 18, 6 - Math.round(k * 3), (u, v, i) => i < 2 || i > 15 ? tone(GOLDS, 0.95 - v * 0.5) : tone(WOOD, 1 - v * 0.55));
    rect(10, 10 - lift + (k > 0.3 ? 0 : 1), 4, 4 - (k > 0.3 ? 2 : 0), (u, v) => tone(GOLDS, 1 - v * 0.7));
    spark(6, 5 - Math.round(t * 4) + 1, k > 0.5 ? Math.sin(t * 9) : 0); spark(18, 3, k > 0.6 ? Math.cos(t * 11) : 0); spark(12, 2, k > 0.8 ? 1 : 0);
  },
  // Logros: una copa de oro con un brillo que la recorre
  advancements(t) {
    const s = -6 + t * 36, shine = (x, y, c) => t && Math.abs(x + y * 0.5 - s) < 1.6 ? 0xFFFFFF : c;
    arc(5.2, 7, 3.2, Math.PI * 0.5, Math.PI * 1.6, GOLDS[2], 0.8); arc(17.8, 7, 3.2, -Math.PI * 0.6, Math.PI * 0.5, GOLDS[1], 0.8);
    each((x, y) => { if (y < 3 || y > 12) return null; const w = y < 5 ? 6.4 : 6.4 - Math.pow((y - 5) / 7, 2) * 4.6; const dx = x - 11.5; if (Math.abs(dx) > w) return null; return shine(x, y, y === 3 ? GOLDS[4] : tone(GOLDS, 0.58 - dx / w * 0.42)); });
    rect(10, 13, 4, 3, (u, v, i) => shine(10 + i, 14, tone(GOLDS, 0.6 - u * 0.4))); rect(7, 16, 10, 2, (u, v, i) => shine(7 + i, 16, tone(GOLDS, 0.9 - u * 0.6)));
    rect(6, 18, 12, 3, (u, v) => tone(WOOD, 0.8 - v * 0.6)); [[0, -2], [-1, 0], [0, 0], [1, 0], [-2, -0], [2, 0], [-1, 1], [1, 1], [0, -1], [0, 1]].forEach(d => set(11 + d[0] + (d[0] > 0 ? 1 : 0), 8 + d[1], 0xFFF6C8));
    spark(19, 3, t > 0.5 ? Math.sin((t - 0.5) * TAU) : 0); spark(4, 14, t > 0.2 && t < 0.6 ? 0.8 : 0);
  },
  // Estadísticas: un pergamino con barras que suben y bajan
  stats(t) {
    rect(4, 3, 16, 18, (u, v) => tone(PAPER, 0.85 - v * 0.35 - (u > 0.9 ? 0.2 : 0))); rect(3, 2, 18, 3, (u, v) => tone(PAPER, 0.75 - v * 0.55)); rect(3, 19, 18, 3, (u, v) => tone(PAPER, 0.6 - v * 0.5)); rect(3, 3, 1, 1, PAPER[0]);
    [[6, 7, RED], [10, 10, GOLDS], [14, 5, BLUE]].forEach(([x, h, r], i) => { const g = Math.max(2, Math.round(h + (t ? Math.sin(t * TAU + i * 2.1) * 3 : 0))); rect(x, 18 - g, 3, g, (u, v) => tone(r, 0.95 - u * 0.5 - v * 0.15)); });
    rect(5, 18, 13, 1, 0x7A5C34);
  },
  // Abrir en LAN: una torre con un cristal que manda ondas
  lan(t) {
    for (let i = 0; i < 3; i++) { const p = (t + i / 3) % 1; if (!t && i) continue; const r = t ? 3 + p * 8 : 6, a = t ? 1 - p : 0.7; if (a > 0.12) { const c = a > 0.55 ? 0x9BF0FF : 0x4FAFD6; arc(11.5, 7, r, -Math.PI * 0.32, Math.PI * 0.32, c, 0.5); arc(11.5, 7, r, Math.PI * 0.68, Math.PI * 1.32, c, 0.5); } }
    poly([[9, 12], [15, 12], [17, 22], [7, 22]], (x, y) => tone(IRON, 0.75 - (x - 7) / 14 - ((x + y * 2) % 5 === 0 ? 0.2 : 0))); rect(7, 11, 10, 2, (u) => tone(IRON, 0.95 - u * 0.5)); rect(10, 17, 4, 5, 0x3A2413); rect(11, 18, 2, 4, 0xFFC65A);
    const f = t ? Math.round(Math.sin(t * TAU)) : 0; poly([[11.5, 2 + f], [14.6, 6.5 + f], [11.5, 11.2 + f], [8.4, 6.5 + f]], (x, y) => tone([0x1E7F9E, 0x35B5D1, 0x7FE8F2, 0xE4FFFF], 0.72 - (x - 8) / 9 + (y < 6 ? 0.15 : -0.05)));
  },
  // Jugadores: dos personajes que se saludan (asienten y parpadean)
  social(t) {
    const head = (x, y, hair, skin, eye, blink) => { rect(x, y, 9, 9, (u, v) => v < 0.3 || (v < 0.55 && (u < 0.12 || u > 0.9)) ? tone(hair, 0.9 - u * 0.5 - v * 0.4) : tone(skin, 0.9 - u * 0.35 - v * 0.25)); if (!blink) { set(x + 2, y + 5, 0xFFFFFF); set(x + 3, y + 5, eye); set(x + 5, y + 5, eye); set(x + 6, y + 5, 0xFFFFFF); } else { set(x + 2, y + 5, skin[1]); set(x + 3, y + 5, skin[1]); set(x + 5, y + 5, skin[1]); set(x + 6, y + 5, skin[1]); } rect(x + 3, y + 7, 3, 1, skin[0]); };
    const a = t ? Math.round(Math.sin(t * TAU) * 1.4) : 0;
    rect(12, 14, 10, 7, (u, v) => tone(VIOLET, 0.8 - u * 0.4 - v * 0.3)); head(12, 5 - a, [0x6B2E12, 0x9C4A1E, 0xC9692E, 0xE88F4C], SKIN, 0x3F7D46, t > 0.4 && t < 0.55);
    rect(2, 17, 10, 6, (u, v) => tone(LEAF, 0.8 - u * 0.4 - v * 0.3)); head(2, 8 + a, [0x2A1A10, 0x3F2818, 0x573820, 0x75502F], SKIN, 0x3C6EBD, t > 0.7 && t < 0.85);
  },
  // Mods: un frasco de alquimia que burbujea y cambia de color
  mods(t) {
    const liquid = t ? [VIOLET, BLUE, LEAF, VIOLET][Math.floor(t * 3.999)] : VIOLET;
    rect(9, 2, 6, 2, (u, v) => tone(WOOD, 0.95 - u * 0.5 - v * 0.2)); rect(10, 4, 4, 6, (u) => tone([0x7FA6B8, 0xA9CCD8, 0xD4EEF4], 0.95 - u * 0.8));
    each((x, y) => { const d = Math.hypot(x - 11.5, y - 14.5); if (d > 7.6) return null; if (d > 6.5) return tone([0x6E95A8, 0x9CC2D0, 0xD4EEF4], 0.55 - (x - 11.5) / 16 - (y - 14.5) / 16); const level = 12.5 + (t ? Math.sin(x * 0.9 + t * TAU) * 0.9 : 0); if (y < level) return 0x35505E; return y < level + 1.1 ? liquid[4] : tone(liquid, 0.72 - (y - 12) / 14 - (x - 11) / 22); });
    if (t) for (let i = 0; i < 5; i++) { const p = (t * 1 + i * 0.23) % 1, x = 8 + (i * 37 % 8), y = 20 - p * 8; set(x, y, liquid[4]); if (i % 2) set(x + 1, y, liquid[3]); if (p > 0.6 && i < 2) set(11 + i, 9 - Math.round((p - 0.6) * 18), liquid[3], 200); }
    line(7, 12, 7, 15, 0xFFFFFF); set(8, 10, 0xFFFFFF);
  },
  // Comentarios: un sobre que se abre y saca una carta con un corazón
  feedback(t) {
    const k = wave(t), up = Math.round(k * 8);
    if (k > 0.1) { rect(6, 12 - up, 12, 9, (u, v) => tone(PAPER, 1 - v * 0.3)); [[10, 0], [13, 0], [9, 1], [10, 1], [11, 1], [12, 1], [13, 1], [14, 1], [10, 2], [11, 2], [12, 2], [13, 2], [11, 3], [12, 3]].forEach(([x, y]) => set(x, 14 - up + y, y < 1 ? RED[3] : RED[2])); }
    rect(3, 10, 18, 11, (u, v) => tone(PAPER, 0.8 - v * 0.35)); for (let i = 0; i < 9; i++) { set(3 + i, 20 - Math.floor(i * 0.7), PAPER[0]); set(20 - i, 20 - Math.floor(i * 0.7), PAPER[0]); }
    if (k > 0.3) poly([[3, 10], [21, 10], [12, 10 - 7 * k]], (x, y) => y > 9 - 7 * k * 0.35 ? null : tone(PAPER, 0.35)); else { for (let y = 0; y < 7; y++) rect(3 + y, 10 + y, 18 - y * 2, 1, y > 4 ? PAPER[1] : tone(PAPER, 0.95)); rect(10, 14, 4, 4, (u, v) => tone(RED, 0.85 - u * 0.35 - v * 0.35)); set(11, 15, RED[4]); }
  },
  // Enlaces: dos eslabones que se tensan
  links(t) {
    const k = t ? Math.round(Math.sin(t * TAU) * 1.5) : 0, link = (cx, cy, r) => each((x, y) => { const dx = (x - cx) * 0.707 + (y - cy) * 0.707, dy = -(x - cx) * 0.707 + (y - cy) * 0.707, q = Math.hypot(Math.max(0, Math.abs(dx) - 3), dy); return q > 4.3 || q < 1.9 ? null : tone(r, 0.55 - dy / 9 + (q > 3.4 ? -0.1 : 0.1)); });
    link(8 - k, 8 - k, GOLDS); link(15 + k, 15 + k, IRON); each((x, y) => { const dx = (x - 8 + k) * 0.707 + (y - 8 + k) * 0.707, dy = -(x - 8 + k) * 0.707 + (y - 8 + k) * 0.707, q = Math.hypot(Math.max(0, Math.abs(dx) - 3), dy); return q > 4.3 || q < 1.9 || dy < 0 || dx < 1 ? null : tone(GOLDS, 0.55 - dy / 9); }); spark(12, 12, t > 0.5 ? Math.sin((t - 0.5) * TAU) : 0);
  },
  // Salir: una puerta que se abre y deja pasar la luz
  quit(t) {
    const k = wave(t), w = Math.round(12 - k * 7);
    rect(4, 2, 16, 20, (u, v, i, j) => tone([0x565B63, 0x6C727B, 0x868D96, 0xA4ABB3], 0.75 - u * 0.4 - ((i * 3 + j * 5) % 7 === 0 ? 0.25 : 0))); rect(6, 4, 12, 18, (u, v) => tone([0xC46A1E, 0xF2A13A, 0xFFD36B, 0xFFF3B8], 0.35 + k * 0.6 - v * 0.25));
    poly([[6, 4], [6 + w, 4 + k * 2.2], [6 + w, 22 - 0], [6, 22]], (x, y) => { const u = (x - 6) / w, v = (y - 4) / 18; return u < 0.12 || u > 0.86 || v < 0.1 || (v > 0.47 && v < 0.56) ? tone(WOOD, 0.85 - u * 0.4) : tone(WOOD, 0.5 - u * 0.3); }); set(6 + w - 2, 13, GOLDS[4]); set(6 + w - 2, 14, GOLDS[2]);
    if (k > 0.5) for (let i = 0; i < 3; i++) set(13 + i * 2, 9 + ((i * 5 + Math.round(t * 20)) % 10), 0xFFFFFF);
  },
  // Desconectarse: un enchufe que se suelta con un chispazo
  disconnect(t) {
    const k = Math.round(wave(t) * 3); line(2, 20, 5 - k, 17 + k, 0x3B4250, 2); poly([[4 - k, 14 + k], [10 - k, 20 + k], [14 - k, 16 + k], [8 - k, 10 + k]], (x, y) => tone(RED, 0.75 - (x + y - 20) / 26)); line(10 - k, 11 + k, 13 - k, 8 + k, IRON[4]); line(13 - k, 14 + k, 16 - k, 11 + k, IRON[3]);
    poly([[13 + k, 5 - k], [19 + k, 11 - k], [22 + k, 7 - k], [17 + k, 2 - k]], (x, y) => tone(BLUE, 0.85 - (x + y - 16) / 24)); if (k > 1) { line(12, 12, 14, 10, 0xFFF08A); set(11, 9, 0xFFFFFF); set(15, 13, 0xFFFFFF); spark(13, 11, t * 2 % 1 + 0.3); }
  },
  // Galería: un cuadro con un paisaje donde sale y se pone el sol
  gallery(t) {
    rect(2, 3, 20, 17, (u, v, i, j) => tone(GOLDS, 0.85 - (u + v) * 0.32 - ((i + j) % 4 === 0 ? 0.12 : 0))); const day = t ? wave(t) : 0;
    const sky = day > 0.66 ? [0x243A78, 0x4A5CA8, 0x8A7CC8] : day > 0.25 ? [0xE8705A, 0xF6A05E, 0xFFD58A] : [0x5FB4EE, 0x8ED0F6, 0xC4EAFF]; rect(4, 5, 16, 13, (u, v) => sky[Math.min(2, Math.floor(v * 3.4))]);
    const sy = 8 + Math.round(day * 8); ball(15, sy, 2.3, day > 0.66 ? [0xF08040, 0xFFB060] : [0xFFD84A, 0xFFF2A0, 0xFFFFE0]); if (day > 0.66) { set(6, 6, 0xFFFFFF); set(10, 7, 0xFFFFFF); set(17, 6, 0xFFFFFF); }
    const d = day > 0.66 ? 0.25 : 0; each((x, y) => { if (x < 4 || x > 19 || y > 17) return null; const m1 = 9 + Math.abs(x - 8) * 0.95, m2 = 12 + Math.abs(x - 15) * 0.7; if (y >= 15.5) return tone(LEAF, 0.7 - d - (y - 15) * 0.1 + (x % 3 === 0 ? 0.15 : 0)); if (y >= m2) return tone([0x3A5A78, 0x4E7696, 0x6E9AB8], 0.8 - d * 2); if (y >= m1) return y < m1 + 2.2 ? 0xF4FAFF : tone([0x42526E, 0x5A6E8E, 0x7C93B2], (x < 8 ? 0.9 : 0.4) - d); return null; }); rect(11, 1, 2, 2, IRON[2]);
  },
  // Personalizar: una túnica que se ondea y cambia de tinte, con aguja e hilo de luz
  person(t) {
    const ramp = t ? [LEAF, BLUE, VIOLET, RED, LEAF][Math.floor(t * 4.999)] : LEAF, s = y => t ? Math.sin(y * 0.6 + t * TAU) * 0.7 * Math.max(0, (y - 10) / 10) : 0;
    each((x, y) => { const X = x - s(y); let w; if (y >= 4 && y <= 21) { const arm = y >= 5 && y <= 12 && Math.abs(X - 11.5) <= 6 + Math.min(4, (y - 4) * 1.1); const body = Math.abs(X - 11.5) <= 5.5 + Math.max(0, (y - 13) * 0.22); if (!arm && !body) return null; if (y < 7 && Math.abs(X - 11.5) < 3.2 - (y - 4) * 0.9) return y === 4 ? null : SKIN[2]; if (y === 14 || y === 15) return X > 10 && X < 13.2 ? GOLDS[3] : WOOD[y === 14 ? 2 : 1]; const fold = Math.sin(X * 1.6) * 0.1; return y > 19.5 ? GOLDS[2] : tone(ramp, 0.72 - (X - 11.5) / 20 - (y - 10) / 40 + fold - (Math.abs(X - 11.5) > 5.8 && y > 8 ? 0.12 : 0)); } return null; });
    if (t) { const a = t * TAU, x = 11.5 + Math.cos(a) * 10, y = 12 + Math.sin(a) * 8.5; spark(Math.round(x), Math.round(y), 0.9); for (let i = 1; i < 5; i++) set(11.5 + Math.cos(a - i * 0.17) * 10, 12 + Math.sin(a - i * 0.17) * 8.5, 0xFFF0A8, 230 - i * 45); }
  },
  // Sonido: un cuerno de caza con sus ondas
  sound(t) {
    for (let i = 0; i < 2; i++) { const p = t ? (t * 2 + i / 2) % 1 : i ? 2 : 0.45; if (p <= 1) arc(13, 9, 4 + p * 7, -Math.PI * 0.32, Math.PI * 0.22, p < 0.6 ? 0xFFE58A : 0xB0751F, 0.55); }
    const b = t ? Math.round(Math.sin(t * TAU * 2) * 0.7) : 0; each((x, y) => { const X = x, Y = y - b; for (let i = 0; i <= 40; i++) { const q = i / 40, cx = 3.5 + q * 10, cy = 19.5 - Math.sin(q * 1.9) * 10.5 * (0.4 + q * 0.6), r = 1.2 + q * q * 3.6; if (Math.hypot(X - cx, Y - cy) <= r) return q > 0.93 ? tone(GOLDS, 0.8 - (Y - cy) / 9) : q > 0.35 && q < 0.45 ? GOLDS[3] : tone(PAPER, 0.72 - (Y - cy) / (r * 2.4) * 0.8); } return null; });
  },
  // Vídeo: un catalejo por el que se ve pasar el cielo
  video(t) {
    rect(2, 4, 20, 14, (u, v) => tone(IRON, 0.7 - (u + v) * 0.3)); rect(4, 6, 16, 10, (u, v, i, j) => { const s = Math.floor(i + (t ? t * 16 : 0)) % 16; const hill = 6 + Math.round(Math.sin(s / 16 * TAU) * 1.6 + Math.sin(s / 8 * TAU)); return j >= hill ? tone(LEAF, 0.75 - (j - hill) * 0.14) : j > 4 ? 0xFFD58A : j > 2 ? 0x8ED0F6 : 0x4E9FE0; }); set(5, 7, 0xFFFFFF); set(6, 7, 0xFFFFFF); set(5, 8, 0xFFFFFF);
    rect(10, 18, 4, 2, IRON[1]); rect(7, 20, 10, 2, (u) => tone(IRON, 0.8 - u * 0.5)); set(20, 17, t ? 0x7CFF9A : 0x3FB586);
  },
  // Controles: un ratón que hace clic
  controls(t) {
    const c = t && Math.sin(t * TAU * 2) > 0.2, my = t ? Math.round(Math.sin(t * TAU)) : 0; line(12, 1, 12, 4, IRON[1]); line(12, 1, 15, 0, IRON[1]);
    each((x, y) => { const Y = y - my, q = Math.hypot((x - 11.5) / 6.6, (Y - 13) / 9); if (q > 1) return null; if (Y < 11 && Math.abs(x - 11.5) < 0.9) return 0x2A3240; if (Y === 11) return 0x4C5563; if (Y < 11 && x < 11 && c) return tone([0x2BA67A, 0x58DDA6, 0xC4FFE4], 0.7 - (x - 5) / 10); return tone(IRON, 0.72 - (x - 11.5) / 14 - (Y - 13) / 24); }); rect(11, 7 + my, 2, 3, GOLDS[3]);
    if (c) { line(3, 5, 5, 7, 0xFFF08A); line(2, 9, 4, 9, 0xFFF08A); line(7, 2, 8, 4, 0xFFF08A); }
  },
  // Teclas: tres teclas que se hunden por turnos
  keys(t) {
    [[8, 3, LEAF], [1, 12, BLUE], [9, 12, RED], [17, 12, GOLDS]].forEach(([x, y, r], i) => { const d = t && Math.floor(t * 4) === i ? 2 : 0, w = i === 3 ? 6 : 7; rect(x, y + 6, w, 3, (u) => tone(r, 0.3 - u * 0.2)); rect(x, y + d, w, 7, (u, v) => v > 0.9 ? r[1] : tone(r, 0.95 - u * 0.3 - v * 0.35)); const cx = x + 3, cy = y + d + 3; set(cx, cy, 0xFFFFFF); if (i === 0) { set(cx - 1, cy + 1, 0xFFFFFF); set(cx + 1, cy + 1, 0xFFFFFF); set(cx, cy - 0, 0xFFFFFF); } else { set(cx - 1, cy, 0xFFFFFF); set(cx, cy + 1, 0xFFFFFF); } });
  },
  // Idioma: un globo terráqueo que gira
  language(t) {
    arc(11.5, 10.5, 10, -Math.PI * 0.45, Math.PI * 0.62, GOLDS[2], 0.6); rect(10, 20, 4, 2, GOLDS[1]); rect(7, 22, 10, 1, GOLDS[2]);
    each((x, y) => { const dx = x - 11, dy = y - 10.5, d = Math.hypot(dx, dy); if (d > 7.9) return null; const z = Math.sqrt(64 - Math.min(64, d * d)), lon = Math.atan2(dx, z) + t * TAU, lat = dy / 8; const land = Math.sin(lon * 2 + 0.6) + Math.cos(lon * 3 + lat * 4) * 0.7 + Math.sin(lat * 5 + lon) * 0.5 > 0.45; return tone(Math.abs(lat) > 0.86 ? IRON : land ? LEAF : BLUE, 0.2 + z / 8 * 0.45 + 0.4 * (-dx * 0.6 - dy * 0.8) / 8); });
  },
  // Chat: un bocadillo donde alguien escribe
  chat(t) {
    each((x, y) => { const q = Math.hypot(Math.max(0, Math.abs(x - 11.5) - 6), Math.max(0, Math.abs(y - 10) - 3.5)); const tail = y > 15 && y < 21 && x >= 6 && x <= 6 + (21 - y); return q > 4 && !tail ? null : tone(PAPER, 0.98 - (y - 3) / 24 - (q > 3.2 && y > 10 ? 0.15 : 0)); });
    for (let i = 0; i < 3; i++) { const d = t ? Math.round(Math.max(0, Math.sin(t * TAU - i * 1.1)) * 2.5) : 0; rect(6 + i * 4, 9 - d, 3, 3, (u, v) => tone([LEAF, BLUE, VIOLET][i], 0.85 - u * 0.3 - v * 0.3)); }
  },
  // Accesibilidad: un ojo que mira a los lados y parpadea
  access(t) {
    const open = t > 0.44 && t < 0.56 ? 0.12 : t > 0.38 && t < 0.62 ? 0.55 : 1, look = t ? Math.sin(t * TAU) * 3.2 : 0;
    each((x, y) => { const u = (x - 11.5) / 10.5; if (Math.abs(u) > 1) return null; const h = (1 - u * u) * 6.6 * open, dy = y - 12; if (Math.abs(dy) > Math.max(0.6, h)) return null; if (Math.abs(dy) > h - 1) return SKIN[1]; const d = Math.hypot(x - 11.5 - look, dy); return d < 1.7 ? 0x14202A : d < 4.2 ? tone([0x1F6B5A, 0x35A07F, 0x66D6A4], 0.65 - dy / 9) : tone([0xC8D2DA, 0xE8EEF2, 0xFFFFFF], 0.9 - (dy + 4) / 20); }); if (open === 1) { set(10 + look, 10, 0xFFFFFF); set(11 + look, 10, 0xFFFFFF); }
    for (let i = 0; i < 5; i++) { const x = 4 + i * 3.7; line(x, 12 - (1 - Math.pow((x - 11.5) / 10.5, 2)) * 6.6 * open - 1, x + (i - 2) * 0.8, 12 - (1 - Math.pow((x - 11.5) / 10.5, 2)) * 6.6 * open - 3.2, 0x6B4426); }
  },
  // Cuentos de Comfy: un libro de cuento que pasa la página y suelta hojas
  tales(t) {
    rect(1, 6, 22, 15, (u, v) => tone(LEAF, 0.6 - v * 0.4 - Math.abs(u - 0.5) * 0.2)); rect(2, 5, 9, 14, (u, v, i, j) => j > 2 && j < 12 && j % 3 === 0 && i > 1 && i < 8 ? PAPER[0] : tone(PAPER, 0.72 + u * 0.25 - v * 0.12 - (u > 0.9 ? 0.3 : 0))); rect(13, 5, 9, 14, (u, v, i, j) => j > 8 && j < 13 && j % 3 === 0 && i > 1 && i < 7 ? PAPER[0] : tone(PAPER, 0.95 - u * 0.2 - v * 0.12 - (u < 0.1 ? 0.3 : 0))); rect(11, 5, 2, 15, LEAF[1]);
    ball(17, 9, 2.4, LEAF); rect(17, 11, 1, 3, WOOD[2]);
    if (t) { const a = Math.cos(t * Math.PI), w = Math.round(Math.abs(a) * 9); const lift = Math.sin(t * Math.PI) * 3; for (let i = 0; i < w; i++) rect(a > 0 ? 13 + i : 10 - i, Math.round(5 - lift * i / 9), 1, 14, tone(PAPER, a > 0 ? 0.95 - i / 30 : 0.7)); for (let i = 0; i < 3; i++) { const p = (t + i / 3) % 1; set(7 + i * 5 + Math.sin(p * 9) * 2, 5 - p * 5, LEAF[3 + i % 2]); } }
  },
  // Mods Comfy's: un corazón de cristal que late
  comfys(t) {
    const s = t ? 1 + 0.16 * Math.max(0, Math.sin(t * TAU * 2)) * (t < 0.5 ? 1 : 0.7) : 1;
    each((x, y) => { const X = (x - 11.5) / (9.2 * s), Y = -(y - 11.6) / (8.6 * s) + 0.12, q = Math.pow(X * X + Y * Y - 0.62, 3) - X * X * Y * Y * Y * 1.25; return q > 0 ? null : tone(RED, 0.62 - X * 0.3 + Y * 0.4); }); rect(6, 7, 2, 2, 0xFFE0D6); set(8, 6, 0xFFE0D6); set(6, 9, RED[4]); spark(19, 4, t ? Math.sin(t * TAU) : 0);
  },
  // Volver: una flecha de madera que señala atrás
  back(t) {
    const d = t ? Math.round(wave(t) * -3) : 0; rect(16, 8, 2, 15, (u) => tone(WOOD, 0.6 - u * 0.4)); poly([[3 + d, 9], [8 + d, 3.6], [22 + d, 3.6], [22 + d, 14.4], [8 + d, 14.4]], (x, y) => tone(WOOD, 0.98 - (y - 3) / 16 - ((y === 7 || y === 11) ? 0.2 : 0))); line(8 + d, 9, 18 + d, 9, 0xFFF3CF); line(8 + d, 9, 11 + d, 6, 0xFFF3CF); line(8 + d, 9, 11 + d, 12, 0xFFF3CF); [[19, 21], [14, 22], [20, 22], [13, 21]].forEach(([x, y]) => set(x, y, LEAF[3]));
  },
};

// ---- La hoja
const names = Object.keys(ICONS);
function png(w, h, data) {
  const raw = Buffer.alloc((w * 4 + 1) * h); for (let y = 0; y < h; y++) Buffer.from(data.buffer, data.byteOffset + y * w * 4, w * 4).copy(raw, y * (w * 4 + 1) + 1);
  const crcT = [...Array(256)].map((_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xEDB88320 ^ (n >>> 1) : n >>> 1; return n >>> 0; });
  const crc = b => { let c = 0xFFFFFFFF; for (const v of b) c = crcT[(c ^ v) & 255] ^ (c >>> 8); return (c ^ 0xFFFFFFFF) >>> 0; };
  const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), l = Buffer.alloc(4), c = Buffer.alloc(4); l.writeUInt32BE(d.length); c.writeUInt32BE(crc(b)); return Buffer.concat([l, b, c]); };
  const head = Buffer.alloc(13); head.writeUInt32BE(w, 0); head.writeUInt32BE(h, 4); head[8] = 8; head[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}
const W = N * FRAMES, H = N * names.length, sheet = new Uint8Array(W * H * 4);
names.forEach((name, row) => { for (let f = 0; f < FRAMES; f++) { px = new Float32Array(N * N * 4); ICONS[name](f / FRAMES); outline(); for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) for (let c = 0; c < 4; c++) sheet[((row * N + y) * W + f * N + x) * 4 + c] = Math.round(px[(y * N + x) * 4 + c]); } });
const out = path.join(__dirname, '..', 'comfys-tales/src/main/resources/assets/comfystales/textures/gui/menu_icons.png');
fs.writeFileSync(out, png(W, H, sheet)); console.log(names.length + ' iconos: ' + names.join(' '));
if (process.argv[2]) { // muestra: 4 fotogramas de cada uno, a 4x, sobre gris oscuro
  const K = 4, cols = 4, shots = [0, 3, 6, 9], cw = N * K * shots.length + 16, rows = Math.ceil(names.length / cols), mw = cw * cols, mh = (N * K + 8) * rows, m = new Uint8Array(mw * mh * 4);
  for (let i = 0; i < m.length; i += 4) { m[i] = 38; m[i + 1] = 44; m[i + 2] = 40; m[i + 3] = 255; }
  names.forEach((_, n) => shots.forEach((f, s) => { for (let y = 0; y < N * K; y++) for (let x = 0; x < N * K; x++) { const q = ((n * N + (y / K | 0)) * W + f * N + (x / K | 0)) * 4, a = sheet[q + 3] / 255, o = (((n / cols | 0) * (N * K + 8) + y) * mw + (n % cols) * cw + s * N * K + x) * 4; for (let c = 0; c < 3; c++) m[o + c] = m[o + c] * (1 - a) + sheet[q + c] * a; } }));
  fs.writeFileSync(process.argv[2], png(mw, mh, m));
}
