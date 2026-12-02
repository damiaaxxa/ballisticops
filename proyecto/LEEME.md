# Ballistic Ops 0.3 beta — Fabric 1.21.11

Se compila en GitHub Actions: reemplaza codigo.zip en el repositorio (Add file -> Upload files)
y la compilacion "Build mod" arranca sola. El .jar sale en Artifacts -> ballisticops-mod.

Novedades 0.3:
- Misiles renombrados MK1 / MK2 / MK3 (+ Crucero, Racimo, Perforador, Napalm) con simbolos en el icono.
- Trayectoria balistica alta, dispersion (CEP), viento, fallos raros, alcance maximo, separacion de etapas.
- Misil crucero que vuela pegado al terreno.
- Combustible: Tanque de combustible junto a la plataforma + Bidones de combustible.
- Silos: Compuertas de silo encima de la plataforma se abren solas al lanzar.
- Laptop: interfaz que cabe en cualquier pantalla, retraso, salvas, impacto previsto, reconocimiento satelital.
- Radar con linea de vision, inhibidor de radar, aviso "TAKE COVER" en la zona de impacto, bunkeres y puerta blindada.
- Sonido: aproximacion que sale del misil, Doppler, variantes, eco, sordera temporal, retumbe, estampido.
- Explosiones: onda expansiva visible, vidrios rotos, arboles carbonizados, incendios, metralla, ceniza,
  explosion submarina completa, el agua rellena el crater.

Ajustes de cada misil (radios, dano, alcance, combustible, etapas): src/main/java/com/ballisticops/missile/MissileTier.java
