# Genera el icono del botón de accesorios de Comfy's Pack: un anillo dorado con una gema turquesa (16x16, pixel art).
# Uso:  powershell -File herramientas\generar-icono-curios.ps1
Add-Type -AssemblyName System.Drawing

$salida = Join-Path $PSScriptRoot "..\comfys-pack\src\main\resources\assets\comfyspack\textures\gui\curios_icon.png"
$bmp = New-Object System.Drawing.Bitmap 16, 16, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)

function Color($hex) { [System.Drawing.ColorTranslator]::FromHtml($hex) }
$oroClaro = Color "#F6DE95"
$oro      = Color "#E9C46A"
$oroMedio = Color "#B5892F"
$oroOscuro= Color "#7A5A1E"
$gemaClara= Color "#CFFFF8"
$gema     = Color "#4FE3D0"
$gemaOsc  = Color "#1F9C8E"

# El aro: centro (7.5, 9.5), radio exterior ~5.6 y radio interior ~3.1
for ($y = 0; $y -lt 16; $y++) {
    for ($x = 0; $x -lt 16; $x++) {
        $dx = $x - 7.5; $dy = $y - 9.5
        $d = [Math]::Sqrt($dx * $dx + $dy * $dy)
        if ($d -le 5.7 -and $d -ge 3.0) {
            # luz desde arriba a la izquierda
            $luz = (-$dx - $dy) / 8.0
            if ($d -ge 5.0)      { $c = $oroOscuro }
            elseif ($luz -gt 0.45) { $c = $oroClaro }
            elseif ($luz -gt 0.0)  { $c = $oro }
            else                   { $c = $oroMedio }
            if ($d -lt 3.6 -and $luz -le 0.0) { $c = $oroOscuro }
            $bmp.SetPixel($x, $y, $c)
        }
    }
}
# La gema encima del aro (rombo de 3x3 con brillo)
$gemaPixeles = @(
    @(7, 2, $gemaClara), @(8, 2, $gema),
    @(6, 3, $gema), @(7, 3, $gemaClara), @(8, 3, $gema), @(9, 3, $gemaOsc),
    @(7, 4, $gema), @(8, 4, $gemaOsc)
)
foreach ($p in $gemaPixeles) { $bmp.SetPixel($p[0], $p[1], $p[2]) }
# Un marquito dorado oscuro alrededor de la gema para que destaque
foreach ($p in @(@(7,1),@(8,1),@(6,2),@(9,2),@(5,3),@(10,3),@(6,4),@(9,4),@(7,5),@(8,5))) {
    if ($bmp.GetPixel($p[0], $p[1]).A -eq 0) { $bmp.SetPixel($p[0], $p[1], $oroOscuro) }
}

$bmp.Save($salida, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Host "Icono creado: $salida"
