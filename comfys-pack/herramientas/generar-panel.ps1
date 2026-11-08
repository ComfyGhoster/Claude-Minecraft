# Genera las texturas del inventario de fantasía de Comfy's Pack (en src\main\resources\assets\comfyspack\textures\gui\):
#   sprites/panel.png        (64x64)  el panel: azul noche con marco dorado y gemas turquesa en las esquinas (se estira
#                                     con "nine slice": las esquinas no se deforman; ver panel.png.mcmeta)
#   sprites/crest.png        (72x18)  el emblema dorado con gema que va arriba en el centro del panel
#   sprites/slot.png         (18x18)  un hueco
#   sprites/slot_hotbar.png  (18x18)  un hueco de la barra rápida (con esquinas doradas)
#   sprites/slot_result.png  (26x26)  el hueco del resultado del crafteo (más grande)
#   sprites/slot_hover.png   (18x18)  el brillo encima del hueco señalado
#   sprites/divider.png      (178x5)  la línea dorada entre la mochila y la barra rápida
#   sprites/arrow.png        (9x9)    la flecha del crafteo
#   pedestal.png             (112x34) el pedestal de piedra con runas que brillan
#   glow.png                 (128x128) un resplandor redondo (blanco: se tiñe al dibujarlo)
#   sprites/hud_bar.png      (256x16) la barra de la brújula de arriba de la pantalla (se estira a lo ancho)
#   sprites/hud_marker.png   (7x4)    el triangulito dorado del centro de la barra
#   sprites/hud_skull.png    (9x9)    la calavera del último punto de muerte
#   sprites/portrait_frame.png (44x44) la estrella dorada del retrato del personaje (HUD de arriba a la izquierda)
#   sprites/bar_frame.png    (32x7)   el marco dorado de las barras (nine slice)
#   sprites/bar_*.png        (160x5)  rellenos: vida, hambre, maná, absorción, veneno, wither, congelado y "rastro" de daño
#   ../entity/compass.png    (16x16)  la brújula 3D que cuelga de la cadera izquierda
# Uso:  pwsh herramientas\generar-panel.ps1 [-Preview <carpeta>]   (Preview = copias ampliadas para verlas)
#
# Igual que generar-manta.ps1: lo dibuja un pequeño programa en C# compilado al momento. Semilla fija: sale siempre igual.
# Al estar en "sprites", un resource pack puede cambiar cualquiera de estas texturas.
param(
    [string]$Carpeta = (Join-Path $PSScriptRoot "..\src\main\resources\assets\comfyspack\textures\gui"),
    [string]$Preview
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$referencias = @([System.Drawing.Bitmap].Assembly.Location, [System.Drawing.Color].Assembly.Location) | Select-Object -Unique
if (-not ($referencias -match 'Primitives')) { $referencias += 'System.Drawing.Primitives' }
Add-Type -ReferencedAssemblies $referencias -TypeDefinition @'
using System;
using System.Drawing;

public static class Panel
{
    static uint Hash(int x, int y, int s)
    {
        unchecked
        {
            uint h = (uint)(x * 374761393 + y * 668265263 + s * 2246822519);
            h = (h ^ (h >> 13)) * 1274126177;
            return h ^ (h >> 16);
        }
    }
    static double Rnd(int x, int y, int s) { return (Hash(x, y, s) & 0xFFFFFF) / (double)0xFFFFFF; }
    static Color C(int rgb) { return Color.FromArgb(255, (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255); }
    static Color A(int a, Color c) { return Color.FromArgb(Math.Max(0, Math.Min(255, a)), c.R, c.G, c.B); }
    static Color Shade(Color c, int d)
    {
        return Color.FromArgb(c.A, Math.Max(0, Math.Min(255, c.R + d)), Math.Max(0, Math.Min(255, c.G + d)), Math.Max(0, Math.Min(255, c.B + d)));
    }
    static Color Mix(Color a, Color b, double t)
    {
        return Color.FromArgb((int)(a.A + (b.A - a.A) * t), (int)(a.R + (b.R - a.R) * t), (int)(a.G + (b.G - a.G) * t), (int)(a.B + (b.B - a.B) * t));
    }

    // Paleta
    static readonly Color Outline = C(0x06070C);
    static readonly Color GoldDark = C(0x6E4F1D);
    static readonly Color Gold = C(0xB8893A);
    static readonly Color GoldLight = C(0xE9C46A);
    static readonly Color GoldShine = C(0xFFF0B0);
    static readonly Color Night = C(0x171B2E);
    static readonly Color NightLine = C(0x2A3150);
    static readonly Color GemDark = C(0x1E6E6A);
    static readonly Color Gem = C(0x39B7AE);
    static readonly Color GemLight = C(0x8FF3E6);
    static readonly Color SlotBase = C(0x0C0F1A);

    static void Set(Bitmap b, int x, int y, Color c)
    {
        if (x >= 0 && y >= 0 && x < b.Width && y < b.Height) b.SetPixel(x, y, c);
    }

    // Tela de fondo: azul noche con un poco de grano y alguna "estrella" suelta
    static Color NightAt(int x, int y)
    {
        double n = Rnd(x, y, 7);
        Color c = Shade(Night, (int)((n - 0.5) * 8));
        double s = Rnd(x, y, 11);
        if (s > 0.992) c = C(0x2C3556);
        else if (s > 0.9975) c = C(0x2E6E73);
        return c;
    }

    // Una gema en rombo de radio r con su engarce dorado, centrada en (cx, cy)
    static void GemAt(Bitmap b, int cx, int cy, int r)
    {
        for (int y = -r - 1; y <= r + 1; y++)
            for (int x = -r - 1; x <= r + 1; x++)
            {
                int d = Math.Abs(x) + Math.Abs(y);
                if (d == r + 1) Set(b, cx + x, cy + y, Outline);
                else if (d == r) Set(b, cx + x, cy + y, (x + y < 0) ? GoldLight : GoldDark);
                else if (d < r)
                {
                    Color c = (x + y < -1) ? GemLight : (x + y > 1 ? GemDark : Gem);
                    Set(b, cx + x, cy + y, c);
                }
            }
        Set(b, cx - 1, cy - 1, Color.White);
    }

    public static Bitmap PanelTexture()
    {
        int S = 64;
        Bitmap b = new Bitmap(S, S);
        for (int y = 0; y < S; y++)
            for (int x = 0; x < S; x++)
            {
                int dx = Math.Min(x, S - 1 - x);
                int dy = Math.Min(y, S - 1 - y);
                int d = Math.Min(dx, dy);
                bool topLeft = (dy == d && y < S / 2) || (dx == d && x < S / 2);
                Color c;
                if (d == 0) c = Outline;
                else if (d <= 3)
                {
                    // Banda dorada con relieve: arriba/izquierda con luz, abajo/derecha en sombra
                    Color[] lit = { GoldShine, GoldLight, Gold };
                    Color[] dim = { Gold, GoldDark, Shade(GoldDark, -20) };
                    c = topLeft ? lit[d - 1] : dim[d - 1];
                }
                else if (d == 4) c = C(0x0A0C14);
                else if (d == 7) c = A(255, Mix(Gold, Night, 0.45));
                else c = NightAt(x, y);
                // Sombra suave junto al borde por dentro
                if (d >= 5 && d <= 6) c = Shade(c, -6);
                b.SetPixel(x, y, c);
            }
        // Esquinas: gema turquesa sobre el borde y un par de volutas doradas
        int[][] corners = { new[] { 0, 0, 1, 1 }, new[] { S - 1, 0, -1, 1 }, new[] { 0, S - 1, 1, -1 }, new[] { S - 1, S - 1, -1, -1 } };
        foreach (int[] k in corners)
        {
            int ox = k[0], oy = k[1], sx = k[2], sy = k[3];
            GemAt(b, ox + sx * 5, oy + sy * 5, 3);
            // Volutas: dos ramitas que salen de la gema siguiendo la línea fina interior
            int[][] curl = { new[] { 10, 7 }, new[] { 11, 7 }, new[] { 12, 8 }, new[] { 12, 9 }, new[] { 11, 10 },
                             new[] { 7, 10 }, new[] { 7, 11 }, new[] { 8, 12 }, new[] { 9, 12 }, new[] { 10, 11 } };
            foreach (int[] p in curl) Set(b, ox + sx * p[0], oy + sy * p[1], Gold);
            Set(b, ox + sx * 11, oy + sy * 9, GoldLight);
            Set(b, ox + sx * 9, oy + sy * 11, GoldLight);
        }
        return b;
    }

    // Emblema de arriba: barra dorada que se afila hacia los lados, con una gema grande en el centro y dos "alas"
    public static Bitmap Crest()
    {
        int W = 72, H = 18;
        Bitmap b = new Bitmap(W, H);
        int cy = 9;
        for (int x = 0; x < W; x++)
        {
            int dist = Math.Abs(x - W / 2);
            int half = dist < 30 ? (dist < 14 ? 2 : 1) : (dist < 35 ? 1 : 0);
            if (half == 0) { if (dist <= 35) Set(b, x, cy, Gold); continue; }
            for (int y = cy - half - 1; y <= cy + half + 1; y++)
            {
                int dy = y - cy;
                Color c = Math.Abs(dy) == half + 1 ? Outline : (dy < 0 ? GoldLight : (dy == 0 ? Gold : GoldDark));
                Set(b, x, y, c);
            }
        }
        // Alas: pequeñas puntas curvas a cada lado de la gema
        for (int s = -1; s <= 1; s += 2)
        {
            int[][] wing = { new[] { 9, -4 }, new[] { 10, -5 }, new[] { 11, -5 }, new[] { 12, -4 }, new[] { 9, 4 }, new[] { 10, 5 }, new[] { 11, 5 }, new[] { 12, 4 } };
            foreach (int[] p in wing) Set(b, W / 2 + s * p[0], cy + p[1], Gold);
            Set(b, W / 2 + s * 13, cy - 3, GoldLight);
            Set(b, W / 2 + s * 13, cy + 3, GoldDark);
        }
        // Engarce redondo y gema
        for (int y = -8; y <= 8; y++)
            for (int x = -8; x <= 8; x++)
            {
                double r = Math.Sqrt(x * x + y * y);
                if (r <= 8.3 && r > 7.3) Set(b, W / 2 + x, cy + y, Outline);
                else if (r <= 7.3 && r > 5.6) Set(b, W / 2 + x, cy + y, (x + y < 0) ? GoldLight : GoldDark);
            }
        GemAt(b, W / 2, cy, 5);
        Set(b, W / 2 - 2, cy - 2, Color.White);
        return b;
    }

    // Hueco: hundido (sombra arriba/izquierda, luz abajo/derecha) y un leve resplandor turquesa abajo
    static Bitmap SlotBox(int S, bool hotbar)
    {
        Bitmap b = new Bitmap(S, S);
        for (int y = 0; y < S; y++)
            for (int x = 0; x < S; x++)
            {
                Color c;
                if (x == 0 || y == 0) c = C(0x05060A);
                else if (x == S - 1 || y == S - 1) c = C(0x2C3452);
                else if (x == 1 || y == 1) c = C(0x080A12);
                else
                {
                    double t = (double)y / S;
                    c = Mix(SlotBase, C(0x13253A), Math.Max(0, t - 0.55) * 1.2);
                    c = Shade(c, (int)((Rnd(x, y, 3) - 0.5) * 4));
                }
                b.SetPixel(x, y, c);
            }
        if (hotbar)
        {
            // Esquinas doradas en L
            int[][] cs = { new[] { 0, 0, 1, 1 }, new[] { S - 1, 0, -1, 1 }, new[] { 0, S - 1, 1, -1 }, new[] { S - 1, S - 1, -1, -1 } };
            foreach (int[] k in cs)
            {
                for (int i = 0; i < 4; i++)
                {
                    Set(b, k[0] + k[2] * i, k[1], i == 0 ? GoldLight : Gold);
                    Set(b, k[0], k[1] + k[3] * i, i == 0 ? GoldLight : Gold);
                }
            }
        }
        return b;
    }

    public static Bitmap Slot() { return SlotBox(18, false); }
    public static Bitmap SlotHotbar() { return SlotBox(18, true); }

    public static Bitmap SlotResult()
    {
        Bitmap b = SlotBox(26, false);
        // Marco dorado alrededor (por fuera del hundido)
        for (int i = 0; i < 26; i++)
        {
            foreach (int[] p in new[] { new[] { i, 0 }, new[] { 0, i } }) Set(b, p[0], p[1], GoldLight);
            foreach (int[] p in new[] { new[] { i, 25 }, new[] { 25, i } }) Set(b, p[0], p[1], GoldDark);
        }
        GemAt(b, 13, 0, 1);
        return b;
    }

    // Brillo del hueco señalado: borde turquesa claro y un velo blanco suave
    public static Bitmap SlotHover()
    {
        int S = 18;
        Bitmap b = new Bitmap(S, S);
        for (int y = 0; y < S; y++)
            for (int x = 0; x < S; x++)
            {
                int d = Math.Min(Math.Min(x, y), Math.Min(S - 1 - x, S - 1 - y));
                Color c = d == 0 ? A(230, GemLight) : (d == 1 ? A(110, GemLight) : A(Math.Max(28, 70 - d * 8), Color.White));
                b.SetPixel(x, y, c);
            }
        return b;
    }

    public static Bitmap Divider()
    {
        int W = 178, H = 5;
        Bitmap b = new Bitmap(W, H);
        for (int x = 0; x < W; x++)
        {
            double edge = Math.Min(x, W - 1 - x) / 24.0;
            int a = (int)(255 * Math.Min(1.0, edge));
            Set(b, x, 2, A(a, Gold));
            Set(b, x, 1, A(a / 3, GoldLight));
        }
        for (int y = -2; y <= 2; y++)
            for (int x = -3; x <= 3; x++)
                if (Math.Abs(x) + Math.Abs(y) * 2 <= 3) Set(b, W / 2 + x, 2 + y, (x + y < 0) ? GemLight : Gem);
        return b;
    }

    public static Bitmap Arrow()
    {
        Bitmap b = new Bitmap(9, 9);
        string[] rows = { "..ooooo..", "..oGGGo..", "..oGgGo..", "..oGgGo..", "ooGGgGGoo", ".oGgggGo.", "..oGgGo..", "...oGo...", "....o...." };
        for (int y = 0; y < 9; y++)
            for (int x = 0; x < 9; x++)
            {
                char ch = rows[y][x];
                if (ch == 'o') Set(b, x, y, Outline);
                else if (ch == 'G') Set(b, x, y, GoldLight);
                else if (ch == 'g') Set(b, x, y, Gold);
            }
        return b;
    }

    // Pedestal visto un poco desde arriba: elipse de piedra oscura con canto, aro dorado y un anillo de runas turquesa
    public static Bitmap Pedestal()
    {
        int W = 112, H = 34;
        Bitmap b = new Bitmap(W, H);
        double cx = 55.5, rx = 54, ry = 13, top = 14, thick = 6;
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++)
            {
                double ex = (x - cx) / rx;
                double eyTop = (y - top) / ry;
                double rTop = Math.Sqrt(ex * ex + eyTop * eyTop);
                // Canto: la misma elipse bajada "thick" píxeles
                double eySide = (y - top - thick) / ry;
                double rSide = Math.Sqrt(ex * ex + eySide * eySide);
                bool inTop = rTop <= 1.0;
                bool inSide = !inTop && rSide <= 1.0 && y > top;
                if (inTop)
                {
                    Color c;
                    if (rTop > 0.965) c = Outline;
                    else if (rTop > 0.92) c = (ex * 0.3 + eyTop < 0) ? GoldLight : Gold;
                    else
                    {
                        c = Shade(C(0x22263A), (int)((Rnd(x, y, 5) - 0.5) * 10 - eyTop * 8));
                        // Anillo de runas: segmentos y puntos que se encienden según el ángulo
                        if (rTop > 0.70 && rTop < 0.84)
                        {
                            double ang = Math.Atan2(eyTop, ex);
                            int seg = (int)Math.Floor((ang + Math.PI) / (2 * Math.PI) * 28);
                            int band = rTop < 0.77 ? 0 : 1;
                            if ((Hash(seg, band, 9) & 3) != 0) c = Mix(c, Gem, 0.85);
                            if (rTop > 0.765 && rTop < 0.775) c = Mix(c, GemLight, 0.5);
                        }
                        if (rTop > 0.52 && rTop < 0.56) c = GoldDark;
                    }
                    b.SetPixel(x, y, c);
                }
                else if (inSide)
                {
                    Color c = rSide > 0.965 ? Outline : Shade(C(0x141726), (int)((Rnd(x, y, 6) - 0.5) * 8));
                    if (Math.Abs(rSide - 0.93) < 0.03 && y > top + thick) c = GoldDark;
                    b.SetPixel(x, y, c);
                }
            }
        return b;
    }

    // ---------------------------------------------------------------- brújula

    // Barra de la brújula (se estira a lo ancho): línea dorada arriba y abajo y franja azul noche translúcida en medio,
    // todo desvaneciéndose hacia los extremos
    public static Bitmap HudBar()
    {
        int W = 256, H = 16;
        Bitmap b = new Bitmap(W, H);
        for (int x = 0; x < W; x++)
        {
            double edge = Math.Min(x, W - 1 - x) / 48.0;
            double f = Math.Min(1.0, edge);
            f = f * f * (3 - 2 * f);
            for (int y = 0; y < H; y++)
            {
                Color c;
                if (y == 0) c = A((int)(230 * f), GoldLight);
                else if (y == H - 1) c = A((int)(230 * f), Gold);
                else if (y == 1 || y == H - 2) c = A((int)(150 * f), Outline);
                else c = A((int)(120 * f), Night);
                b.SetPixel(x, y, c);
            }
        }
        return b;
    }

    // Marcador del centro: triángulo dorado que apunta hacia abajo
    public static Bitmap HudMarker()
    {
        Bitmap b = new Bitmap(7, 4);
        string[] rows = { "ooooooo", ".oGGGo.", "..oGo..", "...o..." };
        for (int y = 0; y < 4; y++)
            for (int x = 0; x < 7; x++)
            {
                if (rows[y][x] == 'o') Set(b, x, y, Outline);
                else if (rows[y][x] == 'G') Set(b, x, y, GoldLight);
            }
        return b;
    }

    // Calavera del último punto de muerte
    public static Bitmap Skull()
    {
        Bitmap b = new Bitmap(9, 9);
        string[] rows = { "..ooooo..", ".oWWWWWo.", "oWWWWWWWo", "oWBBWBBWo", "oWBBWBBWo", "oWWWBWWWo", ".oWWWWWo.", "..oWoWo..", "..ooooo.." };
        Color bone = C(0xE8E2D0), boneShade = C(0xB9B19C), eye = C(0x1A1A22);
        for (int y = 0; y < 9; y++)
            for (int x = 0; x < 9; x++)
            {
                char ch = rows[y][x];
                if (ch == 'o') Set(b, x, y, Outline);
                else if (ch == 'W') Set(b, x, y, (x > 5 || y > 5) ? boneShade : bone);
                else if (ch == 'B') Set(b, x, y, eye);
            }
        return b;
    }

    // Textura de la brújula 3D que cuelga de la cadera: caja de 5x5x1 (en 0,0) y cadenita de 1x2x1 (en 0,8)
    public static Bitmap CompassEntity()
    {
        Bitmap b = new Bitmap(16, 16);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++)
                b.SetPixel(x, y, Shade(Gold, (int)((Rnd(x, y, 21) - 0.5) * 30)));
        // Cara de delante (1,1)-(5,5): aro dorado y esfera con aguja
        string[] face = { "LLLLG", "LNtNG", "LNWNG", "LNNNG", "GGGGD" };
        for (int y = 0; y < 5; y++)
            for (int x = 0; x < 5; x++)
            {
                char ch = face[y][x];
                Color c = ch == 'L' ? GoldLight : ch == 'G' ? Gold : ch == 'D' ? GoldDark : ch == 'N' ? Night : ch == 't' ? GemLight : C(0xDDE3F0);
                b.SetPixel(1 + x, 1 + y, c);
            }
        // Cara de atrás (7,1)-(11,5): placa dorada con una gema en el centro
        for (int y = 0; y < 5; y++)
            for (int x = 0; x < 5; x++)
                b.SetPixel(7 + x, 1 + y, (x == 2 && y == 2) ? Gem : (x + y < 3 ? GoldLight : Gold));
        // Cadenita: eslabones oscuros
        for (int y = 8; y < 11; y++)
            for (int x = 0; x < 4; x++)
                b.SetPixel(x, y, ((x + y) % 2 == 0) ? GoldDark : Gold);
        return b;
    }

    // ---------------------------------------------------------------- HUD de estado (retrato y barras)

    // ¿Está (px, py) dentro de una estrella de 5 puntas (una hacia arriba) de radios exterior R e interior r?
    static bool InStar(double px, double py, double cx, double cy, double R, double r)
    {
        double[] xs = new double[10], ys = new double[10];
        for (int i = 0; i < 10; i++)
        {
            double ang = -Math.PI / 2 + i * Math.PI / 5;
            double rad = (i % 2 == 0) ? R : r;
            xs[i] = cx + Math.Cos(ang) * rad;
            ys[i] = cy + Math.Sin(ang) * rad;
        }
        bool inside = false;
        for (int i = 0, j = 9; i < 10; j = i++)
        {
            if (((ys[i] > py) != (ys[j] > py)) && (px < (xs[j] - xs[i]) * (py - ys[i]) / (ys[j] - ys[i]) + xs[i])) inside = !inside;
        }
        return inside;
    }

    // Estrella del retrato (44x44): cinco puntas con canto dorado en relieve, interior azul noche con alguna estrellita y una
    // gema en la muesca de abajo
    public static Bitmap PortraitFrame()
    {
        int S = 44;
        Bitmap b = new Bitmap(S, S);
        double cx = 21.5, cy = 23.2, R = 21.6, ratio = 0.5;
        for (int y = 0; y < S; y++)
            for (int x = 0; x < S; x++)
            {
                double px = x + 0.5, py = y + 0.5;
                if (!InStar(px, py, cx, cy, R, R * ratio)) continue;
                double dx = px - cx, dy = py - cy;
                Color col;
                double gold = R - 1.3, inner = R - 4.4;
                if (!InStar(px, py, cx, cy, gold, gold * ratio)) col = Outline;
                else if (!InStar(px, py, cx, cy, inner, inner * ratio))
                {
                    // Canto dorado: con luz arriba a la izquierda y sombra abajo a la derecha
                    col = (dx * 0.6 + dy < -3) ? GoldLight : (dx * 0.6 + dy > 4 ? GoldDark : Gold);
                }
                else if (!InStar(px, py, cx, cy, inner - 1.0, (inner - 1.0) * ratio)) col = Outline;
                else
                {
                    col = Mix(C(0x26304F), Night, Math.Min(1.0, (dy + 14) / 28.0));
                    col = A(230, Shade(col, (int)((Rnd(x, y, 31) - 0.5) * 6)));
                    if (Rnd(x, y, 33) > 0.975) col = A(230, C(0x3A4670));
                }
                b.SetPixel(x, y, col);
            }
        // Gema en la muesca de abajo (vértice interior que apunta hacia abajo)
        GemAt(b, (int)Math.Round(cx - 0.5), (int)Math.Round(cy + R * ratio + 1.5), 2);
        return b;
    }

    // Marco de barra (se estira con "nine slice", borde 3): puntas doradas y canal oscuro
    public static Bitmap BarFrame()
    {
        int W = 32, H = 7;
        Bitmap b = new Bitmap(W, H);
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++)
            {
                Color col;
                if (y == 0) col = (x == 0 || x == W - 1) ? Color.Transparent : GoldLight;
                else if (y == H - 1) col = (x == 0 || x == W - 1) ? Color.Transparent : GoldDark;
                else if (x == 0) col = GoldLight;
                else if (x == W - 1) col = GoldDark;
                else if (y == 1 || x == 1 || x == W - 2) col = C(0x05060A);
                else col = A(210, C(0x0C0F1A));
                b.SetPixel(x, y, col);
            }
        return b;
    }

    // Relleno de barra (160x5): degradado vertical con brillo arriba y algo de grano
    public static Bitmap Fill(int top, int bottom)
    {
        int W = 160, H = 5;
        Bitmap b = new Bitmap(W, H);
        Color a = C(top), z = C(bottom);
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++)
            {
                Color col = Mix(a, z, y / (double)(H - 1));
                if (y == 0) col = Mix(col, Color.White, 0.35);
                col = Shade(col, (int)((Rnd(x, y, top & 255) - 0.5) * 10));
                b.SetPixel(x, y, col);
            }
        return b;
    }

    public static Bitmap Glow()
    {
        int S = 128;
        Bitmap b = new Bitmap(S, S);
        for (int y = 0; y < S; y++)
            for (int x = 0; x < S; x++)
            {
                double dx = (x + 0.5 - S / 2.0) / (S / 2.0), dy = (y + 0.5 - S / 2.0) / (S / 2.0);
                double r = Math.Sqrt(dx * dx + dy * dy);
                double a = Math.Max(0, 1 - r);
                a = a * a * (3 - 2 * a);
                b.SetPixel(x, y, Color.FromArgb((int)(a * 255), 255, 255, 255));
            }
        return b;
    }
}
'@

