# Changelog

## 1.0.0 (1 January 2027)

The first stable release. QuickView now does more than open one file: it can show, pick, paste, save and share them, all with native code.

```sh
npm install react-native-quickview@latest
```

Then run `pod install` or `npx react-native spm update`, and rebuild the app.

### New components

- **`QuickViewGrid`**: a native grid, mosaic or list of files, with filters, tile shapes, month labels, pinch to zoom and a scroll bar that can be dragged
- **`QuickViewCollage`**: a few photos and videos in one box, with "+3" for the rest. A tap opens the gallery there
- **Your own options in the viewer**: `menuItems`, in a menu or as buttons in the footer
- **`QuickViewMenu`**: the system's own menu on a long press or a tap, with your own options
- **`QuickViewLink`**: finds the link in a message and shows a preview of the page
- **`QuickViewPaste`**: people can paste photos and files into your text box

### New methods

- `save()` puts a file in Photos or Files, `copy()` puts it on the clipboard, and `unzip()` opens a ZIP
- `hasClipboardContent({ onlyNew: true })` is true only once for everything that is copied

### Better previews

- Gallery: a row of thumbnails to slide through
- The grid and the open gallery can load more files as the user gets near the end, with loading tiles
- ZIPs open as folders in the grid
- Password-protected PDFs and ZIPs ask for the password. On Android, PDFs need Android 15 or later
- Damaged files show a message instead of crashing the app
- Android: a basic view for Word documents
- An icon for every file type
- `getThumbnail()` and `QuickViewThumbnail` also make an image for the URL of a video, without downloading all of it
- `QuickViewThumbnail` shows a photo from a URL without a `thumbnail`
- Thumbnails of photos and videos take much less storage

### Good to know

- To let users save photos on iOS, add `NSPhotoLibraryAddUsageDescription` to `Info.plist`
- iOS: a photo closes with its close button, not by pulling it down

The README is much shorter now. Every option is in the [guide](https://github.com/shubhanshubb/react-native-quickview/blob/main/docs/guide.md).

## 0.2.0 (December 2026)

- `openGallery()`: several files in one preview, with swiping between them. Remote files are downloaded as the user gets near them
- `QuickViewEmbed`: a preview inside your own screen, at the size you give it
- `pick()`: lets the user pick files, photos or videos with the phone's own picker, without a permission
- README: screenshots

## 0.1.1 (December 2026)

- README update. No code changes

## 0.1.0 (December 2026)

Early release, to get feedback before 1.0.0.

- Previews on iOS with QuickLook, and on Android with built-in viewers for images, PDF, SVG, text, video and audio
- Downloads with progress, cancellation, a size limit and a cache
- Sharing, thumbnails, clipboard previews and web page links
- `QuickViewThumbnail`, a thumbnail with a play button that opens the native player
- `getCacheSize()` and `clearCache()`
- Files from Android document pickers (`content://` URIs)
- Swift Package Manager and CocoaPods

## Before 0.1.0

- **December 2026:** the library was built, and tested in simulators and on an iPhone 17 Pro
- **July 2026:** [first plan](docs/original-plan.md) written
- **June 2026:** research started
