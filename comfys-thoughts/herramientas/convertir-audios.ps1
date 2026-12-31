# Convierte los MP3 de ElevenLabs (una carpeta por situación) en los .ogg que usa el mod.
# Uso:  pwsh herramientas\convertir-audios.ps1
# Qué hace con cada archivo: mono, quita silencios del principio y del final, iguala el volumen
# (-20 LUFS, todas las frases suenan igual de fuerte) y añade un fundido mínimo para evitar "clics".
#
# IMPORTANTE: cada archivo se identifica por su NOMBRE (un fragmento de la frase que dice), no por su número.
# La tabla de abajo dice qué frase es cada nombre. El número que sale es el de la frase en en_us.json
# (comfysthoughts.thought.<id>.<n>), así el audio y el subtítulo siempre coinciden.
param(
    [string]$Origen = (Join-Path $env:USERPROFILE "Downloads\Comfy's Thoughts"),
    [string]$Destino = (Join-Path $PSScriptRoot "..\src\main\resources\assets\comfysthoughts\sounds\thought"),
    # Ruta de ffmpeg.exe (versión portátil de https://www.gyan.dev/ffmpeg/builds/). Si ffmpeg está en el PATH no hace falta
    [string]$Ffmpeg = "ffmpeg"
)

# Carpeta de ElevenLabs -> id de la situación, y nombre de archivo (sin .mp3) -> nº de frase en en_us.json
$mapa = [ordered]@{
    "Entrar al mundo" = @{ id = "join_world"; frases = @{
        "Another day" = 1; "Build something nice" = 2; "Good to be back" = 3; "Here we go again" = 4
        "Be nice to me today" = 5; "We're good to go" = 6; "Break first time" = 7; "I have a plan" = 8 } }
    "Noche" = @{ id = "night"; frases = @{
        "Suns going down" = 1; "It's getting dark" = 2; "Night already" = 3 } }
    "Amanecer" = @{ id = "dawn"; frases = @{
        "Sunrise, we made it" = 1; "Finally some light" = 2; "Another night survived" = 3 } }
    "Baja vida" = @{ id = "low_health"; frases = @{
        "I need to get out of here" = 1; "That's bad" = 2; "don't die, don't die" = 3; "I can't take another hit" = 4 } }
    "Hambriento" = @{ id = "hungry"; frases = @{
        "I need to eat something" = 1; "I'm Starving" = 2; "More bread" = 3 } }
    "Caída" = @{ id = "fall_survived"; frases = @{
        "I really" = 1; "Gravity is real" = 2 } }
    "Caída Crítica" = @{ id = "fall_critical"; frases = @{        # caída muy alta y poca vida
        "That was stupid" = 1 } }
    "Creeper" = @{ id = "creeper"; frases = @{
        "What's that a hiss" = 1; "Right behind me" = 2; "Back away" = 3 } }
    "Cueva profunda" = @{ id = "deep_cave"; frases = @{
        "So deep down here" = 1; "Down here" = 2; "Deepslate" = 3 } }
    "Oscuridad" = @{ id = "dark"; frases = @{
        "I can't see a thing" = 1; "It's too dark" = 2; "I need light" = 3 } }
    "Nether" = @{ id = "nether"; frases = @{
        "This is the nether" = 1; "It's hot" = 2; "Close to the portal" = 3 } }
    "End" = @{ id = "end"; frases = @{
        "The end it's so empty" = 1; "So quiet here" = 2; "No turning back now" = 3 } }
    "Lluvia" = @{ id = "rain"; frases = @{
        "Kinda like it" = 1; "It's raining" = 2; "Peaceful" = 3 } }
    "Diamante" = @{ id = "diamond"; frases = @{
        "Finally, some good luck" = 1; "It's that diamond" = 2; "Mine now" = 3 } }
    "Respawn" = @{ id = "respawn"; frases = @{
        "Try again" = 1; "I'm totally fine" = 2; "Where are my things" = 3 } }
    "Inventario lleno" = @{ id = "inventory_full"; frases = @{
        "Pockets full" = 1; "Drop Stuff" = 2; "To much jonk" = 3 } }
    "Herramienta rota" = @{ id = "tool_low"; frases = @{          # poca durabilidad (a punto de romperse)
        "It's about to break" = 1; "No much longer" = 2; "Repair" = 3 } }
    "Herramienta destruida" = @{ id = "tool_broken"; frases = @{  # se ha roto del todo
        "Damn" = 1; "Come on" = 2; "Not now" = 3; "Really" = 4; "Seriously" = 5; "You must be joking" = 6 } }
    "Oscuridad respuestas" = @{ id = "dark_relief"; frases = @{   # cuarta pared: respuesta a poner una luz tras "dark"
        "Thats what i'm talkin about" = 1; "You got it" = 2; "Oh, thanks" = 3; "Much better" = 4; "There we go" = 5 } }
    "Combate" = @{ id = "combat"; frases = @{                     # grito al golpear a un ser vivo
        "Take this" = 1; "Eat this" = 2; "Back off" = 3; "Come at me" = 4
        "Get some" = 5; "Not today" = 6; "Stay back" = 7; "Try me" = 8 } }
    "Matar enemigo" = @{ id = "kill"; frases = @{                 # al matar a un enemigo
        "And stay down" = 1; "That's that" = 2; "Next" = 3 } }
}

if (-not (Test-Path -LiteralPath $Ffmpeg) -and -not (Get-Command $Ffmpeg -ErrorAction SilentlyContinue)) {
    throw "No encuentro ffmpeg ('$Ffmpeg'). Pasa la ruta con -Ffmpeg <ruta\ffmpeg.exe>"
}
New-Item -ItemType Directory -Force $Destino | Out-Null

# Recorta silencio al principio, da la vuelta al audio, recorta el del final y lo vuelve a girar
$recorte = "silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.04"
$filtro = "$recorte,areverse,$recorte,areverse,loudnorm=I=-20:TP=-1.5:LRA=11,afade=t=in:d=0.01"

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
    }
    # Comprobación: tienen que estar todas las frases de la tabla, ni una más ni una menos
    $faltan = $frases.Values | Where-Object { $_ -notin $hechos }
    if ($faltan -or $hechos.Count -ne $frases.Count) { throw "En '$carpeta' faltan frases de la tabla: $($faltan -join ',')" }
    "{0,-16} {1} archivos" -f $id, $hechos.Count
}
