> **Outdated, kept for history.** This is the first plan for the library, from 11 July 2026. Much of it changed before the code was written, and some of its claims turned out to be wrong. See the [README](../README.md) for what the library does today. Two lines about local files were removed.

# React Native QuickView - Implementation Plan

**Project Name:** react-native-quickview
**Status:** Foundation Created, Ready for Implementation
**Created:** 2026-07-11
**Architecture:** Native-First (iOS QuickLook + Android Quick View)

---

## Project Vision

Universal file viewer for React Native that provides **native-feeling file previews** for 300+ formats using platform-native viewers (iOS QuickLook, Android Quick View/Intent system).

**Inspiration:** macOS QuickLook - instant, beautiful, **native** file previews

**Key Principle:** 100% native rendering - no JavaScript-based viewers. Everything delegates to platform APIs for authentic native feel.

---

## What's Been Created So Far

✅ **Project Structure**
- Git repository initialized (main branch)
- Directory structure: `src/{components,viewers,core,types,utils,constants,__tests__}`

✅ **Configuration Files**
- `package.json` - Complete with metadata, scripts, dependencies
- `tsconfig.json` - TypeScript strict mode configuration
- `tsconfig.build.json` - Build-specific TypeScript config

✅ **Type System** (4 files in `src/types/`)
- `file.ts` - File detection types (FileInfo, MagicBytesSignature, DownloadProgress, etc.)
- `viewer.ts` - Viewer types (ViewerProps, ViewerCapabilities, ViewerRegistration, etc.)
- `plugin.ts` - Plugin system types (ViewerPlugin, IPluginRegistry, etc.)
- `quickview.ts` - Main component types (QuickViewProps, QuickViewConfig, QuickViewState, etc.)

---

## Core Architecture - NATIVE FIRST

### Native Viewer Strategy

```
Primary: Native Platform Viewers (300+ formats)
  ├─ iOS: QuickLook Framework
  │   ├─ QLPreviewController (full-screen modal)
  │   ├─ QLPreviewView (embedded preview - iOS 15+)
  │   └─ Supports 100+ formats natively
  │
  ├─ Android: Quick View / Intent System
  │   ├─ Quick View API (Android 7.0+)
  │   ├─ DocumentsContract for preview
  │   ├─ Intent delegation to installed apps
  │   └─ WebView fallback for web formats
  │
  └─ Shared Features:
      ├─ Gesture support (native zoom/pan)
      ├─ Native animations
      ├─ System-level rendering
      ├─ Hardware acceleration
      └─ Platform consistency

Fallback: External Apps
  ├─ iOS: UIDocumentInteractionController
  ├─ Android: Intent.ACTION_VIEW
  └─ Share sheet integration
```

### iOS QuickLook Native Formats (100+)

**Documents:**
- PDF, Pages, Keynote, Numbers
- Word (DOC, DOCX), Excel (XLS, XLSX), PowerPoint (PPT, PPTX)
- RTF, TXT, CSV

**Images:**
- JPG, PNG, GIF, HEIC, HEIF, TIFF, BMP, ICO, WebP
- RAW formats (CR2, NEF, ARW, DNG, etc.)
- PSD (Photoshop)

**Media:**
- MP4, MOV, M4V, AVI, MKV
- MP3, M4A, WAV, AIFF, AAC, FLAC

**Code/Data:**
- HTML, XML, JSON, YAML
- Source code (Swift, Obj-C, JS, Python, etc.)
- Markdown, RSS

**Archives:**
- ZIP (preview contents)

**3D Models:**
- USDZ (AR Quick Look)
- OBJ, STL

### Android Quick View / Intent Formats (200+)

**Documents:**
- PDF (built-in since Android 5.0)
- Office formats (if Google Docs/Drive installed)
- TXT, CSV, RTF

**Images:**
- JPG, PNG, GIF, WebP, BMP, HEIC
- SVG (via WebView)

**Media:**
- MP4, 3GP, WebM, MKV
- MP3, OGG, WAV, AAC, FLAC

**Code/Data:**
- HTML (WebView)
- JSON, XML, TXT
- Markdown (via WebView rendering)