$dir = [System.IO.Path]::GetFullPath($Carpeta)
New-Item -ItemType Directory -Force (Join-Path $dir 'sprites') | Out-Null
$imagenes = [ordered]@{
    'sprites/panel.png'       = [Panel]::PanelTexture()
    'sprites/crest.png'       = [Panel]::Crest()
    'sprites/slot.png'        = [Panel]::Slot()
    'sprites/slot_hotbar.png' = [Panel]::SlotHotbar()
    'sprites/slot_result.png' = [Panel]::SlotResult()
    'sprites/slot_hover.png'  = [Panel]::SlotHover()
    'sprites/divider.png'     = [Panel]::Divider()
    'sprites/arrow.png'       = [Panel]::Arrow()
    'pedestal.png'            = [Panel]::Pedestal()
    'glow.png'                = [Panel]::Glow()
    'sprites/hud_bar.png'     = [Panel]::HudBar()
    'sprites/hud_marker.png'  = [Panel]::HudMarker()
    'sprites/hud_skull.png'   = [Panel]::Skull()
    'sprites/portrait_frame.png' = [Panel]::PortraitFrame()
    'sprites/bar_frame.png'   = [Panel]::BarFrame()
    'sprites/bar_health.png'  = [Panel]::Fill(0xE85050, 0x8E1F25)
    'sprites/bar_hunger.png'  = [Panel]::Fill(0x7FD45A, 0x2E6E26)
    'sprites/bar_mana.png'    = [Panel]::Fill(0x5C9BF5, 0x1F3F8E)
    'sprites/bar_absorb.png'  = [Panel]::Fill(0xF5D978, 0xB8893A)
    'sprites/bar_poison.png'  = [Panel]::Fill(0xA8CC44, 0x4E6B12)
    'sprites/bar_wither.png'  = [Panel]::Fill(0x5A5A5E, 0x1E1E22)
    'sprites/bar_freeze.png'  = [Panel]::Fill(0xCFF0FA, 0x6FA9C6)
    'sprites/bar_trail.png'   = [Panel]::Fill(0xFFF6E0, 0xD8C8A8)
    '../entity/compass.png'   = [Panel]::CompassEntity()
}
foreach ($nombre in $imagenes.Keys) {
    $imagenes[$nombre].Save((Join-Path $dir $nombre), [System.Drawing.Imaging.ImageFormat]::Png)
}
# El panel se estira con "nine slice": 16 píxeles de borde que no se deforman (esquinas con gema) y el resto se repite
$utf8 = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllText((Join-Path $dir 'sprites\panel.png.mcmeta'),
    '{ "gui": { "scaling": { "type": "nine_slice", "width": 64, "height": 64, "border": 16 } } }', $utf8)
[IO.File]::WriteAllText((Join-Path $dir 'sprites\bar_frame.png.mcmeta'),
    '{ "gui": { "scaling": { "type": "nine_slice", "width": 32, "height": 7, "border": 3 } } }', $utf8)
"Texturas guardadas en $dir"

if ($Preview) {
    foreach ($nombre in $imagenes.Keys) {
        $img = $imagenes[$nombre]
        $escala = if ($img.Width -ge 100) { 4 } else { 8 }
        $big = New-Object System.Drawing.Bitmap ($img.Width * $escala), ($img.Height * $escala)
        $g = [System.Drawing.Graphics]::FromImage($big)
        $g.Clear([System.Drawing.ColorTranslator]::FromHtml('#3A3A3A'))
        $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
        $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
        $g.DrawImage($img, 0, 0, $img.Width * $escala, $img.Height * $escala)
        $g.Dispose()
        $ruta = Join-Path ([System.IO.Path]::GetFullPath($Preview)) ("preview-" + ($nombre -replace '[/\\]', '-'))
        $big.Save($ruta, [System.Drawing.Imaging.ImageFormat]::Png); $big.Dispose()
    }
    "Vistas previas en $Preview"
}
foreach ($img in $imagenes.Values) { $img.Dispose() }
