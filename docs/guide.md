# QuickView guide

Every option, for when the [README](../README.md) isn't enough.

- [Permissions](#permissions)
- [Troubleshooting](#troubleshooting)
- [Open one file](#open-one-file)
- [Gallery](#gallery)
- [Grid](#grid)
- [Collage](#collage)
- [Chat](#chat)
- [Embedded preview](#embedded-preview)
- [Video thumbnail](#video-thumbnail)
- [Your own options in the viewer](#your-own-options-in-the-viewer)
- [Menus](#menus)
- [Other things it can do](#other-things-it-can-do)
- [Damaged and locked files](#damaged-and-locked-files)
- [Supported files](#supported-files)
- [Known limitations](#known-limitations)

## Permissions

Viewing files, playing video and audio, thumbnails and picking files need no permission.

- **Downloading:** Android needs `INTERNET`, which the library adds.
- **Saving a photo or video:** iOS needs `NSPhotoLibraryAddUsageDescription`. Android needs nothing.
- **Pasting:** iOS asks the user by itself. Android tells the user.

The library includes Apple's privacy manifest.

This library doesn't take photos, and doesn't read the user's photo library. If your app does, it needs its own permissions for that.

## Troubleshooting

- **The native module `Quickview` can't be found:** repeat steps 1 and 3 of the [setup](../README.md#setup). Also check that you aren't using Expo Go.
- **`http://` links fail, but `https://` links work:** both systems block plain `http`. Use `https`, or allow your server in `NSAppTransportSecurity` on iOS and a network security config on Android.
- **`E_HTTP`:** the server returned an error. Files behind a login need `downloadOptions: { headers }`.
- **`E_UNSUPPORTED`:** this type can't be previewed on this device. Check first with `canPreview()`.
- **The app closes when saving a photo on iOS:** `NSPhotoLibraryAddUsageDescription` is missing.

## Open one file

```jsx
import QuickView, { QuickViewError } from 'react-native-quickview';

try {
  await QuickView.open({
    uri: 'https://example.com/report.pdf',
    onClose: () => console.log('Closed'),
  });
} catch (error) {
  if (error instanceof QuickViewError) {
    console.log(error.code); // Such as E_HTTP
  }
}
```

`uri` can be a web address, a `file://` URI, a path, or a `content://` URI on Android. Remote files are downloaded first.

### All options

- `uri`: the file or web page.
- `fileName`: the name to save a remote file under. Also the title, if you don't set one.
- `title`: shown instead of the file name.
- `subtitle`: under the title, such as "Asha, 2:41 PM". Android only.
- `caption`: below the file, such as the message it came with. Android only.
- `sourceRect`: where the tapped thumbnail is, from `measureInWindow`. The preview grows out of it.
- `externalApp`: for files that can't be previewed in the app. `'ask'` the user before opening another app (default), `'open'` it right away, or `'never'`. Android only.
- `showErrors`: a short message on the screen if it can't be opened. Default: `true`. The error is thrown either way.
- `onClose`: the preview was closed.
- `onDownloadProgress`: `{ progress, bytesWritten, totalBytes }`.
- `downloadOptions`: `headers`, `timeout`, `maxSize`, `cacheFile` and `signal`.

## Gallery

```jsx
await QuickView.openGallery({
  files: [
    { uri: 'https://example.com/photo.jpg', title: 'Photo' },
    { uri: 'https://example.com/clip.mp4' },
    { uri: 'https://example.com/report.pdf' },
  ],
  index: 0,
});
```

Swipe between the files, or slide the row of thumbnails. Set `showThumbnails: false` to hide the row.

**Load more from your API.** This is called a few files before the end:

```jsx
await QuickView.openGallery({
  files: firstPage,
  onEndReached: async () => await api.nextPage(), // [] when there are no more
});
```

### All options

- `files`: each one takes `uri`, `fileName`, `title` and `thumbnail`, and on Android `subtitle` and `caption`.
- `index`: the file to open first.
- `showThumbnails`, `showErrors`: default `true`.
- `onEndReached`: return the next files.
- `onIndexChange(index)`, `onClose()`, `onDownloadProgress(progress)`.
- `onError(error, index)`: a file couldn't be downloaded while the gallery was open. It is tried again on the next visit.
- `downloadOptions`: for every remote file, so your headers go to all of their servers.
- `sourceRect`: see [Open one file](#open-one-file).

A file is downloaded when the user is one file away from it.

## Grid

```jsx
import { QuickViewGrid } from 'react-native-quickview';

<QuickViewGrid files={files} style={{ flex: 1 }} />;
```

Tapping a file opens the gallery, and closing it goes back to the right tile. A ZIP opens as a folder. A link opens in the in-app browser.

**Choose a look**

```jsx
<QuickViewGrid files={files} layout="grid" tileShape="circle" columns={4} />
<QuickViewGrid files={files} layout="mosaic" />
<QuickViewGrid files={files} layout="list" />
```

**Let the user filter by type**

```jsx
<QuickViewGrid files={files} showFilterBar />
```

**Load more from your API**

```jsx
<QuickViewGrid
  files={files}
  loadingMore={isLoading}
  onEndReached={loadNextPage}
/>
```

`loadingMore` shows grey tiles with a moving light. Add the new files to the end of `files`. It works in the open gallery too.

**Show months, like a photo app**

```jsx
<QuickViewGrid files={[{ uri, date: '2026-12-24' }]} />
```

### All props

Each file takes what a gallery file takes, and:

- `thumbnail`: a small image. Without it, photos are downloaded in full, and other remote files show an icon.
- `date`: shows a label where each month begins. Sort the files by date first.
- `kind`: `'image'`, `'video'`, `'audio'`, `'link'` or `'document'`, if the address has no extension.

Look:

- `layout`: `'grid'` (default), `'mosaic'` or `'list'`.
- `columns`: 1 to 15. Default: 3. The user can pinch to change it.
- `tileShape`: `'square'` (default), `'rounded'` or `'circle'`.
- `cornerRadius`, `spacing`, `tileColor`: your own values.
- `showScrollBar`: a bar that can be dragged. Default: `true`.
- `formatDate(date)`: your own text for the date labels.

Filter:

- `filter`: `'all'` or one kind.
- `showFilterBar`, `filterLabels`, `onFilterChange(filter)`.

Events:

- `onFilePress(file, index)`: replaces opening the gallery.
- `onEndReached()`, `onIndexChange(index)`, `onClose()`, `onError(error, index)`.
- `onMenuItemPress(id, file, index)`, `onMenuActionComplete(action, file, index)`.

Other:

- `menuActions`, `menuItems`, `menuLabels`: see [Menus](#menus).
- `linkPreviews`: loads the title and image of links from their pages. Default: `true`.
- `showErrors`, `showThumbnails`, `downloadOptions`, `backLabel`.

## Collage

```jsx
import { QuickViewCollage } from 'react-native-quickview';

<QuickViewCollage files={[{ uri: photo }, { uri: video }]} />;
```

Shows up to four photos and videos in one box, and "+3" on the last one if there are more. A tap opens the gallery at that file. The gallery has all of the files.

**Your own style**

```jsx
<QuickViewCollage
  files={files}
  spacing={6}
  style={{ borderRadius: 24, borderWidth: 2, borderColor: '#1565D8' }}
  tileStyle={{ borderRadius: 12 }}
/>
```

To show what the user picks:

```jsx
const files = await QuickView.pick({ type: 'media', multiple: true });
```

### All props of QuickViewCollage

- `files`: the same as in the [gallery](#gallery). A video without a `thumbnail` gets one, also from a URL.
- `maxTiles`: from 1 to 5. Default: 4.
- `spacing`: between the tiles. Default: 2.
- `style`: the box. The default is full width, 4:3, with rounded corners.
- `tileStyle`, `tileColor`, `moreTextStyle`: each tile, the color behind it, and the "+3".
- `menuActions`, `menuItems`, `menuLabels`: what a long press shows, as in [menus](#menus). Default: Share, Save and Copy. `menuActions={[]}` removes those. [The viewer](#your-own-options-in-the-viewer) has your options too.
- `onMenuItemPress(id, file, index)`, `onMenuActionComplete(action, file, index)`.
- `onFilePress(file, index)`: replaces opening the gallery.
- `onIndexChange`, `onEndReached`, `onClose`, `onDownloadProgress`, `onError`.
- `showErrors`, `showThumbnails`, `downloadOptions`. The headers in `downloadOptions` aren't used to make video thumbnails, so pass a `thumbnail` for videos that need them.

## Chat

**Links in messages**

```jsx
import { QuickViewLink } from 'react-native-quickview';

<QuickViewLink text={message.text} />;
```

It finds the first link in the text and shows a card with its image and title. If there is no link, it shows nothing.

To make the card, the app visits the page. The site can see that, so ask yourself if that is fine for links that other people send.

**A file in a message**

```jsx
const thumbnail = await QuickView.getThumbnail({
  uri,
  width: 220,
  height: 150,
});
```

**Pasted files**

Put your text box in `QuickViewPaste`. A long press on it then offers Paste for a copied photo or file too, not only for text:

```jsx
import { QuickViewPaste } from 'react-native-quickview';

<QuickViewPaste onPaste={(file) => setAttachment(file)}>
  <TextInput value={text} onChangeText={setText} />
</QuickViewPaste>;
```

- `file` has the same `uri`, `name`, `size` and `mimeType` as a [picked file](#about-picked-files).
- Text is pasted into the text box as usual.
- On Android it also takes GIFs, stickers and pictures from the keyboard.

For a paste button of your own:

```jsx
await QuickView.openClipboard(); // A copied file, photo, text or link
```

Call it only when the user taps something, because iOS asks them for permission.

`example/src/ChatScreen.tsx` is a complete chat screen.

### All props of QuickViewLink

- `text`: a message, or `uri`: an address.
- `title`: replaces the title of the page.
- `onPress`: replaces opening the in-app browser.
- `style`, `titleStyle`, `hostStyle`.
- `showErrors`, `onError(error)`.

`findLink(text)` returns only the address, or `null`.

## Embedded preview

```jsx
import { QuickViewEmbed } from 'react-native-quickview';

<QuickViewEmbed
  uri="https://example.com/report.pdf"
  style={{ height: 420, borderRadius: 16 }}
/>;
```

It needs a size, such as `flex: 1` or a height.

### Good to know

- It also takes `fileName`, `downloadOptions`, `onDownloadProgress`, `onLoad` and `onError`.
- Web pages, and types that can't be previewed, call `onError` with `E_UNSUPPORTED`. The view stays empty, so you can show your own message.
- Inside a `ScrollView`, dragging a PDF scrolls the file, not your screen. Leave some space around it.
- In lists, use a thumbnail instead. A full viewer in every row makes scrolling slow.
- On iOS, `onLoad` is called when QuickLook gets the file, which can be a moment before it is drawn.

## Video thumbnail

```jsx
import { QuickViewThumbnail } from 'react-native-quickview';

<QuickViewThumbnail
  uri="https://example.com/clip.mp4"
  thumbnail="https://example.com/clip.jpg"
/>;
```

Tapping it plays the video in the native player. Closing the player stops it. Your screen needs no modal and no video component.

**Sideways video:** on Android, the player has a button for it. On iOS, the video turns with the phone if your app allows landscape: turn on Landscape Left and Landscape Right for your app's target in Xcode, under **General > Deployment Info**. Your other screens can then turn too.

### All props

It takes every option of `open()` except `sourceRect`, and:

- `thumbnail`: your image. Without it, photos show themselves, and one is created for local files and for videos.
- `playButton`: whether to show the button. Default: `true` for videos.
- `style`, `playButtonStyle`, `playIconColor`.
- `renderPlayButton({ opening })`: your own button.
- `accessibilityLabel`, `onError(error)`.

## Your own options in the viewer

```jsx
await QuickView.openGallery({
  files,
  menuItems: [
    { id: 'favourite', title: 'Favourite', icon: 'heart' },
    {
      id: 'comment',
      title: 'Comment',
      icon: 'text.bubble',
      closesViewer: true,
    },
    { id: 'delete', title: 'Delete', icon: 'trash', destructive: true },
  ],
  onMenuItemPress: (id, file, index) => console.log(id, file.uri),
});
```

They are behind a button with three dots. This works in `open()`, `openGallery()`, `QuickViewGrid`, `QuickViewCollage` and `QuickViewThumbnail`. The grid and the collage show the same options on a long press.

- `menuPlacement`: `'menu'` (default), or `'footer'` for buttons at the bottom, as in Apple's Photos. Your options come first, and the last destructive one has a button of its own. On iOS, what doesn't fit goes behind three dots. Buttons show the `icon`. On Android, these have one: `square.and.arrow.up`, `square.and.arrow.down`, `doc.on.doc`, `pencil`, `trash`, `text.bubble`, `heart`, `star` and `info.circle`. Others show their `title`.
- `closesViewer`: closes the viewer before `onMenuItemPress` is called. Use it if the option opens a screen of your app, which would be behind the viewer otherwise.
- `menuActions`: default on iOS: `['save', 'copy']`, with Save to Gallery for photos and videos. Default on Android: none, because Save and Share have their own buttons there. `[]` removes them.
- `menuLabels`: translations.
- `onMenuItemPress`: gets `(id)` in `open()` and the thumbnail, and `(id, file, index)` elsewhere.
- `onMenuActionComplete(action)`, or `(action, file, index)`.
- `showThumbnails: false` hides the gallery's row of small images.

QuickLook's own Share button on iOS can't be removed.

## Menus

```jsx
import { QuickViewMenu } from 'react-native-quickview';

<QuickViewMenu
  file={{ uri }}
  menuItems={[
    { id: 'reply', title: 'Reply', icon: 'arrowshape.turn.up.left' },
    { id: 'delete', title: 'Delete', icon: 'trash', destructive: true },
  ]}
  onMenuItemPress={(id) => console.log(id)}
>
  <Bubble />
</QuickViewMenu>;
```

A long press opens the system's own menu with Share, Save and Copy, and your options below. The grid has the same menu.

**A menu list on a button:** use `openOn="press"` and leave out `file`. It then shows only your own options:

```jsx
<QuickViewMenu
  openOn="press"
  menuItems={[
    { id: 'edit', title: 'Edit', icon: 'pencil' },
    { id: 'delete', title: 'Delete', icon: 'trash', destructive: true },
  ]}
  onMenuItemPress={(id) => console.log(id)}
>
  <Text>Options</Text>
</QuickViewMenu>
```

### All props

- `file`: `{ uri, fileName }`. Remote files are downloaded when needed.
- `openOn`: `'longPress'` (default) or `'press'`.
- `menuActions`: which of `'share'`, `'save'` and `'copy'` to show.
- `menuItems`: `id`, `title`, `icon` and `destructive`. The icon is the name of an SF Symbol, and only shows on iOS.
- `menuLabels`: translations.
- `onMenuItemPress(id)`, `onMenuActionComplete(action)`, `onError(error)`.
- `showErrors`, `downloadOptions`, `style`.

## Other things it can do

**Pick files or photos,** without a permission:

```jsx
const [file] = await QuickView.pick();
const photos = await QuickView.pick({ type: 'media', multiple: true });
const pdfs = await QuickView.pick({ mimeTypes: ['application/pdf'] });
```

**Download, then share, save or copy:**

```jsx
const uri = await QuickView.download({ uri: 'https://example.com/photo.jpg' });

await QuickView.share({ uri });
await QuickView.save({ uri }); // To Photos, Files or Downloads
await QuickView.copy({ uri });
```

**Open a ZIP:**

```jsx
const files = await QuickView.unzip({ uri, password }); // [{ uri, path, size }]
```

**Your own "Clear downloads" button:**

```jsx
const bytes = await QuickView.getCacheSize();
await QuickView.clearCache();
```

This deletes only QuickView's copies, never the user's files. `example/src/StorageScreen.tsx` is a complete storage screen.

### All methods

- `open(options)`: resolves once the preview is on the screen.
- `openGallery(options)`: several files.
- `canPreview({ uri, mimeType })`: whether this type opens inside the app.
- `download({ uri, fileName, headers, timeout, maxSize, cacheFile, signal, onProgress })`: the `file://` URI of the copy. Pass an `AbortController` signal to cancel.
- `share({ uri })`: on iOS, `false` if the user closed the sheet. Android doesn't report that, so it is always `true`.
- `save({ uri })`: `false` if the user cancelled.
- `copy({ uri })`: puts the file on the clipboard.
- `unzip({ uri, password })`: every file in a ZIP. Fails with `E_PASSWORD` if it needs one, or if yours is wrong.
- `pick({ type, multiple, mimeTypes })`: each file has a `uri`, `name`, `size` and `mimeType`. Empty if the user cancels.
- `getThumbnail({ uri, width, height })`: the `file://` URI of a small image, of a local file or the URL of a video. Fails with `E_UNSUPPORTED` if there is none.
- `hasClipboardContent({ onlyNew })`: doesn't read it, so nobody is asked for permission. With `onlyNew`, `true` only once for everything that is copied.
- `openClipboard(options)`: `false` if there was nothing to show.
- `readClipboard()`: a copied link, or a `file://` URI. `null` if there was nothing.
- `getCacheSize()`, `clearCache()`.

`share`, `save`, `copy` and `unzip` need a local file, and so does `getThumbnail` unless it is a video. Call `download()` first.

### About picked files

- They are copies in QuickView's cache. Copy a file somewhere else if your app needs to keep it.
- Photos may include where they were taken. Remove that before uploading, if it matters for your app.
- Android's photo picker hides the real name, so you get one such as `22.mp4`.
- On Android 12 and older, `type: 'media'` opens the file picker. This is untested.
- If Android closes your app while the picker is open, the user has to pick again.
- Another picker also works. Pass its `uri` to QuickView.

### About web links

`open()` takes any link. The server's response decides what happens:

- **A file** is downloaded and previewed.
- **A web page** opens in Safari's in-app view on iOS, or a Chrome Custom Tab on Android, without your `headers`.

Set `fileName` to always treat a link as a file.

## Damaged and locked files

- **Damaged:** the user sees a short message, and your app keeps running. Set `showErrors: false` to show your own for errors when opening.
- **Locked PDF or ZIP:** the user is asked for the password. On Android, PDFs need Android 15 or later for that. Older versions show a message.
- **Locked Word files:** Android shows a message and a button to open another app. Untested on iOS.

### Error codes

- `E_BUSY`: a preview or picker is already open.
- `E_CANCELLED`: the user or your app cancelled it.
- `E_FILE_NOT_FOUND`: the local file isn't there.
- `E_HTTP`: the server returned an error.
- `E_INVALID_URI`: the address can't be used.
- `E_IO`: the file couldn't be read or written, or is damaged.
- `E_NETWORK`: no connection, or it took too long.
- `E_NO_VIEW_CONTROLLER`: your app isn't on the screen.
- `E_PASSWORD`: the ZIP needs a password, or this one is wrong.
- `E_PERMISSION`: the user didn't allow it.
- `E_TOO_LARGE`: over your `maxSize`, or a ZIP that is too large.
- `E_UNSUPPORTED`: this type can't be shown.
- `E_UNKNOWN`: anything else.

## Supported files

**iOS: 70 types.** Reported by QuickLook on iOS 27.3.

- **PDF:** `pdf`
- **Images:** `jpg` `jpeg` `png` `gif` `webp` `bmp` `heic` `heif` `tiff` `svg` `ico` `psd` `dng` `avif`
- **Video:** `mp4` `m4v` `mov` `3gp` `avi`
- **Audio:** `mp3` `m4a` `aac` `wav` `aiff` `caf` `ogg` `flac`
- **Office:** `doc` `docx` `xls` `xlsx` `ppt` `pptx` `rtf`
- **iWork:** `pages` `numbers` `key`
- **Text:** `txt` `text` `log` `csv` `tsv` `json` `xml` `md` `markdown` `html` `htm` `vtt` `diff` `patch`
- **Code:** `js` `mjs` `java` `swift` `m` `mm` `h` `c` `cc` `cpp` `hpp` `py` `rb` `php` `sh`
- **Other:** `zip` `ics` `vcf`

**Android: 71 types.** Other files open in another app, after asking the user.

- **PDF:** `pdf`
- **Images:** `jpg` `jpeg` `png` `gif` `webp` `bmp` `svg`, and `heic` `heif` on Android 9 or later
- **Video:** `mp4` `m4v` `mov` `3gp` `webm`
- **Audio:** `mp3` `m4a` `aac` `wav` `ogg` `flac`
- **Word:** `docx`, in a basic view: text, lists, tables and pictures, without the page layout
- **Text:** the same as iOS, plus `yaml` `yml` `toml` `ini` `conf` `srt` `properties`
- **Code:** the same as iOS, plus `cjs` `jsx` `ts` `tsx` `css` `scss` `kt` `kts` `cs` `go` `rs` `sql` `gradle`

In the grid, `zip` opens as a folder on both.

### Exceptions

- Other iOS versions may differ. Check with `canPreview()`.
- iOS accepts `avi` and `vtt`, but in our tests `avi` showed only its name and size, and `vtt` was blank in the simulator.
- Whether a video or audio file plays also depends on its codecs.
- Android shows text and code without colours, and only the first 512 KB.
- ZIPs over 2 GB unpacked, or with more than 10,000 files, are refused.

## Known limitations

- Remote files are downloaded completely before they open. Video streaming is planned.
- **Android:** PDFs have no text selection or search.
- **iOS:** QuickLook's own buttons, including Share, can't be hidden or restyled.
- **iOS:** A preview closes with its close button. Pulling a photo down only makes it bounce, because QuickLook doesn't pass that gesture on (seen on iOS 27.3).
- **React Native 0.79 and older** doesn't work.
