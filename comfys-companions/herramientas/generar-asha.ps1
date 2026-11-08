# Prepara TODO lo de las voces de Asha a partir de herramientas\asha-frases.json y de los mp3 de ElevenLabs:
#   - convierte los mp3 a .ogg (mono, -20 LUFS, sin silencios) en assets\...\sounds\asha\<id>_<n>.ogg
#   - mide lo que dura cada audio -> durations.json (claves "asha.<id>.<n>")
#   - escribe sounds.json (los eventos de sonido de Asha)
#   - escribe AshaLine.java (el enum con todas las frases)
#   - escribe las frases (subtítulos) de en_us y de todos los es_* (los demás idiomas conservan lo que ya tenían y, lo que
#     no esté traducido, sale en inglés hasta que se traduzca)
#
# Cada mp3 se identifica por su NOMBRE (un fragmento de lo que dice): se empareja con la frase más parecida de su carpeta.
# El script imprime qué frase ha entendido para cada archivo, para poder revisarlo. Si algo no cuadra se detiene.
#
# Uso:  pwsh herramientas\generar-asha.ps1 -Ffmpeg <ruta\ffmpeg.exe>
#       pwsh herramientas\generar-asha.ps1 -SoloTexto      (sin audio: solo frases e idiomas, no necesita ffmpeg)
param(
    [string]$Origen = "C:\Users\xyeig\Downloads\Comfy's Companions\Asha",
    [string]$Ffmpeg = "ffmpeg",
    [switch]$SoloTexto
)

$ErrorActionPreference = "Stop"
$raiz = Join-Path $PSScriptRoot ".."
$assets = Join-Path $raiz "src\main\resources\assets\comfyscompanions"
$java = Join-Path $raiz "src\main\java\com\comfyghoster\comfyscompanions\AshaLine.java"
$utf8 = New-Object Text.UTF8Encoding($false)
$datos = Get-Content -LiteralPath (Join-Path $PSScriptRoot "asha-frases.json") -Raw -Encoding UTF8 | ConvertFrom-Json
$lineas = @($datos.lineas)

function Normalizar([string]$texto) {
    $t = $texto.ToLowerInvariant() -replace "['’]", ""
    return @(($t -replace "[^a-z0-9]+", " ").Trim().Split(" ", [StringSplitOptions]::RemoveEmptyEntries))
}

