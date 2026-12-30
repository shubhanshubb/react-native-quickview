import QuickLook
import UIKit
import UniformTypeIdentifiers

final class PreviewItem: NSObject, QLPreviewItem {
  /// Shown for files that can't be loaded. QuickLook has no error page of its
  /// own for these: it goes black, and swiping stops working.
  static var unavailable: URL {
    let file = FileManager.default.temporaryDirectory.appendingPathComponent(unavailableName)
    try? Data("This file could not be loaded.".utf8).write(to: file)
    return file
  }

  private static let unavailableName = "quickview-unavailable.txt"
  private var type: UTType? {
    UTType(filenameExtension: previewItemURL?.pathExtension ?? label.lowercased())
  }
  var isPlayable: Bool { type?.conforms(to: .audiovisualContent) == true }
  /// Saved to Photos, and not to Files.
  var isMedia: Bool { type.map { $0.conforms(to: .image) || $0.conforms(to: .movie) } == true }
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
  private var stripBottom: NSLayoutConstraint?
  private var stripTrailing: NSLayoutConstraint?
  private let menu: ViewerMenu
  private weak var menuBar: ViewerMenuBar?
  private var menuCenter: NSLayoutConstraint?
  private var menuTrailing: NSLayoutConstraint?
  private let onMenuSelect: (String, Int, String) -> Void
  private var barTimer: Timer?
  private var lastTap = Date.distantPast
  private var indexObservation: NSKeyValueObservation?
  /// Weak, because React Native may remove the thumbnail while we're open.
  private weak var sourceView: UIView?
  /// Set if a tile of a grid was tapped. Every file has its own tile then.
  private weak var grid: QuickviewGridImpl?
  private let onClose: () -> Void

  private init(
    items: [PreviewItem], id: String?, firstIndex: Int, sourceView: UIView?, menu: ViewerMenu,
    onMenuSelect: @escaping (String, Int, String) -> Void, onClose: @escaping () -> Void
  ) {
    self.menu = menu
    self.onMenuSelect = onMenuSelect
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
    menu: ViewerMenu,
    from controller: UIViewController,
    onMenuSelect: @escaping (String, Int, String) -> Void,
    onIndexChange: @escaping (Int) -> Void = { _ in },
    onPresented: @escaping () -> Void,
    onClose: @escaping () -> Void
  ) {
    let presenter = PreviewPresenter(
      items: items,
      id: id,
      firstIndex: index,
      sourceView: controller.view.window.flatMap { findView(in: $0, matching: sourceRect) },
      menu: menu,
      onMenuSelect: onMenuSelect,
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
      presenter?.placeStrip(at: next)
      presenter?.strip?.select(next)
      presenter?.showMenu(at: next)
      presenter?.grid?.reveal(next)
      presenter?.checkCurrent()
      onIndexChange(next)
    }
    if thumbnails { presenter.addStrip(to: preview, selected: index) }
    if !menu.isEmpty { presenter.addMenu(to: preview, selected: index) }
    if thumbnails || !menu.isEmpty { presenter.followTaps(on: preview) }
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
    let bottom = strip.bottomAnchor.constraint(equalTo: preview.view.safeAreaLayoutGuide.bottomAnchor)
    let trailing = strip.trailingAnchor.constraint(equalTo: preview.view.trailingAnchor)
    NSLayoutConstraint.activate([
      strip.leadingAnchor.constraint(equalTo: preview.view.leadingAnchor, constant: 12),
      trailing,
      strip.heightAnchor.constraint(equalToConstant: ThumbnailStrip.height),
      bottom,
    ])
    self.strip = strip
    stripBottom = bottom
    stripTrailing = trailing
    placeStrip(at: selected)
  }

