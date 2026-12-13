<p align="center">
  <img src="assets/readme/hero.png" width="100%" alt="OpenMinimal — One home. Two ways to use it. Classic Grid and Vertical List on Android.">
</p>

<p align="center">
  <strong>Android 10+</strong> &nbsp; · &nbsp; Kotlin + Jetpack Compose &nbsp; · &nbsp; Free and ad-free &nbsp; · &nbsp; <a href="LICENSE">GPLv3</a>
</p>
<p align="center">
  <a href="https://github.com/Burak-GGM/open-minimal/raw/refs/heads/main/store/video/openminimal-en.mp4"><strong>▶ Watch the 24-second tour</strong></a> &nbsp; · &nbsp;
  <a href="#build-and-run">Build and run</a> &nbsp; · &nbsp;
  <a href="PRIVACY.md">Privacy</a> &nbsp; · &nbsp;
  <a href="README.tr.md">Türkçe</a>
</p>

## A familiar grid, or a list under your thumb

OpenMinimal is a home screen for Android. Set up a page of widgets and folders for the week, then switch to a short list of favorite apps for the weekend. **Each layout remembers where you left things.** Change layouts in Settings whenever you like.

<p align="center">
  <a href="store/phone/08-glass.png"><img src="store/phone/08-glass.png" width="30%" alt="Glass grid with folders, a translucent dock and unframed icons"></a> &nbsp;
  <a href="store/phone/02-vertical.png"><img src="assets/readme/browse.gif" width="30%" alt="A thumb scrolls from the favorites list into all apps"></a> &nbsp;
  <a href="store/phone/03-minimal.png"><img src="store/phone/03-minimal.png" width="30%" alt="Minimal home with text-only favorites"></a>
</p>
<p align="center"><sub>Glass grid &nbsp; · &nbsp; One-handed browsing &nbsp; · &nbsp; Text-only favorites</sub></p>

- **Classic Grid** &nbsp; Drag an app onto another to start a folder. Leave space where you want it, resize a widget, or move your dock above the search bar.
- **Vertical List** &nbsp; Put favorites within reach, slide along the alphabet to jump to a letter, or scroll straight into all apps. Hold a favorite to remove it.
- **Both** &nbsp; Long-press empty space to add a widget or open Home settings. Search apps offline, save a style preset, or export your layout to a local file.

## Try a home screen

Choose **Start with a preset** during setup or open **Home settings → Preset Store**. Browse four grids and four lists offline. Tap a preview to enlarge it, then apply the look to your own apps. Matching backgrounds are optional and only appear in OpenMinimal.

To keep the store in Settings alone, turn off **Show Preset Store icon** in the store’s settings. The same menu lets you return to your device wallpaper.

<p align="center">
  <a href="app/src/main/res/drawable-nodpi/store_preview_classic.webp"><img src="app/src/main/res/drawable-nodpi/store_preview_classic.webp" width="22%" alt="Classic grid"></a> &nbsp;
  <a href="app/src/main/res/drawable-nodpi/store_preview_glass.webp"><img src="app/src/main/res/drawable-nodpi/store_preview_glass.webp" width="22%" alt="Prism glass panels"></a> &nbsp;
  <a href="app/src/main/res/drawable-nodpi/store_preview_carbon.webp"><img src="app/src/main/res/drawable-nodpi/store_preview_carbon.webp" width="22%" alt="Carbon monochrome list"></a> &nbsp;
  <a href="app/src/main/res/drawable-nodpi/store_preview_minimal.webp"><img src="app/src/main/res/drawable-nodpi/store_preview_minimal.webp" width="22%" alt="Paper text-only list"></a>
</p>

[How to add another preset](docs/PRESET-CATALOG.md)

## Make one change at a time

Start with **Minimal**, **Android**, **Glass** or **Vivid**. Keep the glass dock and turn off icon frames. Move the search bar to the top, use monochrome icons, or hide labels entirely.

<p align="center">
  <a href="store/phone/04-settings.png"><img src="store/phone/04-settings.png" width="30%" alt="Layout and base style are independent controls"></a> &nbsp;
  <a href="store/phone/06-search.png"><img src="store/phone/06-search.png" width="30%" alt="Live preview of the search bar position and shape"></a> &nbsp;
  <a href="store/phone/07-icons.png"><img src="store/phone/07-icons.png" width="30%" alt="Icon treatments and the independent Glass frames switch"></a>
</p>

**Advanced setup** is optional. Jump to any of six sections and see the result as you adjust it. Finish at any time. To revisit the guide, open **Settings → About → Run setup again**.

| Try this | Where to go |
| --- | --- |
| Keep Glass panels with plain icons | Icons & style → Icons → Follow style → turn off Glass frames around icons |
| Put a calendar above favorites | Vertical List → edit your home → Add widget |
| Browse apps without typing | Swipe up on the grid, or slide along the alphabet in the list |
| Undo a removal | Tap Undo in the message, or swipe the message away to dismiss it |

## Your data

No account, advertising or analytics. The launcher stores your layout on your device. Contacts, notification previews, calendar access and Focus tools are optional. Web search hands your query to another app and can be turned off. Exported backups are unencrypted. [Read the privacy policy](PRIVACY.md).

## Build and run

Use JDK 17 or 21 and Android SDK 37. Set `ANDROID_HOME` or configure the SDK in Android Studio. From the project root, run

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest lintDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk` on an Android 10+ device or emulator. The development package `org.openminimal.launcher.dev` can coexist with `org.openminimal.launcher`. You can explore setup before making OpenMinimal your default home app.

### Contribute

[Report an issue](https://github.com/Burak-GGM/open-minimal/issues) with your Android version, layout, style and steps to reproduce. Please remove personal information from screenshots. For translations, start with the [English resources](app/src/main/res/values) and compare the [Turkish resources](app/src/main/res/values-tr).

[Support](mailto:burakserce001@gmail.com) &nbsp; · &nbsp; [Source license](LICENSE) &nbsp; · &nbsp; [AOSP, Lawnchair and other credits](NOTICE)
