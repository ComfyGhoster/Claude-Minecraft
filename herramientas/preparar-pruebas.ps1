# Deja listos los juegos de prueba (carpeta run/) de todos los mods, como le gustan al usuario:
#  1) Comfy's Melodies en run/mods, para que suene su musica. Son enlaces al mismo archivo: no ocupan mas disco
#  2) NUNCA en pantalla completa exclusiva (F11), que interrumpe lo que se este haciendo: una ventana normal que llena la pantalla
#  4) Sin la intro de Comfy's Tales: directas al menu, que es tiempo perdido en cada prueba (-ConIntro la deja, para probar la propia intro)
#  3) Si el usuario esta jugando (una instancia de Modrinth App abierta), SIN VOLUMEN, para no molestarle; si no, con sonido
# Pasarlo justo antes de abrir una prueba: -Mod comfys-camera prepara solo ese (o la ruta de su carpeta).
# Volver a pasarlo entero despues de compilar Melodies (Gradle crea un archivo nuevo) o al crear un mod.
#  5) Comfy's Atmosphere (y Sodium, que lo necesita) en run/mods, para disfrutar de como se ve. Tambien por enlaces
param([string]$Mod, [switch]$ConIntro)
$raiz = Split-Path $PSScriptRoot -Parent
$jar = Get-ChildItem "$raiz\comfys-melodies\build\libs\comfysmelodies-*.jar" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $jar) { throw "Falta compilar Comfy's Melodies" }
$atmosphere = Get-ChildItem "$raiz\comfys-atmosphere\build\libs\comfysatmosphere-*.jar" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $atmosphere) { throw "Falta compilar Comfy's Atmosphere" }
$sodium = Get-ChildItem "$raiz\comfys-atmosphere\run\mods\sodium-neoforge-*.jar" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $sodium) { throw 'Falta Sodium en comfys-atmosphere/run/mods' }
Add-Type -AssemblyName System.Windows.Forms
$hueco = [System.Windows.Forms.Screen]::PrimaryScreen.WorkingArea
# (Windows da las medidas ya escaladas, p. ej. al 125 %; Minecraft las quiere en pixeles de verdad)
$real = (Get-CimInstance Win32_VideoController | Where-Object CurrentHorizontalResolution | Select-Object -First 1).CurrentHorizontalResolution
$escala = $real / [System.Windows.Forms.Screen]::PrimaryScreen.Bounds.Width
# (sin la barra de tareas ni la del titulo de la ventana)
$ventana = [ordered]@{ fullscreen = 'false'; overrideWidth = [int]($hueco.Width * $escala); overrideHeight = [int](($hueco.Height - 32) * $escala) }
# (por el programa, no por la orden: Sodium cambia el texto de la orden de su proceso y ahi no sale Modrinth)
$jugando = @(Get-CimInstance Win32_Process -Filter "Name like 'java%'" | Where-Object { $_.ExecutablePath -match 'ModrinthApp' }).Count -gt 0
# (la escala de interfaz con la que juega el usuario, para ver los menus como el)
$ventana.guiScale = '3'
$ventana.soundCategory_master = if ($jugando) { '0.0' } else { '1.0' }
$carpetas = if ($Mod) { Get-Item $(if (Test-Path $Mod) { $Mod } else { "$raiz\$Mod" }) } else { Get-ChildItem $raiz -Directory -Filter 'comfys-*' }
$puestos = 0
foreach ($carpeta in $carpetas) {
    # (Core es una biblioteca, sin juego de pruebas)
    if ($carpeta.Name -eq 'comfys-core') { continue }
    $run = "$($carpeta.FullName)\run"
    New-Item -ItemType Directory -Force "$run\mods" | Out-Null
    # (Melodies ya se carga a si mismo)
    if ($carpeta.Name -ne 'comfys-melodies') {
        Get-ChildItem "$run\mods" -Filter 'comfysmelodies-*.jar' | Remove-Item
        New-Item -ItemType HardLink -Path "$run\mods\$($jar.Name)" -Target $jar.FullName | Out-Null
    }
    # (Atmosphere ya se carga a si mismo, y su Sodium es el de donde salen los enlaces)
    if ($carpeta.Name -ne 'comfys-atmosphere') {
        Get-ChildItem "$run\mods" -Filter 'comfysatmosphere-*.jar' | Remove-Item
        New-Item -ItemType HardLink -Path "$run\mods\$($atmosphere.Name)" -Target $atmosphere.FullName | Out-Null
        if (-not (Get-ChildItem "$run\mods" -Filter 'sodium-*.jar')) {
            New-Item -ItemType HardLink -Path "$run\mods\$($sodium.Name)" -Target $sodium.FullName | Out-Null
        }
    }
    $opciones = "$run\options.txt"
    $lineas = @(if (Test-Path $opciones) { Get-Content $opciones })
    foreach ($clave in $ventana.Keys) {
        $lineas = @($lineas | Where-Object { $_ -notmatch "^${clave}:" }) + "${clave}:$($ventana[$clave])"
    }
    Set-Content $opciones $lineas
    # (sin la ventana de carga de NeoForge: con el ordenador ocupado, al pasarle la ventana al juego fallaba el arranque)
    $fml = "$run\config\fml.toml"
    if (Test-Path $fml) {
        (Get-Content $fml) -replace '^earlyWindowControl\s*=\s*true', 'earlyWindowControl = false' | Set-Content $fml
    }
    $tales = "$run\config\comfystales-client.toml"
    $intro = "intro = $(if ($ConIntro) { 'true' } else { 'false' })"
    if (Test-Path $tales) {
        (Get-Content $tales) -replace '^\s*intro\s*=.*', $intro | Set-Content $tales
    } else {
        # (lo demas lo rellena el juego al abrirse)
        New-Item -ItemType Directory -Force "$run\config" | Out-Null
        Set-Content $tales $intro
    }
    $puestos++
}
"Listas las pruebas de $puestos mods: ventana de $($ventana.overrideWidth)x$($ventana.overrideHeight), sin F11 y $(if ($jugando) { 'SIN VOLUMEN (el usuario esta jugando)' } else { 'con musica' })"
