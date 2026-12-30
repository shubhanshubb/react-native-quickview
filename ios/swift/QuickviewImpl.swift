import UIKit

// Under CocoaPods this is all one module.
#if SWIFT_PACKAGE
import QuickviewInterface
#endif

/// Everything the React Native module does. QuickviewModule.mm only forwards
/// to this class, so no React Native types are needed here.
@objc(QuickviewImpl) public final class QuickviewImpl: NSObject, QuickviewInterface {
  private let downloader = Downloader()

  public func invalidate() {
    downloader.invalidate()
  }

  public func preview(
    uri: String,
    title: String?,
    sourceRect: CGRect,
    viewerMenu: [String: Any],
    onMenuSelect: @escaping (String, Int, String) -> Void,
    onClose: @escaping () -> Void,
    resolve: @escaping QuickviewResolve,
    reject: @escaping QuickviewReject
  ) {
    onMain(reject) {
      let file = try LocalFile.existing(uri)
      if PreviewPresenter.isPresenting || WebPagePresenter.isPresenting {
        throw QuickviewError(.busy, "A preview is already open.")
      }
      guard PreviewPresenter.canPreview(file) else {
        throw QuickviewError(.unsupported, "QuickLook can't preview \(file.lastPathComponent)")
      }
      PreviewPresenter.present(
        [PreviewItem(url: file, title: title)],
        sourceRect: sourceRect,
        menu: ViewerMenu(viewerMenu),
        from: try Self.topViewController(),
        onMenuSelect: onMenuSelect,
        onPresented: { resolve(nil) },
        onClose: onClose)
    }
  }

  public func openGallery(
    id: String,
    files: [[String: Any]],
    index: Int,
    sourceRect: CGRect,
    thumbnails: Bool,
    viewerMenu: [String: Any],
    onMenuSelect: @escaping (String, Int, String) -> Void,
    onIndexChange: @escaping (Int) -> Void,
    onClose: @escaping () -> Void,
    resolve: @escaping QuickviewResolve,
    reject: @escaping QuickviewReject
  ) {
    onMain(reject) {
      guard files.indices.contains(index) else {
        throw QuickviewError(.invalidUri, "There is no file at index \(index).")
      }
      _ = try LocalFile.existing(files[index]["uri"] as? String ?? "")
      if PreviewPresenter.isPresenting || WebPagePresenter.isPresenting {
        throw QuickviewError(.busy, "A preview is already open.")
      }
      PreviewPresenter.present(
        files.map(PreviewItem.init),
        id: id,
        index: index,
        sourceRect: sourceRect,
        thumbnails: thumbnails,
        menu: ViewerMenu(viewerMenu),
        from: try Self.topViewController(),
        onMenuSelect: onMenuSelect,
        onIndexChange: onIndexChange,
        onPresented: { resolve(nil) },
        onClose: onClose)
    }
  }

  public func addGalleryFiles(id: String, files: [[String: Any]]) {
    DispatchQueue.main.async {
      PreviewPresenter.add(files.map(PreviewItem.init), id: id)
    }
  }

  public func setGalleryFile(id: String, index: Int, uri: String?) {
    DispatchQueue.main.async {
      let file = uri.flatMap { try? LocalFile.existing($0) }
      PreviewPresenter.setFile(file ?? PreviewItem.unavailable, at: index, id: id)
    }
  }

  public func openWebPage(
    url: String,
    onClose: @escaping () -> Void,
    resolve: @escaping QuickviewResolve,
    reject: @escaping QuickviewReject
  ) {
    onMain(reject) {
      // SFSafariViewController crashes on any other scheme.
      guard let page = URL(string: url), ["http", "https"].contains(page.scheme?.lowercased()) else {
        throw QuickviewError(.invalidUri, "Not an http(s) URL: \(url)")
      }
      if PreviewPresenter.isPresenting || WebPagePresenter.isPresenting {
        throw QuickviewError(.busy, "A preview is already open.")
      }
      WebPagePresenter.present(
        page, from: try Self.topViewController(), onPresented: { resolve(nil) }, onClose: onClose)
    }
  }

