# Diseño de la mesa de trabajo entera (lo carga generar-recursos.ps1). Medidas en 16avos de bloque:
# x = ancho (0..64), y = alto (0..42), z = fondo (0 = pared del fondo, 32 = frente).
# Regla: delante (z > 16) no hay bloques por encima de y = 16, así que ahí solo van objetos planos (tapete, regla, lápices...).
# Los objetos altos van en la mitad de atrás (z < 16), donde sí hay bloques en las alturas 1 y 2.

# LA MESA (el tablero está a y = 15) ---------------------------------------------------------------------------------------
B 0 12 0 64 15 32 'wood'                   # tablero
B 1 10.5 1 63 12 31 'dark'                 # canto oscuro bajo el tablero
foreach ($x in 0.5, 30.5, 60.5) {          # seis patas gruesas
    foreach ($z in 0.5, 28.5) { B $x 0 $z ($x + 3) 10.5 ($z + 3) 'dark' }
}
B 3.5 3 3.5 60.5 4.5 28.5 'dark'           # estante de abajo
B 3.5 6.5 0.5 60.5 8.5 2.5 'dark'          # travesaño de atrás
B 0.5 6.5 3.5 2.5 8.5 28.5 'dark'          # travesaños laterales
B 61.5 6.5 3.5 63.5 8.5 28.5 'dark'
foreach ($x in 5, 19, 35, 49) {            # cuatro cajones con pomo
    B $x 7.2 29.8 ($x + 12) 10 31 'wood'
    B ($x + 4.8) 8.2 31 ($x + 7.2) 9.2 32 'brass'
}
# bajo la mesa: un cofre, una caja, un saco, un cubo y un farol
B 6 4.5 9 18 9.3 21 'wood'
B 6 7.2 9 18 7.9 21 'dark'
B 11 6.4 21 13 8 21.4 'brass'
B 22 4.5 10 29 8.5 18 'dark'
B 22 8.5 11 28 9.2 17 'wood'
B 38 4.5 9 46 8.5 17 'red'
B 40 8.5 11 44 9.3 15 'red'
B 50 4.5 13 55 8.5 18 'metal'
B 49.5 8.5 12.5 55.5 9 18.5 'metal'
B 56 4.5 18 59.5 7.5 21.5 'brass'
B 57 7.5 19 58.5 8.7 20.5 'metal'

