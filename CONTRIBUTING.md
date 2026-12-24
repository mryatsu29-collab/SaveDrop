# Colabora con SaveDrop

[English](#contributing-to-savedrop) · [Inicio](README.md) · [Seguridad](SECURITY.md)

## Reportar un error

Busca en [Incidencias](https://github.com/mryatsu29-collab/SaveDrop/issues) si alguien ya reportó el problema. Para reproducir un fallo nos sirven el modelo del teléfono, la versión de Android, la versión de SaveDrop y la diferencia entre lo que esperabas y lo que viste.

Si el problema depende de un enlace, indica primero la plataforma y el tipo de publicación. Comparte un ejemplo público solo si es necesario. Quita los datos de sesión y oculta la información personal de las capturas.

## Proponer cambios

1. Crea una rama para un cambio concreto. Abre el proyecto siguiendo las [instrucciones de compilación](README.md#abrir-el-proyecto).
2. Para cambios de código, prueba el comportamiento que modificaste y agrega una prueba si puedes reproducirlo de forma automática. Para cambios de interfaz incluye una captura sin datos privados.
3. Abre una solicitud de cambios. Explica el problema, la solución y qué probaste. Si algo quedó pendiente, indícalo.

Para traducciones, edita [el catálogo](tools/translations.tsv). Cada fila lleva español, inglés, francés, portugués y alemán, en ese orden. Conserva los marcadores como `%1$s`. Desde la raíz ejecuta los siguientes comandos con Python 3.

```sh
python3 tools/generate_locales.py
python3 tools/check_locales.py
```

Antes de enviar, revisa `git diff --cached --stat`. Excluye datos privados, claves de firma, contraseñas, archivos de respaldo y compilaciones de distribución. Mantén las atribuciones de terceros.

## Contributing to SaveDrop

Check [existing issues](https://github.com/mryatsu29-collab/SaveDrop/issues) before filing a report. Include the device, Android and SaveDrop versions, steps, expected behavior and actual result. Share only public examples with personal details removed.

Use a focused branch. Follow the [build instructions](README.en.md#development), test your change and describe what you verified in the pull request. For translation changes, edit [the catalog](tools/translations.tsv) in Spanish, English, French, Portuguese and German column order, preserve placeholders and run the two Python commands above. Keep third-party attribution intact. Exclude signing files, backups, private data and release binaries.
