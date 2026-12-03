# Ballistic Ops 0.6 beta — Fabric 1.21.11

![Ballistic Ops](docs/logo.png)

Se compila solo en GitHub Actions: cada cambio en la carpeta `proyecto/` del repositorio arranca la
compilación "Build mod". El .jar sale en Actions -> (la compilación) -> Artifacts -> ballisticops-mod.
(Si no existe la carpeta `proyecto/`, se usa `codigo.zip` como antes.)

## Novedades 0.6

### Arreglos y ajustes
- **Bombas sin doble explosión** (se quitó el eco duplicado y el golpe de impacto hipersónico).
- **Vehículos siempre en tercera persona** (aviones y camión); al bajarte vuelve tu vista de antes.
- **Daño a bloques en 6 fases** (archivo `config/ballisticops-server.properties` o comando de admin `/ballisticops damage 0-5`): 0 nada, 1 superficial (vidrios y hojas), 2 leve, 3 medio (con fuego), 4 fuerte, 5 completo.
- **Rangos en el tooltip** de cada objeto: misiles, bombas, radares (detección, voladores bajos, antimisiles, alerta de lanzamiento), antimisiles, sirenas, radio, jammer, antiaéreo y aviones.

### Aviones
- **Vuelo libre en todas las direcciones**: loops, toneles, vuelo invertido. El ratón es la palanca; **V** cambia a "apuntar con el ratón" (más fácil). Cámara de persecución que sigue el alabeo.
- **3 cazas de la Segunda Guerra Mundial** (más rápidos que los bombarderos):
  - **Caza ligero** (tipo Spitfire): el más ágil, 6 ametralladoras.
  - **Caza de escolta** (tipo P-51): el más rápido.
  - **Cazabombardero** (tipo P-47): el más resistente, 8 ametralladoras y 2 bombas de 250 kg bajo las alas.
  - **Clic izquierdo dispara**: trazadoras, munición limitada, **recalentamiento** (si se pasa se traban unos segundos) y **rearme** aterrizando y quedándote quieto. Mira de colimador y barra de calor en el HUD.
- **Aviones visibles y audibles desde lejos** (hasta ~3200 bloques), también fuera de la distancia de renderizado y con Voxy.

### Misiles
- **Estelas como en los videos reales**: jirones irregulares (nunca bolitas redondas) que se juntan en una cinta continua, iluminados de naranja junto al motor, y que con el tiempo se tuercen y retuercen con la turbulencia y el viento.
- **Lanzamiento cinematográfico** de 10 s: voz del control de lanzamiento ("secuencia de lanzamiento iniciada", 5-4-3-2-1, "ignición, despegue"), vapor, chispas de los ignitores, el suelo tiembla, las **mordazas** sueltan el misil y el **brazo umbilical** de la torre se aparta.
- **Sonidos nuevos del motor**: rugido con el traqueteo grave y el chisporroteo típico de un cohete, encendido más fuerte, despegue que se aleja con ecos del terreno.

### Radares y defensa
- **Rangos largos**: MK1 600, MK2 1000, MK3 1500, MK4 2200, MK5 3000 bloques.
- **Alerta por fases con voz** (en español o inglés según el idioma del juego): "misil detectado", "impacto en 30 / 20 / 10 segundos", 5-4-3-2-1, "misil interceptado", "fin de la alerta". Se oye ~200 bloques alrededor del radar y de sus sirenas.
- **MK4 y MK5** avisan de **lanzamientos lejanos** (hasta el doble de su rango) con alarma.
- **Crucero y supersónico** aparecen de repente, cerca, como un punto naranja **sin alarma**.
- **Ajustes por radar**: ignorar misiles propios, alertar solo si caen cerca de la base, voz y sirenas sí/no.
- **Mini radar** en el escritorio de la laptop con cada misil como un punto y su rumbo.
- **Radio de campaña**: clic derecho a un radar para sintonizarlo; llevándola en el inventario oyes sus alertas donde estés.
- **Sirenas** que se oyen hasta ~640 bloques, cada vez más apagadas con la distancia.
- **Antimisiles**: solo disparan a lo que un radar enlazado detecta, hasta **1/4 del rango del radar** (150 a 750 bloques), con más acierto según el MK (55 % a 92 %).
- **Antiaéreo manual**: clic derecho para subirte; apuntas con el ratón y disparas con clic izquierdo. Pantalla de artillero con mira de anillos, brújula, elevación, marcos sobre los aviones, telémetro, **marcador de adelanto (LEAD)**, espoleta automática (R) o manual (rueda) y zoom (clic derecho).

### Escotillas blindadas y silos
- **Escotillas de 1x1 a 5x5** que se abren con redstone o clic derecho.
- La de **5x5 sobre una plataforma de lanzamiento** (en cualquier parte del pozo) es la **compuerta del silo**: se parte en dos y se abre sola al lanzar, con 5 s de maquinaria, y se cierra después.

### Modelos 3D (GeckoLib)
- Plataforma de lanzamiento (anillo, mordazas, torre umbilical), laptop, sirena (gira al sonar), jammer (antena que gira), lanzador de antimisiles (se ven los misiles cargados), tanque de combustible, mesa de ensamblaje, escotillas.

### Identidad y compatibilidad
- Ícono y logo nuevos, descripción para Mod Menu, manual del juego ampliado (app "Manual" de la laptop).
- Compatible con **Sodium, Iris, Voxy y Sound Physics Remastered**.
- Voces del radar: Piper TTS (rhasspy).

## Novedades 0.5

