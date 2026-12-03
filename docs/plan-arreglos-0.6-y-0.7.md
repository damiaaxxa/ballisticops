# Ballistic Ops — arreglos de la 0.6 y diseño de la 0.7

Fecha: 2026-12-03 · Rama de trabajo: `update-0.6`

Orden acordado: primero los arreglos de la 0.6, después la 0.7. No se escribe código hasta que el usuario lo indique.

---

## Parte 1 — Arreglos de la 0.6 (tras la prueba del usuario)

### 1. Misiles flotando sobre la plataforma
- Todos los misiles se ven separados de la base, como si flotaran. El brazo de la torre umbilical (a la derecha) tampoco toca el misil.
- Objetivo: el misil apoya en la base y el brazo toca el misil, en **todos** los tipos.
- Notas técnicas: el anillo del modelo GeckoLib (`models_dev.py pad()`) llega a y=6 px, pero `MissileMesh` empieza en y=16 px (`PadRenderer`: `translate(0.5, 1.0, 0.5)`), lo que deja un hueco. El brazo `umbilical` llega a x=7 px y no alcanza la superficie, porque el radio cambia según el misil. Hay que subir pedestal, anillo y abrazaderas (o bajar la malla) y alargar el brazo según el radio de cada misil.

### 2. Laptop: la interfaz pasa a verde militar
- Se **mantiene** el modelo 3D verde militar. La interfaz que se abre (`LaptopScreen`) cambia para coincidir con él.
- La carcasa y el teclado de la interfaz van en verde militar, y el escritorio pasa del azul a tonos verdes como el radar del modelo.
- Agregar **botones militares**: interruptores con tapa de seguridad, tornillos, esquinas reforzadas y rótulos estarcidos.

### 3. Humo transparente donde la estela choca con la explosión
- Al caer un misil, donde la estela se junta con el humo de la explosión, el humo se transparenta.
- El humo en sí está casi en su versión definitiva: no cambiar su aspecto, solo arreglar el choque.
- Sospecha: orden o mezcla alfa entre `TrailParticle` y `CloudParticle` (ambas `PARTICLE_ATLAS_TRANSLUCENT`).

### 4. Misiles puestos demasiado oscuros
- Se ven muy oscuros aunque haya luz, con un corte a la mitad entre la parte iluminada y la oscura.
- Objetivo: que se vean bien iluminados.
- Revisar en `PadRenderer` el muestreo de luz (i==1 / i==3) y las normales/sombreado de `MissileMesh`.

### 5. Columna de agua tras la bomba de 10.000 kg
- La bomba más potente (Grand Slam) deja una pared o columna gigante de agua parada. Eliminarla.
- Revisar la lógica de inundación del cráter (`CraterJob` / `ImpactManager`, `floodLevel`).

### 6. Bomba sísmica (Earthquake) más fuerte bajo tierra
- Hace poco daño para lo que pesa. La penetración está bien, pero puede entrar un poco más.
- La explosión subterránea debe ser **mucho más grande**, sin salir a la superficie.

### 7. Un solo modo de control del avión
- Se elimina el modo que "va derecho y casi no se siente".
- Queda un solo modo: el avión sigue al mouse con retraso (la mira va adelante y el avión la alcanza) y puede hacer 360, loops y volar invertido.
- Se mantiene la cámara de persecución con movimiento realista.
- Código: `PlaneEntity.flyFree` / `flyAir`, `PlaneClient` (tecla V, stick virtual), `CameraMixin`, `PlaneHud`.

### 8. Fuego del motor del misil
- La llama debe ser animada, más puntiaguda e intensa.
- Justo detrás, el humo sale un poco anaranjado y luego se vuelve blanco como ahora.

### 9. Misiles visibles a lo lejos
- Hoy a distancia solo se ven 3 puntitos naranjos. Debe verse el misil completo con su llama.
- Mantener la compatibilidad con Voxy.

### 10. No se puede subir al Flak Gun (causa encontrada)
- Al hacer clic derecho no pasa nada.
- **Causa:** `ModEntities.GUN_SEAT` usa `.disableSaving()`. Vanilla `Entity.startRiding` devuelve `false` en el servidor si `!entity.type.isSaveable()`, así que `FlakBlockEntity.man()` descarta el asiento.
- **Arreglo:** quitar `.disableSaving()`. El asiento ya se borra solo en `tick()` cuando no tiene pasajeros.