**Archives:**
- ZIP (with installed file manager)

---

## What Needs to Be Built

### Phase 1: Native Modules (Critical)

1. **iOS QuickLook Bridge** (`ios/QuickViewModule.swift`)
   - Objective-C/Swift module
   - QLPreviewController integration (modal)
   - QLPreviewView integration (embedded - iOS 15+)
   - QLPreviewItem implementation
   - Support for local + remote files
   - Download progress callbacks
   - Error handling

2. **Android Quick View Bridge** (`android/QuickViewModule.kt`)
   - Kotlin/Java module
   - Quick View API integration (Android 7.0+)
   - Intent.ACTION_VIEW delegation
   - DocumentsContract integration
   - FileProvider setup for secure file sharing
   - WebView fallback for HTML/Markdown
   - Download handling
   - MIME type resolution

3. **Native Type Specs** (`src/specs/`)
   - TurboModule/Fabric specs (for New Architecture)
   - Codegen for type safety
   - Platform interface definitions

### Phase 2: Download & File Management

4. **Download Manager** (`src/core/download/`)
   - Native download using URLSession (iOS) / DownloadManager (Android)
   - Progress callbacks to JS
   - Cache management (LRU cache)
   - Background download support
   - Resume capability
   - File verification (checksums)

5. **File System Bridge** (`src/core/filesystem/`)
   - Temporary file management
   - Cache directory handling
   - File cleanup utilities
   - Storage permission handling (Android)

6. **MIME Type Resolver** (`src/core/mime/`)
   - Extension to MIME mapping (300+ formats)
   - Platform MIME detection
   - Content-Type header parsing
   - Fallback MIME types

### Phase 3: Core Systems (JS Layer)

7. **File Type Detector** (`src/core/detector/`)
   - Extension parser
   - MIME type detection
   - Platform capability checker
   - Format support matrix

8. **Extension Database** (`src/constants/extensions.ts`)
   - 300+ file extensions mapped to:
     - MIME types
     - Platform support (iOS/Android)
     - Fallback strategies
     - Display names

9. **Error Handling System** (`src/core/errors/`)
   - Native error translation
   - User-friendly messages
   - Retry logic
   - Fallback strategies

### Phase 4: React Components (JS Layer)

10. **QuickView Component** (`src/components/QuickView.tsx`)
    - Main public API
    - Native module orchestration
    - Loading states
    - Error handling
    - Remote file downloads
    - Two modes:
      - `modal` - Full-screen native preview
      - `embedded` - Inline preview (iOS 15+ only)

11. **QuickViewModal Component** (`src/components/QuickViewModal.tsx`)
    - Modal wrapper around native preview
    - Animation support
    - Gesture dismissal
    - Share button integration

12. **QuickViewEmbed Component** (`src/components/QuickViewEmbed.ios.tsx`)
    - iOS 15+ embedded preview
    - Uses QLPreviewView via UIViewRepresentable
    - Gesture support
    - Custom styling

13. **Error Components** (`src/components/ErrorView.tsx`)
    - Platform-specific error messages
    - "Open in external app" button
    - Retry functionality
    - Fallback options

14. **Loading Components** (`src/components/LoadingView.tsx`)
    - Download progress indicator
    - Platform-native activity indicators
    - Cancel download button

### Phase 5: Platform Features

15. **Share Integration** (`src/features/share/`)
    - iOS: UIActivityViewController
    - Android: Intent.ACTION_SEND
    - Native share sheet

16. **Print Support** (`src/features/print/`)
    - iOS: UIPrintInteractionController
    - Android: PrintManager
    - Preview before print

17. **Thumbnail Generator** (`src/features/thumbnails/`)
    - iOS: QLThumbnailGenerator
    - Android: ThumbnailUtils
    - Cache thumbnails

### Phase 6: Advanced Features

18. **Background Downloads** (`src/features/background/`)
    - iOS: URLSessionDownloadTask with background config
    - Android: DownloadManager with notifications
    - Progress notifications

19. **File Security** (`src/features/security/`)
    - File encryption for sensitive docs
    - Secure storage
    - Auto-cleanup on app close

