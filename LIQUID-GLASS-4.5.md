# SaveDrop 4.5 · Integración de componentes de Convx

Se trabaja en la aplicación principal existente. No se han importado pantallas musicales ni creado otra aplicación de demostración. La variante development permite validar el mismo código sin sobrescribir la instalación oficial.

## Componentes incorporados

Fuentes de los componentes identificados como Apache-2.0 en Convx-nightly-r52.zip:

- Kyant0 Backdrop 2.0.0: captura de capas, blur RenderEffect, lente AGSL, dispersión, highlights y sombras.
- FloatingTabBar 1.0.1 de Elyes Mansour, con las adaptaciones documentadas en Convx: indicador arrastrable, muestra óptica de iconos y reflejo interactivo.
- DampedDragAnimation e InteractiveHighlight del catálogo AndroidLiquidGlass: resortes AndroidX, escala elástica, velocidad y luz ligada a la interacción.
- Capsule: esquinas de curvatura continua.

Código compilado desde fuentes bajo ui/convx, conservando las cabeceras y avisos. No se incluye el wrapper GlassEffect, Motion ni las pantallas GPL de Convx. El motor FletchMcKee anterior se retiró del código compilado.

## Integración

La barra conserva Inicio, Historial y Configuración y sus acciones existentes. El colapso por scroll, buscador y accesorios musicales del componente de referencia no se habilitan.

BackdropBlur conserva su API para reutilizar el motor nuevo en las superficies existentes, incluidos los menús y controles multimedia. Los menús mantienen su transformación desde el botón original; no cambian sus opciones ni sus acciones. La física compartida de las otras transiciones sigue usando AndroidX; no se añade un segundo motor de terceros.

Las preferencias de transparencia, blur, refracción, reflejos, iluminación, sombras y reducción de efectos alimentan el adaptador. Bajo deshabilita la captura; Medio reduce blur y evita dispersión; Alto admite dispersión; Ultra habilita profundidad. Automático conserva el regulador basado en FrameMetrics existente.

Android 13+ permite la lente AGSL. Android 12 utiliza RenderEffect sin refracción AGSL; las versiones anteriores mantienen una superficie de contraste compatible.

## Adaptaciones necesarias respecto de Convx

- Jobs cancelables para que una liberación antigua no encoja el indicador durante un gesto nuevo; retarget con posición y velocidad actuales.
- Escala de iconos leída en la fase de dibujo, evitando recomponer las filas en cada frame.
- Captura sin el límite de 200 ms de Convx: SaveDrop muestra vídeo e iconos en movimiento y no puede actualizar esa muestra a 5 Hz.
- Coordenadas de pantalla para popups en ventanas distintas.
- Protección frente a capturas ancestrales: impide ciclos de RenderNode que provocan cierres nativos de HWUI.
- El botón original de los menús no captura su propia pantalla; el popup sí puede muestrearla.
- Semántica de pestaña seleccionada y preferencias de reducción de movimiento.

## Validación y límites

Los interruptores y sliders emplean LiquidToggle/LiquidSlider adaptados del catálogo: comparten lente, reflejos y DampedDragAnimation. Se conservan los gestos nativos de Compose, la semántica accesible y los callbacks de búsqueda del reproductor. La configuración visual se obtiene de un único adaptador. Los menús y respuestas de pulsación usan resortes compartidos con amortiguación controlada; no se modifican sus acciones.

Las pruebas de regresión incluyen navegación interrumpida, liberación seguida de un nuevo gesto y movimiento desactivado. Se comprobó la integración en un teléfono Android 16, incluida la ejecución real de AGSL y la apertura del menú del historial.

Durante la primera prueba física se detectó un cierre nativo por captura recursiva; se corrigió separando el origen del efecto y añadiendo una protección en LayerBackdrop. No se considera validado un escenario solo porque compile.

No se garantiza equivalencia visual exacta con iOS ni 60/120 FPS constantes. La prueba de desarrollo no sustituye un benchmark de release en diferentes dispositivos. Consultar VALIDACION-CONVX.md para los resultados finales y escenarios pendientes.
