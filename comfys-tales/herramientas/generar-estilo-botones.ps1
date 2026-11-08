# Genera el estilo de los botones, deslizadores, campos de texto y fondos de menú de Comfy's Tales (tema oscuro con dorado,
# como el botón "Elegir raza"). Sustituye a los gráficos de Minecraft con el mismo nombre y tamaño (assets/minecraft/...):
# así TODAS las pantallas del juego (pausa, ajustes, mundos...) cambian de aspecto sin tocar su código, y Essential y los
# demás mods que añaden sus botones a esas pantallas siguen funcionando.
#
# Uso (desde la carpeta comfys-tales):   .\herramientas\generar-estilo-botones.ps1
# Necesita la carpeta build\moddev\artifacts (se crea al compilar el mod una vez) para copiar los ".mcmeta" de Minecraft,
# que dicen cómo se estira cada gráfico (nine_slice) y que hay que traer con él.
param(
    [string]$ClientJar = "$PSScriptRoot\..\build\moddev\artifacts\neoforge-21.1.264-client-extra-aka-minecraft-resources.jar",
    [string]$Out = "$PSScriptRoot\..\src\main\resources\assets\minecraft\textures\gui"
)

Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.Drawing

function C([string]$hex, [int]$alpha = 255) {
    [System.Drawing.Color]::FromArgb($alpha, [Convert]::ToInt32($hex.Substring(0, 2), 16), [Convert]::ToInt32($hex.Substring(2, 2), 16), [Convert]::ToInt32($hex.Substring(4, 2), 16))
}

function Lerp($a, $b, [double]$t) {
    $t = [Math]::Max(0.0, [Math]::Min(1.0, $t))
    [System.Drawing.Color]::FromArgb(255,
        [int]($a.R + ($b.R - $a.R) * $t), [int]($a.G + ($b.G - $a.G) * $t), [int]($a.B + ($b.B - $a.B) * $t))
}

# Un rectángulo con borde de 1 píxel, esquinas redondeadas (píxeles transparentes), degradado vertical y un biselado
# (luz arriba y a la izquierda, sombra abajo y a la derecha)
function New-Panel($w, $h, $outline, $top, $bottom, $hi, $lo) {
    $bmp = New-Object System.Drawing.Bitmap $w, $h, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    for ($y = 0; $y -lt $h; $y++) {
        for ($x = 0; $x -lt $w; $x++) {
            $corner = (($x -eq 0) -or ($x -eq $w - 1)) -and (($y -eq 0) -or ($y -eq $h - 1))
            if ($corner) { $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0)); continue }
            if ($x -eq 0 -or $y -eq 0 -or $x -eq $w - 1 -or $y -eq $h - 1) { $bmp.SetPixel($x, $y, $outline); continue }
            $c = Lerp $top $bottom (($y - 1) / [Math]::Max(1, $h - 3))
            if ($y -eq 1 -or $x -eq 1) { $c = $hi }
            elseif ($y -eq $h - 2 -or $x -eq $w - 2) { $c = $lo }
            $bmp.SetPixel($x, $y, $c)
        }
    }
    $bmp
}

function Save($bmp, $path) {
    $dir = Split-Path $path
    New-Item -ItemType Directory -Force $dir | Out-Null
    $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}

$zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $ClientJar))
function Vanilla-Size($rel) {
    $e = $zip.Entries | Where-Object { $_.FullName -eq "assets/minecraft/textures/gui/$rel" }
    if (-not $e) { throw "No está en el jar de Minecraft: $rel" }
    $s = $e.Open(); $img = [System.Drawing.Image]::FromStream($s); $size = @($img.Width, $img.Height); $img.Dispose(); $s.Dispose(); $size
}
function Copy-Meta($rel) {
    $e = $zip.Entries | Where-Object { $_.FullName -eq "assets/minecraft/textures/gui/$rel.mcmeta" }
    if ($e) {
        $dest = Join-Path $Out "$rel.mcmeta"
        New-Item -ItemType Directory -Force (Split-Path $dest) | Out-Null
        $r = New-Object IO.StreamReader($e.Open()); $text = $r.ReadToEnd(); $r.Close()
        [IO.File]::WriteAllText($dest, $text, (New-Object Text.UTF8Encoding($false)))
    }
}

$W = "sprites/widget"
$dark = C "060705"
$gold = C "C9A64E"