  public func canPreview(
    uri: String,
    mimeType: String?,
    resolve: @escaping QuickviewResolve,
    reject: @escaping QuickviewReject
  ) {
    let fileExtension = LocalFile.fileExtension(forMimeType: mimeType)
      ?? (LocalFile.url(from: uri) ?? URL(string: uri))?.pathExtension
      ?? ""
    onMain(reject) {
      resolve(!fileExtension.isEmpty && PreviewPresenter.canPreview(fileExtension: fileExtension))
    }
  }

  public func download(
    id: String,
    url: String,
    fileName: String?,
    headers: [String: Any]?,
    timeout: Double,
    maxSize: Double,
    useCache: Bool,
    skipWebPages: Bool,
    onProgress: @escaping (Int64, Int64) -> Void,
    resolve: @escaping QuickviewResolve,
    reject: @escaping QuickviewReject
  ) {
    guard let parsedUrl = URL(string: url), parsedUrl.host != nil else {
      let error = QuickviewError(.invalidUri, "Not a valid URL: \(url)")
      reject(error.code.rawValue, error.message)
      return
    }
    let request = DownloadRequest(
      id: id,
      url: parsedUrl,
      fileName: fileName?.isEmpty == false ? fileName : nil,
      headers: (headers ?? [:]).compactMapValues { $0 as? String },
      timeout: timeout > 0 ? timeout : nil,
      maxSize: maxSize > 0 ? Int64(exactly: maxSize.rounded(.down)) : nil,
      useCache: useCache,
      skipWebPages: skipWebPages)
    downloader.download(request, progress: onProgress) { result in
      switch result {
      case .success(let file): resolve(file.absoluteString)
      case .failure(let error) where error.code == .webPage: resolve(nil)
      case .failure(let error): reject(error.code.rawValue, error.message)
      }
    }
  }

  public func cancelDownload(id: String) {
    downloader.cancel(id: id)
  }

  public func share(uri: String, resolve: @escaping QuickviewResolve, reject: @escaping QuickviewReject) {
    onMain(reject) {
      let file = try LocalFile.existing(uri)
      let controller = try Self.topViewController()
      let sheet = UIActivityViewController(activityItems: [file], applicationActivities: nil)
      sheet.completionWithItemsHandler = { _, completed, _, error in
        if let error {
          reject(QuickviewError.Code.io.rawValue, error.localizedDescription)
        } else {
          resolve(completed)
        }
      }
      // iPad shows this as a popover, which crashes without an anchor.
      if let popover = sheet.popoverPresentationController, let view = controller.view {
        popover.sourceView = view
        popover.sourceRect = CGRect(x: view.bounds.midX, y: view.bounds.midY, width: 0, height: 0)
        popover.permittedArrowDirections = []
      }
      controller.present(sheet, animated: true)
    }
  }

  public func save(uri: String, resolve: @escaping QuickviewResolve, reject: @escaping QuickviewReject) {
    onMain(reject) {
      FileSaver.save(try LocalFile.existing(uri), from: Self.topViewController) { result in
        switch result {
        case .success(let saved): resolve(saved)
        case .failure(let error): reject(error.code.rawValue, error.message)
        }
      }
    }
  }

  public func copy(uri: String, resolve: @escaping QuickviewResolve, reject: @escaping QuickviewReject) {
    onMain(reject) {
      try Clipboard.write(try LocalFile.existing(uri))
      resolve(nil)
    }
  }

  public func askPassword(
    title: String, message: String, confirm: String, cancel: String,
    resolve: @escaping QuickviewResolve, reject: @escaping QuickviewReject
  ) {
    onMain(reject) {
      PasswordPrompt.show(
        title: title, message: message, confirm: confirm, cancel: cancel, from: try Self.topViewController(),
        completion: { resolve($0) })
    }
  }