- **Misiles lisos y redondos**: ahora se dibujan como un cuerpo redondo de verdad (en vuelo, en la plataforma y en el camión), con la punta afilada.
- **Cada misil con su habilidad propia** (sale en el tooltip):
  - **MK1 (Scud)** – metralla: esquirlas que dañan a todo lo que esté a la vista hasta ~40 bloques y rompen vidrios y hojas. Estela café sucia (combustible líquido).
  - **MK2 (Pershing II)** – buscador radar: al bajar fija al mob, jugador o vehículo que se mueva más cerca y lo persigue. Al jugador le sale "MISSILE LOCK".
  - **MK3 (Peacekeeper)** – MIRV: suelta 6 ojivas que caen brillando en anillo alrededor del objetivo.
  - **Táctico (Iskander)** – 3 señuelos que confunden a radares e interceptores.
  - **ICBM (Topol-M)** – pulso electromagnético: apaga radares, antimisiles, sirenas, jammers, laptops y lámparas por 60 s, con estática en la pantalla.
  - **Crucero (Tomahawk)** – lanzado desde la laptop, da vueltas sobre el objetivo hasta que aprietas ATTACK; con LOCK TARGET lo mandas a otro lado en pleno vuelo. Casi sin estela.
  - **Supersónico (BrahMos)** – atraviesa paredes y explota dentro del edificio. Estela fina.
- **Radar en 3D** (GeckoLib): plato parabólico que gira, con luces según el nivel. **Requiere GeckoLib 5.4+**.
- **Sonido de vuelo igual para todos los misiles** (el del MK3), sin pitidos ni bucles feos.

### Parche 0.5 (1)
- **Misiles lejanos a velocidad constante**: antes, si el misil iba a una zona sin jugadores, se "congelaba" mientras cargaba el terreno y parecía frenar. Ahora carga ~3 s de ruta por delante (y la zona del objetivo desde el lanzamiento) y, si aun así el terreno no está listo, el misil sigue volando igual. De lejos se dibuja con su velocidad real, sin tirones.
- **Supersónico inteligente**: radar de seguimiento del terreno. Mira ~3 s adelante en 5 direcciones, sube sobre colinas, árboles y edificios con 8 bloques de margen, o los rodea si es más fácil (montañas, torres), y vuelve a bajar a ras de suelo. Solo atraviesa paredes en el picado final sobre el objetivo.
- **Motor de los aviones más real**: motor radial de 9 cilindros con sus explosiones irregulares, resonancia de los escapes y el zumbido de la hélice. De lejos se oye un retumbe grave, y los bombarderos de varios motores tienen el "uaa-uaa" típico de motores desincronizados.
- **Humo de explosión realista**: al explotar sale una masa de humo y polvo densa y compacta que tapa la bola de fuego (iluminada de naranja por dentro un momento) y se hincha despacio en vez de dispersarse en bolitas. Luego sube una columna oscura. Solo los más fuertes (MK3, ICBM y termobárico/MOAB) forman un **hongo**: el núcleo caliente sube, se enrolla en un sombrero ancho y redondo sobre un tallo de polvo, y queda flotando ~40 s llevado por el viento. Lo genera cada cliente, así que puede ser mucho más denso sin cargar la red.
- **Explosiones que se oyen de muy lejos** (estilo Explosion Overhaul): volumen completo hasta ~500 bloques y luego se desvanece poco a poco; una grande se sigue oyendo a 2500–3000 bloques. El sonido cambia con la distancia (estallido seco → bum → retumbe pesado → golpe grave) y llega con el retraso real del sonido (~7 s a 2500 bloques).

### Guerra aérea: bombarderos de la Segunda Guerra Mundial
- **3 aviones pilotables** (modelos 3D GeckoLib, con hélices, tren de aterrizaje, compuertas, alerones y torretas que se mueven):
  - **Bombardero en picado** (tipo SBD Dauntless): rápido y ágil, 2 asientos, 1000 kg de bombas, frenos de picado y sirena al picar.
  - **Bombardero mediano** (tipo B-25 Mitchell): 2 motores, 4 asientos, 3000 kg.
  - **Bombardero pesado** (tipo B-17): 4 motores, 4 asientos, 10 000 kg (el único que lleva Grand Slam y MOAB).
- **Cómo se vuela**: el avión gira hacia donde miras (mouse), **W/S** acelerador, **A/D** timón, **Ctrl** frenos/flaps, **Espacio** suelta bombas (mantener = ráfaga), **C** mirar libre, **Shift** saltar en paracaídas. Para despegar: acelera a fondo y mira hacia arriba. Para aterrizar: baja suave con el tren abajo (sale solo cerca del suelo).
- **Cargar bombas**: clic derecho al avión con la bomba en la mano. Shift + clic derecho con la mano vacía la descarga. Shift + golpe lo guarda en el inventario.
- **HUD de cabina**: velocidad, altura, acelerador, daño, bombas, aviso de STALL/PULL UP, un círculo donde apunta la nariz y un rombo rojo donde caería la bomba.
- **6 bombas** (los radares y antimisiles NO las ven): 250 kg, 500 kg, incendiaria (revienta a 30 bloques y llueve fuego), Tallboy (se entierra ~14 bloques y explota), Grand Slam (la más grande, tamaño MK3) y MOAB (con paracaídas, revienta sobre el suelo). Todas silban al caer.
- **Cañón antiaéreo (flak)**: apunta solo a aviones pilotados (nunca a misiles ni bombas, ni a los aviones de quien lo puso), anticipa la trayectoria y dispara granadas que revientan en nubes negras.
- Cinemático: estelas de condensación a gran altura, vórtices en las puntas de las alas, humo y fuego cuando el avión está dañado, cámara que se inclina con el avión, Doppler del motor cuando pasa cerca.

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
