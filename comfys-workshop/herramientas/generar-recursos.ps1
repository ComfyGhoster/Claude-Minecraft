# Genera las texturas (pixel art 16x16) y los modelos 3D del bloque "Mesa de trabajo" de Comfy's Workshop.
# Ejecutar con:  pwsh -File herramientas\generar-recursos.ps1
# Así se puede retocar el aspecto cambiando colores/medidas aquí y volviendo a generar, sin editar JSON a mano.
#
# La mesa mide 4 bloques de ancho x 2 de fondo x 3 de alto. Aquí se diseña entera en un espacio de 64 (ancho, x) x 42 (alto, y)
# x 32 (fondo, z) en 16avos de bloque, con el frente hacia el sur (+z) y el tablero de herramientas al fondo (z = 0).
# Luego se corta en 16 modelos, uno por bloque: la mesa (altura 0) y la fila de atrás (alturas 1 y 2).

Add-Type -AssemblyName System.Drawing
$raiz = Split-Path $PSScriptRoot -Parent
$assets = Join-Path $raiz 'src\main\resources\assets\comfysworkshop'
$texDir = Join-Path $assets 'textures\block'
$modelDir = Join-Path $assets 'models\block'
$itemDir = Join-Path $assets 'models\item'
$stateDir = Join-Path $assets 'blockstates'
foreach ($d in $texDir, $modelDir, $itemDir, $stateDir) { New-Item -ItemType Directory -Force $d | Out-Null }

$rng = New-Object System.Random 7

function Color([int]$r, [int]$g, [int]$b) { [System.Drawing.Color]::FromArgb(255, [math]::Max(0, [math]::Min(255, $r)), [math]::Max(0, [math]::Min(255, $g)), [math]::Max(0, [math]::Min(255, $b))) }

