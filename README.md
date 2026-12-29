# react-native-quickview

Native file previews for React Native: QuickLook on iOS, in-app viewers on Android

Created by [Shubhanshu Barnwal](https://shubhanshubb.dev)

> **Beta.** Versions 0.x are a beta, and the API may still change. The public release, 1.0.0, is planned for 1 January 2027. So far it has been tested on one real iPhone, and in simulators and emulators. It has not been tested on a real Android phone.

![A PDF on iOS, a video on Android, a preview embedded in a screen, and thumbnails in a chat](https://raw.githubusercontent.com/shubhanshubb/react-native-quickview/main/docs/screenshots/overview.png)

- Opens PDFs, images, video, audio and text inside your app. iOS also opens Word, Excel, PowerPoint and iWork files.
- Shows one file, a gallery to swipe through, or a preview embedded in your own screen.
- Grows out of the tapped thumbnail. On Android you can drag it down to close.
- Plays video in a native player, so your screen needs no modal or video component.
- Opens links to web pages in the phone's in-app browser.
- Downloads remote files with progress, cancellation, a size limit and a cache.
- Made for chat apps too: thumbnails, sender and caption, and previews of pasted files.
- No JavaScript renderers and no third-party JavaScript dependencies.

## Setup

### Install with an AI assistant

Paste this into any AI coding tool that can edit your project:

```text
Set up react-native-quickview in this React Native app. It previews files with
QuickLook on iOS and in-app viewers on Android.
Docs: https://github.com/shubhanshubb/react-native-quickview#readme

1. Check that the app uses React Native 0.80 or later with the New
   Architecture, iOS 15.1 or later, Android minSdkVersion 24 or later and
   compileSdkVersion 36 or later. If it doesn't, stop and tell me what needs
   to change. Don't upgrade anything yourself.
2. Install react-native-quickview with the package manager this project already
   uses (check the lockfile).
3. iOS dependencies: if the app uses CocoaPods (ios/Podfile.lock exists), run
   `pod install` in ios/. If it uses Swift Package Manager
   (ios/<App>.xcodeproj/.spm-injected.json exists), run
   `npx react-native spm update`. Don't switch from one to the other.
4. If NSPhotoLibraryAddUsageDescription is missing from ios/<App>/Info.plist,
   add it with a short text saying the app saves photos and videos the user
   chooses. Keep it if it is already there.
5. Android needs no manifest or Gradle changes. Don't add permissions.
6. Find where the app opens or shows files, and show me where you would use:
   - QuickView.open({ uri, onClose }) to preview a file or link
   - <QuickViewThumbnail uri thumbnail onClose onError /> for videos
   Wait for my approval before changing existing screens. Catch errors:
   open() rejects with a QuickViewError that has a `code`.
7. Run the type check, then rebuild the app for iOS and Android. Reloading
   JavaScript is not enough.

Tell me what you changed, and anything you couldn't check.
```

Or follow the steps below yourself.

### Requirements

|              | Minimum                                                                                              |
| ------------ | ---------------------------------------------------------------------------------------------------- |
| React Native | 0.80, with the New Architecture. Developed and tested with 0.89. It doesn't build with 0.79 or older |
| iOS          | 15.1. Tested on 27.3                                                                                 |
| Android      | 7.0 (API 24), with `compileSdkVersion` 36 or later. Tested on Android 16                             |

This is a native module, so it doesn't work in Expo Go. Expo development builds are untested.

### 1. Install

```sh
npm install react-native-quickview
# or
yarn add react-native-quickview
```

React Native links it automatically. There is nothing to register in your native code.

### 2. iOS

Run the command for the way your app installs iOS dependencies.

**Swift Package Manager**, the default for new React Native 0.89 apps:

```sh
npx react-native spm update
```

**CocoaPods:**

```sh
cd ios && pod install
```

Then add this to `ios/<YourApp>/Info.plist`, inside the main `<dict>`. The share sheet's "Save Image" needs it:

```xml
<key>NSPhotoLibraryAddUsageDescription</key>
<string>Saves the photos and videos you choose to your library.</string>
```

### 3. Android

Nothing to add. The library brings its own viewer screen, file provider and internet permission.

### 4. Rebuild the app

Reloading JavaScript isn't enough after adding a native module:

```sh
npx react-native run-ios
npx react-native run-android
```

### 5. Check that it works

```jsx
import { Button } from 'react-native';
import QuickView from 'react-native-quickview';

export function TestButton() {
  return (
    <Button
      title="Open a PDF"
      onPress={() =>
        QuickView.open({ uri: 'https://example.com/report.pdf' }).catch(
          (error) => console.warn(error.code, error.message)
        )
      }
    />
  );
}
```

Use the address of a real PDF. It should open inside your app.

### Permissions

Viewing files, playing video and audio, and showing thumbnails need no permission, because your app passes in the file.

| Feature                  | iOS                                              | Android                          |
| ------------------------ | ------------------------------------------------ | -------------------------------- |
| Downloading              | None                                             | `INTERNET`, added by the library |
| Saving a photo or video  | `NSPhotoLibraryAddUsageDescription`, from step 2 | None                             |
| Picking files and photos | None                                             | None                             |
| Pasting                  | iOS asks the user by itself                      | None. Android tells the user     |

The library includes Apple's privacy manifest.

This library doesn't take photos or show a gallery of all the user's photos. What your app needs for that depends on how it does it:

| Your app uses                            | iOS                              | Android                                                           |
| ---------------------------------------- | -------------------------------- | ----------------------------------------------------------------- |
| The camera                               | `NSCameraUsageDescription`       | Depends on your camera library, often `CAMERA`                    |
| Its own gallery of all the user's photos | `NSPhotoLibraryUsageDescription` | `READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO` on Android 13 or later |

### Troubleshooting

| Problem                                         | Fix                                                                                                                                                          |
| ----------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| The native module `Quickview` can't be found    | Repeat steps 2 and 4. Also check that you aren't using Expo Go                                                                                               |
| `http://` links fail, but `https://` links work | iOS and Android block plain `http` by default. Use `https`, or allow your server in `NSAppTransportSecurity` on iOS and a network security config on Android |
| `E_UNSUPPORTED`                                 | The file type can't be previewed on this device. Check first with `canPreview()`                                                                             |
| `E_HTTP`                                        | The server returned an error. Files behind a login need `downloadOptions: { headers }`                                                                       |
| The app closes when saving a photo on iOS       | `NSPhotoLibraryAddUsageDescription` is missing from `Info.plist`                                                                                             |

## Usage

```js
import QuickView, { QuickViewError } from 'react-native-quickview';

try {
  // Remote files are downloaded first. Local paths and file:// URIs also work.
  await QuickView.open({
    uri: 'https://example.com/report.pdf',
    onDownloadProgress: ({ progress }) => console.log(progress), // 0 to 1, or null
    onClose: () => console.log('Closed'),
  });
} catch (error) {
  if (error instanceof QuickViewError) {
    console.log(error.code); // For example E_HTTP or E_UNSUPPORTED
  }
}
```

### Methods

| Method                                                                                  | Result                                                                                                                                 |
| --------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| `open(options)`                                                                         | Resolves once the preview is on screen                                                                                                 |
| `openGallery({ files, index })`                                                         | Previews several files, with swiping between them. See [Gallery](#gallery)                                                             |
| `canPreview({ uri, mimeType })`                                                         | Whether this file type can be previewed inside the app                                                                                 |
| `download({ uri, fileName, headers, timeout, maxSize, cacheFile, signal, onProgress })` | The `file://` URI of the local copy                                                                                                    |
| `share({ uri })`                                                                        | Opens the share sheet. On iOS, `false` if the user dismissed it. Android doesn't report that, so it is always `true`. Local files only |
| `getThumbnail({ uri, width, height })`                                                  | The `file://` URI of a small image. Fails with `E_UNSUPPORTED` for files that have none. Local files only                              |
| `pick(options)`                                                                         | Lets the user pick files, photos or videos with the phone's own picker. Empty if they cancel                                           |
| `hasClipboardContent()`                                                                 | Whether something was copied. Doesn't read it, so there is no permission prompt                                                        |
| `openClipboard(options)`                                                                | Previews what was copied. `false` if there was nothing to show                                                                         |
| `readClipboard()`                                                                       | A copied link, or a `file://` URI for a copied file, image or text. `null` if there was nothing                                        |
| `getCacheSize()`                                                                        | Bytes used on the device by downloads, pasted files and thumbnails                                                                     |
| `clearCache()`                                                                          | Deletes all of those files from the device                                                                                             |

Pass an `AbortController` signal to cancel a download.

### `open()` options

| Option               | Description                                                                                                                                                                                                                                                               |
| -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `uri`                | An `http(s)` URL of a file or [web page](#web-links), a `file://` URI, an absolute path, or on Android a `content://` URI                                                                                                                                                 |
| `fileName`           | The name to save a remote file under. Also the title, if you don't set one                                                                                                                                                                                                |
| `title`              | Shown instead of the file name                                                                                                                                                                                                                                            |
| `subtitle`           | Shown under the title, such as "Asha, 2:41 PM". Android only                                                                                                                                                                                                              |
| `caption`            | Shown below the file, such as the message it came with. Android only                                                                                                                                                                                                      |
| `sourceRect`         | Where the tapped thumbnail is, from `measureInWindow`. The preview grows out of it                                                                                                                                                                                        |
| `externalApp`        | For files that can't be previewed in the app: `'ask'` the user before opening another app (default), `'open'` it right away, or `'never'`. Android only. On iOS these files fail with `E_UNSUPPORTED`. Also used for web pages if no browser can show them inside the app |
| `onClose`            | Called when the preview closes. Not called for files opened in another app                                                                                                                                                                                                |
| `onDownloadProgress` | `{ progress, bytesWritten, totalBytes }` for remote files                                                                                                                                                                                                                 |
| `downloadOptions`    | `headers`, `timeout`, `maxSize`, `cacheFile` and `signal` for remote files                                                                                                                                                                                                |

### Gallery

```jsx
await QuickView.openGallery({
  files: [
    { uri: 'https://example.com/photo.jpg', title: 'Photo' },
    { uri: 'https://example.com/clip.mp4' },
    { uri: 'https://example.com/report.pdf' },
  ],
  index: 0,
  onIndexChange: (index) => console.log('Now showing', index),
  onError: (error, index) => console.log(index, error.code),
  onClose: () => console.log('Closed'),
});
```

- **Files:** each one takes `uri`, `fileName`, `title`, and on Android `subtitle` and `caption`. Types can be mixed.
- **Options:** `sourceRect`, `downloadOptions`, and the callbacks above.
- **Downloads:** the first file is downloaded before the gallery opens, and if that fails `openGallery()` rejects. The others are downloaded when the user is one file away. If one of those fails, its page says so, `onError` is called, and it is tried again on the next visit.
- **Videos** don't start by themselves on Android.
- **Files Android can't show**, such as Word, get a page that says so. Galleries never open another app.

### Embedded in your own screen

```jsx
import { QuickViewEmbed } from 'react-native-quickview';

<QuickViewEmbed
  uri="https://example.com/report.pdf"
  style={{ height: 420, borderRadius: 16 }}
  onLoad={() => console.log('Loaded')}
  onError={(error) => console.log(error.code)}
/>;
```

It needs a size, such as `flex: 1` or a height. It also takes `fileName`, `downloadOptions` and `onDownloadProgress`, and shows a spinner while downloading.

- **Errors:** the view stays empty and calls `onError`, so you can show your own message. On Android, Word and Excel files fail with `E_UNSUPPORTED`. Web pages fail with it on both platforms.
- **`onLoad` on iOS** is called when QuickLook gets the file, which can be a moment before it is drawn.
- **Inside a `ScrollView`:** dragging a PDF or long text scrolls the file, not your screen. Leave some space around it.
- **In lists and chats,** use [`QuickViewThumbnail`](#video-thumbnails) or `getThumbnail()` instead. A full viewer in every row makes scrolling slow.

### In a chat

```jsx
const thumbnail = await QuickView.getThumbnail({
  uri,
  width: 220,
  height: 150,
});

const onPress = () =>
  bubbleRef.current.measureInWindow((x, y, width, height) =>
    QuickView.open({
      uri,
      subtitle: 'Asha, 2:41 PM',
      caption: 'Here is the report',
      sourceRect: { x, y, width, height, borderRadius: 14 },
    })
  );
```

`example/src/ChatScreen.tsx` is a complete chat screen, with upload progress and pasted files.

Call `openClipboard()` and `readClipboard()` only when the user taps something. iOS may ask them for permission, and Android tells them the clipboard was read.

### Picking files and photos

`pick()` opens the phone's own picker. It needs no permission, because the app only gets what the user picks:

```jsx
// Any file
const [file] = await QuickView.pick();

if (file) {
  await QuickView.open({ uri: file.uri, title: file.name });
}

// Several photos or videos
const media = await QuickView.pick({ type: 'media', multiple: true });

// Only PDFs
const pdfs = await QuickView.pick({ mimeTypes: ['application/pdf'] });
```

Each file has a `uri`, `name`, `size` in bytes and `mimeType`. If the user cancels, the list is empty.

- **The files are copies** in QuickView's cache, so you can preview or upload them right away. `clearCache()` deletes the copies, never the originals. Copy a file somewhere else if your app needs to keep it.
- **Photos may include where they were taken.** Remove that before you upload them, if it matters for your app.
- **Names of photos:** Android's photo picker hides the real name, so you get one such as `22.mp4`.
- **Android 12 and older:** `type: 'media'` opens the file picker, showing only photos and videos. This is untested.
- **If Android closes your app while the picker is open**, which can happen when memory is low, the picked files are lost and the user has to pick again.

Using another picker also works. Pass the `uri` it gives you to `open()`, `share()` or `getThumbnail()`. `content://` URIs from Android are fine.

### Video thumbnails

`QuickViewThumbnail` shows your image with a play button. Tapping it plays the video in the native player, and closing the player stops the video.

```jsx
import { QuickViewThumbnail } from 'react-native-quickview';

<QuickViewThumbnail
  uri="https://example.com/clip.mp4"
  thumbnail="https://example.com/clip.jpg"
  onClose={() => console.log('Closed')}
  onError={(error) => console.log(error.code)}
/>;
```

It takes every `open()` option except `sourceRect`, which it sets itself, and these:

| Prop                               | Description                                                                                    |
| ---------------------------------- | ---------------------------------------------------------------------------------------------- |
| `thumbnail`                        | Your image. For local files you can leave it out, and one is created                           |
| `playButton`                       | Whether to show the play button. Defaults to `true` if the file name ends in a video extension |
| `style`                            | Added to the default look: full width, 16:9, with rounded corners                              |
| `playButtonStyle`, `playIconColor` | Restyle the circle and the icon                                                                |
| `renderPlayButton`                 | Replaces the play button with your own. Receives `{ opening }`                                 |
| `accessibilityLabel`               | Defaults to "Play" or "Open" and the file name                                                 |
| `onError`                          | Called with a `QuickViewError` if the file can't be opened                                     |

It works for other files too, without the play button.

### The Android viewer

- **Video:** play, seek, skip 10 seconds, speed from 0.5× to 2×, mute, loop, rotate, and zoom by pinching or double-tapping.
- **Every file:** share, and save to the device. On Android 10 and later saving needs no permission. Older versions ask where to save.

On iOS these controls are QuickLook's own.

### Web links

`open()` and `openClipboard()` accept any `http(s)` link:

- **A link to a file** is downloaded and previewed.
- **A link to a web page** opens inside your app, in Safari's in-app view on iOS or a Chrome Custom Tab on Android. `onClose` works here too.

The server's response decides which one it is. Set `fileName` to always treat a link as a file. Pages open without your `headers`, and `title`, `subtitle`, `caption` and `sourceRect` don't apply to them. `download()` always saves what the link returns, including a page's HTML.

### Your own "Clear downloads" button

Design the button however you like. These two methods do the work:

```jsx
const [size, setSize] = useState(0);

useEffect(() => {
  QuickView.getCacheSize().then(setSize);
}, []);

const clear = async () => {
  await QuickView.clearCache();
  setSize(await QuickView.getCacheSize());
};

<Button
  title={`Clear downloads (${(size / 1e6).toFixed(1)} MB)`}
  onPress={clear}
/>;
```

Only QuickView's own files are deleted, never the user's files or your app's. `example/src/StorageScreen.tsx` is a complete storage screen.

## Supported files

**iOS: 70 file types**, as reported by QuickLook on iOS 27.3. Other iOS versions may differ, so check with `canPreview()`.

**Android: 70 file types** inside the app. Any other file opens in another app on the phone, after asking the user.

| Kind          | iOS                                                                                           | Android                                                                                     |
| ------------- | --------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------- |
| PDF           | `pdf`                                                                                         | `pdf`                                                                                       |
| Images        | `jpg` `jpeg` `png` `gif` `webp` `bmp` `heic` `heif` `tiff` `svg` `ico` `psd` `dng` `avif`     | `jpg` `jpeg` `png` `gif` `webp` `bmp` `svg`, and `heic` `heif` on Android 9 or later        |
| Video         | `mp4` `m4v` `mov` `3gp` `avi`                                                                 | `mp4` `m4v` `mov` `3gp` `webm`                                                              |
| Audio         | `mp3` `m4a` `aac` `wav` `aiff` `caf` `ogg` `flac`                                             | `mp3` `m4a` `aac` `wav` `ogg` `flac`                                                        |
| Office        | `doc` `docx` `xls` `xlsx` `ppt` `pptx` `rtf`                                                  | In another app                                                                              |
| iWork         | `pages` `numbers` `key`                                                                       | In another app                                                                              |
| Text and data | `txt` `text` `log` `csv` `tsv` `json` `xml` `md` `markdown` `html` `htm` `vtt` `diff` `patch` | The same, plus `yaml` `yml` `toml` `ini` `conf` `srt` `properties`                          |
| Source code   | `js` `mjs` `java` `swift` `m` `mm` `h` `c` `cc` `cpp` `hpp` `py` `rb` `php` `sh`              | The same, plus `cjs` `jsx` `ts` `tsx` `css` `scss` `kt` `kts` `cs` `go` `rs` `sql` `gradle` |
| Other         | `zip` `ics` `vcf`                                                                             | In another app                                                                              |

On iOS, QuickLook accepts `avi` and `vtt`, but in our tests it showed only the name and size of the AVI. The VTT displayed on a real iPhone, but was blank in the simulator.

Whether a video or audio file plays also depends on its codecs. Android shows text and code without formatting, and only the first 512 KB.

## Background

Research and planning for this library started in June 2026, more than six months before the 1.0.0 release. The [changelog](CHANGELOG.md) has the timeline, and the [first plan](docs/original-plan.md) is from July 2026.

## Tested on

We opened one sample file of each type in the real viewer and checked a screenshot of it.

| Platform   | Device                           | Result                                                                                                                  |
| ---------- | -------------------------------- | ----------------------------------------------------------------------------------------------------------------------- |
| iOS 27.3   | **iPhone 17 Pro**, release build | 63 of the 64 types tested displayed. `avi` did not. All 18 checks of downloads, errors, thumbnails and the cache passed |
| iOS 27.3   | iPhone 17 simulator              | 62 of the 64 types tested displayed. `avi` and `vtt` did not                                                            |
| Android 16 | Emulator                         | All 70 types displayed                                                                                                  |

The gallery and the embedded view have been tested in the iOS simulator and the Android emulator only.

Not tested on iOS yet: `dng`, `xls`, `ppt`, `pages`, `numbers` and `key`.

## Known limitations

- Remote files are downloaded completely before they open. There is no streaming.
- **Android:** PDFs have no text selection or search, and password-protected PDFs show a message instead.
- **iOS:** QuickLook's own buttons, including Share, can't be hidden or restyled.
- **iOS:** in the simulator, iOS may refuse to read the clipboard without showing its permission prompt. On a real iPhone it asks, and a copied photo was read correctly. Other copied content is untested there.

## Running the example

```sh
yarn
yarn example samples # serves the sample files
yarn example start
yarn example ios
```

## Contributing

- [Development workflow](CONTRIBUTING.md#development-workflow)
- [Sending a pull request](CONTRIBUTING.md#sending-a-pull-request)
- [Code of conduct](CODE_OF_CONDUCT.md)

## Author

Made by **Shubhanshu Barnwal**: [website](https://shubhanshubb.dev), [GitHub](https://github.com/shubhanshubb), [email](mailto:connect@shubhanshubb.dev)

If QuickView saves you time, you can [buy me a coffee](https://buymeacoffee.com/shubhanshubb).

## License

MIT

---

Made with [create-react-native-library](https://github.com/callstack/react-native-builder-bob)
