# Validación de integración Convx

## Compilación

- Production Debug y Production Release compiladas correctamente.
- Pruebas unitarias Production y Sandbox ejecutadas sin fallos.
- Regresiones específicas: cambio rápido de destino, liberación seguida de otro gesto y movimiento desactivado.
- Release generada sin firma de distribución. No se sustituyó la aplicación oficial.

## Dispositivo Android 16

Se instaló com.angel.savedrop.development junto a la aplicación oficial. Se comprobó navegación, arrastre del indicador, apertura del menú de historial y representación de sliders con lente sobre la pista. Se corrigió un cierre nativo causado por captura recursiva de capas.

La verificación de interruptores, accesibilidad mediante lector de pantalla, rotación, búsqueda de vídeo y gestos repetidos sigue siendo parcial. No se han medido FPS mediante un benchmark controlado de release; las capturas estáticas no certifican la fluidez de una animación. Tampoco se comprobó toda la matriz de versiones Android.

## Compatibilidad

AGSL disponible desde Android 13; RenderEffect desde Android 12; alternativas de contraste en dispositivos anteriores o calidad baja. Los controles reutilizan ajustes globales y preferencias de movimiento reducido. No se integraron pagos ni se modificaron descargas, cuentas o datos de producción.