# Crea un PNG de 16x16 rellenándolo con un bloque de código: recibe x e y y devuelve un color
function New-Texture([string]$name, [scriptblock]$pixel) {
    $bmp = New-Object System.Drawing.Bitmap 16, 16
    for ($y = 0; $y -lt 16; $y++) {
        for ($x = 0; $x -lt 16; $x++) {
            $bmp.SetPixel($x, $y, (& $pixel $x $y))
        }
    }
    $bmp.Save((Join-Path $texDir "$name.png"), [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}

# Madera clara anaranjada: tablones horizontales de 4 píxeles con veta y juntas oscuras
New-Texture 'workbench_wood' {
    param($x, $y)
    $n = $rng.Next(-7, 8)
    $row = [math]::Floor($y / 4)
    $shift = ($row * 5) % 16
    if ($y % 4 -eq 3) { return (Color 120 74 34) }
    if ((($x + $shift) % 16) -eq 0) { return (Color 126 78 36) }
    $base = 176 + (($row % 2) * 8)
    Color ($base + $n) (112 + [math]::Floor($base / 6) + $n) (52 + $n)
}
# Madera oscura (patas, cajones y estantes de abajo)
New-Texture 'workbench_dark' {
    param($x, $y)
    $n = $rng.Next(-6, 7)
    if ($x % 8 -eq 0) { return (Color 70 42 22) }
    Color (112 + $n) (70 + $n) (38 + $n)
}
# Tablero de herramientas: madera con filas de agujeros cuadrados
New-Texture 'workbench_pegboard' {
    param($x, $y)
    $n = $rng.Next(-5, 6)
    if (($x % 4 -eq 1 -or $x % 4 -eq 2) -and ($y % 4 -eq 1 -or $y % 4 -eq 2)) { return (Color 74 44 22) }
    if ($y % 8 -eq 7) { return (Color 150 96 46) }
    Color (168 + $n) (108 + $n) (54 + $n)
}
# Tapete azul turquesa con borde y cuadrícula (como en la referencia)
New-Texture 'workbench_mat' {
    param($x, $y)
    $n = $rng.Next(-4, 5)
    if ($x -eq 0 -or $y -eq 0 -or $x -eq 15 -or $y -eq 15) { return (Color 24 86 96) }
    if ($x -eq 1 -or $y -eq 1 -or $x -eq 14 -or $y -eq 14) { return (Color 42 130 140) }
    if (($x % 3 -eq 0) -and ($y % 3 -eq 0)) { return (Color 50 150 156) }
    Color (34 + $n) (112 + $n) (122 + $n)
}
# Colores lisos con un poco de ruido para libros, metal y papel
function New-Solid([string]$name, [int]$r, [int]$g, [int]$b) {
    New-Texture $name {
        param($x, $y)
        $n = $rng.Next(-8, 9)
        if ($x -eq 0 -or $y -eq 0) { return (Color ($r - 22) ($g - 22) ($b - 22)) }
        Color ($r + $n) ($g + $n) ($b + $n)
    }.GetNewClosure()
}
New-Solid 'workbench_green' 70 130 76
New-Solid 'workbench_metal' 150 154 160
New-Solid 'workbench_red' 176 64 50
New-Solid 'workbench_paper' 226 218 190
New-Solid 'workbench_teal' 90 170 176
New-Solid 'workbench_brass' 200 160 70

# --- Diseño de la mesa entera -----------------------------------------------------------------------------------------------
# Cada caja: x1 y1 z1 x2 y2 z2 y su textura. Se van añadiendo a la lista $design
$design = New-Object System.Collections.ArrayList
function B([double]$x1, [double]$y1, [double]$z1, [double]$x2, [double]$y2, [double]$z2, [string]$tex) {
    [void]$design.Add(@($x1, $y1, $z1, $x2, $y2, $z2, $tex))
}

# El diseno (las cajas de la mesa) esta en diseno-mesa.ps1
. (Join-Path $PSScriptRoot 'diseno-mesa.ps1')

# --- Corte en modelos -------------------------------------------------------------------------------------------------------
$textures = [ordered]@{
    particle = 'comfysworkshop:block/workbench_wood'
    wood     = 'comfysworkshop:block/workbench_wood'
    dark     = 'comfysworkshop:block/workbench_dark'
    pegboard = 'comfysworkshop:block/workbench_pegboard'
    mat      = 'comfysworkshop:block/workbench_mat'
    green    = 'comfysworkshop:block/workbench_green'
    metal    = 'comfysworkshop:block/workbench_metal'
    red      = 'comfysworkshop:block/workbench_red'
    paper    = 'comfysworkshop:block/workbench_paper'
    teal     = 'comfysworkshop:block/workbench_teal'
    brass    = 'comfysworkshop:block/workbench_brass'
}

function Save-Json($obj, [string]$path) {
    $json = $obj | ConvertTo-Json -Depth 12
    [System.IO.File]::WriteAllText($path, $json, (New-Object System.Text.UTF8Encoding $false))
}

function Faces([string]$tex) {
    $face = [ordered]@{ texture = "#$tex" }
    [ordered]@{ north = $face; east = $face; south = $face; west = $face; up = $face; down = $face }
}

# Qué piezas existen: la mesa entera (h = 0) y, arriba, solo la fila de atrás (d = 1)
function Is-Part([int]$u, [int]$d, [int]$h) { return ($h -eq 0) -or ($d -eq 1) }

Get-ChildItem $modelDir -Filter 'workbench_*.json' | Remove-Item -Force
$partNames = @()
for ($h = 0; $h -lt 3; $h++) {
    for ($d = 0; $d -lt 2; $d++) {
        for ($u = 0; $u -lt 4; $u++) {
            if (-not (Is-Part $u $d $h)) { continue }
            # la celda de este bloque dentro del diseño: x de 16u a 16u+16, y de 16h a 16h+16, z (d = 0 delante: 16..32; d = 1 detrás: 0..16)
            $cx = 16 * $u; $cy = 16 * $h; $cz = if ($d -eq 0) { 16 } else { 0 }
            $elements = @()
            foreach ($b in $design) {
                $x1 = [math]::Max($b[0], $cx); $x2 = [math]::Min($b[3], $cx + 16)
                $y1 = [math]::Max($b[1], $cy); $y2 = [math]::Min($b[4], $cy + 16)
                $z1 = [math]::Max($b[2], $cz); $z2 = [math]::Min($b[5], $cz + 16)
                if (($x2 - $x1) -le 0.0001 -or ($y2 - $y1) -le 0.0001 -or ($z2 - $z1) -le 0.0001) { continue }
                $faces = Faces $b[6]
                # El tapete se dibuja con su textura entera repartida por TODA la caja original (no un trozo por bloque):
                # así no se ven líneas donde se cruzan los bloques
                if ($b[6] -eq 'mat') {
                    $w = $b[3] - $b[0]; $dd = $b[5] - $b[2]
                    $faces.up = [ordered]@{
                        texture = '#mat'
                        uv      = @((($x1 - $b[0]) / $w * 16), (($z1 - $b[2]) / $dd * 16), (($x2 - $b[0]) / $w * 16), (($z2 - $b[2]) / $dd * 16))
                    }
                }
                $elements += , ([ordered]@{
                        from  = @(($x1 - $cx), ($y1 - $cy), ($z1 - $cz))
                        to    = @(($x2 - $cx), ($y2 - $cy), ($z2 - $cz))
                        faces = $faces
                    })
            }
            $name = "workbench_u${u}_d${d}_h${h}"
            $partNames += , @($u, $d, $h, $name)
            Save-Json ([ordered]@{ parent = 'minecraft:block/block'; textures = $textures; elements = $elements }) (Join-Path $modelDir "$name.json")
        }
    }
}

# El objeto (inventario y mano) enseña la mesa entera a mitad de tamaño (los modelos no pueden pasar de 48 unidades):
# se centra restando 8 en x y 4 en y
$both = @()
foreach ($b in $design) {
    $both += , ([ordered]@{
            from  = @(($b[0] / 2 - 8), ($b[1] / 2 - 2.5), ($b[2] / 2))
            to    = @(($b[3] / 2 - 8), ($b[4] / 2 - 2.5), ($b[5] / 2))
            faces = (Faces $b[6])
        })
}
$display = [ordered]@{
    gui                   = [ordered]@{ rotation = @(30, 225, 0); translation = @(0, 0, 0); scale = @(0.32, 0.32, 0.32) }
    ground                = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 2, 0); scale = @(0.2, 0.2, 0.2) }
    fixed                 = [ordered]@{ rotation = @(0, 180, 0); translation = @(0, 0, 0); scale = @(0.3, 0.3, 0.3) }
    thirdperson_righthand = [ordered]@{ rotation = @(75, 45, 0); translation = @(0, 2.5, 0); scale = @(0.15, 0.15, 0.15) }
    firstperson_righthand = [ordered]@{ rotation = @(0, 45, 0); translation = @(0, 2, 0); scale = @(0.25, 0.25, 0.25) }
}
Save-Json ([ordered]@{ parent = 'minecraft:block/block'; textures = $textures; elements = $both; display = $display }) (Join-Path $itemDir 'workbench.json')

