# Ballistic Ops 0.4 beta — Fabric 1.21.11

Se compila solo en GitHub Actions: cada cambio en la carpeta `proyecto/` del repositorio arranca la
compilación "Build mod". El .jar sale en Actions -> (la compilación) -> Artifacts -> ballisticops-mod.
(Si no existe la carpeta `proyecto/`, se usa `codigo.zip` como antes.)

## Novedades 0.4

Visual
- Todos los misiles rediseñados en base a misiles reales (Scud, Pershing II, Peacekeeper, ATACMS,
  Tomahawk, PAC-3...): cuerpos redondos, puntas ojivales lisas, texturas 32x con costuras, remaches,
  bandas de colores OTAN (amarillo = alto explosivo, rojo claro = incendiario), estarcidos, hollín.
- Estela de humo densa (partículas chicas, sin huecos) que se ensancha y se va con el viento.
- Diamantes de choque en la llama, cono de vapor al romper la barrera del sonido, brillo de reentrada.

Sonido
- Motor nuevo: rugido grave con crepitar (medido contra un video real), capa lejana de retumbe.
- El sonido sigue al misil aunque esté fuera del alcance de render, con retraso por la velocidad del
  sonido, Doppler y más fuerte por detrás. "Zuuum" cuando pasa cerca.
- Estampido sónico doble cuando el cono de Mach te alcanza; un misil supersónico no se oye antes.
- Lanzamiento realista: relés, hidráulicos, descarga de vapor, encendido. Sin alarma ni pitidos.
- Sound Physics Remastered (opcional): los sonidos lejanos se reproducen en su lugar real.

Juego
- Racimo: 24 submuniciones repartidas parejo; en el centro deja ~3 corazones con diamante.
- Lentes de señal: ahora se ven sobre los ojos (capa de equipo con correa).
- 4 misiles nuevos: Balístico táctico (Iskander, zigzag final), ICBM móvil (Topol-M, lanzamiento
  en frío), Termobárico (nube de combustible + ignición, peor en búnkeres), Crucero supersónico
  (BrahMos, vuela a 3-4 bloques del suelo).
- Camión lanzamisiles (TEL de 8 ruedas): manejable, patas estabilizadoras, brazo hidráulico, panel
  de lanzamiento (agacharse + clic derecho).

Configuración
- config/ballisticops-client.properties: particle_density (0.25 - 2.0), camera_shake (0 - 2).
- config/ballisticops-server.properties: block_damage (true/false).

Ajustes de cada misil (radios, daño, alcance, combustible, etapas): src/main/java/com/ballisticops/missile/MissileTier.java