---

## Parte 2 — Diseño de la 0.7: bases y defensa

### Blindaje
- **Hormigón reforzado en 3 niveles:** normal, de alta resistencia y de búnker con acero. El último solo lo rompen de verdad el Perforador y las bombas sísmicas.
- **Daño acumulado:** el blindaje se agrieta por fases antes de romperse.
- **Herramienta de reparación** ("fixer") para arreglar las grietas.

### Trincheras
- Bloques de trinchera que se sientan reales: paredes con tablas, pasarelas de madera y bordes de sacos de arena. Se usarán junto con mods de armas.
- **Sacos de arena** sueltos, para armar parapetos.
- **Alambre de púas:**
  - ralentiza mucho;
  - quita 1,5 corazones cada 2 s con armadura de hierro completa;
  - propuesta: solo duele al moverse, y las explosiones lo cortan.

### Búnker
- **Onda expansiva:** entra por puertas y aberturas abiertas. Con todo cerrado, adentro estás a salvo.
- **Botón de cierre total:** cierra todas las puertas blindadas y trampillas **vinculadas** a la base. Nunca mueve puertas vanilla.
- **Luces de alarma rojas giratorias:** se encienden cuando el radar detecta algo.

### Defensa por capas
- **Lejos:** los interceptores existentes.
- **Ametralladora antimisil automática:**
  - trazadoras **rojas**, como en la vida real: cada tantas balas una se ve como una línea de luz, no como un láser;
  - solo derriba bombas débiles. Propuesta: 250 kg, incendiaria y el misil MK1.
- **Ametralladora antiaérea automática:**
  - bloque separado, con trazadoras **verdes**;
  - solo acierta a aviones que vienen de frente: si giras, la esquivas.
- **Batería de misiles antiaéreos:** pieza aparte de las dos ametralladoras.
- **Munición limitada y recarga.**
- **Saturación:** con 3 misiles juntos la defensa se satura y alguno pasa.

### Centro de mando
- Consola separada de la laptop de lanzamiento.
- Al principio conecta solo **2** cosas. Cada **servidor** suma **2** conexiones.
- **Servidor:** bloque tipo torre de 1 de ancho × 2 de fondo × 2 de alto, como un cuadrado de 2×2 partido a la mitad.
- **Qué es "tu base":** solo lo que vinculas con el Signal Linker a la consola, no una zona. Así una aldea encima no cuenta, y en la 0.8 las cosas del enemigo tampoco.
- **Conexiones gratis:** solo radares y defensas gastan conexiones. Puertas, trampillas, luces y sirenas se vinculan gratis.

### Flak Gun: pasa a arma pesada antipersonas
- La ametralladora antiaérea nueva cubre los aviones, así que el Flak se diferencia:
  - más pesado;
  - explosión pequeña de 3×3 al impactar;
  - rompe tierra fácilmente, pero le cuesta mucho la piedra;
  - pensado contra personas más que contra aviones.
- **Munición:**
  - **normal:** la explosión de 3×3;
  - **incendiaria:** fuego en escala chica;
  - **de metralla:** mucho escombro y daño en 7 bloques a la redonda; si estás cubierto, no te llega.
- **Humo del impacto:** muy poco, del tamaño de un bloque aproximadamente. El color depende del bloque: marrón en tierra, gris en piedra, etc.

### Descartado
- Losa de detonación (muy rota).
- Señuelos.
- Montículos de tierra: los sacos de arena cubren lo mismo.

---

## Anotado para más adelante
- **0.8:** guerra entre bases (equipos).
- **0.9 (crafteos):** los misiles más caros que las bombas; la munición especial del Flak más cara.
- **Versión futura:** morteros, en la línea antipersonas.
- **Ruta:** 0.7 bases y defensa → 0.8 guerra entre bases → 0.9 crafteos y progresión → 1.0 lanzamiento.

## Opciones de configuración rechazadas (no agregar)
Regeneración, bloques indestructibles, zonas protegidas, opciones de fuego/escombros/drops, por dimensión, de balance y visuales.
