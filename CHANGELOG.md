# Changelog

## 1.0.0 (1 January 2027)

The public release.

- `QuickViewGrid`: a native grid, mosaic or list of files, with filters, tile shapes, month labels, pinch to zoom and a scroll bar that can be dragged
- `QuickViewMenu`: the system's own menu on a long press or a tap, with your own options
- `QuickViewLink`: finds the link in a message and shows a preview of the page
- Gallery: a row of thumbnails to slide through
- `QuickViewPaste`: people can paste photos and files into your text box
- Pagination in the grid and the open gallery, with loading tiles
- `save()`, `copy()` and `unzip()`
- ZIPs open as folders in the grid
- Password-protected PDFs and ZIPs
- Android: a basic view for Word documents
- Damaged files show a message on both platforms
- An icon for every file type
- A much shorter README, with the details in a [guide](docs/guide.md)

## 0.2.0 (December 2026)

- `openGallery()`: several files in one preview, with swiping between them. Remote files are downloaded as the user gets near them
- `QuickViewEmbed`: a preview inside your own screen, at the size you give it
- `pick()`: lets the user pick files, photos or videos with the phone's own picker, without a permission
- README: screenshots

## 0.1.1 (December 2026)

- The README now says that 0.1.x is a beta. No code changes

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
