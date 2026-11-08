# Genera las texturas de Comfy's Pack en src\main\resources\assets\comfyspack\textures\:
#   gui/blanket.png      (480x270) la manta: cuero marrón como el saco (bundle) de Minecraft, con pliegues y costuras
#   gui/mat.png          (120x120) la mantita de crafteo: lona clara con borde de cuero cosido
#   gui/heart_full.png   (48x44)   el corazón de vida lleno, muy detallado
#   gui/heart_empty.png  (48x44)   el mismo corazón vacío (lo que se ve donde falta vida)
#   gui/heart_cracks.png (48x44)   grietas que se ponen encima cuando queda poca vida
#   entity/pouch.png     (32x32)   el saco en 3D que lleva el jugador en la cadera
# Uso:  pwsh herramientas\generar-manta.ps1 [-Preview <carpeta>]   (Preview = copias ampliadas para verlas bien)
#
# El dibujo lo hace un pequeño programa en C# (Add-Type lo compila al momento): pintar píxel a píxel desde PowerShell
# sería muy lento con texturas de este tamaño. Todo es "aleatorio" pero con semilla fija: sale siempre igual.
param(
    [string]$Carpeta = (Join-Path $PSScriptRoot "..\src\main\resources\assets\comfyspack\textures"),
    [string]$Preview
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
# Las librerías de dibujo que hay que pasarle al compilador de C# (en PowerShell 7 Bitmap vive en System.Drawing.Common)
$referencias = @([System.Drawing.Bitmap].Assembly.Location, [System.Drawing.Color].Assembly.Location) | Select-Object -Unique
if (-not ($referencias -match 'Primitives')) { $referencias += 'System.Drawing.Primitives' }
Add-Type -ReferencedAssemblies $referencias -TypeDefinition @'
using System;
using System.Drawing;
using System.Drawing.Imaging;

public static class Texturas
{
    // ---------------------------------------------------------------- utilidades
    static uint Hash(int x, int y, int s)
    {
        unchecked
        {
            uint h = (uint)(x * 374761393 + y * 668265263 + s * 2246822519);
            h = (h ^ (h >> 13)) * 1274126177;
            return h ^ (h >> 16);
        }
    }

    // Número entre 0 y 1 fijo para cada punto
    static double Rnd(int x, int y, int s) { return (Hash(x, y, s) & 0xFFFFFF) / (double)0xFFFFFF; }

    // Ruido suave: interpola entre puntos de una rejilla (cada "tam" píxeles)
    static double Suave(double x, double y, double tam, int s)
    {
        double fx = x / tam, fy = y / tam;
        int x0 = (int)Math.Floor(fx), y0 = (int)Math.Floor(fy);
        double tx = fx - x0, ty = fy - y0;
        tx = tx * tx * (3 - 2 * tx); ty = ty * ty * (3 - 2 * ty);
        double a = Rnd(x0, y0, s), b = Rnd(x0 + 1, y0, s), c = Rnd(x0, y0 + 1, s), d = Rnd(x0 + 1, y0 + 1, s);
        return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty;
    }

    static Color Mezcla(Color a, Color b, double t)
    {
        t = Math.Max(0, Math.Min(1, t));
        return Color.FromArgb(255, (int)(a.R + (b.R - a.R) * t), (int)(a.G + (b.G - a.G) * t), (int)(a.B + (b.B - a.B) * t));
    }

    static Color Luz(Color c, double f)
    {
        Func<double, int> k = v => (int)Math.Max(0, Math.Min(255, v));
        return Color.FromArgb(c.A, k(c.R * f), k(c.G * f), k(c.B * f));
    }

    static Color Hex(string h) { return ColorTranslator.FromHtml(h); }

    // Colores del saco de Minecraft (cuero marrón y cordel claro)
    static readonly Color CueroOsc = Hex("#4A2C17"), Cuero = Hex("#7B4B27"), CueroMedio = Hex("#94602F"), CueroClaro = Hex("#B07A3E");
    static readonly Color Borde = Hex("#2E1A0D"), Cordel = Hex("#D9B57A"), CordelOsc = Hex("#A8834C");
    static readonly Color Lona = Hex("#E6D8B4"), LonaOsc = Hex("#BFAE84"), LonaClara = Hex("#F4EAD0");

    // Pliegues suaves de una tela grande (0 = sombra, 1 = brillo)
    static double Pliegues(int x, int y)
    {
        double v = 0.55
            + 0.14 * Math.Sin(x * 0.024 + y * 0.012 + 3.0 * Suave(x, y, 90, 7))
            + 0.09 * Math.Sin(x * 0.010 - y * 0.031 + 2.0 * Suave(x, y, 60, 9))
            + 0.20 * (Suave(x, y, 45, 3) - 0.5)
            + 0.08 * (Suave(x, y, 12, 5) - 0.5);
        return Math.Max(0, Math.Min(1, v));
    }

    // Cuero: color según los pliegues + grano fino irregular
    static Color CueroEn(int x, int y, double luzExtra)
    {
        double p = Pliegues(x, y);
        Color c = p < 0.5 ? Mezcla(CueroOsc, Cuero, p * 2) : Mezcla(Cuero, CueroClaro, (p - 0.5) * 2);
        double grano = 0.94 + 0.12 * Rnd(x, y, 11) - 0.05 * (Suave(x, y, 3, 13) > 0.7 ? 1 : 0);
        return Luz(c, grano * luzExtra);
    }

    // ---------------------------------------------------------------- manta de cuero
    public static Bitmap Manta(int W, int H)
    {
        var bmp = new Bitmap(W, H, PixelFormat.Format32bppArgb);
        for (int y = 0; y < H; y++)
        for (int x = 0; x < W; x++)
        {
            int d = Math.Min(Math.Min(x, W - 1 - x), Math.Min(y, H - 1 - y));
            bool largo = Math.Min(y, H - 1 - y) <= Math.Min(x, W - 1 - x);
            int a = largo ? x : y;   // posición a lo largo del borde más cercano
            Color c;
            if (d <= 1) c = Borde;
            else if (d <= 29)
            {
                // El canto del saco: cuero más oscuro y un poco más brillante hacia fuera (está levantado)
                c = CueroEn(x, y, 0.80 + 0.12 * (1 - d / 29.0));
                // Costura: puntadas de cordel a 8 píxeles del borde de dentro
                if (d == 21 && (a % 6) < 3) c = Cordel;
                else if (d == 22 && (a % 6) < 3) c = CordelOsc;
                // Remaches en las esquinas
                if ((x < 30 || W - 1 - x < 30) && (y < 30 || H - 1 - y < 30))
                {
                    int cx = x < 30 ? 14 : W - 15, cy = y < 30 ? 14 : H - 15;
                    double r = Math.Sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy));
                    if (r <= 2.2) c = Hex("#D8C39A");
                    else if (r <= 3.3) c = Hex("#6E5B3C");
                    else if (r <= 6.5) c = Luz(CueroOsc, 0.9);
                }
            }
            else if (d <= 30) c = Borde;
            else
            {
                // La tela del centro: cuero algo más claro, con las arrugas
                c = CueroEn(x, y, 1.0);
                // Una sombra suave junto al canto (el canto está levantado y hace sombra)
                double sombra = Math.Max(0, 1 - (d - 30) / 10.0);
                c = Luz(c, 1 - 0.25 * sombra);
            }
            bmp.SetPixel(x, y, c);
        }
        return bmp;
    }

    // ---------------------------------------------------------------- mantita de crafteo
    public static Bitmap Mantita(int S)
    {
        var bmp = new Bitmap(S, S, PixelFormat.Format32bppArgb);
        for (int y = 0; y < S; y++)
        for (int x = 0; x < S; x++)
        {
            int d = Math.Min(Math.Min(x, S - 1 - x), Math.Min(y, S - 1 - y));
            bool largo = Math.Min(y, S - 1 - y) <= Math.Min(x, S - 1 - x);
            int a = largo ? x : y;
            Color c;
            if (d == 0) c = Borde;
            else if (d <= 8)
            {
                // Ribete de cuero con su costura
                c = CueroEn(x + 300, y + 100, 0.95);
                if (d == 5 && (a % 6) < 3) c = Cordel;
            }
            else if (d == 9) c = Borde;
            else
            {
                // Lona clara con trama de tejido y arrugas muy suaves
                double p = 0.55 + 0.3 * (Suave(x, y, 30, 41) - 0.5) + 0.1 * Math.Sin(x * 0.05 + y * 0.02);
                c = Mezcla(LonaOsc, LonaClara, p);
                double trama = ((x % 2 == 0) ^ (y % 2 == 0)) ? 1.025 : 0.975;
                c = Luz(c, trama * (0.97 + 0.05 * Rnd(x, y, 33)));
                // Sombra del ribete sobre la lona
                c = Luz(c, 1 - 0.18 * Math.Max(0, 1 - (d - 9) / 6.0));
            }
            bmp.SetPixel(x, y, c);
        }
        return bmp;
    }

    // ---------------------------------------------------------------- corazón de vida
    // Forma de corazón: (x² + y² - 1)³ - x²·y³ <= 0, con el origen en el centro y "y" hacia arriba
    static double Corazon(double x, double y)
    {
        double a = x * x + y * y - 1;
        return a * a * a - x * x * y * y * y;
    }

    static bool Dentro(int px, int py, int W, int H)
    {
        if (px < 0 || py < 0 || px >= W || py >= H) return false;
        double x = (px + 0.5 - W / 2.0) / (W * 0.40);
        double y = -(py + 0.5 - H * 0.56) / (H * 0.36);
        return Corazon(x, y) <= 0;
    }

    // Distancia (en píxeles, hasta 3) al borde de la forma
    static int AlBorde(int px, int py, int W, int H)
    {
        for (int r = 1; r <= 3; r++)
            for (int dy = -r; dy <= r; dy++)
                for (int dx = -r; dx <= r; dx++)
                    if (Math.Abs(dx) + Math.Abs(dy) == r && !Dentro(px + dx, py + dy, W, H)) return r;
        return 4;
    }

    public static Bitmap Corazon(int W, int H, bool lleno)
    {
        var bmp = new Bitmap(W, H, PixelFormat.Format32bppArgb);
        Color contorno = lleno ? Hex("#3A0610") : Hex("#1C1416");
        for (int y = 0; y < H; y++)
        for (int x = 0; x < W; x++)
        {
            if (!Dentro(x, y, W, H)) { bmp.SetPixel(x, y, Color.Transparent); continue; }
            int b = AlBorde(x, y, W, H);
            Color c;
            if (b <= 2) c = contorno;
            else
            {
                // Degradado de arriba a abajo, más oscuro cerca del borde, y un brillo en el lóbulo de la izquierda
                double t = y / (double)H;
                Color arriba = lleno ? Hex("#FF5468") : Hex("#5A4347");
                Color abajo = lleno ? Hex("#9E1027") : Hex("#2E2124");
                c = Mezcla(arriba, abajo, t * 1.1);
                if (b == 3) c = Luz(c, 0.72);
                double hx = x - W * 0.30, hy = y - H * 0.32;
                double brillo = hx * hx / 30.0 + hy * hy / 14.0;
                if (brillo < 1.0) c = Mezcla(c, lleno ? Hex("#FFD3D8") : Hex("#8A7478"), 1 - brillo);
                if (Math.Abs(x - W * 0.27) <= 1 && Math.Abs(y - H * 0.30) <= 1 && lleno) c = Color.White;
                // Una sombra suave abajo a la derecha (da volumen)
                double sx = x - W * 0.62, sy = y - H * 0.62;
                if (sx * sx / 120.0 + sy * sy / 60.0 < 1.0) c = Luz(c, 0.93);
            }
            bmp.SetPixel(x, y, c);
        }
        return bmp;
    }

    // Grietas: una raja en zigzag desde la muesca de arriba hacia abajo, con dos ramitas; borde claro a un lado
    public static Bitmap Grietas(int W, int H)
    {
        var bmp = new Bitmap(W, H, PixelFormat.Format32bppArgb);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) bmp.SetPixel(x, y, Color.Transparent);
        Color raja = Hex("#24030A"), filo = Hex("#FF8C99");
        int[][] puntos = { new[] { 24, 11 }, new[] { 21, 16 }, new[] { 26, 20 }, new[] { 22, 27 }, new[] { 25, 33 }, new[] { 24, 37 } };
        int[][][] ramas = {
            new[] { new[] { 26, 20 }, new[] { 31, 22 }, new[] { 34, 20 } },
            new[] { new[] { 22, 27 }, new[] { 17, 29 }, new[] { 14, 27 } },
        };
        Action<int[][]> linea = pts =>
        {
            for (int i = 0; i + 1 < pts.Length; i++)
            {
                int x0 = pts[i][0], y0 = pts[i][1], x1 = pts[i + 1][0], y1 = pts[i + 1][1];
                int n = Math.Max(Math.Abs(x1 - x0), Math.Abs(y1 - y0));
                for (int k = 0; k <= n; k++)
                {
                    int x = x0 + (x1 - x0) * k / Math.Max(1, n), y = y0 + (y1 - y0) * k / Math.Max(1, n);
                    if (!Dentro(x, y, W, H)) continue;
                    bmp.SetPixel(x, y, raja);
                    if (Dentro(x + 1, y, W, H) && bmp.GetPixel(x + 1, y).A == 0) bmp.SetPixel(x + 1, y, filo);
                }
            }
        };
        linea(puntos);
        foreach (var r in ramas) linea(r);
        return bmp;
    }

    // ---------------------------------------------------------------- saco de la cadera
    // La textura sigue el "desplegado" de las cajas del modelo (ver PouchLayer): el saco (6x6x4) arriba a la izquierda,
    // el cuello (4x1x3) debajo y el nudo (2x2x2) más abajo. Se pinta todo de cuero y luego el cuello y el nudo de cordel
    public static Bitmap Saco()
    {
        var bmp = new Bitmap(32, 32, PixelFormat.Format32bppArgb);
        for (int y = 0; y < 32; y++)
        for (int x = 0; x < 32; x++)
        {
            Color c = CueroEn(x * 7, y * 7, 1.0);
            // Costura vertical en el centro de cada cara del saco
            if (y >= 4 && y < 10 && (x == 7 || x == 17) && y % 2 == 0) c = Cordel;
            // Borde de abajo del saco más oscuro (redondeado)
            if (y == 9 && x < 20) c = Luz(c, 0.7);
            if (y >= 10 && y < 14 && x < 14) c = ((x + y) % 2 == 0) ? Cordel : CordelOsc;
            if (y >= 14 && y < 18 && x < 8) c = ((x + y) % 3 == 0) ? CordelOsc : Cordel;
            bmp.SetPixel(x, y, c);
        }
        return bmp;
    }
}
'@

