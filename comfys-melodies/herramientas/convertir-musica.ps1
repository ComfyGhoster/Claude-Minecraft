# Convierte las canciones de ElevenLabs (una carpeta por situación) en los .ogg del mod y genera
# sounds.json y tracks.json automáticamente.
#
# Uso:  pwsh herramientas\convertir-musica.ps1 -Ffmpeg <ruta\ffmpeg.exe>
#
# Cómo organizar las canciones:
#   Descargas\Comfy's Melodies\Día\Morning Over the Meadow.mp3
#   Descargas\Comfy's Melodies\Combate\Steel and Embers.mp3
#   Descargas\Comfy's Melodies\Bosque\Mushroom Mischief.mp3
#   ...
# - El NOMBRE DEL ARCHIVO es el título que sale en el aviso "Ahora suena".
# - La CARPETA dice en qué situación suena (tabla de abajo). Las carpetas que no existan se ignoran.
# - Las carpetas de BIOMA (Bosque, Desierto) suenan de día solo en esos biomas, en lugar de la música de "Día".
#
# Qué hace con cada canción: estéreo 44,1 kHz, quita el silencio del principio y del final, iguala el volumen
# en dos pasadas (sin "aplastar" la dinámica de la música) y la guarda como .ogg.
# OJO: borra los .ogg que hubiera antes en la carpeta de música del mod (esa carpeta la genera solo este script).
param(
    [string]$Origen = (Join-Path $env:USERPROFILE "Downloads\Comfy's Melodies"),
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
    # Tema de la LUNA ZOMBIE (evento de Comfy's Scary Monsters): suena toda esa noche, en bucle sin costura y sin silencios
    "Luna Zombie" = @{ situacion = "zombie_moon"; lufs = -17; prefijo = "zombiemoon"; bucle = 4 }
    # Temas de bioma: "biomes" son ids de bioma o etiquetas (#...). En esos biomas sustituyen a las canciones generales de su situación.
    # "bucle" (segundos): la canción se convierte en un BUCLE sin costura (su final se funde con su principio) y en el juego se repite sin
    # parar mientras sigas en ese bioma, como en Terraria. Un bioma nombrado tal cual (sin #) gana a las etiquetas: el Aspen Glade de
    # Biomes O' Plenty es un bosque por etiqueta, pero suena el desierto
    "Bosque"   = @{ situacion = "day"; lufs = -21; prefijo = "forest"
                    biomes = @("#minecraft:is_forest", "#c:is_forest", "#c:is_tree/coniferous", "#c:is_tree/deciduous",
                               "biomesoplenty:old_growth_woodland", "*forest*", "*woodland*", "*woods*"); bucle = 6 }
    "Pantano"  = @{ situacion = "day"; lufs = -21; prefijo = "swamp";  biomes = @("#c:is_swamp");         bucle = 4 }
    # Desierto: también por NOMBRE (muchos biomas de mods secos no llevan la etiqueta de desierto): oasis, dunas, mesas, baldíos...
    "Desierto" = @{ situacion = "day"; lufs = -21; prefijo = "desert"; bucle = 4
                    biomes = @("#c:is_desert", "#c:is_badlands", "#minecraft:is_badlands", "biomesoplenty:aspen_glade", "*desert*", "*oasis*",
                               "*dune*", "*badlands*", "*mesa*", "*:*sands", "*arid*", "biomesoplenty:wasteland*", "biomesoplenty:dryland",
                               "*sandstone_valley", "*bryce_canyon", "*red_rock_canyon", "*salt_lakes*") }
    # Sabana y parecidos (matorral, estepa, outback, praderas secas). Sin bucle: sus dos canciones se alternan con pausas
    "Sabana"   = @{ situacion = "day"; lufs = -21; prefijo = "savanna"
                    biomes = @("#c:is_savanna", "#minecraft:is_savanna", "*savanna*", "*scrub*", "*steppe*", "*outback", "*dry_bushland",
                               "*dry_tropical_grassland", "terralith:savanna_badlands", "wythers:savanna_badlands") }
}

# Canciones (por TÍTULO = nombre del archivo sin extensión) que el combate, los asaltos y los jefes no pueden cortar: su música
# espera a que terminen. Para las épicas que se estropean si se cortan a mitad
$sinInterrumpir = @("Beyond the Horizon")