  public func unzip(
    uri: String, password: String?, resolve: @escaping QuickviewResolve, reject: @escaping QuickviewReject
  ) {
    DispatchQueue.global(qos: .userInitiated).async {
      do {
        resolve(ZipFolder.list(try ZipFolder.unpack(try LocalFile.existing(uri), password: password)))
      } catch let error as QuickviewError {
        reject(error.code.rawValue, error.message)
      } catch {
        reject(QuickviewError.Code.io.rawValue, error.localizedDescription)
      }
    }
  }

  public func showToast(_ message: String) {
    DispatchQueue.main.async { Toast.show(message) }
  }

  public func hasClipboardContent(
    onlyNew: Bool, resolve: @escaping QuickviewResolve, reject: @escaping QuickviewReject
  ) {
    onMain(reject) { resolve(onlyNew ? Clipboard.hasNewContent() : Clipboard.hasContent) }
  }

  public func readClipboard(resolve: @escaping QuickviewResolve, reject: @escaping QuickviewReject) {
    onMain(reject) {
      Clipboard.read { Self.settle($0, resolve, reject) }
    }
  }

  public func pick(
    media: Bool,
    multiple: Bool,
    mimeTypes: [String],
    resolve: @escaping QuickviewResolve,
    reject: @escaping QuickviewReject
  ) {
    onMain(reject) {
      if FilePicker.isPresenting {
        throw QuickviewError(.busy, "A picker is already open.")
      }
      FilePicker.present(
        media: media, multiple: multiple, mimeTypes: mimeTypes, from: try Self.topViewController()
      ) { result in
        let files = result.map { files in
          files.map { file -> [String: Any] in
            var value: [String: Any] = [
              "uri": file.url.absoluteString, "name": file.url.lastPathComponent, "size": file.size,
            ]
            value["mimeType"] = file.mimeType
            return value
          }
        }
        Self.settle(files, resolve, reject)
      }
    }
  }

  public func thumbnail(
    uri: String,
    size: CGSize,
    resolve: @escaping QuickviewResolve,
    reject: @escaping QuickviewReject
  ) {
    onMain(reject) {
      let completion = { (result: Result<URL, QuickviewError>) -> Void in
        Self.settle(result.map(\.absoluteString), resolve, reject)
      }
      if let url = URL(string: uri), ["http", "https"].contains(url.scheme?.lowercased()) {
        Thumbnails.create(forRemoteVideo: url, size: size, completion: completion)
      } else {
        Thumbnails.create(for: try LocalFile.existing(uri), size: size, completion: completion)
      }
    }
  }

  public func clearCache(resolve: @escaping QuickviewResolve, reject: @escaping QuickviewReject) {
    do {
      try DownloadCache.clear()
      resolve(nil)
    } catch {
      reject(QuickviewError.Code.io.rawValue, error.localizedDescription)
    }
  }

  public func cacheSize(resolve: @escaping QuickviewResolve, reject: @escaping QuickviewReject) {
    resolve(NSNumber(value: DownloadCache.size))
  }

  private static func settle<Value>(
    _ result: Result<Value, QuickviewError>, _ resolve: QuickviewResolve, _ reject: QuickviewReject
  ) {
    switch result {
    case .success(let value): resolve(value)
    case .failure(let error): reject(error.code.rawValue, error.message)
    }
  }

  private func onMain(_ reject: @escaping QuickviewReject, _ work: @escaping () throws -> Void) {
    DispatchQueue.main.async {
      do {
        try work()
      } catch let error as QuickviewError {
        reject(error.code.rawValue, error.message)
      } catch {
        reject(QuickviewError.Code.io.rawValue, error.localizedDescription)
      }
    }
  }

  private static func topViewController() throws -> UIViewController {
    let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
    let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
    var top = scene?.windows.first(where: \.isKeyWindow)?.rootViewController
    while let presented = top?.presentedViewController, !presented.isBeingDismissed {
      top = presented
    }
    // UIKit silently ignores a present() while another one is being dismissed.
    guard let top, top.viewIfLoaded?.window != nil, top.presentedViewController == nil else {
      throw QuickviewError(.noViewController, "There is no screen to present from right now.")
    }
    return top
  }
}
