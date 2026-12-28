# react-native-quickview

Native file previews for React Native: QuickLook on iOS, in-app viewers on Android

> **Coming soon to npm.** The first release is planned for 1 January 2027. So far it has been tested in simulators and emulators only, not on real devices.

- Opens PDFs, images, video, audio and text inside your app. iOS also opens Word, Excel, PowerPoint and iWork files.
- Grows out of the tapped thumbnail. On Android you can drag it down to close.
- Opens links to web pages in the phone's in-app browser.
- Downloads remote files with progress, cancellation, a size limit and a cache.
- Made for chat apps too: thumbnails, sender and caption, and previews of pasted files.
- No JavaScript renderers and no third-party JavaScript dependencies.

## Installation

Not on npm yet. Once it is released:

```sh
npm install react-native-quickview
```

Requires the New Architecture. Developed against React Native 0.89. On iOS it supports Swift Package Manager and CocoaPods.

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

| Method | Result |
| --- | --- |
| `open(options)` | Resolves once the preview is on screen |
| `canPreview({ uri, mimeType })` | Whether this file type can be previewed inside the app |
| `download({ uri, fileName, headers, timeout, maxSize, cacheFile, signal, onProgress })` | The `file://` URI of the local copy |
| `share({ uri })` | Opens the share sheet. On iOS, `false` if the user dismissed it. Android doesn't report that, so it is always `true`. Local files only |
| `getThumbnail({ uri, width, height })` | The `file://` URI of a small image. Fails with `E_UNSUPPORTED` for files that have none. Local files only |
| `hasClipboardContent()` | Whether something was copied. Doesn't read it, so there is no permission prompt |
| `openClipboard(options)` | Previews what was copied. `false` if there was nothing to show |
| `readClipboard()` | A copied link, or a `file://` URI for a copied file, image or text. `null` if there was nothing |
| `getCacheSize()` | Bytes used on the device by downloads, pasted files and thumbnails |
| `clearCache()` | Deletes all of those files from the device |

Pass an `AbortController` signal to cancel a download.

### `open()` options

| Option | Description |
| --- | --- |
| `uri` | An `http(s)` URL of a file or [web page](#web-links), a `file://` URI or an absolute path |
| `fileName` | The name to save a remote file under. Also the title, if you don't set one |
| `title` | Shown instead of the file name |
| `subtitle` | Shown under the title, such as "Asha, 2:41 PM". Android only |
| `caption` | Shown below the file, such as the message it came with. Android only |
| `sourceRect` | Where the tapped thumbnail is, from `measureInWindow`. The preview grows out of it |
| `externalApp` | For files that can't be previewed in the app: `'ask'` the user before opening another app (default), `'open'` it right away, or `'never'`. Android only. On iOS these files fail with `E_UNSUPPORTED`. Also used for web pages if no browser can show them inside the app |
| `onClose` | Called when the preview closes. Not called for files opened in another app |
| `onDownloadProgress` | `{ progress, bytesWritten, totalBytes }` for remote files |
| `downloadOptions` | `headers`, `timeout`, `maxSize`, `cacheFile` and `signal` for remote files |

### In a chat

```jsx
const thumbnail = await QuickView.getThumbnail({ uri, width: 220, height: 150 });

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

<Button title={`Clear downloads (${(size / 1e6).toFixed(1)} MB)`} onPress={clear} />;
```

Only QuickView's own files are deleted, never the user's files or your app's. `example/src/StorageScreen.tsx` is a complete storage screen.

## Supported files

**iOS: 70 file types**, as reported by QuickLook on iOS 27.3. Other iOS versions may differ, so check with `canPreview()`.

**Android: 69 file types** inside the app. Any other file opens in another app on the phone, after asking the user.

| Kind | iOS | Android |
| --- | --- | --- |
| PDF | `pdf` | `pdf` |
| Images | `jpg` `jpeg` `png` `gif` `webp` `bmp` `heic` `heif` `tiff` `svg` `ico` `psd` `dng` `avif` | `jpg` `jpeg` `png` `gif` `webp` `bmp`, and `heic` `heif` on Android 9 or later |
| Video | `mp4` `m4v` `mov` `3gp` `avi` | `mp4` `m4v` `mov` `3gp` `webm` |
| Audio | `mp3` `m4a` `aac` `wav` `aiff` `caf` `ogg` `flac` | `mp3` `m4a` `aac` `wav` `ogg` `flac` |
| Office | `doc` `docx` `xls` `xlsx` `ppt` `pptx` `rtf` | In another app |
| iWork | `pages` `numbers` `key` | In another app |
| Text and data | `txt` `text` `log` `csv` `tsv` `json` `xml` `md` `markdown` `html` `htm` `vtt` `diff` `patch` | The same, plus `yaml` `yml` `toml` `ini` `conf` `srt` `properties` |
| Source code | `js` `mjs` `java` `swift` `m` `mm` `h` `c` `cc` `cpp` `hpp` `py` `rb` `php` `sh` | The same, plus `cjs` `jsx` `ts` `tsx` `css` `scss` `kt` `kts` `cs` `go` `rs` `sql` `gradle` |
| Other | `zip` `ics` `vcf` | In another app |

On iOS, QuickLook accepts `avi` and `vtt`, but in our tests it showed only the name and size of the AVI, and a blank screen for the VTT.

Whether a video or audio file plays also depends on its codecs. Android shows text and code without formatting, and only the first 512 KB.

## Background

Research and planning for this library started in June 2026, more than six months before its first release.

## Tested on

We opened one sample file of each type in the real viewer and checked a screenshot of it.

| Platform | Device | Result |
| --- | --- | --- |
| iOS 27.3 | iPhone 17 simulator | 62 of the 64 types tested displayed. `avi` and `vtt` did not |
| Android 16 | Emulator | All 69 types displayed |

Not tested on iOS yet: `dng`, `xls`, `ppt`, `pages`, `numbers` and `key`.

## Known limitations

- Remote files are downloaded completely before they open. There is no streaming.
- **Android:** PDFs have no text selection or search, and password-protected PDFs show a message instead.
- **iOS:** QuickLook's own buttons, including Share, can't be hidden or restyled.
- **iOS:** reading the clipboard is not confirmed in a real app yet. In the simulator, iOS refused it without showing its permission prompt.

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

## License

MIT

---

Made with [create-react-native-library](https://github.com/callstack/react-native-builder-bob)