# Blockstate: qué modelo y giro usa cada pieza y orientación
# (el modelo mira al sur; girar 90 grados lo lleva al oeste, 180 al norte y 270 al este)
# Las combinaciones que no existen (por ejemplo delante y en altura 2) usan un modelo vacío: nunca aparecen en el juego,
# pero así Minecraft no avisa de "modelo que falta" por cada una
Save-Json ([ordered]@{ textures = [ordered]@{ particle = 'comfysworkshop:block/workbench_wood' }; elements = @() }) (Join-Path $modelDir 'workbench_empty.json')
$variants = [ordered]@{}
foreach ($pair in @(@('south', 0), @('west', 90), @('north', 180), @('east', 270))) {
    for ($h = 0; $h -lt 3; $h++) {
        for ($d = 0; $d -lt 2; $d++) {
            for ($u = 0; $u -lt 4; $u++) {
                $model = if (Is-Part $u $d $h) { "workbench_u${u}_d${d}_h${h}" } else { 'workbench_empty' }
                $entry = [ordered]@{ model = "comfysworkshop:block/$model" }
                if ($pair[1] -ne 0) { $entry.y = $pair[1] }
                $variants["facing=$($pair[0]),u=$u,d=$d,h=$h"] = $entry
            }
        }
    }
}
Save-Json ([ordered]@{ variants = $variants }) (Join-Path $stateDir 'workbench.json')
Write-Host "Recursos generados: $($design.Count) cajas en el diseño, $($partNames.Count) modelos."
