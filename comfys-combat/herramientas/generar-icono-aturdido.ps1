# Genera el icono del efecto "Aturdido" (18x18, el tamaño de los iconos de efectos de Minecraft):
# tres estrellitas amarillas con borde oscuro, como las que dan vueltas al marearse en los dibujos animados.
# Uso:  pwsh herramientas\generar-icono-aturdido.ps1
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$destino = Join-Path $PSScriptRoot "..\src\main\resources\assets\comfyscombat\textures\mob_effect\stunned.png"
New-Item -ItemType Directory -Force (Split-Path $destino) | Out-Null

$bmp = New-Object System.Drawing.Bitmap 18, 18
$borde = [System.Drawing.ColorTranslator]::FromHtml('#5A3A00')
$amarillo = [System.Drawing.ColorTranslator]::FromHtml('#FFE14D')
$brillo = [System.Drawing.ColorTranslator]::FromHtml('#FFF8C8')

# Una estrella de 5x5 en forma de "+" gordo, con el centro brillante
function Estrella([int]$cx, [int]$cy) {
    $forma = @(
        '..#..',
        '.###.',
        '#####',
        '.###.',
        '.#.#.'
    )
    for ($y = 0; $y -lt 5; $y++) {
        for ($x = 0; $x -lt 5; $x++) {
            if ($forma[$y][$x] -eq '#') {
                $px = $cx - 2 + $x; $py = $cy - 2 + $y
                # Borde: los vecinos vacíos se pintan oscuros
                foreach ($d in @(@(-1, 0), @(1, 0), @(0, -1), @(0, 1))) {
                    $nx = $px + $d[0]; $ny = $py + $d[1]
                    if ($nx -ge 0 -and $ny -ge 0 -and $nx -lt 18 -and $ny -lt 18 -and $bmp.GetPixel($nx, $ny).A -eq 0) {
                        $bmp.SetPixel($nx, $ny, $borde)
                    }
                }
            }
        }
    }
    for ($y = 0; $y -lt 5; $y++) {
        for ($x = 0; $x -lt 5; $x++) {
            if ($forma[$y][$x] -eq '#') {
                $c = if ($x -eq 2 -and $y -eq 2) { $brillo } else { $amarillo }
                $bmp.SetPixel($cx - 2 + $x, $cy - 2 + $y, $c)
            }
        }
    }
}

Estrella 4 5
Estrella 13 4
Estrella 9 12
$bmp.Save([System.IO.Path]::GetFullPath($destino), [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
"Icono guardado en $([System.IO.Path]::GetFullPath($destino))"
