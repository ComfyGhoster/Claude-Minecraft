# Convierte las canciones de ElevenLabs (una carpeta por situación) en los .ogg del mod y genera
# sounds.json y tracks.json automáticamente.
#
# Uso:  pwsh herramientas\convertir-musica.ps1 -Ffmpeg <ruta\ffmpeg.exe>
#
# Cómo organizar las canciones:
#   C:\Users\xyeig\Downloads\Comfy's Melodies\Día\Morning Over the Meadow.mp3
#   C:\Users\xyeig\Downloads\Comfy's Melodies\Combate\Steel and Embers.mp3
#   ...
# - El NOMBRE DEL ARCHIVO es el título que sale en el aviso "Ahora suena".
# - La CARPETA dice en qué situación suena (tabla de abajo). Las carpetas que no existan se ignoran.
#
# Qué hace con cada canción: estéreo 44,1 kHz, quita el silencio del principio y del final, iguala el volumen
# en dos pasadas (sin "aplastar" la dinámica de la música) y la guarda como .ogg.
# OJO: borra los .ogg que hubiera antes en la carpeta de música del mod (esa carpeta la genera solo este script).
param(
    [string]$Origen = "C:\Users\xyeig\Downloads\Comfy's Melodies",
    [string]$Mod = (Join-Path $PSScriptRoot "..\src\main\resources\assets\comfysmelodies"),
    [string]$Ffmpeg = "ffmpeg"
)
$ErrorActionPreference = "Stop"

# Carpeta -> situación y volumen objetivo (LUFS: más alto = más fuerte). La música tranquila va más baja,
# como la de Minecraft; combate, jefes y asaltos algo más fuertes para que se note la tensión
$carpetas = [ordered]@{
    "Menú"    = @{ situacion = "menu";       lufs = -20 }
    "Día"     = @{ situacion = "day";        lufs = -21 }
    "Noche"   = @{ situacion = "night";      lufs = -22 }
    "Cueva"   = @{ situacion = "cave";       lufs = -22 }
    "Agua"    = @{ situacion = "underwater"; lufs = -22 }
    "Nether"  = @{ situacion = "nether";     lufs = -20 }
    "End"     = @{ situacion = "end";        lufs = -21 }
    "Combate" = @{ situacion = "combat";     lufs = -18 }
    "Asalto"  = @{ situacion = "raid";       lufs = -18 }
    "Jefe"    = @{ situacion = "boss";       lufs = -17 }
}

if (-not (Test-Path -LiteralPath $Ffmpeg) -and -not (Get-Command $Ffmpeg -ErrorAction SilentlyContinue)) {
    throw "No encuentro ffmpeg ('$Ffmpeg'). Pasa la ruta con -Ffmpeg <ruta\ffmpeg.exe>"
}
if (-not (Test-Path -LiteralPath $Origen)) { throw "No existe la carpeta de origen: $Origen" }

$destino = Join-Path $Mod "sounds\music"
New-Item -ItemType Directory -Force $destino | Out-Null
Get-ChildItem -LiteralPath $destino -Filter *.ogg | ForEach-Object { [IO.File]::Delete($_.FullName) }

# "Mañana en el Prado" -> "manana_en_el_prado" (Minecraft solo admite minúsculas, números y _ en los nombres)
function ConvertTo-Slug([string]$texto) {
    $sinAcentos = -join ($texto.Normalize([Text.NormalizationForm]::FormD).ToCharArray() |
        Where-Object { [Globalization.CharUnicodeInfo]::GetUnicodeCategory($_) -ne 'NonSpacingMark' })
    return (($sinAcentos.ToLowerInvariant() -replace '[^a-z0-9]+', '_').Trim('_'))
}

$recorte = "silenceremove=start_periods=1:start_threshold=-60dB:start_silence=0.05"
$sonidos = [ordered]@{}
$pistas = New-Object System.Collections.Generic.List[object]

foreach ($carpeta in $carpetas.Keys) {
    $ruta = Join-Path $Origen $carpeta
    if (-not (Test-Path -LiteralPath $ruta)) { continue }
    $situacion = $carpetas[$carpeta].situacion
    $lufs = $carpetas[$carpeta].lufs
    $archivos = Get-ChildItem -LiteralPath $ruta -File | Where-Object { $_.Extension -in '.mp3', '.wav', '.ogg', '.flac' } | Sort-Object Name
    foreach ($archivo in $archivos) {
        $titulo = $archivo.BaseName
        $id = "${situacion}_$(ConvertTo-Slug $titulo)"
        if ($sonidos.Contains("music.$id")) { throw "Hay dos canciones con el mismo título en '$carpeta': $titulo" }
        $salida = Join-Path $destino "$id.ogg"

        # Pasada 1: medir el volumen real de la canción
        $medida = & $Ffmpeg -hide_banner -nostats -i $archivo.FullName -af "$recorte,areverse,$recorte,areverse,loudnorm=I=${lufs}:TP=-1.5:LRA=14:print_format=json" -f null - 2>&1 | Out-String
        $json = [regex]::Match($medida, '\{[^{}]*"input_i"[^{}]*\}').Value
        if (-not $json) { throw "ffmpeg no pudo medir $($archivo.FullName)" }
        $m = $json | ConvertFrom-Json
        # Pasada 2: aplicar la corrección de forma lineal (sube o baja todo por igual)
        $filtro = "$recorte,areverse,$recorte,areverse," +
            "loudnorm=I=${lufs}:TP=-1.5:LRA=14:measured_I=$($m.input_i):measured_TP=$($m.input_tp):measured_LRA=$($m.input_lra):measured_thresh=$($m.input_thresh):offset=$($m.target_offset):linear=true," +
            "afade=t=in:d=0.05"
        & $Ffmpeg -y -hide_banner -loglevel error -i $archivo.FullName -af $filtro -ac 2 -ar 44100 -c:a libvorbis -q:a 4 $salida
        if ($LASTEXITCODE -ne 0) { throw "ffmpeg falló con $($archivo.FullName)" }

        $sonidos["music.$id"] = [ordered]@{ sounds = @([ordered]@{ name = "comfysmelodies:music/$id"; stream = $true }) }
        $pistas.Add([ordered]@{ id = $id; sound = "comfysmelodies:music.$id"; title = $titulo; situations = @($situacion) })
        "{0,-11} {1}" -f $situacion, $titulo
    }
}

$utf8 = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllText((Join-Path $Mod "sounds.json"), ($sonidos | ConvertTo-Json -Depth 6), $utf8)
[IO.File]::WriteAllText((Join-Path $Mod "comfysmelodies\tracks.json"), ([ordered]@{ tracks = $pistas } | ConvertTo-Json -Depth 6), $utf8)
"Listo: $($pistas.Count) canciones. Ahora hay que recompilar el mod (gradlew build)."
