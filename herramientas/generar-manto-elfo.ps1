# Genera la textura del manto del Elfo (Comfy's Tales): tela café de aventurero, gastada, con jirones y el faldón de atrás
# terminado en V. Se ejecuta con:  powershell -File herramientas\generar-manto-elfo.ps1
# y escribe comfys-tales\src\main\resources\assets\comfystales\textures\entity\elf_mantle.png (64x64)
#
# Zonas de la textura (las mismas que ElfCosmetics.java; cada caja de Minecraft se "despliega" así: arriba y abajo en la
# primera fila, y los cuatro lados en la segunda):
#   cuello          caja 10x2x7  en (0,0)
#   hombro derecho  caja 5x2x7   en (0,9)      hombro izquierdo en (24,9)
#   faldón trasero  plano 17x14  en (0,18)     (cara de delante 0..17, cara de detrás 17..34)
#   solapa derecha  plano 3x7    en (36,18)    solapa izquierda en (44,18)

Add-Type -AssemblyName System.Drawing
$out = Join-Path $PSScriptRoot "..\comfys-tales\src\main\resources\assets\comfystales\textures\entity\elf_mantle.png"
New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null

$bmp = New-Object System.Drawing.Bitmap 64, 64, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$rand = New-Object System.Random 1234

function Clamp([int]$v) { if ($v -lt 0) { 0 } elseif ($v -gt 255) { 255 } else { $v } }

# Color de tela: café con ruido, manchas más oscuras y zonas gastadas más claras
function Fabric([int]$x, [int]$y, [double]$shade) {
    $n = $rand.Next(-9, 10)
    $r = 104; $g = 74; $b = 44
    $blotch = [Math]::Sin($x * 0.9 + $y * 0.4) + [Math]::Cos($x * 0.35 - $y * 1.1)
    if ($blotch -gt 1.3) { $r -= 16; $g -= 13; $b -= 9 }      # mancha oscura
    elseif ($blotch -lt -1.4) { $r += 18; $g += 15; $b += 10 } # zona gastada
    # Trama: líneas horizontales muy suaves
    if ($y % 2 -eq 0) { $n -= 3 }
    $r = Clamp ([int](($r + $n) * $shade)); $g = Clamp ([int](($g + $n) * $shade)); $b = Clamp ([int](($b + $n * 0.6) * $shade))
    return [System.Drawing.Color]::FromArgb(255, $r, $g, $b)
}

function FillRegion([int]$x0, [int]$y0, [int]$w, [int]$h, [double]$shade) {
    for ($y = $y0; $y -lt $y0 + $h; $y++) {
        for ($x = $x0; $x -lt $x0 + $w; $x++) { $bmp.SetPixel($x, $y, (Fabric $x $y $shade)) }
    }
}

# Despliega una caja: arriba/abajo (fila 1) y los 4 lados (fila 2). shadeTop/shadeSide/shadeBottom oscurecen cada cara
function PaintBox([int]$u, [int]$v, [int]$w, [int]$h, [int]$d) {
    FillRegion ($u + $d) $v $w $d 1.08            # arriba (más claro: le da la luz)
    FillRegion ($u + $d + $w) $v $w $d 0.62       # abajo (en sombra)
    FillRegion $u ($v + $d) ($d + $w + $d + $w) $h 0.95
    # Ribete oscuro en el borde de abajo de los lados (el dobladillo) y costura clara arriba
    for ($x = $u; $x -lt $u + 2 * $d + 2 * $w; $x++) {
        $c = $bmp.GetPixel($x, $v + $d + $h - 1)
        $bmp.SetPixel($x, $v + $d + $h - 1, [System.Drawing.Color]::FromArgb(255, [int]($c.R * 0.62), [int]($c.G * 0.6), [int]($c.B * 0.6)))
        if ($x % 2 -eq 0) {
            $bmp.SetPixel($x, $v + $d, [System.Drawing.Color]::FromArgb(255, 150, 118, 78))
        }
    }
}