20. **Offline Support** (`src/features/offline/`)
    - Smart caching
    - Cache size limits
    - LRU eviction
    - Manual cache management API

### Phase 7: Testing & Documentation

21. **Test Suite** (`src/__tests__/`)
    - Unit tests for JS layer
    - Native module mocks
    - Integration tests
    - E2E tests with Detox
    - 80%+ coverage target

22. **Example App** (`example/`)
    - React Native 0.76.5 demo app
    - All file types demonstrated
    - Remote file examples
    - Download progress demo
    - Error handling demo
    - Modal vs Embedded modes

23. **Documentation**
    - README.md with platform capabilities
    - Native setup guide
    - Supported formats matrix
    - Migration guide from react-native-file-viewer

---

## API Design (Native-First)

### Basic Usage

```tsx
import { QuickView } from 'react-native-quickview';

// Simple modal preview (both platforms)
<QuickView
  uri="file:///path/to/document.pdf"
  mode="modal" // Default
/>

// Embedded preview (iOS 15+ only, fallback to modal on Android)
<QuickView
  uri="https://example.com/report.xlsx"
  mode="embedded"
  style={{ flex: 1 }}
  onLoadEnd={(fileInfo) => console.log('Loaded:', fileInfo)}
  onError={(error) => console.error('Failed:', error)}
/>

// Remote file with download progress
<QuickView
  uri="https://example.com/large-video.mp4"
  onDownloadProgress={(progress) => {
    console.log(`${progress.progress}% downloaded`);
  }}
  onLoadStart={() => console.log('Starting download...')}
/>
```

### Imperative API

```tsx
import QuickView from 'react-native-quickview';

// Open modal preview programmatically
QuickView.open({
  uri: 'https://example.com/document.pdf',
  fileName: 'Document.pdf', // Optional
  onClose: () => console.log('Preview closed'),
});

// Check if file can be previewed
const canPreview = await QuickView.canPreview({
  uri: 'file:///path/to/file.xyz',
  mimeType: 'application/xyz', // Optional
});

// Get supported formats for current platform
const formats = QuickView.getSupportedFormats(); // ['pdf', 'jpg', ...]

// Open in external app
QuickView.openExternal({
  uri: 'file:///path/to/document.pdf',
});

// Share file
QuickView.share({
  uri: 'file:///path/to/document.pdf',
  subject: 'Check this out', // iOS only
  message: 'Sharing document',
});

// Generate thumbnail
const thumbnailUri = await QuickView.getThumbnail({
  uri: 'file:///path/to/document.pdf',
  size: { width: 200, height: 200 },
  page: 1, // For multi-page docs
});

// Download remote file
const localPath = await QuickView.download({
  uri: 'https://example.com/file.pdf',
  onProgress: (progress) => console.log(progress),
});

// Clear cache
await QuickView.clearCache();
```

### Component Props

```tsx
interface QuickViewProps {
  // Required
  uri: string; // Local or remote

  // Mode
  mode?: 'modal' | 'embedded'; // Default: 'modal'

  // Optional metadata
  fileName?: string;
  mimeType?: string;

  // Styling (embedded mode only)
  style?: ViewStyle;

  // Callbacks
  onLoadStart?: () => void;
  onLoadEnd?: (fileInfo: FileInfo) => void;
  onError?: (error: QuickViewError) => void;
  onDownloadProgress?: (progress: DownloadProgress) => void;
  onClose?: () => void; // Modal mode only

  // Configuration
  showShareButton?: boolean; // iOS: default true, Android: varies
  showPrintButton?: boolean; // iOS only, default true
  enableGestures?: boolean; // Default: true (native gestures)
  cacheFile?: boolean; // Cache downloaded files, default: true

  // Download options
  downloadOptions?: {
    headers?: Record<string, string>;
    timeout?: number; // milliseconds
    maxSize?: number; // bytes
  };
}
```

---

## Technical Stack (Native-First)

