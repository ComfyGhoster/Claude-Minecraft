# HOTSWAP: aplica los cambios de código a un Minecraft de pruebas QUE YA ESTÁ ABIERTO, sin cerrarlo.
#
# 1) Abrir el juego con la JetBrains Runtime y el puerto de depuración (desde la carpeta del mod):
#      .\gradlew.bat runClient -I $env:USERPROFILE\herramientas-mcp\hotswap.init.gradle "-Porg.gradle.java.installations.paths=$env:USERPROFILE/jbr-21"
#    (o en VS Code: Ejecutar y depurar → "Client", que ya usa la JBR y aplica los cambios al guardar)
# 2) Cambiar el código y ejecutar:
#      .\herramientas\hotswap.ps1 -Mod comfys-combat              → manda todos los .java cambiados (según git)
#      .\herramientas\hotswap.ps1 -Mod comfys-combat -Archivos client\FxClock.java
#      .\herramientas\hotswap.ps1 -Mod comfys-combat -SoloCompilar  → solo comprueba que compila
#
# Qué SÍ se puede cambiar en caliente: el interior de los métodos, métodos y campos nuevos, clases nuevas.
# Qué NO (hay que reiniciar): mixins, registros (bloques, objetos, entidades, sonidos), @SubscribeEvent nuevos,
# lo que se calcula una sola vez al arrancar (valores static ya inicializados, la config ya leída).
# Texturas, modelos e idiomas: F3+T dentro del juego.
param(
    [Parameter(Mandatory = $true)][string]$Mod,
    [string[]]$Archivos,
    [int]$Puerto = 5005,
    [switch]$SoloCompilar
)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$m = Join-Path $raiz $Mod
$src = Join-Path $m 'src\main\java'
$jbr = Join-Path $env:USERPROFILE 'jbr-21\bin'
if (-not (Test-Path "$jbr\javac.exe")) { throw "No encuentro la JBR en $jbr" }
if (-not (Test-Path "$m\build\moddev\clientLegacyClasspath.txt")) { throw "Falta $Mod\build\moddev: abre el juego una vez con gradlew runClient" }

# Qué archivos mandar: los indicados o los .java cambiados/nuevos según git
if (-not $Archivos) {
    Push-Location $m
    $Archivos = git status --porcelain --untracked-files=all -- src/main/java | ForEach-Object { $_.Substring(3).Trim('"') } |
        Where-Object { $_ -like '*.java' } | ForEach-Object { Join-Path $m $_ }
    Pop-Location
} else {
    # Vale una ruta completa o el final de la ruta (p. ej. "client\FxClock.java")
    $Archivos = foreach ($a in $Archivos) {
        if (Test-Path $a) { (Resolve-Path $a).Path; continue }
        $fin = $a -replace '/', '\'
        $hallado = Get-ChildItem $src -Recurse -Filter (Split-Path $fin -Leaf) | Where-Object { $_.FullName.EndsWith($fin) } | Select-Object -First 1
        if ($hallado) { $hallado.FullName } else { Write-Host "No encuentro $a en $src" }
    }
}
if (-not $Archivos) { Write-Host "No hay archivos .java cambiados en $Mod."; exit 0 }
Write-Host "Archivos:"; $Archivos | ForEach-Object { Write-Host "  $_" }

# Classpath igual que el del juego (Minecraft + NeoForge + librerías + las clases del mod)
$clases = Join-Path $m 'build\classes\java\main'
$cp = @($clases) + (Get-Content "$m\build\moddev\clientLegacyClasspath.txt") + (Get-ChildItem "$m\build\moddev\artifacts" -Filter *.jar).FullName
$vm = Get-Content "$m\build\moddev\clientRunVmArgs.txt"
$i = [array]::IndexOf($vm, '-p'); if ($i -ge 0) { $cp += ($vm[$i + 1] -replace '\\\\', '\') -split ';' }
$cpTxt = ($cp | Where-Object { $_ }) -join ';'

$out = Join-Path $env:TEMP "comfys-hotswap\$Mod"
if (Test-Path $out) { Remove-Item $out -Recurse -Force -Confirm:$false }
New-Item -ItemType Directory -Force $out | Out-Null

# -sourcepath con el código del mod: así ve los métodos nuevos de otras clases; -implicit:none: solo genera las pedidas
& "$jbr\javac.exe" -nowarn -proc:none -encoding UTF-8 --release 21 -parameters -sourcepath $src -implicit:none -cp $cpTxt -d $out @Archivos
if ($LASTEXITCODE -ne 0) { throw "No compila: corrige los errores de arriba (el juego sigue como estaba)." }
$nuevas = Get-ChildItem $out -Recurse -Filter *.class
Write-Host "Compilado: $($nuevas.Count) clase(s)."
if ($SoloCompilar) { exit 0 }

# Copiar también a build\classes (y bin\main si existe, la carpeta de VS Code): las clases NUEVAS se cargan de ahí
foreach ($d in @($clases, (Join-Path $m 'bin\main'))) { if (Test-Path $d) { Copy-Item "$out\*" $d -Recurse -Force } }

# Mandar las clases al juego abierto con jdb (redefine). Las clases que el juego aún no ha usado no se pueden
# redefinir: no pasa nada, se cargarán nuevas desde build\classes cuando hagan falta.
$cmds = foreach ($c in $nuevas) {
    $nombre = $c.FullName.Substring($out.Length + 1) -replace '\.class$', '' -replace '\\', '.'
    "redefine $nombre $($c.FullName -replace '\\','/')"
}
$salida = (($cmds + 'exit') -join "`n") + "`n" | & "$jbr\jdb.exe" -connect "com.sun.jdi.SocketAttach:hostname=127.0.0.1,port=$Puerto" 2>&1 | Out-String
if ($salida -match 'Connection refused|Unable to attach|java.net.ConnectException') { throw "No hay ningún juego escuchando en el puerto $Puerto (¿lo abriste con hotswap.init.gradle?)." }
$fallos = $salida -split "`n" | Where-Object { $_ -match 'Failed|Error|not loaded|No class named|redefine.*not' }
if ($fallos) { Write-Host "Avisos de jdb:"; $fallos | ForEach-Object { Write-Host "  $_" } }
Write-Host "Hotswap hecho: $($nuevas.Count) clase(s) enviadas al juego."