# ---------------------------------------------------------------- audio
$duraciones = [ordered]@{}
if (-not $SoloTexto) {
    if (-not (Test-Path -LiteralPath $Ffmpeg) -and -not (Get-Command $Ffmpeg -ErrorAction SilentlyContinue)) {
        throw "No encuentro ffmpeg ('$Ffmpeg'). Pasa la ruta con -Ffmpeg <ruta\ffmpeg.exe> (o usa -SoloTexto)"
    }
    $ffprobe = if (Test-Path -LiteralPath $Ffmpeg) { Join-Path (Split-Path $Ffmpeg) "ffprobe.exe" } else { "ffprobe" }
    $destino = Join-Path $assets "sounds\asha"
    if (Test-Path $destino) { Remove-Item $destino -Recurse -Force }
    New-Item -ItemType Directory -Force $destino | Out-Null
    $recorte = "silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.04"
    $filtro = "$recorte,areverse,$recorte,areverse,loudnorm=I=-20:TP=-1.5:LRA=11,afade=t=in:d=0.01"

    # Las líneas que comparten carpeta (p. ej. is_that_you y found_thanks en "Encontrada") se emparejan juntas
    $grupos = $lineas | Group-Object carpeta
    foreach ($grupo in $grupos) {
        $dir = Join-Path $Origen $grupo.Name
        if (-not (Test-Path -LiteralPath $dir)) { "SIN CARPETA  {0}" -f $grupo.Name; continue }
        $archivos = @(Get-ChildItem -LiteralPath $dir -File -Filter *.mp3)
        if ($archivos.Count -eq 0) { "SIN AUDIOS   {0}" -f $grupo.Name; continue }
        # Todas las frases candidatas del grupo
        $candidatas = @()
        foreach ($linea in $grupo.Group) {
            for ($i = 0; $i -lt $linea.frases.Count; $i++) {
                $candidatas += [pscustomobject]@{ Id = $linea.id; N = $i + 1; Texto = $linea.frases[$i].en; Tokens = (Normalizar $linea.frases[$i].en) }
            }
        }
        $pares = @()
        foreach ($archivo in $archivos) {
            $ft = Normalizar $archivo.BaseName
            foreach ($c in $candidatas) {
                $comunes = @($ft | Where-Object { $c.Tokens -contains $_ }).Count
                $puntos = $comunes / [math]::Max(1, $ft.Count) - 0.01 * [math]::Abs($c.Tokens.Count - $ft.Count)
                $pares += [pscustomobject]@{ Archivo = $archivo; C = $c; Puntos = $puntos }
            }
        }
        $usadosArchivo = @{}; $usadosFrase = @{}
        foreach ($par in ($pares | Sort-Object Puntos -Descending)) {
            $kf = $par.Archivo.FullName; $kc = "$($par.C.Id).$($par.C.N)"
            if ($usadosArchivo.ContainsKey($kf) -or $usadosFrase.ContainsKey($kc)) { continue }
            if ($par.Puntos -lt 0.3) { throw "Emparejamiento dudoso: '$($par.Archivo.BaseName)' con '$($par.C.Texto)' ($($par.Puntos))" }
            $usadosArchivo[$kf] = $true; $usadosFrase[$kc] = $true
            $salida = Join-Path $destino ("{0}_{1}.ogg" -f $par.C.Id, $par.C.N)
            & $Ffmpeg -y -loglevel error -i $par.Archivo.FullName -af $filtro -ac 1 -ar 44100 -c:a libvorbis -q:a 5 $salida
            if ($LASTEXITCODE -ne 0) { throw "ffmpeg falló con $($par.Archivo.FullName)" }
            $seg = (& $ffprobe -v error -show_entries format=duration -of csv=p=0 $salida | Select-Object -First 1)
            $duraciones["asha.$kc"] = [math]::Round([double]::Parse($seg.Trim(), [Globalization.CultureInfo]::InvariantCulture), 3)
            "{0,-22} {1,-12} <- {2}" -f $grupo.Name, $kc, $par.Archivo.BaseName
        }
        if ($usadosArchivo.Count -ne $archivos.Count) { throw "En '$($grupo.Name)' hay archivos sin frase" }
    }
    # Qué frases (no pendientes) se han quedado sin audio
    foreach ($linea in $lineas) {
        for ($i = 1; $i -le $linea.frases.Count; $i++) {
            if (-not $duraciones.Contains("asha.$($linea.id).$i")) {
                "FALTA AUDIO  {0}.{1}{2}" -f $linea.id, $i, $(if ($linea.pendiente) { " (pendiente, normal)" } else { "  <-- revisa" })
            }
        }
    }

    # durations.json: se conservan las del jugador (voice) y se sustituyen las de Asha
    $archivoDur = Join-Path $assets "durations.json"
    $todas = [ordered]@{}
    $existentes = Get-Content -LiteralPath $archivoDur -Raw -Encoding UTF8 | ConvertFrom-Json
    foreach ($p in $existentes.PSObject.Properties) { if (-not $p.Name.StartsWith("asha.")) { $todas[$p.Name] = $p.Value } }
    foreach ($k in $duraciones.Keys) { $todas[$k] = $duraciones[$k] }
    [IO.File]::WriteAllText($archivoDur, (($todas | ConvertTo-Json) -replace "`r`n", "`n"), $utf8)
    "durations.json: {0} entradas ({1} de Asha)" -f $todas.Count, $duraciones.Count

    # sounds.json: los eventos del jugador (voice.*) tal cual, y los de Asha que tienen audio
    $archivoSon = Join-Path $assets "sounds.json"
    $entradas = New-Object System.Collections.Generic.List[string]
    foreach ($l in (Get-Content -LiteralPath $archivoSon -Encoding UTF8)) {
        if ($l -match '^\s*"voice\.') { $entradas.Add($l.TrimEnd().TrimEnd(",").Trim()) }
    }
    foreach ($k in $duraciones.Keys) {
        $nombre = $k.Substring(5)                       # "<id>.<n>"
        $archivoOgg = $nombre.Substring(0, $nombre.LastIndexOf(".")) + "_" + $nombre.Substring($nombre.LastIndexOf(".") + 1)
        $entradas.Add(('"asha.{0}": {{ "sounds": [ "comfyscompanions:asha/{1}" ] }}' -f $nombre, $archivoOgg))
    }
    [IO.File]::WriteAllText($archivoSon, ("{`n" + (($entradas | ForEach-Object { "  $_" }) -join ",`n") + "`n}`n"), $utf8)
    "sounds.json: {0} eventos" -f $entradas.Count
}