  /// Between QuickLook's own buttons: Markup on the left, and Share on the right.
  private func addMenu(to preview: QLPreviewController, selected: Int) {
    let bar = ViewerMenuBar(isFooter: menu.isFooter) { [weak self, weak preview] entry in
      guard let self, let preview, self.items.indices.contains(preview.currentPreviewItemIndex) else { return }
      let index = preview.currentPreviewItemIndex
      let item = self.items[index]
      self.onMenuSelect(entry.id, index, item.isUnavailable ? "" : item.previewItemURL?.absoluteString ?? "")
      if entry.closes { preview.presentingViewController?.dismiss(animated: true) }
    }
    bar.translatesAutoresizingMaskIntoConstraints = false
    preview.view.addSubview(bar)
    let safeArea = preview.view.safeAreaLayoutGuide
    NSLayoutConstraint.activate([
      bar.heightAnchor.constraint(equalToConstant: ViewerMenuBar.height),
      bar.bottomAnchor.constraint(equalTo: safeArea.bottomAnchor, constant: 6),
    ])
    menuCenter = bar.centerXAnchor.constraint(equalTo: preview.view.centerXAnchor)
    menuTrailing = bar.trailingAnchor.constraint(equalTo: safeArea.trailingAnchor, constant: -88)
    menuBar = bar
    showMenu(at: selected)
  }

  private func showMenu(at index: Int) {
    guard items.indices.contains(index) else { return }
    let isMedia = items[index].isMedia
    menuBar?.show(menu.entries(isMedia: isMedia), maxButtons: isMedia ? 3 : 2)
    // Documents also have a search button on the left.
    (isMedia ? menuTrailing : menuCenter)?.isActive = false
    (isMedia ? menuCenter : menuTrailing)?.isActive = true
  }

  private func followTaps(on preview: QLPreviewController) {
    let tap = UITapGestureRecognizer(target: self, action: #selector(tapped))
    tap.cancelsTouchesInView = false
    tap.delegate = self
    preview.view.addGestureRecognizer(tap)
    followBars(of: preview)
  }

  /// Above QuickLook's own buttons, and also above the progress bar of a video,
  /// next to the button for its speed.
  private func placeStrip(at index: Int) {
    let isPlayable = items[index].isPlayable
    stripBottom?.constant = isPlayable ? -124 : -64
    stripTrailing?.constant = isPlayable ? -64 : -12
    strip?.setGlass(!items[index].isMedia)
    guard let strip, strip.window != nil else { return }
    UIView.animate(withDuration: 0.25) { strip.superview?.layoutIfNeeded() }
  }

  @objc private func tapped() { lastTap = Date() }

  func gestureRecognizer(
    _ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer
  ) -> Bool { true }

  /// A tap hides QuickLook's bars, and nothing tells us, so this looks often.
  private func followBars(of preview: QLPreviewController) {
    var wasHidden: Bool?
    barTimer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self, weak preview] timer in
      guard let self, let preview else { return timer.invalidate() }
      self.strip?.isHidden = self.hasNoRoomForStrip(in: preview)
      guard let bars = Self.navigation(in: preview) else { return }
      let isHidden = bars.isNavigationBarHidden
      self.matchBackground(of: preview, isBlack: isHidden)
      defer { wasHidden = isHidden }
      guard let wasHidden, wasHidden != isHidden else { return }
      // QuickLook also hides them by itself, when a photo opens.
      if isHidden, Date().timeIntervalSince(self.lastTap) > 1 { return }
      for bar in [self.strip, self.menuBar] as [UIView?] {
        bar?.isUserInteractionEnabled = !isHidden
        UIView.animate(withDuration: 0.2) { bar?.alpha = isHidden ? 0 : 1 }
      }
    }
  }

  /// Without its bars, QuickLook shows photos and videos on black, also in
  /// light mode. Light glass is grey there.
  private func matchBackground(of preview: QLPreviewController, isBlack: Bool) {
    let index = preview.currentPreviewItemIndex
    let isMedia = items.indices.contains(index) && items[index].isMedia
    let style: UIUserInterfaceStyle = isBlack && isMedia ? .dark : .unspecified
    for bar in [strip, menuBar] as [UIView?] where bar?.overrideUserInterfaceStyle != style {
      bar?.overrideUserInterfaceStyle = style
    }
  }

  /// On a phone held sideways, it would cover the play button of a video.
  private func hasNoRoomForStrip(in preview: QLPreviewController) -> Bool {
    let index = preview.currentPreviewItemIndex
    return preview.traitCollection.verticalSizeClass == .compact
      && items.indices.contains(index) && items[index].isPlayable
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