| Component | iOS | Android |
|-----------|-----|---------|
| **Preview** | QuickLook Framework | Quick View API / Intent |
| **Embedded** | QLPreviewView (iOS 15+) | Custom WebView (HTML/PDF) |
| **Download** | URLSession | DownloadManager |
| **File Provider** | FileManager | FileProvider |
| **Share** | UIActivityViewController | Intent.ACTION_SEND |
| **Thumbnails** | QLThumbnailGenerator | ThumbnailUtils |
| **JS Bridge** | Swift TurboModule | Kotlin TurboModule |
| **Type Safety** | TypeScript Strict | TypeScript Strict |
| **Build Tool** | Builder Bob + CocoaPods | Builder Bob + Gradle |
| **Testing** | Jest + Detox | Jest + Detox |

---

## Native Module Architecture

### iOS Module Structure

```
ios/
├── QuickViewModule.swift          # Main TurboModule
├── QuickViewPreviewController.swift # QLPreviewController wrapper
├── QuickViewEmbedView.swift       # QLPreviewView wrapper (iOS 15+)
├── QuickViewDownloader.swift      # URLSession download manager
├── QuickViewThumbnails.swift      # QLThumbnailGenerator wrapper
├── QuickViewModule.m              # Objective-C bridge
└── QuickView.podspec              # CocoaPods spec
```

### Android Module Structure

```
android/
├── src/main/java/com/quickview/
│   ├── QuickViewModule.kt         # Main TurboModule
│   ├── QuickViewActivity.kt       # Preview activity
│   ├── QuickViewProvider.kt       # FileProvider implementation
│   ├── QuickViewDownloader.kt     # DownloadManager wrapper
│   ├── QuickViewThumbnails.kt     # Thumbnail generator
│   └── QuickViewWebView.kt        # WebView for HTML/Markdown
├── src/main/res/
│   └── xml/
│       └── file_paths.xml         # FileProvider paths
└── build.gradle                   # Gradle config
```

---

## Supported Formats (300+)

### Tier 1: Full Native Support (100+ formats)

**iOS QuickLook Built-in:**
- Documents: PDF, DOC, DOCX, XLS, XLSX, PPT, PPTX, RTF, TXT, CSV, Pages, Numbers, Keynote
- Images: JPG, PNG, GIF, HEIC, HEIF, TIFF, BMP, ICO, WebP, PSD, RAW formats
- Media: MP4, MOV, M4V, MP3, M4A, WAV, AIFF, AAC
- Code: HTML, XML, JSON, Swift, Obj-C, JS, Python, Java, etc.
- 3D: USDZ (AR Quick Look)

**Android Native:**
- Documents: PDF (built-in), TXT, CSV, RTF
- Images: JPG, PNG, GIF, WebP, BMP, HEIC
- Media: MP4, 3GP, WebM, MP3, OGG, WAV, AAC
- HTML (WebView)

### Tier 2: Intent/External App (200+ formats)

Anything installed apps can handle:
- Office formats (via Google Docs/Microsoft Office)
- Archives: ZIP, RAR, 7Z (via file managers)
- CAD: DWG, DXF (via AutoCAD apps)
- Design: AI, EPS, SKETCH (via design apps)
- Code: Any language (via code editors)
- etc.

---

## Bundle Size (Minimal)

**Target:** ~50 KB total, ~15 KB gzipped

**Why so small?**
- No JS-based viewers (no syntax highlighters, no PDF renderers, etc.)
- No heavy dependencies (no Reanimated, no Gesture Handler, just React Native core)
- Minimal JS code (just bridge to native)
- Platform APIs do all the heavy lifting

**Breakdown:**
- TypeScript types: ~10 KB
- JS bridge code: ~20 KB
- Native modules: ~50 KB iOS + ~60 KB Android
- Total: **~140 KB installed, ~50 KB JS bundle**

---

## Platform Capabilities Matrix

