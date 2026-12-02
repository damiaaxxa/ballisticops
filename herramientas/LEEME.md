# Herramientas (Python) usadas para generar recursos del mod

Se corren con Python 3 + numpy, scipy, Pillow (y ffmpeg para los sonidos). Escriben directo en `proyecto/src/main/resources/...`
(las rutas dentro de los scripts apuntan a `/home/claude/work/proyecto`; cámbialas si las corres en otra carpeta).

- `missiles.py` – modelos y texturas de los misiles (128x), pieles lisas (`textures/entity/missile`) y `MissileShapes.java`.
- `hdtex.py` – utilidades de texturas realistas. `blocks_hd.py` – bloques 64x. `icons_hd.py` – ítems 64x.
- `truck.py` – texturas/modelos del camión. `particles_tex2.py` – partículas. `fx_tex.py` – llama y brillo del motor.
- `synth.py` – sonidos sintetizados (motor, despegue, estampido sónico, impacto, metralla, EMP...).
- `preview.py`, `mesh_preview.py`, `fx_preview.py` – vistas previas.
