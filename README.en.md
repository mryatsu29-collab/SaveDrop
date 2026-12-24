![SaveDrop for Android 10 and up. Version 5.1.2. TikTok, X and YouTube.](docs/savedrop.png)

<p align="center"><a href="README.md">Español</a> &nbsp; · &nbsp; <a href="#development">Build</a> &nbsp; · &nbsp; <a href="CHANGELOG.md">History (ES)</a> &nbsp; · &nbsp; <a href="CONTRIBUTING.md">Contribute</a> &nbsp; · &nbsp; <a href="LICENSE">GPLv3</a></p>

Share a link from Android, choose a format and play the video from your history. SaveDrop brings your **TikTok, X and YouTube** downloads together in a native app built with Kotlin and Jetpack Compose.

## Using the app

1. Share a public TikTok, X or YouTube video link with SaveDrop. Alternatively, select **Paste link** on the home screen and tap **Analyze video**.
2. Review the preview and select an available format. Downloads can continue in the background.
3. Find the file in **History** and open it in the built-in player. The production app saves files in `Download/SaveDrop/`.

The interface supports Spanish, English, Portuguese, French and German. You can adjust the theme, motion and transparency. Only save content you own or have permission to download. Format availability and download success depend on the external services.

## Privacy

The app keeps download history in a local SQLite database. Analyzing links and fetching media require network access.

- TikWM receives the normalized TikTok URL, including any remaining query parameters.
- FxTwitter and, when needed, vxTwitter receive the post path, which can include an account name and post ID. The app resolves shortened links first.
- The on-device yt-dlp engine connects to YouTube. Its update feature contacts GitHub.

Preview and media requests reach the servers that host the content. Keep private links and session data out of the app and any bug reports.

## Development

Open the directory containing `settings.gradle.kts` with an Android Studio version that supports Android Gradle Plugin 8.13.0. Use JDK 17 and Android SDK 36. Sync Gradle and select **productionDebug** to run the app with a separate development ID. Debug builds use local debug signing. The project targets 32-bit and 64-bit ARM devices.

```sh
./gradlew :app:testProductionDebugUnitTest :app:testSandboxDebugUnitTest
./gradlew :app:assembleProductionDebug
```

Use `gradlew.bat` on Windows. On macOS or Linux, use `sh gradlew` if extracting the files removed the executable bit. The **sandboxDebug** variant uses simulated accounts and payments. Use fictional data only.

## Code and notices

The [data layer](app/src/main/java/com/angel/savedrop/data) contains metadata providers, background work and history. The [UI](app/src/main/java/com/angel/savedrop/ui) includes the player, navigation and settings. See the [translation catalog](tools/translations.tsv), [app tests](app/src/test) and [sandbox tests](app/src/testSandbox).

## Get involved

[Report a bug](https://github.com/mryatsu29-collab/SaveDrop/issues/new?template=bug.yml) with a public example. See [Contributing](CONTRIBUTING.md) for translations and patches, and [Security](SECURITY.md) for handling sensitive information.

## License

SaveDrop’s own code is available under the [GNU General Public License, version 3](LICENSE) (GPL-3.0-only). External components retain their own licenses and attributions. See the [third-party notices](THIRD-PARTY-LICENSES.md) and [bundled licenses](app/src/main/assets/licenses).
