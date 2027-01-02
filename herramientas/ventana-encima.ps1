# Pone las ventanas de los juegos de PRUEBA por encima de todas las demas, para poder verlas desde lejos sin tener que hacer clic.
# No les da el teclado (si se esta escribiendo en otra ventana, se sigue escribiendo ahi). Si el usuario esta JUGANDO (una instancia de Modrinth App
# abierta), no: taparian su partida. Lo lanza cada prueba al empezar y se acaba solo, al cerrarse la prueba o tras -Segundos
param([int]$Segundos = 180)
Add-Type @'
using System;
using System.Runtime.InteropServices;
public static class Ventana {
    [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr h, IntPtr encima, int x, int y, int ancho, int alto, uint como);
    [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int como);
    [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr h);
    [DllImport("user32.dll")] public static extern int GetWindowLong(IntPtr h, int cual);
}
'@
$hasta = (Get-Date).AddSeconds($Segundos)
$vista = $false
while ((Get-Date) -lt $hasta) {
    $java = @(Get-Process java, javaw -ErrorAction SilentlyContinue)
    $jugando = @($java | Where-Object { $_.Path -match 'ModrinthApp' }).Count -gt 0
    $pruebas = @($java | Where-Object { $_.Path -notmatch 'ModrinthApp' -and $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -match '^Minecraft' })
    foreach ($p in $pruebas) {
        $h = $p.MainWindowHandle
        $encima = ([Ventana]::GetWindowLong($h, -20) -band 8) -ne 0
        if ([Ventana]::IsIconic($h) -and -not $jugando) { [Ventana]::ShowWindow($h, 4) | Out-Null }
        # (-1 = encima de todas; -2 = normal. 0x53 = sin moverla, sin cambiarle el tamano, sin darle el teclado y visible)
        if ($encima -eq $jugando) { [Ventana]::SetWindowPos($h, [IntPtr]$(if ($jugando) { -2 } else { -1 }), 0, 0, 0, 0, 0x53) | Out-Null }
        $vista = $true
    }
    if ($vista -and $pruebas.Count -eq 0) { break }
    Start-Sleep -Milliseconds 700
}