| Feature | iOS | Android | Notes |
|---------|-----|---------|-------|
| **Modal Preview** | ✅ QLPreviewController | ✅ Intent/Quick View | Both platforms |
| **Embedded Preview** | ✅ QLPreviewView (iOS 15+) | ⚠️ Limited (WebView only) | iOS 15+ native, Android custom |
| **Gesture Support** | ✅ Native | ✅ Native | Zoom, pan, swipe |
| **Share** | ✅ UIActivityViewController | ✅ Intent.ACTION_SEND | Native share sheet |
| **Print** | ✅ UIPrintInteractionController | ✅ PrintManager | Native print |
| **Thumbnails** | ✅ QLThumbnailGenerator | ✅ ThumbnailUtils | Platform APIs |
| **Background Download** | ✅ URLSession | ✅ DownloadManager | Native download |
| **PDF** | ✅ Native | ✅ Native (Android 5.0+) | Built-in |
| **Office Formats** | ✅ Native | ⚠️ Needs Google Docs | iOS built-in |
| **Images** | ✅ 30+ formats | ✅ 10+ formats | iOS more formats |
| **Video/Audio** | ✅ Native | ✅ Native | Both platforms |
| **Code Files** | ✅ Syntax highlighted | ⚠️ Plain text | iOS better |
| **Archives** | ✅ Preview contents | ⚠️ Needs app | iOS can browse ZIP |
| **3D/AR** | ✅ USDZ (AR Quick Look) | ❌ Not supported | iOS exclusive |

---

## Competitive Advantages

vs **react-native-file-viewer** (old library):

1. ✅ **Native Feel** - 100% platform APIs, zero JS rendering
2. ✅ **Embedded Mode** - iOS 15+ inline preview (not just modal)
3. ✅ **Download Handling** - Built-in with progress tracking
4. ✅ **TypeScript** - Full type safety
5. ✅ **Modern Architecture** - TurboModules ready (New Architecture)
6. ✅ **Better Error Handling** - User-friendly messages + fallbacks
7. ✅ **Thumbnails** - Generate previews for lists
8. ✅ **Background Downloads** - Continue in background
9. ✅ **Share/Print** - Built-in integration
10. ✅ **Cache Management** - Smart caching with LRU
11. ✅ **Active Maintenance** - Modern React Native support
12. ✅ **Smaller Bundle** - No JS viewers (~50 KB vs 200+ KB)

vs **JS-based viewers**:

1. ✅ **Authentic Native Feel** - Platform consistency
2. ✅ **Better Performance** - Hardware acceleration
3. ✅ **More Formats** - 300+ vs 60 with JS viewers
4. ✅ **Smaller Bundle** - 50 KB vs 200+ KB
5. ✅ **Native Gestures** - Platform-standard interactions
6. ✅ **Accessibility** - Native VoiceOver/TalkBack
7. ✅ **Security** - Platform sandboxing
8. ✅ **Battery Efficient** - Native rendering

---

## Dependencies (Minimal)

```json
{
  "peerDependencies": {
    "react": "*",
    "react-native": ">=0.70.0"
  },
  "dependencies": {
    // NONE - pure native implementation
  }
}
```

**No external dependencies!** Everything uses platform APIs.

---

## Example Use Cases

### 1. Document Management App
```tsx
// View documents from cloud storage
<QuickView uri="https://s3.amazonaws.com/docs/contract.pdf" />
```

### 2. Email Attachments
```tsx
// Preview email attachments inline
<QuickView
  uri={attachment.uri}
  mode="embedded"
  style={{ height: 400 }}
/>
```

### 3. File Browser App
```tsx
// Generate thumbnails for file list
const thumbnail = await QuickView.getThumbnail({
  uri: file.uri,
  size: { width: 100, height: 100 },
});

// Open on tap
<Pressable onPress={() => QuickView.open({ uri: file.uri })}>
  <Image source={{ uri: thumbnail }} />
</Pressable>
```

### 4. Download Manager
```tsx
// Download with progress
QuickView.download({
  uri: 'https://example.com/large-file.zip',
  onProgress: (p) => setProgress(p.progress),
}).then((localPath) => {
  QuickView.open({ uri: localPath });
});
```

---

## Implementation Phases

### Week 1: iOS Foundation
- [ ] iOS QuickLook module (modal)
- [ ] iOS download manager
- [ ] iOS file provider
- [ ] Basic QuickView component
- [ ] Example app setup