# Un plano (caja de grosor 0): cara de delante en (u, v) y cara de detrás en (u + w, v), cada una de w x h
# mask: función que dice si el píxel (col, fila) existe (si no, transparente). Los bordes de la tela se oscurecen
function PaintPlane([int]$u, [int]$v, [int]$w, [int]$h, [scriptblock]$mask, [double]$shadeFront, [double]$shadeBack) {
    foreach ($face in 0, 1) {
        $fu = $u + $face * $w
        $shade = if ($face -eq 0) { $shadeFront } else { $shadeBack }
        for ($row = 0; $row -lt $h; $row++) {
            for ($col = 0; $col -lt $w; $col++) {
                # La cara de detrás se ve "del revés": se refleja para que la silueta coincida
                $mc = if ($face -eq 1) { $w - 1 - $col } else { $col }
                if (& $mask $mc $row) {
                    $c = Fabric ($fu + $col) ($v + $row) $shade
                    # Cerca de un borde roto: más oscuro y deshilachado
                    if (-not (& $mask $mc ($row + 1)) -or -not (& $mask ($mc - 1) $row) -or -not (& $mask ($mc + 1) $row)) {
                        $c = [System.Drawing.Color]::FromArgb(255, [int]($c.R * 0.7), [int]($c.G * 0.66), [int]($c.B * 0.62))
                    }
                    $bmp.SetPixel($fu + $col, $v + $row, $c)
                } else {
                    $bmp.SetPixel($fu + $col, $v + $row, [System.Drawing.Color]::FromArgb(0, 0, 0, 0))
                }
            }
        }
    }
}

# --- Cuello y hombreras -------------------------------------------------------------------------------------------------
PaintBox 0 0 10 2 7
PaintBox 0 9 5 2 7
PaintBox 24 9 5 2 7

# --- Faldón trasero: 17 de ancho x 14 de alto, termina en V con jirones -----------------------------------------------
# Hasta qué fila llega cada columna (simétrico, para que se vea igual por los dos lados)
$jag = @(0, -1, 0, -2, 0, 0, -1, 0, 0, 0, -1, 0, 0, -2, 0, -1, 0)
$back = {
    param($col, $row)
    if ($col -lt 0 -or $col -gt 16 -or $row -lt 0) { return $false }
    $limit = 13 - [Math]::Floor([Math]::Abs($col - 8) * 0.75) + $jag[[Math]::Min($col, 16 - $col)]
    # Dos desgarros (muescas) a los lados
    if (($col -eq 4 -or $col -eq 12) -and $row -gt $limit - 3) { return $false }
    # Agujeros por el desgaste
    if (($col -eq 5 -and $row -eq 6) -or ($col -eq 11 -and ($row -eq 9 -or $row -eq 10)) -or ($col -eq 9 -and $row -eq 3)) { return $false }
    return $row -le $limit
}
PaintPlane 0 18 17 14 $back 0.8 1.0
# Una costura vertical de remiendo en la cara de detrás
for ($row = 2; $row -lt 9; $row += 2) { $bmp.SetPixel(17 + 7, 18 + $row, [System.Drawing.Color]::FromArgb(255, 152, 120, 80)) }
# Un remiendo más claro
for ($row = 3; $row -lt 6; $row++) { for ($col = 12; $col -lt 15; $col++) {
    $c = $bmp.GetPixel(17 + $col, 18 + $row)
    if ($c.A -gt 0) { $bmp.SetPixel(17 + $col, 18 + $row, [System.Drawing.Color]::FromArgb(255, (Clamp ($c.R + 22)), (Clamp ($c.G + 16)), (Clamp ($c.B + 8)))) }
} }

# --- Solapas de delante: 3 x 7, con el borde de abajo roto ------------------------------------------------------------
$flapRight = { param($col, $row) if ($col -lt 0 -or $col -gt 2 -or $row -lt 0) { return $false }; return $row -le @(6, 5, 4)[$col] }
$flapLeft = { param($col, $row) if ($col -lt 0 -or $col -gt 2 -or $row -lt 0) { return $false }; return $row -le @(4, 5, 6)[$col] }
PaintPlane 36 18 3 7 $flapRight 1.0 0.8
PaintPlane 44 18 3 7 $flapLeft 1.0 0.8

$bmp.Save($out, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Output "Textura guardada en $out"
