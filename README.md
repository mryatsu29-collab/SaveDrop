![SaveDrop para Android 10 o posterior. Versión 5.1.2. TikTok, X y YouTube.](docs/savedrop.png)

<p align="center">
  <a href="https://github.com/mryatsu29-collab/SaveDrop/releases/download/v5.1.2/SaveDrop-5.1.2.apk"><img src="docs/descargar-apk.svg" width="304" alt="Descargar APK de SaveDrop 5.1.2 para Android" /></a><br />
  Android 10 o posterior · 206 MB · <a href="https://github.com/mryatsu29-collab/SaveDrop/releases/tag/v5.1.2">Notas de la versión</a> · <a href="https://github.com/mryatsu29-collab/SaveDrop/releases/download/v5.1.2/SHA256SUMS.txt">SHA-256</a>
</p>

<p align="center"><a href="README.en.md">English</a> &nbsp; · &nbsp; <a href="#abrir-el-proyecto">Compilar</a> &nbsp; · &nbsp; <a href="CHANGELOG.md">Versiones</a> &nbsp; · &nbsp; <a href="CONTRIBUTING.md">Colaborar</a> &nbsp; · &nbsp; <a href="LICENSE">GPLv3</a></p>

Comparte un enlace desde Android, elige el formato y reproduce el video desde tu historial. SaveDrop reúne tus descargas de **TikTok, X y YouTube** en una app nativa hecha con Kotlin y Jetpack Compose.

## Cómo se usa

1. En TikTok, X o YouTube, comparte el enlace de un video público con SaveDrop. También puedes elegir **Pegar enlace** en Inicio y tocar **Analizar video**.
2. Revisa la vista previa y elige entre los formatos que ofrezca la fuente. Las descargas continúan en segundo plano.
3. En **Historial**, busca el archivo y ábrelo en el reproductor integrado. La versión principal guarda los archivos en `Download/SaveDrop/`.

La interfaz está disponible en español, inglés, portugués, francés y alemán. Puedes ajustar el tema, el movimiento y la transparencia. Usa la aplicación con contenido propio o que tengas autorización para guardar. Los servicios externos pueden limitar los formatos disponibles o dejar de responder.

## Qué datos salen del teléfono

El historial se guarda en una base de datos SQLite local. El análisis del enlace y la descarga requieren conexiones de red.

| Fuente | Información que se comparte |
| --- | --- |
| TikTok | TikWM recibe la URL normalizada, incluidos los parámetros que conserve el enlace. |
| X / Twitter | FxTwitter y, cuando corresponde, vxTwitter reciben la ruta de la publicación, que puede incluir el nombre de usuario y el identificador. Los enlaces cortos se resuelven primero. |
| YouTube | El motor yt-dlp consulta YouTube desde el dispositivo. La opción de actualizar el motor consulta GitHub. |

Las vistas previas y los archivos se solicitan a los servidores que alojan el material. Evita pegar enlaces privados o con datos de sesión.

## Abrir el proyecto

Usa un JDK 17, Android SDK 36 y Android Studio con soporte para el complemento de Android 8.13.0. Abre la carpeta que contiene `settings.gradle.kts`, sincroniza Gradle y selecciona **productionDebug**. Para probar esa variante no necesitas la firma de distribución. El proyecto genera paquetes para ARM de 32 y 64 bits.

En macOS o Linux, desde la raíz del proyecto, puedes ejecutar las pruebas y compilar la variante de desarrollo con estos comandos.

```sh
./gradlew :app:testProductionDebugUnitTest :app:testSandboxDebugUnitTest
./gradlew :app:assembleProductionDebug
```

En Windows usa `gradlew.bat` en lugar de `./gradlew`. Si tu sistema perdió el permiso de ejecución al extraer el ZIP, usa `sh gradlew` en macOS o Linux.

| Variante | Uso |
| --- | --- |
| `productionDebug` | Flujo principal con un identificador de desarrollo separado. |
| `sandboxDebug` | Pruebas locales con cuentas y pagos simulados. Usa únicamente los datos ficticios. |

## Mapa del código

- [Enlaces y descargas](app/src/main/java/com/angel/savedrop/data) reúne los proveedores de metadatos, WorkManager y el historial.
- [Interfaz](app/src/main/java/com/angel/savedrop/ui) contiene la navegación, los ajustes y el reproductor.
- [Traducciones](tools/translations.tsv) es el catálogo de los cinco idiomas.
- [Pruebas de la aplicación](app/src/test) y [pruebas del simulador](app/src/testSandbox) cubren los dos entornos.

## Participa en SaveDrop

Si un enlace deja de funcionar, [reporta el fallo](https://github.com/mryatsu29-collab/SaveDrop/issues/new?template=bug.yml) con un ejemplo público. La [guía de colaboración](CONTRIBUTING.md) explica cómo proponer mejoras y corregir traducciones. Consulta [Seguridad](SECURITY.md) para manejar información sensible.

## Licencia

El código propio de SaveDrop se distribuye bajo la [Licencia Pública General de GNU, versión 3](LICENSE) (GPL-3.0-only). Los componentes externos conservan sus licencias y atribuciones. Consulta los [avisos de terceros](THIRD-PARTY-LICENSES.md) y [textos incluidos en la aplicación](app/src/main/assets/licenses).
