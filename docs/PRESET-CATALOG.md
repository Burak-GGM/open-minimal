# Preset Store

The catalog ships in the app. It works offline and its previews use example data. A look applies to the user's apps. Widgets, folders, pinned positions and favorites stay with their respective layouts. The first switch to a new layout uses the regular one-time seeding rule. During setup the user can choose starter apps after choosing a look.

| Play image | Store title | Catalog ID | Optional backdrop |
|---|---|---|---|
| 01 | Classic | classic | terrace |
| 02 | Prism | glass | prism |
| 03 | Dusk | dusk | dusk |
| 04 | Bloom | bloom | bloom |
| 05 | Graphite | graphite | carbon |
| 06 | Paper | sand | sand |
| 07 | Fully customizable | customize | Guide |
| 08 | Open source | source | Guide |
| 09 | Carbon | carbon | carbon |
| 10 | Amber | amber | dusk |

## Add a look

1. Capture the launcher with a test profile and sample data. Keep personal information out of previews. Use the clean portrait capture without store captions. Put a WebP thumbnail source in `app/src/main/res/drawable-nodpi/store_preview_NAME.webp`. Existing previews are 660 pixels wide with a 1080 × 2424 aspect ratio.
2. Reuse an existing `HomeBackdrop` or add a new background in the same directory as `store_wall_NAME.webp`. Give the background a permanent ID. Set `light` for artwork that needs dark text. The app draws it behind Home, leaving the system wallpaper untouched.
3. Add a title and short description to the English and Turkish `store_strings.xml` resources. Add a `HomePreset` to `PresetCatalog.entries` in `app/src/main/java/org/openminimal/launcher/data/HomePreset.kt`. Use a unique ID and preview. The UI derives the filters and cards from the entries. Informational screenshots belong in the guides in `ui/settings/PresetStorePage.kt`.
4. Check the preview against the applied result with and without the matching wallpaper. Check Back, Undo, a locked layout and a populated home. Verify that the store stays accessible in Settings with its launcher entry turned off. Run `./gradlew testDebugUnitTest lintDebug assembleDebug`.

Backups store the background ID alongside normal settings. Unknown IDs fall back to the device wallpaper. Android keeps icon visibility on each device. The separate personal Style presets feature remains appearance-only.
