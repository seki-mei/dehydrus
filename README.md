# Dehydrus
Offline, read-only tag browser for a Hydrus export folder on Android 8+.
Can share images and videos, and supply them to apps that ask for one.

- `assets/index.html`: all of the UI, sidecar parsing and search
- `src/app/dehydrus/Scanner.java`: folder walk, sidecar matching, index cache
- `src/app/dehydrus/MainActivity.java`: WebView shell, file access, thumbnail drawing
- `src/app/dehydrus/Thumbs.java`: thumbnail store
- `src/app/dehydrus/PickActivity.java`: the same page, opened by another app to pick a file
- `src/app/dehydrus/FileProvider.java`, `Offers.java`: read-only access to the files that were shared or picked
- `build.sh`: builds `dehydrus-<version>.apk`; the packages it needs are listed at the top

The signing key `dehydrus.jks` is not in this repository. Put your copy next to `build.sh` before building:
Android only installs an update if it is signed with the same key. Without one, `build.sh` makes a new key.
Raise `android:versionCode` in `AndroidManifest.xml` for each release.

## Searching and viewing
- The grid updates when a tag is finished: after a space, a picked suggestion, Enter, or closing the keyboard.
- Swipe sideways for the next image, up or down to close. In the tag list, tapping a tag searches only that tag, and `+` adds it to the search.

## Selecting, sharing, picking
- Hold a thumbnail to start selecting, then tap others. ⤢ or holding opens the viewer without losing the selection.
- Hold and then drag to select everything from the held thumbnail to your finger. If the held one was already selected, this unselects.
- Hide removes the selected files from view until the next search or restart. Enter in the search box, pulling down at the top, or the menu also brings them back. Pulling down rescans too.
- All selects every result of the current search, or unselects them if they are all selected.
- Other apps see `image.jpg` instead of the real filename, unless that is changed in the menu. Metadata inside the file is not touched.
- Dehydrus is offered when an app opens a gallery or file chooser. Android's own photo picker can't list other apps.

## Sidecars
`a.jpg.json`, `a.jpg.tags.json`, `a.json`, or the same with `.txt`.
- txt: one tag per line
- json: every string under a key containing "tag"; without such a key, every string that isn't a URL
- no sidecar: comma-separated tags are read from the filename

Files and folders starting with a dot are ignored.
