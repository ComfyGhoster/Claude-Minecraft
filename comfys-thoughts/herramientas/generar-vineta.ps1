# Genera textures/gui/vignette.png: una viñeta que solo oscurece los bordes de la pantalla.
# Es una imagen cuadrada (se estira a toda la pantalla): totalmente transparente en el centro,
# con un degradado que empieza al 80 % del camino hacia los bordes y llega a negro puro (alfa 255) en las esquinas.
# La intensidad final en el juego la multiplica la opción vignetteIntensity del config.
# Uso:  pwsh herramientas\generar-vineta.ps1
Add-Type -AssemblyName System.Drawing

$tam = 512
$inicio = 0.80   # a esta distancia (1.0 = mitad de un lado) empieza a oscurecerse
$fin = 1.20      # a esta distancia ya es negro total
$curva = 1.7     # >1 = el oscurecimiento sube más despacio al principio y más fuerte al final

$bmp = New-Object System.Drawing.Bitmap $tam, $tam, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
for ($y = 0; $y -lt $tam; $y++) {
    for ($x = 0; $x -lt $tam; $x++) {
        $dx = [Math]::Abs((($x + 0.5) / $tam) * 2 - 1)
        $dy = [Math]::Abs((($y + 0.5) / $tam) * 2 - 1)
        # Una "elipse cuadrada": oscurece los lados igual que las esquinas, y las esquinas algo más
        $r = [Math]::Pow([Math]::Pow($dx, 3) + [Math]::Pow($dy, 3), 1.0 / 3.0)
        $t = [Math]::Min(1.0, [Math]::Max(0.0, ($r - $inicio) / ($fin - $inicio)))
        $suave = $t * $t * (3 - 2 * $t)
        $alfa = [int][Math]::Round(255 * [Math]::Pow($suave, $curva))
        $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb($alfa, 0, 0, 0))
    }
}

$salida = Join-Path $PSScriptRoot "..\src\main\resources\assets\comfysthoughts\textures\gui\vignette.png"
$salida = [System.IO.Path]::GetFullPath($salida)
$bmp.Save($salida, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()

# Comprobación rápida de cuánto oscurece en cada zona
$img = [System.Drawing.Bitmap]::FromFile($salida)
$zonas = @(
    @{ n = "centro";                  x = 256; y = 256 },
    @{ n = "a 60 % hacia el lado";    x = 410; y = 256 },
    @{ n = "a 80 % hacia el lado";    x = 460; y = 256 },
    @{ n = "borde (mitad del lado)";  x = 511; y = 256 },
    @{ n = "esquina";                 x = 511; y = 511 }
)
foreach ($z in $zonas) { "{0,-24} opacidad {1,3}/255" -f $z.n, $img.GetPixel($z.x, $z.y).A }
$img.Dispose()
