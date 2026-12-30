import QuickLook
import UIKit

final class PreviewItem: NSObject, QLPreviewItem {
  /// Shown for files that can't be loaded. QuickLook has no error page of its
  /// own for these: it goes black, and swiping stops working.
  static var unavailable: URL {
    let file = FileManager.default.temporaryDirectory.appendingPathComponent(unavailableName)
    try? Data("This file could not be loaded.".utf8).write(to: file)
    return file
  }

  private static let unavailableName = "quickview-unavailable.txt"
  var isUnavailable: Bool { previewItemURL?.lastPathComponent == Self.unavailableName }

  /// Nil while it is downloading. QuickLook shows a spinner for that.
  var previewItemURL: URL?
  let previewItemTitle: String?
  /// For the row of thumbnails. Empty if there is none until it is downloaded.
  let image: String
  /// Its extension, in capitals.
  let label: String

  init(url: URL?, title: String?, image: String = "", label: String = "") {
    self.image = image
    self.label = label
    previewItemURL = url
    previewItemTitle = title
  }

  /// `file` is NativeGalleryFile from NativeQuickview.ts.
  convenience init(_ file: [String: Any]) {
    let uri = file["uri"] as? String ?? ""
    let isRemote = ["http", "https"].contains(URL(string: uri)?.scheme?.lowercased())
    self.init(
      url: isRemote ? nil : (try? LocalFile.existing(uri)) ?? PreviewItem.unavailable,
      title: file["title"] as? String,
      image: file["image"] as? String ?? "",
      label: file["label"] as? String ?? "")
  }
}

/// Shows files in QLPreviewController. Main thread only.
final class PreviewPresenter: NSObject, QLPreviewControllerDataSource, QLPreviewControllerDelegate,
  UIGestureRecognizerDelegate
{
  // QLPreviewController holds its data source and delegate weakly, so this
  // keeps the presenter alive while the preview is open.
  private static var active: PreviewPresenter?

  static var isPresenting: Bool { active != nil }

  private var items: [PreviewItem]
  /// QuickLook doesn't know yet that there are more files.
  private var hasNewItems = false
  private let id: String?
  private let firstIndex: Int
  /// What QuickLook got for each item, because it asks for the next ones early.
  private var served = [Int: URL?]()
  private var pendingRefresh: DispatchWorkItem?
  /// Files that were looked at, so that the user is only told once.
  private var checked = Set<URL>()
  private weak var preview: QLPreviewController?
  private weak var strip: ThumbnailStrip?
  private var barTimer: Timer?
  private var lastTap = Date.distantPast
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
    thumbnails: Bool = false,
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
      guard next != current, presenter?.items.indices.contains(next) == true else { return }
      current = next
      presenter?.refreshWhenSettled()
      presenter?.strip?.select(next)
      presenter?.grid?.reveal(next)
      presenter?.checkCurrent()
      onIndexChange(next)
    }
    if thumbnails { presenter.addStrip(to: preview, selected: index) }
    controller.present(preview, animated: true) { [weak presenter] in
      presenter?.checkCurrent()
      onPresented()
    }
  }

  private func checkCurrent() {
    guard let index = preview?.currentPreviewItemIndex, items.indices.contains(index),
      let file = items[index].previewItemURL, checked.insert(file).inserted
    else { return }
    DamagedFile.check(file) { [weak self] in
      guard let self, self.preview?.currentPreviewItemIndex == index else {
        self?.checked.remove(file)
        return
      }
      Toast.show(DamagedFile.message)
    }
  }

  static func add(_ items: [PreviewItem], id: String) {
    guard let presenter = active, presenter.id == id, !items.isEmpty else { return }
    presenter.items += items
    presenter.hasNewItems = true
    presenter.strip?.add(items)
    presenter.refreshWhenSettled()
  }

  static func setFile(_ file: URL, at index: Int, id: String) {
    guard let presenter = active, presenter.id == id, presenter.items.indices.contains(index) else { return }
    presenter.items[index].previewItemURL = file
    presenter.strip?.update(index)
    presenter.refreshWhenSettled()
    if presenter.preview?.currentPreviewItemIndex == index { presenter.checkCurrent() }
  }

  private func addStrip(to preview: QLPreviewController, selected: Int) {
    let strip = ThumbnailStrip(items: items, selected: selected) { [weak preview] in
      guard let preview, preview.currentPreviewItemIndex != $0 else { return }
      preview.currentPreviewItemIndex = $0
    }
    strip.translatesAutoresizingMaskIntoConstraints = false
    preview.view.addSubview(strip)
    NSLayoutConstraint.activate([
      strip.leadingAnchor.constraint(equalTo: preview.view.leadingAnchor, constant: 12),
      strip.trailingAnchor.constraint(equalTo: preview.view.trailingAnchor, constant: -12),
      strip.heightAnchor.constraint(equalToConstant: ThumbnailStrip.height),
      // Above QuickLook's own buttons.
      strip.bottomAnchor.constraint(equalTo: preview.view.safeAreaLayoutGuide.bottomAnchor, constant: -64),
    ])
    self.strip = strip
    let tap = UITapGestureRecognizer(target: self, action: #selector(tapped))
    tap.cancelsTouchesInView = false
    tap.delegate = self
    preview.view.addGestureRecognizer(tap)
    followBars(of: preview)
  }

  @objc private func tapped() { lastTap = Date() }

  func gestureRecognizer(
    _ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer
  ) -> Bool { true }

  /// A tap hides QuickLook's bars, and nothing tells us, so this looks often.
  private func followBars(of preview: QLPreviewController) {
    var wasHidden: Bool?
    barTimer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self, weak preview] timer in
      guard let strip = self?.strip, let preview else { return timer.invalidate() }
      guard let bars = Self.navigation(in: preview) else { return }
      let isHidden = bars.isNavigationBarHidden
      defer { wasHidden = isHidden }
      guard let self, let wasHidden, wasHidden != isHidden else { return }
      // QuickLook also hides them by itself, when a photo opens.
      if isHidden, Date().timeIntervalSince(self.lastTap) > 1 { return }
      strip.isUserInteractionEnabled = !isHidden
      UIView.animate(withDuration: 0.2) { strip.alpha = isHidden ? 0 : 1 }
    }
  }

  private static func navigation(in controller: UIViewController) -> UINavigationController? {
    controller as? UINavigationController ?? controller.children.lazy.compactMap(navigation).first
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
      if self.hasNewItems {
        self.hasNewItems = false
        self.served = [:]
        preview.reloadData()
        if preview.currentPreviewItemIndex != index { preview.currentPreviewItemIndex = index }
        return
      }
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
    if let grid { return grid.galleryTile(at: controller.currentPreviewItemIndex) }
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
    barTimer?.invalidate()
    Self.active = nil
    onClose()
  }
}