### Week 2: Android Foundation
- [ ] Android Quick View module
- [ ] Android Intent delegation
- [ ] Android download manager
- [ ] Android FileProvider setup
- [ ] Platform parity testing

### Week 3: Advanced Features
- [ ] Embedded mode (iOS 15+)
- [ ] Thumbnail generation
- [ ] Share integration
- [ ] Print support
- [ ] Background downloads

### Week 4: Polish & Release
- [ ] Error handling refinement
- [ ] Cache management
- [ ] Documentation
- [ ] Example app polish
- [ ] Testing suite
- [ ] npm publish

---

## Future Roadmap (Post v1.0)

### v1.1.0 - Gallery Viewer (Priority Feature)

**Core Concept:** Native image gallery for viewing multiple images - think iOS Photos app or Google Photos.

- [ ] **QuickViewGallery Component** - Native multi-image gallery
  - **iOS Implementation:**
    - UIPageViewController for swipe navigation
    - UIScrollView with zooming for each image
    - Native gestures (pinch-to-zoom, swipe-to-dismiss)
    - Share sheet integration

  - **Android Implementation:**
    - ViewPager2 for horizontal paging
    - PhotoView / Zoomage for pinch-to-zoom
    - Native touch gestures
    - Share intent integration

  - **Features:**
    - ✅ Swipe left/right between images
    - ✅ Pinch to zoom on current image
    - ✅ Double-tap to zoom
    - ✅ Image counter (e.g., "3 / 15")
    - ✅ Share current image button
    - ✅ Download remote images with progress
    - ✅ Lazy loading (load adjacent images)
    - ✅ Full-screen immersive mode
    - ✅ Landscape/portrait support
    - ✅ Video support in gallery (play inline)
    - ✅ Grid thumbnail overview (tap to jump)

**API Design:**

```tsx
import { QuickViewGallery } from 'react-native-quickview';

// Basic gallery
<QuickViewGallery
  images={[
    { uri: 'https://example.com/photo1.jpg' },
    { uri: 'https://example.com/photo2.jpg' },
    { uri: 'https://example.com/photo3.jpg' },
    { uri: 'https://example.com/video.mp4', type: 'video' },
  ]}
  initialIndex={0}
/>

// Advanced gallery with callbacks
<QuickViewGallery
  images={photos}
  initialIndex={2}
  enableZoom={true}
  showCounter={true}
  showShareButton={true}
  showGridButton={true}
  onIndexChange={(index) => console.log(`Viewing: ${index}`)}
  onImagePress={() => console.log('Toggle UI')}
  onImageLongPress={(image) => console.log('Long press options')}
  onClose={() => console.log('Gallery closed')}
/>

// Imperative API
import QuickView from 'react-native-quickview';

QuickView.openGallery({
  images: photoArray,
  initialIndex: 5,
  options: {
    enableZoom: true,
    showShareButton: true,
    showGridButton: true,
    backgroundColor: '#000000',
  },
  onClose: () => console.log('Closed'),
});

// Mixed media gallery (images + videos)
QuickView.openGallery({
  items: [
    { uri: 'photo1.jpg', type: 'image' },
    { uri: 'video1.mp4', type: 'video' },
    { uri: 'photo2.jpg', type: 'image' },
  ],
  initialIndex: 0,
});
```

**Component Props:**

```tsx
interface QuickViewGalleryProps {
  // Required
  images: Array<{
    uri: string;
    type?: 'image' | 'video';
    thumbnail?: string; // Optional thumbnail for faster loading
    caption?: string; // Optional caption overlay
  }>;

  // Optional
  initialIndex?: number; // Start at this image (default: 0)

  // UI Options
  enableZoom?: boolean; // Default: true
  showCounter?: boolean; // Show "3 / 15" counter (default: true)
  showShareButton?: boolean; // Default: true
  showGridButton?: boolean; // Grid overview button (default: true)
  backgroundColor?: string; // Background color (default: black)

  // Gestures
  enableSwipeToDismiss?: boolean; // Swipe down to close (default: true)
  enableDoubleTapZoom?: boolean; // Double-tap to zoom (default: true)

  // Callbacks
  onIndexChange?: (index: number) => void;
  onImagePress?: (image: GalleryImage, index: number) => void;
  onImageLongPress?: (image: GalleryImage, index: number) => void;
  onZoomChange?: (scale: number) => void;
  onClose?: () => void;

  // Performance
  preloadAdjacent?: number; // Preload N adjacent images (default: 1)
  cacheImages?: boolean; // Cache downloaded images (default: true)
}
```