$dir = [System.IO.Path]::GetFullPath($Carpeta)
New-Item -ItemType Directory -Force (Join-Path $dir 'gui'), (Join-Path $dir 'entity') | Out-Null
$imagenes = [ordered]@{
    'gui/blanket.png'      = [Texturas]::Manta(480, 270)
    'gui/mat.png'          = [Texturas]::Mantita(120)
    'gui/heart_full.png'   = [Texturas]::Corazon(48, 44, $true)
    'gui/heart_empty.png'  = [Texturas]::Corazon(48, 44, $false)
    'gui/heart_cracks.png' = [Texturas]::Grietas(48, 44)
    'entity/pouch.png'     = [Texturas]::Saco()
}
foreach ($nombre in $imagenes.Keys) {
    $imagenes[$nombre].Save((Join-Path $dir $nombre), [System.Drawing.Imaging.ImageFormat]::Png)
}
"Texturas guardadas en $dir"

if ($Preview) {
    foreach ($nombre in $imagenes.Keys) {
        $img = $imagenes[$nombre]
        $escala = if ($img.Width -ge 200) { 3 } else { 8 }
        $big = New-Object System.Drawing.Bitmap ($img.Width * $escala), ($img.Height * $escala)
        $g = [System.Drawing.Graphics]::FromImage($big)
        $g.Clear([System.Drawing.ColorTranslator]::FromHtml('#3A3A3A'))
        $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
        $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
        $g.DrawImage($img, 0, 0, $img.Width * $escala, $img.Height * $escala)
        $g.Dispose()
        $ruta = Join-Path ([System.IO.Path]::GetFullPath($Preview)) ("preview-" + ($nombre -replace '[/\\]', '-'))
        $big.Save($ruta, [System.Drawing.Imaging.ImageFormat]::Png); $big.Dispose()
        "Vista previa: $ruta"
    }
}
foreach ($img in $imagenes.Values) { $img.Dispose() }
