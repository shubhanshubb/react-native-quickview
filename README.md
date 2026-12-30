# react-native-quickview

One library to preview files in React Native. Native on iOS and Android.

Created by [Shubhanshu Barnwal](https://shubhanshubb.dev)

![Scrolling a grid of photos, opening one, swiping, and pressing one for its menu](https://raw.githubusercontent.com/shubhanshubb/react-native-quickview/main/docs/screenshots/demo.gif)

```sh
npm install react-native-quickview
```

```jsx
import QuickView from 'react-native-quickview';

await QuickView.open({ uri: 'https://example.com/report.pdf' });
```

## Highlights

- **PDF, photos, video, audio, text and Word**, with one call
- **Gallery, grid, mosaic and list**, with filters and pagination
- **Damaged files show an error, not a crash**
- **Locked PDFs and ZIPs** ask for the password
- **Long-press menus** with your own options
- **Link previews**, found in your messages by themselves
- **Pick, paste, share, save and copy** without extra libraries
- **Swift and Kotlin.** No JavaScript renderers

## Setup

You need React Native 0.80 or later with the New Architecture, iOS 15.1 or later, and Android 7.0 or later with `compileSdkVersion` 36. It doesn't work in Expo Go.

**1. Install the iOS part**

```sh
npx react-native spm update   # Swift Package Manager
cd ios && pod install         # or CocoaPods
```

**2. Add this to `Info.plist`,** so users can save photos:

```xml
<key>NSPhotoLibraryAddUsageDescription</key>
<string>Saves the photos and videos you choose to your library.</string>
```

**3. Rebuild the app.** Android needs nothing else.

<details>
<summary><b>Install with an AI assistant</b></summary>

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
   - <QuickViewGrid files style={{ flex: 1 }} /> for a screen full of files
   Wait for my approval before changing existing screens. Catch errors:
   open() rejects with a QuickViewError that has a `code`.
7. Run the type check, then rebuild the app for iOS and Android. Reloading
   JavaScript is not enough.

Tell me what you changed, and anything you couldn't check.
```

</details>

Problems? See [troubleshooting](https://github.com/shubhanshubb/react-native-quickview/blob/main/docs/guide.md#troubleshooting).

## Use it

**Several files, with swiping**

```jsx
await QuickView.openGallery({ files: [{ uri: photo }, { uri: video }] });
```

**A screen full of files**

```jsx
<QuickViewGrid files={files} showFilterBar style={{ flex: 1 }} />
```

![The grid on iOS, and the mosaic and list on Android](https://raw.githubusercontent.com/shubhanshubb/react-native-quickview/main/docs/screenshots/grid.png)

**A link in a chat message**

```jsx
<QuickViewLink text={message.text} />
```

**A video with a play button**

```jsx
<QuickViewThumbnail uri={video} thumbnail={image} />
```

**A preview inside your screen**

```jsx
<QuickViewEmbed uri={pdf} style={{ height: 420 }} />
```

**A long-press menu**

```jsx
<QuickViewMenu file={{ uri }} menuItems={[{ id: 'reply', title: 'Reply' }]}>
  <Bubble />
</QuickViewMenu>
```

**Pick a file, then show it**

```jsx
const [file] = await QuickView.pick();
if (file) await QuickView.open({ uri: file.uri });
```

**[Read the guide](https://github.com/shubhanshubb/react-native-quickview/blob/main/docs/guide.md)** for every option, `save()`, `copy()`, `unzip()`, pagination and error codes.

## Supported files

About 70 types on each platform: PDF, images, video, audio, text and code.

- **iOS** also opens Word, Excel, PowerPoint and iWork files.
- **Android** shows Word (`docx`) in a basic view. Other files open in another app, after asking the user.

[See the full list](https://github.com/shubhanshubb/react-native-quickview/blob/main/docs/guide.md#supported-files).

## Tested on

An iPhone 17 Pro with version 0.1, iPhone simulators, and an Android 16 emulator. **Not on a real Android phone yet.** If you try it on one, please [tell us how it went](https://github.com/shubhanshubb/react-native-quickview/issues).

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) and the [changelog](CHANGELOG.md). To run the example: `yarn`, `yarn example samples`, `yarn example start`, then `yarn example ios`.

## Author

Made by **Shubhanshu Barnwal**: [website](https://shubhanshubb.dev), [GitHub](https://github.com/shubhanshubb), [email](mailto:connect@shubhanshubb.dev)

If QuickView saves you time, you can [buy me a coffee](https://buymeacoffee.com/shubhanshubb).

## License

MIT

---

Made with [create-react-native-library](https://github.com/callstack/react-native-builder-bob)
