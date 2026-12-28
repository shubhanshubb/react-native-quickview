import QuickLook
import UIKit

private final class PreviewItem: NSObject, QLPreviewItem {
  let previewItemURL: URL?
  let previewItemTitle: String?

  init(url: URL, title: String?) {
    previewItemURL = url
    previewItemTitle = title
  }
}

/// Shows one file in QLPreviewController. Main thread only.
final class PreviewPresenter: NSObject, QLPreviewControllerDataSource, QLPreviewControllerDelegate {
  // QLPreviewController holds its data source and delegate weakly, so this
  // keeps the presenter alive while the preview is open.
  private static var active: PreviewPresenter?

  static var isPresenting: Bool { active != nil }

  private let item: PreviewItem
  /// Weak, because React Native may remove the thumbnail while we're open.
  private weak var sourceView: UIView?
  private let onClose: () -> Void

  private init(item: PreviewItem, sourceView: UIView?, onClose: @escaping () -> Void) {
    self.item = item
    self.sourceView = sourceView
    self.onClose = onClose
  }

  static func present(
    _ file: URL,
    title: String?,
    sourceRect: CGRect,
    from controller: UIViewController,
    onPresented: @escaping () -> Void,
    onClose: @escaping () -> Void
  ) {
    let presenter = PreviewPresenter(
      item: PreviewItem(url: file, title: title),
      sourceView: controller.view.window.flatMap { findView(in: $0, matching: sourceRect) },
      onClose: onClose)
    active = presenter
    let preview = QLPreviewController()
    preview.dataSource = presenter
    preview.delegate = presenter
    controller.present(preview, animated: true, completion: onPresented)
  }

  static func canPreview(_ file: URL) -> Bool {
    QLPreviewController.canPreview(file as NSURL)
  }

  /// QuickLook says no to files that don't exist, so this asks about an empty one.
  static func canPreview(fileExtension: String) -> Bool {
    let file = FileManager.default.temporaryDirectory
      .appendingPathComponent(UUID().uuidString)
      .appendingPathExtension(fileExtension)
    guard FileManager.default.createFile(atPath: file.path, contents: nil) else {
      return false
    }
    defer { try? FileManager.default.removeItem(at: file) }
    return canPreview(file)
  }

  func numberOfPreviewItems(in controller: QLPreviewController) -> Int { 1 }

  func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem { item }

  /// QuickLook zooms out of this view, and back into it on close.
  func previewController(_ controller: QLPreviewController, transitionViewFor item: QLPreviewItem) -> UIView? {
    sourceView?.window == nil ? nil : sourceView
  }

  /// The outermost view at this position, so everything inside it zooms too.
  private static func findView(in view: UIView, matching rect: CGRect) -> UIView? {
    guard !rect.isNull, !rect.isEmpty else { return nil }
    let frame = view.convert(view.bounds, to: nil)
    let offsets = [
      frame.minX - rect.minX, frame.minY - rect.minY, frame.width - rect.width, frame.height - rect.height,
    ]
    if offsets.allSatisfy({ abs($0) < 1 }) {
      return view
    }
    for child in view.subviews.reversed() where !child.isHidden {
      if let match = findView(in: child, matching: rect) {
        return match
      }
    }
    return nil
  }

  func previewControllerDidDismiss(_ controller: QLPreviewController) {
    Self.active = nil
    onClose()
  }
}
