# Convierte los MP3 de ElevenLabs (una carpeta por tipo de frase) en los .ogg que usa el mod, y mide su duración.
# Uso:  pwsh herramientas\convertir-audios.ps1 -Ffmpeg <ruta\ffmpeg.exe>
# Qué hace con cada archivo: mono, quita silencios del principio y del final, iguala el volumen
# (-20 LUFS, todas las frases suenan igual de fuerte) y añade un fundido mínimo para evitar "clics".
# Además escribe src\main\resources\assets\comfyscompanions\durations.json con lo que dura cada audio
# (el subtítulo se queda en pantalla justo ese tiempo).
#
# IMPORTANTE: cada archivo se identifica por su NOMBRE (un fragmento de la frase que dice), no por su número.
# La tabla de abajo dice qué frase es cada nombre. El número que sale es el de la frase en en_us.json
# (comfyscompanions.voice.<id>.<n>), así el audio y el subtítulo siempre coinciden.
param(
    [string]$Origen = "C:\Users\xyeig\Downloads\Comfy's Companions",
    [string]$Destino = (Join-Path $PSScriptRoot "..\src\main\resources\assets\comfyscompanions\sounds\voice"),
    [string]$Duraciones = (Join-Path $PSScriptRoot "..\src\main\resources\assets\comfyscompanions\durations.json"),
    # Ruta de ffmpeg.exe (versión portátil de https://www.gyan.dev/ffmpeg/builds/). ffprobe.exe debe estar en la misma carpeta
    [string]$Ffmpeg = "ffmpeg"
)

# Carpeta de ElevenLabs -> id de la voz, y nombre de archivo (sin .mp3) -> nº de frase en en_us.json
$mapa = [ordered]@{
    "Come on" = @{ id = "come_on"; frases = @{
        "Come on" = 1; "Come on, over here" = 2; "Come on, let's go" = 3; "Hey, Come on" = 4; "Come on, this way" = 5 } }
    "Come on urgente" = @{ id = "come_on_urgent"; frases = @{
        "Come on, come on, hurry" = 1; "Over here, quick, come on" = 2; "I need you here, now" = 3
        "Come on, come on" = 4; "Get over here, now" = 5 } }
    "Go away" = @{ id = "go_away"; frases = @{
        "Go away" = 1; "Go away get out of here" = 2; "Go on go away" = 3; "Go away now" = 4; "Go away 2" = 5 } }
    "Go away urgente" = @{ id = "go_away_urgent"; frases = @{
        "Go, go, go" = 1; "RUUUN" = 2; "Get out of here, now" = 3; "Go, get away from here" = 4; "Move, move, go" = 5 } }
}

if (-not (Test-Path -LiteralPath $Ffmpeg) -and -not (Get-Command $Ffmpeg -ErrorAction SilentlyContinue)) {
    throw "No encuentro ffmpeg ('$Ffmpeg'). Pasa la ruta con -Ffmpeg <ruta\ffmpeg.exe>"
}
$ffprobe = if (Test-Path -LiteralPath $Ffmpeg) { Join-Path (Split-Path $Ffmpeg) "ffprobe.exe" } else { "ffprobe" }
New-Item -ItemType Directory -Force $Destino | Out-Null

# Recorta silencio al principio, da la vuelta al audio, recorta el del final y lo vuelve a girar
$recorte = "silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.04"
$filtro = "$recorte,areverse,$recorte,areverse,loudnorm=I=-20:TP=-1.5:LRA=11,afade=t=in:d=0.01"

$tiempos = [ordered]@{}
foreach ($carpeta in $mapa.Keys) {
    $id = $mapa[$carpeta].id
    $frases = $mapa[$carpeta].frases
    $archivos = Get-ChildItem -LiteralPath (Join-Path $Origen $carpeta) -File -Filter *.mp3
    $hechos = @()
    foreach ($archivo in $archivos) {
        if (-not $frases.ContainsKey($archivo.BaseName)) {
            throw "No sé qué frase es '$($archivo.BaseName)' en '$carpeta'. Añádela a la tabla del script."
        }
        $n = $frases[$archivo.BaseName]
        $hechos += $n
        $salida = Join-Path $Destino "${id}_$n.ogg"
        & $Ffmpeg -y -loglevel error -i $archivo.FullName -af $filtro -ac 1 -ar 44100 -c:a libvorbis -q:a 5 $salida
        if ($LASTEXITCODE -ne 0) { throw "ffmpeg falló con $($archivo.FullName)" }
        $segundos = (& $ffprobe -v error -show_entries format=duration -of csv=p=0 $salida | Select-Object -First 1)
        $tiempos["${id}.$n"] = [math]::Round([double]::Parse($segundos.Trim(), [Globalization.CultureInfo]::InvariantCulture), 3)
    }
    # Comprobación: tienen que estar todas las frases de la tabla, ni una más ni una menos
    $faltan = $frases.Values | Where-Object { $_ -notin $hechos }
    if ($faltan -or $hechos.Count -ne $frases.Count) { throw "En '$carpeta' faltan frases de la tabla: $($faltan -join ',')" }
    "{0,-16} {1} archivos" -f $id, $hechos.Count
}

$json = ($tiempos | ConvertTo-Json) -replace "`r`n", "`n"
[IO.File]::WriteAllText((Resolve-Path (Split-Path $Duraciones)).Path + "\" + (Split-Path $Duraciones -Leaf), $json, (New-Object Text.UTF8Encoding($false)))
"durations.json: $($tiempos.Count) entradas"