### v1.2.0 - Advanced Gallery Features
- [ ] Grid thumbnail overview (tap to jump to image)
- [ ] Video playback in gallery
- [ ] Slideshow mode with auto-advance
- [ ] Image captions/descriptions overlay
- [ ] Live Photos support (iOS only)
- [ ] Animated GIF support
- [ ] Image editing (crop, rotate, filters)
- [ ] Multi-select mode (select multiple images)
- [ ] Favorites/bookmarking
- [ ] EXIF data viewer (location, camera settings)

### v1.3.0 - Gallery Grid View
- [ ] **QuickViewGrid Component** - Grid thumbnail browser
  - Launch into gallery mode on tap
  - Multi-select mode
  - Drag to reorder
  - Pull-to-refresh
  - Infinite scroll pagination

---

## Known Limitations

### iOS
- Embedded mode requires iOS 15+ (fallback to modal on older versions)
- Some formats require iWork apps installed (Pages, Numbers, Keynote)
- AR Quick Look (USDZ) requires iOS 12+ and ARKit-capable device

### Android
- Office format support depends on installed apps (Google Docs, Microsoft Office)
- Embedded mode limited to WebView (HTML, basic PDF)
- No native ZIP browsing (requires file manager app)
- PDF support requires Android 5.0+ (API 21+)

### Cross-Platform
- Format support varies by platform (see matrix above)
- Some files may open external app instead of in-app preview
- Very large files (>100MB) may cause memory issues
- Remote files must be downloaded first (no streaming preview)

---

## Next Steps (When Ready)

1. **Setup iOS native module** with QuickLook integration
2. **Setup Android native module** with Intent system
3. **Implement download manager** (both platforms)
4. **Create QuickView component** (JS layer)
5. **Build example app** with test files
6. **Write native tests** (XCTest + JUnit)
7. **Write JS tests** (Jest)
8. **Documentation** with platform capabilities
9. **Publish to npm**

---

## Files Already Created

```
react-native-quickview/
├── .git/                                 ✅ Git initialized (main branch)
├── package.json                          ✅ Complete metadata (updated)
├── tsconfig.json                         ✅ Strict mode config
├── tsconfig.build.json                   ✅ Build config
└── src/
    └── types/
        ├── index.ts                      ✅ Type exports
        ├── file.ts                       ✅ File detection types
        ├── viewer.ts                     ✅ Viewer types (native-focused)
        ├── plugin.ts                     ✅ Plugin system types
        └── quickview.ts                  ✅ Main component types
```

---

## Reference Projects

**Similar Native Approaches:**
- `react-native-document-picker` - Native file picking
- `react-native-share` - Native share sheets
- `react-native-pdf` - But we use native QuickLook instead
- `react-native-file-viewer` - Our spiritual predecessor (we improve on this)

**Apple Documentation:**
- QuickLook Framework: https://developer.apple.com/documentation/quicklook
- QLPreviewController: https://developer.apple.com/documentation/quicklook/qlpreviewcontroller
- QLPreviewView: https://developer.apple.com/documentation/quicklook/qlpreviewview (iOS 15+)

**Android Documentation:**
- Quick View: https://developer.android.com/training/sharing/receive
- Intent.ACTION_VIEW: https://developer.android.com/reference/android/content/Intent#ACTION_VIEW
- FileProvider: https://developer.android.com/reference/androidx/core/content/FileProvider

---

**Ready to build native file viewing perfection!** 🚀

Last Updated: 2026-07-11
Status: Foundation Complete, Awaiting Native Module Implementation
Architecture: **Native-First (iOS QuickLook + Android Quick View)**
