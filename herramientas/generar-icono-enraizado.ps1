# Genera el icono del efecto "Enraizado" (Comfy's Tales): unas raíces cafés que suben desde abajo, 18x18 con fondo
# transparente. Se ejecuta con:  powershell -File herramientas\generar-icono-enraizado.ps1
Add-Type -AssemblyName System.Drawing
$out = Join-Path $PSScriptRoot "..\comfys-tales\src\main\resources\assets\comfystales\textures\mob_effect\rooted.png"
New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
$bmp = New-Object System.Drawing.Bitmap 18, 18, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)

$dark = [System.Drawing.Color]::FromArgb(255, 58, 36, 18)
$mid = [System.Drawing.Color]::FromArgb(255, 112, 76, 42)
$light = [System.Drawing.Color]::FromArgb(255, 156, 116, 70)

# Cada raíz: lista de píxeles (x, y) desde el suelo hacia arriba, curvándose
$roots = @(
    @(@(3,16),@(3,15),@(4,14),@(4,13),@(5,12),@(5,11),@(6,10),@(6,9),@(7,8)),
    @(@(8,16),@(8,15),@(8,14),@(9,13),@(9,12),@(9,11),@(9,10),@(9,9),@(9,8),@(10,7),@(10,6),@(10,5),@(9,4)),
    @(@(14,16),@(14,15),@(13,14),@(13,13),@(12,12),@(12,11),@(11,10),@(11,9)),
    @(@(6,16),@(5,15)),
    @(@(11,16),@(12,15))
)
foreach ($root in $roots) {
    for ($i = 0; $i -lt $root.Count; $i++) {
        $x = $root[$i][0]; $y = $root[$i][1]
        $bmp.SetPixel($x, $y, $mid)
        # Grosor: un píxel oscuro a la izquierda en la parte de abajo (las raíces son más gruesas abajo)
        if ($i -lt $root.Count / 2 -and $x -gt 0) { $bmp.SetPixel($x - 1, $y, $dark) }
        if ($i % 3 -eq 1 -and $x -lt 17) { $bmp.SetPixel($x + 1, $y, $light) }
    }
}
# El suelo
for ($x = 1; $x -lt 17; $x++) { $bmp.SetPixel($x, 17, $dark) }

$bmp.Save($out, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Output "Icono guardado en $out"