# EL TABLERO DE HERRAMIENTAS (pared del fondo, de y 15 a 42) -------------------------------------------------------------
B 0 15 0 64 42 2 'pegboard'
B 0 15 0 2.5 42 3.5 'wood'                 # tres postes
B 30.5 15 0 33.5 42 3.5 'wood'
B 61.5 15 0 64 42 3.5 'wood'
B 0 38 0 64 42 3.5 'wood'                  # viga de arriba
B 22 38.8 3.5 42 41.2 4.2 'dark'           # letrero
B 23 39.3 4.2 41 40.7 4.4 'paper'
B 30 39.7 4.4 34 40.3 4.55 'red'
# estante bajo (y 24) y alto (y 31), con sus soportes
B 3 24 2 30.5 25.4 8 'wood'
B 33.5 24 2 61 25.4 8 'wood'
B 3 31 2 30.5 32.4 7 'wood'
B 33.5 31 2 61 32.4 7 'wood'
foreach ($x in 5, 26, 36, 56) { B $x 22.5 2 ($x + 1.5) 24 5 'wood' }
# estante bajo izquierdo: tarros, frasco, libros y un cofrecito
B 4 25.4 3 7.2 29.4 6.2 'teal'
B 4.3 29.4 3.3 6.9 30.1 5.9 'dark'
B 8.6 25.4 3.2 11.6 28.6 6 'green'
B 8.9 28.6 3.5 11.3 29.3 5.7 'dark'
B 13 25.4 3.4 15.4 28.2 5.8 'red'
B 17 25.4 2.8 22.5 26.6 7 'red'
B 17.3 26.6 2.8 22 27.6 6.8 'paper'
B 17 27.6 2.8 22.5 28.8 7 'green'
B 24 25.4 2.8 30 29.2 7 'dark'
B 24 27 2.8 30 27.8 7 'brass'
# estante bajo derecho: rollos de papel, caja, lata y una vela
B 34.5 25.4 3 41 28.2 5.8 'paper'
B 36 25.4 2.9 37 28.2 5.9 'red'
B 39 25.4 2.9 40 28.2 5.9 'red'
B 43 25.4 3 49 28.8 7 'dark'
B 43 27 3 49 27.8 7 'brass'
B 51 25.4 3.2 55 28 6.2 'metal'
B 51.3 28 3.5 54.7 28.7 5.9 'brass'
B 57 25.4 3.2 60 25.9 6.2 'brass'
B 58 25.9 4 59.2 29.2 5.2 'paper'
# estante alto: fila de libros de pie, tarros, reloj de arena y papeles
$colors = 'red', 'green', 'paper', 'teal', 'brass', 'red', 'green', 'paper'
for ($i = 0; $i -lt 8; $i++) {
    $h = 3.6 + (($i * 7) % 3) * 0.7
    B (4 + $i * 3.1) 32.4 2.6 (6.7 + $i * 3.1) (32.4 + $h) 6 $colors[$i]
}
B 35 32.4 3 38.5 36.2 6.2 'teal'
B 40 32.4 3 43 35.4 6 'green'
B 45 32.4 3 48 33 6 'brass'
B 45.6 33 3.6 47.4 35.8 5.4 'teal'
B 45 35.8 3 48 36.4 6 'brass'
B 50 32.4 3 58 33.6 6.6 'paper'
B 51 33.6 3.4 57 34.6 6.2 'paper'
B 52 34.6 3.6 56 35.4 6 'red'
# nota clavada con chincheta
B 51 19.8 2 55.5 23.4 2.15 'paper'
B 52.8 22.6 2.15 53.6 23.4 2.45 'red'
# herramientas colgadas (y 15 a 22): sierra, martillos, alicates, llave, cinceles y taladro
B 4 16 2 17 21 2.3 'metal'
B 2.5 17 2 4.2 20 2.7 'wood'
B 20 15.8 2 21.2 21.5 2.5 'wood'
B 18.5 20.5 2 23 22.3 3 'metal'
B 25 16 2 26 20.5 2.3 'metal'
B 26.6 16 2 27.6 20.5 2.3 'metal'
B 25 16 2.3 27.6 18.2 2.6 'red'
B 35 16 2 36.6 21.8 2.3 'metal'
B 34.3 20.6 2 37.3 22.2 2.3 'metal'
for ($i = 0; $i -lt 4; $i++) {
    $x = 39 + $i * 2.2
    B $x 15.8 2 ($x + 1) 20.8 2.3 'metal'
    B $x 20.8 2 ($x + 1) 22.2 2.4 'wood'
}
B 50 16 2 56 19 2.6 'metal'
B 56 16.5 2 58.5 18.5 2.7 'wood'
B 59 15.6 2 60.2 21.5 2.5 'wood'
B 57.2 20.5 2 61.2 22.2 3 'metal'

# ENCIMA DE LA MESA (y 15) -----------------------------------------------------------------------------------------------
B 18 15 8 46 15.4 26 'mat'                 # tapete grande en el centro
B 3 15 4 10.5 16.6 16 'green'              # pila de libros a la izquierda (mitad de atrás)
B 3.5 16.6 4.5 10 17.8 15.5 'red'
B 4 17.8 5 9.5 18.6 15 'paper'
B 11 15 16 17 15.2 26 'teal'               # plano enrollado
B 11 15.2 18 17 15.5 19 'paper'
B 3 15 24 15 15.4 26.5 'wood'              # regla
B 48 15 26 56 15.6 27.2 'red'              # lápices
B 56 15 26.3 57.4 15.5 26.9 'wood'
B 48 15 28.4 55 15.6 29.6 'green'
B 11 15 3 15.5 15.6 7.5 'brass'            # vela
B 12.5 15.6 4.5 14 20 6 'paper'
B 52 15 3.5 62 16.2 10 'dark'              # yunque pequeño
B 54 16.2 4.5 60 17.8 9 'dark'
B 50 15.4 10.6 58 16 12 'wood'             # martillo y cinceles
B 57 15.4 9.8 59.4 17.2 12.8 'metal'
B 50 15 13.5 58 15.5 14.4 'metal'
B 50 15 15.7 58 15.5 16.6 'metal'
B 50 15 17.9 58 15.5 18.8 'metal'
B 49 15 20 58 16 25.5 'wood'               # cepillo de carpintero
B 60 15 12.5 64 16 16 'metal'              # tornillo de banco al fondo, en el extremo
B 60.5 16 13 63.5 18.5 15.5 'metal'
B 62 17 15.5 63 18 16 'metal'
