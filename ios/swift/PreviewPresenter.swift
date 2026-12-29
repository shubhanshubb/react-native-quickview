import QuickLook
import UIKit

final class PreviewItem: NSObject, QLPreviewItem {
  /// Shown for files that can't be loaded. QuickLook has no error page of its
  /// own for these: it goes black, and swiping stops working.
  static var unavailable: URL {
    let file = FileManager.default.temporaryDirectory.appendingPathComponent("quickview-unavailable.txt")
    try? Data("This file could not be loaded.".utf8).write(to: file)
    return file
  }

  /// Nil while it is downloading. QuickLook shows a spinner for that.
  var previewItemURL: URL?
  let previewItemTitle: String?

  init(url: URL?, title: String?) {
    previewItemURL = url
    previewItemTitle = title
  }
}

/// Shows files in QLPreviewController. Main thread only.
final class PreviewPresenter: NSObject, QLPreviewControllerDataSource, QLPreviewControllerDelegate {
  // QLPreviewController holds its data source and delegate weakly, so this
  // keeps the presenter alive while the preview is open.
  private static var active: PreviewPresenter?

  static var isPresenting: Bool { active != nil }

  private let items: [PreviewItem]
  private let id: String?
  private let firstIndex: Int
  /// What QuickLook got for each item, because it asks for the next ones early.
  private var served = [Int: URL?]()
  private var pendingRefresh: DispatchWorkItem?
  private weak var preview: QLPreviewController?
  private var indexObservation: NSKeyValueObservation?
  /// Weak, because React Native may remove the thumbnail while we're open.
  private weak var sourceView: UIView?
  /// Set if a tile of a grid was tapped. Every file has its own tile then.
  private weak var grid: QuickviewGridImpl?
  private let onClose: () -> Void

  private init(
    items: [PreviewItem], id: String?, firstIndex: Int, sourceView: UIView?, onClose: @escaping () -> Void
  ) {
    self.items = items
    self.id = id
    self.firstIndex = firstIndex
    self.sourceView = sourceView
    self.onClose = onClose
  }

  static func present(
    _ items: [PreviewItem],
    id: String? = nil,
    index: Int = 0,
    sourceRect: CGRect,
    from controller: UIViewController,
    onIndexChange: @escaping (Int) -> Void = { _ in },
    onPresented: @escaping () -> Void,
    onClose: @escaping () -> Void
  ) {
    let presenter = PreviewPresenter(
      items: items,
      id: id,
      firstIndex: index,
      sourceView: controller.view.window.flatMap { findView(in: $0, matching: sourceRect) },
      onClose: onClose)
    presenter.grid = QuickviewGridImpl.takeOrigin(index: index, rect: sourceRect)
    active = presenter
    let preview = QLPreviewController()
    preview.dataSource = presenter
    preview.delegate = presenter
    preview.currentPreviewItemIndex = index
    presenter.preview = preview
    var current = index
    presenter.indexObservation = preview.observe(\.currentPreviewItemIndex) { [weak presenter] preview, _ in
      let next = preview.currentPreviewItemIndex
      guard next != current, items.indices.contains(next) else { return }
      current = next
      presenter?.refreshWhenSettled()
      presenter?.grid?.reveal(next)
      onIndexChange(next)
    }
    controller.present(preview, animated: true, completion: onPresented)
  }

  static func setFile(_ file: URL, at index: Int, id: String) {
    guard let presenter = active, presenter.id == id, presenter.items.indices.contains(index) else { return }
    presenter.items[index].previewItemURL = file
    presenter.refreshWhenSettled()
  }

  /// Refreshing in the middle of a swipe leaves QuickLook on the wrong page,
  /// and it stops swiping. So this waits until nothing has moved for a while.
  private func refreshWhenSettled() {
    pendingRefresh?.cancel()
    let refresh = DispatchWorkItem { [weak self] in
      guard let self, let preview = self.preview else { return }
      if Self.isMoving(preview.view) {
        self.refreshWhenSettled()
        return
      }
      let index = preview.currentPreviewItemIndex
      guard self.items.indices.contains(index), let used = self.served[index],
        used != self.items[index].previewItemURL
      else { return }
      preview.refreshCurrentPreviewItem()
    }
    pendingRefresh = refresh
    DispatchQueue.main.asyncAfter(deadline: .now() + 0.4, execute: refresh)
  }

  private static func isMoving(_ view: UIView) -> Bool {
    if let scroll = view as? UIScrollView, scroll.isTracking || scroll.isDragging || scroll.isDecelerating {
      return true
    }
    return view.subviews.contains(where: isMoving)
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

  func numberOfPreviewItems(in controller: QLPreviewController) -> Int { items.count }

  func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem {
    served[index] = .some(items[index].previewItemURL)
    return items[index]
  }

  /// QuickLook zooms out of this view, and back into it on close.
  func previewController(_ controller: QLPreviewController, transitionViewFor item: QLPreviewItem) -> UIView? {
    if let grid { return grid.tile(at: controller.currentPreviewItemIndex) }
    // The thumbnail belongs to the first file only.
    guard controller.currentPreviewItemIndex == firstIndex, sourceView?.window != nil else { return nil }
    return sourceView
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