# ---------------------------------------------------------------- AshaLine.java
$sb = New-Object Text.StringBuilder
[void]$sb.AppendLine("package com.comfyghoster.comfyscompanions;")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("// AUTOGENERADO por herramientas\generar-asha.ps1 a partir de herramientas\asha-frases.json: no se edita a mano.")
[void]$sb.AppendLine("// Las frases que dice Asha. Cada variante tiene su subtítulo (comfyscompanions.asha.<id>.<n>) y su audio (sonido asha.<id>.<n>,")
[void]$sb.AppendLine("// si existe). 'overlap' = puede sonar a la vez que otras voces; si no, espera su turno en la cola (ver CompanionVoice).")
[void]$sb.AppendLine("public enum AshaLine {")
for ($i = 0; $i -lt $lineas.Count; $i++) {
    $l = $lineas[$i]
    $sep = if ($i -eq $lineas.Count - 1) { ";" } else { "," }
    $overlap = if ($l.overlap) { "true" } else { "false" }
    $ambiente = if ($l.ambiente) { "true" } else { "false" }
    $coment = if ($l.nota) { "  // $($l.nota)" } else { "" }
    [void]$sb.AppendLine(('    {0}("{1}", {2}, {3}, {4}){5}{6}' -f $l.id.ToUpperInvariant(), $l.id, $l.frases.Count, $overlap, $ambiente, $sep, $coment))
}
[void]$sb.AppendLine("")
[void]$sb.AppendLine("    private final String id;")
[void]$sb.AppendLine("    private final int variants;")
[void]$sb.AppendLine("    private final boolean overlap;")
[void]$sb.AppendLine("    private final boolean ambient;")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("    AshaLine(String id, int variants, boolean overlap, boolean ambient) {")
[void]$sb.AppendLine("        this.id = id;")
[void]$sb.AppendLine("        this.variants = variants;")
[void]$sb.AppendLine("        this.overlap = overlap;")
[void]$sb.AppendLine("        this.ambient = ambient;")
[void]$sb.AppendLine("    }")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("    public String id() {")
[void]$sb.AppendLine("        return id;")
[void]$sb.AppendLine("    }")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("    public int variants() {")
[void]$sb.AppendLine("        return variants;")
[void]$sb.AppendLine("    }")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("    // true = puede sonar a la vez que otras voces (gritos de dolor, avisos urgentes...)")
[void]$sb.AppendLine("    public boolean overlap() {")
[void]$sb.AppendLine("        return overlap;")
[void]$sb.AppendLine("    }")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("    // true = charla de relleno: si ya suena otra voz, se descarta en vez de esperar en la cola")
[void]$sb.AppendLine("    public boolean ambient() {")
[void]$sb.AppendLine("        return ambient;")
[void]$sb.AppendLine("    }")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("    // Clave de idioma del subtítulo de la variante número ""variant"" (empezando en 1)")
[void]$sb.AppendLine("    public String subtitleKey(int variant) {")
[void]$sb.AppendLine("        return ""comfyscompanions.asha."" + id + ""."" + variant;")
[void]$sb.AppendLine("    }")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("    // Nombre del evento de sonido de la variante número ""variant"" (empezando en 1)")
[void]$sb.AppendLine("    public String soundName(int variant) {")
[void]$sb.AppendLine("        return ""asha."" + id + ""."" + variant;")
[void]$sb.AppendLine("    }")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("    // Clave de esa variante en durations.json")
[void]$sb.AppendLine("    public String durationKey(int variant) {")
[void]$sb.AppendLine("        return ""asha."" + id + ""."" + variant;")
[void]$sb.AppendLine("    }")
[void]$sb.AppendLine("}")
[IO.File]::WriteAllText($java, $sb.ToString().Replace("`r`n", "`n"), $utf8)
"AshaLine.java: {0} frases" -f $lineas.Count

# ---------------------------------------------------------------- idiomas
function Escapar([string]$s) { return $s.Replace("\", "\\").Replace('"', '\"') }
function BloqueIdioma([string]$campo) {
    $filas = New-Object System.Collections.Generic.List[string]
    foreach ($l in $lineas) {
        for ($i = 0; $i -lt $l.frases.Count; $i++) {
            $filas.Add(('  "comfyscompanions.asha.{0}.{1}": "{2}",' -f $l.id, ($i + 1), (Escapar $l.frases[$i].$campo)))
        }
    }
    return $filas
}
function EscribirIdioma([string]$nombre, [string]$campo) {
    $ruta = Join-Path $assets "lang\$nombre.json"
    if (-not (Test-Path $ruta)) { "(no existe $nombre.json)"; return }
    $texto = [IO.File]::ReadAllText($ruta, $utf8)
    $nl = if ($texto.Contains("`r`n")) { "`r`n" } else { "`n" }
    $filas = New-Object System.Collections.Generic.List[string]
    $filas.AddRange([string[]]($texto -split [regex]::Escape($nl)))
    $primera = -1
    for ($i = 0; $i -lt $filas.Count; $i++) {
        if ($filas[$i].TrimStart().StartsWith('"comfyscompanions.asha.')) { if ($primera -lt 0) { $primera = $i } }
    }
    if ($primera -lt 0) { throw "$nombre.json no tiene frases de Asha donde insertar" }
    $filas.RemoveAll([Predicate[string]]{ param($f) $f.TrimStart().StartsWith('"comfyscompanions.asha.') }) | Out-Null
    $filas.InsertRange($primera, [string[]](BloqueIdioma $campo))
    [IO.File]::WriteAllText($ruta, ($filas -join $nl), $utf8)
    # Comprobación: tiene que seguir siendo un JSON válido
    $null = Get-Content -LiteralPath $ruta -Raw -Encoding UTF8 | ConvertFrom-Json
    "{0}.json OK" -f $nombre
}
EscribirIdioma "en_us" "en"
foreach ($n in "es_es", "es_mx", "es_ar", "es_cl", "es_ec", "es_uy", "es_ve") { EscribirIdioma $n "es" }
