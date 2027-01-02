# Pone la ventana de cada juego de PRUEBA delante de las demas UNA SOLA VEZ, al aparecer, para poder verla desde lejos sin tener que hacer clic.
# Despues no la toca mas: se puede cambiar de ventana con alt + tab, taparla o minimizarla (antes se quedaba fija encima y se volvia a abrir sola).
# No le da el teclado (si se esta escribiendo en otra ventana, se sigue escribiendo ahi). Si el usuario esta JUGANDO (una instancia de Modrinth App
# abierta), ni eso: taparia su partida. Lo lanza cada prueba al empezar y se acaba solo, al cerrarse la prueba o tras -Segundos
param([int]$Segundos = 180)
Add-Type @'
using System;
using System.Runtime.InteropServices;
public static class Ventana {
    [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr h, IntPtr encima, int x, int y, int ancho, int alto, uint como);
}
'@
$hasta = (Get-Date).AddSeconds($Segundos)
$vistas = @{}
while ((Get-Date) -lt $hasta) {
    $java = @(Get-Process java, javaw -ErrorAction SilentlyContinue)
    $jugando = @($java | Where-Object { $_.Path -match 'ModrinthApp' }).Count -gt 0
    $pruebas = @($java | Where-Object { $_.Path -notmatch 'ModrinthApp' -and $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -match '^Minecraft' })
    foreach ($p in $pruebas) {
        if ($vistas.ContainsKey($p.Id)) { continue }
        $vistas[$p.Id] = $true
        if ($jugando) { continue }
        # (-1 = encima de todas; -2 = normal: la sube delante y enseguida la suelta. 0x53 = sin moverla, sin cambiarle el tamano, sin darle el teclado y visible)
        [Ventana]::SetWindowPos($p.MainWindowHandle, [IntPtr](-1), 0, 0, 0, 0, 0x53) | Out-Null
        [Ventana]::SetWindowPos($p.MainWindowHandle, [IntPtr](-2), 0, 0, 0, 0, 0x53) | Out-Null
    }
    if ($vistas.Count -gt 0 -and $pruebas.Count -eq 0) { break }
    Start-Sleep -Milliseconds 700
}
