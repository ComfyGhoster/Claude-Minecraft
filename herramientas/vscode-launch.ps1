# Crea .vscode\launch.json en la carpeta PRINCIPAL con un "Client · <mod>" por cada mod Comfy's.
# Por qué: VS Code solo lee el launch.json de la carpeta abierta, y ModDevGradle lo genera dentro de cada mod
# (comfys-x\.vscode\launch.json), así que abriendo "Claude Minecraft" no aparecía ningún "Client".
# Con la configuración de usuario de VS Code (JBR + hotCodeReplace) estos "Client" hacen HOTSWAP: guardas y se aplica.
# Volver a ejecutarlo si se añade un mod nuevo:   .\herramientas\vscode-launch.ps1
# Un mod sale en la lista cuando tiene build\moddev\clientRunVmArgs.txt (se crea al compilarlo o importarlo una vez).
$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$configs = @()
$orden = 0
foreach ($d in Get-ChildItem $raiz -Directory -Filter 'comfys-*' | Sort-Object Name) {
    if (-not (Test-Path "$($d.FullName)\build\moddev\clientRunVmArgs.txt")) { Write-Host "Sin preparar (compílalo una vez): $($d.Name)"; continue }
    $linea = Select-String -Path "$($d.FullName)\gradle.properties" -Pattern '^\s*mod_id\s*=' | Select-Object -First 1
    if (-not $linea) { Write-Host "Sin mod_id: $($d.Name)"; continue }
    $modId = ($linea.Line -split '=', 2)[1].Trim()
    $w = '${workspaceFolder}\' + $d.Name
    $bonito = ($d.Name -replace '^comfys-', '') -split '-' | ForEach-Object { $_.Substring(0, 1).ToUpper() + $_.Substring(1) }
    $configs += [ordered]@{
        type               = 'java'
        request            = 'launch'
        name               = "Client · " + ($bonito -join ' ')
        presentation       = [ordered]@{ group = "Mods Comfy's"; order = $orden++ }
        projectName        = $d.Name
        mainClass          = 'net.neoforged.devlaunch.Main'
        args               = @("@$w\build\moddev\clientRunProgramArgs.txt")
        vmArgs             = @("@$w\build\moddev\clientRunVmArgs.txt", "-Dfml.modFolders=$modId%%$w\bin\main")
        cwd                = "$w\run"
        env                = @{}
        console            = 'internalConsole'
        shortenCommandLine = 'none'
    }
}
$json = [ordered]@{ version = '0.2.0'; configurations = $configs } | ConvertTo-Json -Depth 6
New-Item -ItemType Directory -Force "$raiz\.vscode" | Out-Null
[IO.File]::WriteAllText("$raiz\.vscode\launch.json", $json, [Text.UTF8Encoding]::new($false))
Write-Host "Listo: $($configs.Count) configuraciones 'Client' en .vscode\launch.json"
