# Funciones de ayuda para la API de Modrinth.
# Uso: . .\herramientas\modrinth.ps1   (el punto inicial carga las funciones en la terminal)

$ModrinthApi = "https://api.modrinth.com/v2"
$ModrinthHeaders = @{ "User-Agent" = "xyeig/claude-minecraft (personal project)" }
if ($env:MODRINTH_TOKEN) { $ModrinthHeaders["Authorization"] = $env:MODRINTH_TOKEN }

# Busca mods por texto. Ejemplo: Buscar-Mod "minimapa"
function Buscar-Mod([string]$Texto, [int]$Limite = 10) {
    $q = [uri]::EscapeDataString($Texto)
    $r = Invoke-RestMethod "$ModrinthApi/search?query=$q&limit=$Limite&facets=[[%22project_type:mod%22]]" -Headers $ModrinthHeaders
    $r.hits | Select-Object title, slug, author, downloads, @{n = "loaders"; e = { $_.categories -join ", " } }
}

# Muestra la información de un mod. Ejemplo: Info-Mod "sodium"
function Info-Mod([string]$Slug) {
    $p = Invoke-RestMethod "$ModrinthApi/project/$Slug" -Headers $ModrinthHeaders
    $p | Select-Object title, description, downloads, loaders, @{n = "versiones_mc"; e = { ($_.game_versions | Select-Object -Last 5) -join ", " } }
}

# Lista las versiones de un mod. Ejemplo: Versiones-Mod "sodium"
function Versiones-Mod([string]$Slug, [int]$Limite = 10) {
    Invoke-RestMethod "$ModrinthApi/project/$Slug/version" -Headers $ModrinthHeaders |
        Select-Object -First $Limite name, version_number, @{n = "mc"; e = { $_.game_versions -join ", " } }, @{n = "loaders"; e = { $_.loaders -join ", " } }
}
