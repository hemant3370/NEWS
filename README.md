# NEWS — a little perspective, every day

A Kotlin / Jetpack Compose news reader with an editorial Material 3 interface, live RSS headlines, and interactive 3D page turns.

## Build

Open this folder in a current Android Studio installation. Install Android SDK 37.1 and Build Tools 36.0.0, and use JDK 17 or newer (Android Studio’s bundled JDK works).

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest # requires a running emulator or device
```

The application ID remains `com.hemant.myfeed`. This version supports Android 8.0 (API 26) and newer, targets API 37, and uses AGP 9.4.1, Gradle 9.8.2, Kotlin / Compose compiler 2.4.21, Compose BOM 2026.11.01, Activity 1.13.0, and Lifecycle 2.11.1. AGP supplies built-in Kotlin support; the root Kotlin plugin declaration upgrades its compiler dependency without applying the legacy Android Kotlin plugin to the app.

## Reading experience

- **Today:** choose a topic, search the current edition, and refresh live headlines.
- **Page turns:** swipe horizontally or use Previous / Next. The sheet’s hinge rotation, perspective, and shading follow the pager’s drag position, including cancelled/reversed gestures. Scroll vertically inside each sheet for long summaries or large text.
- **Explore:** discover nine topic feeds.
- **Saved:** bookmark summaries and links for reading offline; search, reopen, or remove them.
- **Settings:** System / Light / Dark appearance and reduced motion. Reduced motion replaces 3D turns with standard swipe paging and instant button navigation. System animation scaling is respected by Compose animations.
- Adaptive tablet layout, edge-to-edge insets, landscape support, and accessible text controls.
- Full articles open in the installed browser; sharing uses the Android share sheet.

Artwork is generated locally with Compose Canvas and is decorative, not a photograph of the reported event. No API keys are required.

## Architecture

`MainActivity` hosts Compose. `NewsViewModel` exposes immutable `StateFlow` state, cancels obsolete topic requests, and serializes bookmark updates. `NewsRepository` fetches HTTPS RSS on an IO dispatcher with timeouts and a response-size limit. `RssParser` handles RSS and Atom, rejects document declarations, filters non-web article links, and deduplicates stories. Atomic JSON files in private app storage preserve the latest successful edition per topic and bookmarked summaries. UI collection is lifecycle-aware.

Feed definitions are in `app/src/main/java/com/hemant/myfeed/data/Article.kt`. The default catalog uses BBC News / BBC Sport public RSS feeds. The app displays publisher attribution and the original links; check publisher terms before commercial redistribution. Network failures retain cached stories and present an explicit offline / retry state. A fresh installation requires connectivity to obtain its first edition; no sample stories are presented as live news.

## Migration notes

This replaces the Java / XML UI, Support libraries, Butter Knife, Realm, Firebase 2.x catalog client, advertising SDK, and bundled legacy flip-view implementation. The old Firebase-managed source catalog is replaced by the explicit RSS catalog above. The original app’s Realm database stored topic configuration, not saved articles, and is not migrated. Existing Realm files are left untouched. The old Firebase configuration file is retained for reference but is not used by the build. Wake-lock and external-storage permissions and forced portrait orientation have been removed.

The app keeps its package name and an alias for the previous launcher component. Release signing is intentionally not configured; use your existing Play signing setup before publishing. The old screenshots in the repository show the historical Java version.

Gradle 9.8.2 is the verified local build version. Gradle 9.9.3 was available at migration time, but downloads from both official distribution hosts timed out in this environment. The wrapper is pinned to the compatible version that could be tested.

## Verification

Verified locally on 29 November 2026: debug and optimized unsigned release APK builds pass; all six JVM tests pass; all three Compose tests pass on an API 37 emulator in portrait and landscape. Android lint reports no errors and one warning for the newer, unavailable Gradle download. Light and dark appearance were inspected in the emulator.

Unit tests cover RSS / Atom parsing, invalid links, duplicate removal, declaration rejection, and search. Instrumented Compose tests cover page boundaries, swipe navigation, saving the visible article, and reduced-motion navigation. Use an emulator to verify gesture rendering and screen-reader behavior before release.

Version references: [Android Gradle plugin](https://developer.android.com/reference/tools/gradle-api), [Compose setup](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler), [Kotlin releases](https://kotlinlang.org/docs/releases.html).
