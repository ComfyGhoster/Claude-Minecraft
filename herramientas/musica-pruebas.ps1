# Pone Comfy's Melodies en las pruebas (run/mods) de todos los mods, para que suene su musica al abrir cualquiera con runClient.
# Son enlaces al mismo archivo: no ocupan mas disco. Volver a pasarlo despues de compilar Melodies (Gradle crea un archivo nuevo).
$raiz = Split-Path $PSScriptRoot -Parent
$jar = Get-ChildItem "$raiz\comfys-melodies\build\libs\comfysmelodies-*.jar" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $jar) { throw "Falta compilar Comfy's Melodies" }
$puestos = 0
foreach ($mod in Get-ChildItem $raiz -Directory -Filter 'comfys-*') {
    # (Melodies ya se carga a si mismo; Core es una biblioteca, sin juego de pruebas)
    if ($mod.Name -in 'comfys-melodies', 'comfys-core') { continue }
    $mods = "$($mod.FullName)\run\mods"
    New-Item -ItemType Directory -Force $mods | Out-Null
    Get-ChildItem $mods -Filter 'comfysmelodies-*.jar' | Remove-Item
    New-Item -ItemType HardLink -Path "$mods\$($jar.Name)" -Target $jar.FullName | Out-Null
    $puestos++
}
"Comfy's Melodies puesto en las pruebas de $puestos mods"