# Opciones especiales por canción (por TÍTULO). Mandan sobre las de su carpeta:
# - bucle = 0: suena una vez entera con su final (aunque su carpeta sea de bucles)
# - weight: probabilidad relativa de salir (1 = normal; 0.35 = bastante menos)
# - pauseAfterMin / pauseAfterMax: silencio al azar (segundos) después de ella, en vez del normal
# - invitesRest = $true: canción para descansar (Asha puede sentarse contigo mientras suena)
# - fin (segundos): la canción se CORTA ahí antes de todo lo demás (para quitar un final que se desvanece antes de hacer el bucle)
$especiales = @{
    # Luna Zombie: su final se desvanece desde el segundo 110; se corta en el 108 (45 compases a 100 BPM) y el bucle funde 2 compases
    "Zombie Moon" = @{ fin = 108.0; bucle = 4.8 }
    # Bosque tranquilo y misterioso: de ánimo muy distinto al otro tema de bosque (más intenso), así que sale poco
    # y deja un silencio largo antes de que vuelva a sonar música de bosque
    "Wandering the Ancient Wilds" = @{ bucle = 0; weight = 0.35; pauseAfterMin = 150; pauseAfterMax = 360 }
    # Variación nocturna del tema principal: Asha puede sentarse a tu lado si te quedas quieto escuchándola
    "Tales Beneath the Stars" = @{ invitesRest = $true }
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
        $prefijo = if ($carpetas[$carpeta].prefijo) { $carpetas[$carpeta].prefijo } else { $situacion }
        $id = "${prefijo}_$(ConvertTo-Slug $titulo)"
        if ($sonidos.Contains("music.$id")) { throw "Hay dos canciones con el mismo título en '$carpeta': $titulo" }
        $salida = Join-Path $destino "$id.ogg"

        $bucle = $carpetas[$carpeta].bucle
        $esp = $especiales[$titulo]
        if ($esp -and $esp.ContainsKey('bucle')) { $bucle = $esp.bucle }
        $base = "$recorte,areverse,$recorte,areverse"
        if ($esp -and $esp.ContainsKey('fin')) { $base = "atrim=0:$($esp.fin),asetpts=PTS-STARTPTS,$base" }
        if ($bucle) {
            # BUCLE sin costura: los primeros $bucle segundos se funden (fundido cruzado de potencia constante: no baja el volumen a mitad)
            # con los últimos. El archivo empieza justo después de ese trozo y termina con la mezcla del final con el principio: al volver
            # a empezar, la música sigue donde iba, sin corte
            $grafo = "[0:a]$base,asplit=2[a][b];[a]atrim=0:${bucle},asetpts=PTS-STARTPTS[h];" +
                "[b]atrim=start=${bucle},asetpts=PTS-STARTPTS[c];[c][h]acrossfade=d=${bucle}:c1=qsin:c2=qsin"
        }
        # Pasada 1: medir el volumen real de la canción
        if ($bucle) {
            $medida = & $Ffmpeg -hide_banner -nostats -i $archivo.FullName -filter_complex "$grafo,loudnorm=I=${lufs}:TP=-1.5:LRA=14:print_format=json" -f null - 2>&1 | Out-String
        } else {
            $medida = & $Ffmpeg -hide_banner -nostats -i $archivo.FullName -af "$base,loudnorm=I=${lufs}:TP=-1.5:LRA=14:print_format=json" -f null - 2>&1 | Out-String
        }
        $json = [regex]::Match($medida, '\{[^{}]*"input_i"[^{}]*\}').Value
        if (-not $json) { throw "ffmpeg no pudo medir $($archivo.FullName)" }
        $m = $json | ConvertFrom-Json
        # Pasada 2: aplicar la corrección de forma lineal (sube o baja todo por igual)
        $volumen = "loudnorm=I=${lufs}:TP=-1.5:LRA=14:measured_I=$($m.input_i):measured_TP=$($m.input_tp):measured_LRA=$($m.input_lra):measured_thresh=$($m.input_thresh):offset=$($m.target_offset):linear=true"
        if ($bucle) {
            & $Ffmpeg -y -hide_banner -loglevel error -i $archivo.FullName -filter_complex "$grafo,$volumen[out]" -map "[out]" -ac 2 -ar 44100 -c:a libvorbis -q:a 4 $salida
        } else {
            & $Ffmpeg -y -hide_banner -loglevel error -i $archivo.FullName -af "$base,$volumen,afade=t=in:d=0.05" -ac 2 -ar 44100 -c:a libvorbis -q:a 4 $salida
        }
        if ($LASTEXITCODE -ne 0) { throw "ffmpeg falló con $($archivo.FullName)" }

        $sonidos["music.$id"] = [ordered]@{ sounds = @([ordered]@{ name = "comfysmelodies:music/$id"; stream = $true }) }
        $pista = [ordered]@{ id = $id; sound = "comfysmelodies:music.$id"; title = $titulo; situations = @($situacion) }
        if ($carpetas[$carpeta].biomes) { $pista.biomes = @($carpetas[$carpeta].biomes) }
        if ($bucle) { $pista.loop = $true }
        if ($sinInterrumpir -contains $titulo) { $pista.uninterruptible = $true }
        if ($esp) {
            foreach ($clave in 'weight', 'pauseAfterMin', 'pauseAfterMax', 'invitesRest') {
                if ($esp.ContainsKey($clave)) { $pista[$clave] = $esp[$clave] }
            }
        }
        $pistas.Add($pista)
        "{0,-11} {1}" -f $carpeta, $titulo
    }
}

$utf8 = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllText((Join-Path $Mod "sounds.json"), ($sonidos | ConvertTo-Json -Depth 6), $utf8)
[IO.File]::WriteAllText((Join-Path $Mod "comfysmelodies\tracks.json"), ([ordered]@{ tracks = $pistas } | ConvertTo-Json -Depth 6), $utf8)
"Listo: $($pistas.Count) canciones. Ahora hay que recompilar el mod (gradlew build)."
