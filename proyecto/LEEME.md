# Ballistic Ops 0.5 beta (en desarrollo) — Fabric 1.21.11

Se compila solo en GitHub Actions: cada cambio en la carpeta `proyecto/` del repositorio arranca la
compilación "Build mod". El .jar sale en Actions -> (la compilación) -> Artifacts -> ballisticops-mod.
(Si no existe la carpeta `proyecto/`, se usa `codigo.zip` como antes.)

## Novedades 0.5 (en desarrollo)

- **Misiles lisos y redondos**: ahora se dibujan como un cuerpo redondo de verdad (en vuelo, en la plataforma y en el camión), con la punta afilada.
- **Cada misil con su habilidad propia** (sale en el tooltip):
  - **MK1 (Scud)** – metralla: esquirlas que dañan a todo lo que esté a la vista hasta ~40 bloques y rompen vidrios y hojas. Estela café sucia (combustible líquido).
  - **MK2 (Pershing II)** – buscador radar: al bajar fija al mob, jugador o vehículo que se mueva más cerca y lo persigue. Al jugador le sale "MISSILE LOCK".
  - **MK3 (Peacekeeper)** – MIRV: suelta 6 ojivas que caen brillando en anillo alrededor del objetivo.
  - **Táctico (Iskander)** – 3 señuelos que confunden a radares e interceptores.
  - **ICBM (Topol-M)** – pulso electromagnético: apaga radares, antimisiles, sirenas, jammers, laptops y lámparas por 60 s, con estática en la pantalla.
  - **Crucero (Tomahawk)** – lanzado desde la laptop, da vueltas sobre el objetivo hasta que aprietas ATTACK; con LOCK TARGET lo mandas a otro lado en pleno vuelo. Casi sin estela.
  - **Supersónico (BrahMos)** – atraviesa paredes y explota dentro del edificio. Estela fina.

## Novedades 0.4.1

- **Lanzamiento en 3 etapas** (todos los misiles, plataforma y camión): 1) un propulsor chico lo saca del lanzador y sube unos bloques, 2) se inclina hacia el objetivo, 3) se enciende el motor principal con destello, rugido y llama larga, y acelera de golpe.
- **Llama real**: pluma brillante con núcleo blanco y bordes amarillos/naranjas (2–3 veces el largo del misil al encender), con diamantes de choque. **Brillo del motor** (centro blanco + halo naranja) que se ve desde muy lejos.
- **Luz real**: la llama ilumina el suelo al despegar y la bola de fuego ilumina todo alrededor (se nota mucho de noche).
- **Explosión nueva**: bola de fuego amarilla que se enfría a naranja y pasa a humo gris iluminado desde dentro, y fragmentos encendidos que caen dejando estelas finas.
- **Estela** más blanca y gruesa; de lejos, una línea blanca larga.
- **Velocidad**: todos los misiles ~20 % más rápidos; el supersónico mucho más (≈ Mach 2.6) con llama que crece con la velocidad.
- **Impacto supersónico**: estruendo muy fuerte al estrellarse, más fuerte cuanto más rápido iba.
- **Texturas realistas**: misiles y camión 128x (puntas puntiagudas reales), bloques 64x (menos los bloques quemados, que siguen estilo Minecraft), ítems 64x, partículas más finas.
- Arreglos: posición del asiento del camión, la laptop muestra la versión real del mod, y FIRE usa las coordenadas escritas aunque no hayas apretado SET TARGET.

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