# ---- Botones: normal, con el ratón encima (borde dorado) y desactivado
$size = Vanilla-Size "$W/button.png"
Save (New-Panel $size[0] $size[1] $dark (C "272D23") (C "181C15") (C "3A4333") (C "10130E")) (Join-Path $Out "$W/button.png")
Save (New-Panel $size[0] $size[1] $gold (C "353F2C") (C "212819") (C "6E6238") (C "2A2515")) (Join-Path $Out "$W/button_highlighted.png")
Save (New-Panel $size[0] $size[1] (C "0A0B09") (C "141711") (C "0F110C") (C "161912") (C "0C0E0A")) (Join-Path $Out "$W/button_disabled.png")
foreach ($n in "button", "button_highlighted", "button_disabled") { Copy-Meta "$W/$n.png" }

# ---- Deslizadores: la pista (con borde dorado al pasar el ratón) y la manija dorada
$size = Vanilla-Size "$W/slider.png"
Save (New-Panel $size[0] $size[1] $dark (C "12150F") (C "0D0F0B") (C "1A1E15") (C "0A0C08")) (Join-Path $Out "$W/slider.png")
Save (New-Panel $size[0] $size[1] $gold (C "171B12") (C "0F120C") (C "3A3524") (C "0A0C08")) (Join-Path $Out "$W/slider_highlighted.png")
$size = Vanilla-Size "$W/slider_handle.png"
Save (New-Panel $size[0] $size[1] $dark (C "D6B95E") (C "9B7A30") (C "F3E2A0") (C "6F5622")) (Join-Path $Out "$W/slider_handle.png")
Save (New-Panel $size[0] $size[1] $dark (C "F0D27C") (C "C29A3C") (C "FFF1BE") (C "8A6C28")) (Join-Path $Out "$W/slider_handle_highlighted.png")
foreach ($n in "slider", "slider_highlighted", "slider_handle", "slider_handle_highlighted") { Copy-Meta "$W/$n.png" }

# ---- Campos de texto
$size = Vanilla-Size "$W/text_field.png"
Save (New-Panel $size[0] $size[1] (C "4A4430") (C "0B0D09") (C "0B0D09") (C "0B0D09") (C "0B0D09")) (Join-Path $Out "$W/text_field.png")
Save (New-Panel $size[0] $size[1] $gold (C "0B0D09") (C "0B0D09") (C "0B0D09") (C "0B0D09")) (Join-Path $Out "$W/text_field_highlighted.png")
foreach ($n in "text_field", "text_field_highlighted") { Copy-Meta "$W/$n.png" }

# ---- Barra de desplazamiento de las listas
$size = Vanilla-Size "$W/scroller.png"
Save (New-Panel $size[0] $size[1] $dark (C "8A8467") (C "6F6A52") (C "B3AC8A") (C "5A5642")) (Join-Path $Out "$W/scroller.png")
$size = Vanilla-Size "$W/scroller_background.png"
Save (New-Panel $size[0] $size[1] $dark (C "0C0E0A") (C "0C0E0A") (C "0C0E0A") (C "0C0E0A")) (Join-Path $Out "$W/scroller_background.png")
foreach ($n in "scroller", "scroller_background") { Copy-Meta "$W/$n.png" }

# ---- Fondos de las pantallas: velo oscuro con un toque verde (deja ver el panorama o el mundo) y líneas finas doradas
function Solid($name, $hex, $alpha) {
    $size = Vanilla-Size $name
    $bmp = New-Object System.Drawing.Bitmap $size[0], $size[1], ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    for ($y = 0; $y -lt $size[1]; $y++) { for ($x = 0; $x -lt $size[0]; $x++) { $bmp.SetPixel($x, $y, (C $hex $alpha)) } }
    Save $bmp (Join-Path $Out $name)
}
Solid "menu_background.png" "090C08" 175
Solid "inworld_menu_background.png" "090C08" 150
Solid "menu_list_background.png" "050705" 120
Solid "inworld_menu_list_background.png" "050705" 105

function Separator($name, $topHex, $topAlpha) {
    $size = Vanilla-Size $name
    $bmp = New-Object System.Drawing.Bitmap $size[0], $size[1], ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    for ($y = 0; $y -lt $size[1]; $y++) {
        for ($x = 0; $x -lt $size[0]; $x++) {
            $bmp.SetPixel($x, $y, $(if ($y -eq 0) { C $topHex $topAlpha } else { C "000000" 150 }))
        }
    }
    Save $bmp (Join-Path $Out $name)
}
foreach ($n in "header_separator.png", "footer_separator.png", "inworld_header_separator.png", "inworld_footer_separator.png") {
    Separator $n "8A7A45" 230
}

$zip.Dispose()
Write-Host "Estilo generado en $Out"
