# App Update

In-app updates for Android apps that are not on Google Play. The app asks your server for the newest release, downloads the APK, checks it and opens the Android installer.

- Continues a broken or paused download where it stopped, also after the app was closed
- Installs only a file with the expected SHA-256, package name, signing certificate and a higher version code
- Refuses redirects from HTTPS to HTTP and recognises WiFi login pages
- Optional updates that stay quiet for a day once closed, and required updates that block the app
- Ready-made interface built with [Glass UI](https://github.com/Solusi-Koding/glass-ui), in English and Indonesian

It is a Compose Multiplatform library for Android (API 26 and up) and iOS (`iosArm64`, `iosSimulatorArm64`). Installing only works on Android. The iOS targets exist so shared code compiles.

## Install

```kotlin
commonMain.dependencies {
    implementation("com.solusikoding:app-update:0.1.0")
}
```

In an app that is only for Android the same line goes into `dependencies`. Version 0.1.0 is built with Kotlin 2.5.0, Compose Multiplatform 1.13.0 and Glass UI 0.1.1.

The library adds the permissions `INTERNET` and `REQUEST_INSTALL_PACKAGES` and its own file provider to the manifest. Google Play restricts `REQUEST_INSTALL_PACKAGES`, so leave the library out of builds for the Play Store.

## Use

Create one `Updates` for the whole process:

```kotlin
class MyApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val updates by lazy {
        Updates(
            ApkUpdater(this, scope, UpdateStrings.Indonesian),
            JsonReleaseSource("https://example.com/app/release.json"),
            PreferencesSkipStore(this),
        )
    }
}
```

Connect it to the activity:

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { updates.checkQuietly() } }
    setContent {
        UiTheme {
            val state by updates.updater.state.collectAsState()
            val required = state.release?.takeIf { it.requiredFor(updates.updater.versionCode) }
            if (required != null) {
                UpdateRequiredScreen(updates, required)
            } else {
                OverlayHost {
                    App()
                    UpdateSheet(updates)
                }
            }
        }
    }
}

override fun onResume() {
    super.onResume()
    updates.updater.resumed()
}
```

For a button in the settings, `updates.check()` returns the text to show, or null when the sheet opened.

## Server

`JsonReleaseSource` expects this answer:

```json
{
  "version": "1.4.0",
  "versionCode": 12,
  "minVersionCode": 8,
  "forceUpdate": false,
  "notes": "What changed",
  "size": 18874368,
  "sha256": "…",
  "url": "app-1.4.0.apk"
}
```

`versionCode`, `sha256` and `url` are needed. A relative `url` starts from the address of the JSON. Versions below `minVersionCode` have to update, `forceUpdate` makes every older version update. `"available": false` means there is no release. Continuing a download needs a server that supports `Range`.

Every release needs a higher `versionCode` and the same signing key as the installed app.

## Adapt

- Another way to ask for the release: implement `ReleaseSource`, `url` has to be a complete address.
- Another place to remember a closed release: implement `SkipStore`.
- Other texts: pass your own `UpdateStrings`. Texts for errors of your own `ReleaseSource` go into `readable` of `Updates`.
- Your own interface: read `updates.updater.state` and call `download`, `pause`, `install` and `openPermission`.

## Sample

```sh
./gradlew :sample:installDebug -PreleaseUrl=http://10.0.2.2:8000/release.json
./gradlew :sample:assembleDebug -PversionCode=2
```

The first line installs version 1 on an emulator, the second builds the release to offer to it.

## Release

The version is `VERSION_NAME` in `gradle.properties`. A version on Maven Central can never be changed or removed.

Try a build locally first, it ends up in `build/repo`:

```sh
./gradlew publishAllPublicationsToBuildRepository
```

Publishing needs these in `~/.gradle/gradle.properties`, never in this repository:

```properties
mavenCentralUsername=
mavenCentralPassword=
signing.keyId=
signing.password=
signing.secretKeyRingFile=
```

```sh
./gradlew publishToMavenCentral
```

This uploads the version for review. Release it by hand at https://central.sonatype.com/publishing/deployments.

## License

Apache License 2.0, see `LICENSE`.
