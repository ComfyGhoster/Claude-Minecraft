# Convierte las frases de presentación de las razas (mp3 de ElevenLabs) a .ogg mono para Minecraft:
# recorta el silencio del principio y del final, normaliza el volumen y las deja en assets/comfystales/sounds/voice/.
# Si no hay ffmpeg en el PATH, descarga una copia portátil en la carpeta temporal (solo se usa para esto).
#
# Uso (en PowerShell, desde la carpeta comfys-tales):   .\herramientas\convertir-voces.ps1
param(
    [string]$Origen = "$env:USERPROFILE\Downloads\Comfy's Tales",
    [string]$Destino = "$PSScriptRoot\..\src\main\resources\assets\comfystales\sounds\voice"
)

$ErrorActionPreference = "Stop"

$ffmpeg = (Get-Command ffmpeg -ErrorAction SilentlyContinue).Source
if (-not $ffmpeg) {
    $dir = Join-Path $env:TEMP "comfys-ffmpeg"
    $found = Get-ChildItem $dir -Recurse -Filter ffmpeg.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $found) {
        New-Item -ItemType Directory -Force $dir | Out-Null
        $zip = Join-Path $dir "ffmpeg.zip"
        Write-Host "Descargando ffmpeg portátil (una sola vez)..."
        Invoke-WebRequest "https://www.gyan.dev/ffmpeg/builds/ffmpeg-release-essentials.zip" -OutFile $zip
        Expand-Archive $zip -DestinationPath $dir -Force
        $found = Get-ChildItem $dir -Recurse -Filter ffmpeg.exe | Select-Object -First 1
    }
    $ffmpeg = $found.FullName
}

New-Item -ItemType Directory -Force $Destino | Out-Null

# nombre de salida -> archivo de origen
$voces = @{
    "select_human" = "$Origen\Humano\Select Humano\Every journey starts with a single step..mp3"
    "select_elf"   = "$Origen\Elfo\Select Elfo\The trees remember. Do you.mp3"
}

foreach ($nombre in $voces.Keys) {
    $entrada = $voces[$nombre]
    $salida = Join-Path $Destino "$nombre.ogg"
    $filtro = "silenceremove=start_periods=1:start_threshold=-45dB,areverse,silenceremove=start_periods=1:start_threshold=-45dB,areverse,loudnorm=I=-18:TP=-2"
    & $ffmpeg -y -loglevel error -i $entrada -af $filtro -ac 1 -ar 44100 -c:a libvorbis -q:a 5 $salida
    Write-Host "OK: $salida"
}
