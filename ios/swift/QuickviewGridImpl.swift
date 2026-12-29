import UIKit

#if SWIFT_PACKAGE
import QuickviewInterface
#endif

struct GridItem: Hashable {
  let uri: String
  let fileName: String?
  let image: String
  let name: String
  let detail: String
  let label: String
  let isVideo: Bool
  /// Tells the same file apart when it is in the list twice.
  let copy: Int
}

/// A grid like the one in Photos.
@objc(QuickviewGridImpl) public final class QuickviewGridImpl: UIView, QuickviewGridInterface {
  public var onPress: ((Int, CGRect) -> Void)?
  public var onFilter: ((Int) -> Void)?
  public var onEnd: (() -> Void)?
  public var onMenu: ((Int, String) -> Void)?

  /// The tile that was tapped last, for the gallery that it opens.
  private static var tapped: (grid: Weak, index: Int, rect: CGRect)?
  private struct Weak { weak var value: QuickviewGridImpl? }

  private var menu: [FileMenuEntry] = []
  private let images = GridImages()
  private let filterBar = UISegmentedControl()
  private let filterBox = UIView()
  private var filterTitles: [String] = []
  private var selectedFilter = 0
  /// Other files are about to be shown, so start at the first one.
  private var startsAtTop = false
  private var requestedColumns = 0
  private var columns = 3
  private var spacing: CGFloat = 2
  private var arrangement = GridArrangement.grid
  private var style = GridCell.Style()
  /// How many files there were when onEnd was called.
  private var endCount = 0

  private lazy var collection = UICollectionView(
    frame: bounds, collectionViewLayout: GridLayout(columns: columns, spacing: spacing, arrangement: arrangement))

  private lazy var source = UICollectionViewDiffableDataSource<Int, GridItem>(collectionView: collection) {
    [weak self] collection, indexPath, item in
    let cell = collection.dequeueReusableCell(withReuseIdentifier: GridCell.identifier, for: indexPath)
    if let self, let cell = cell as? GridCell {
      cell.show(item, images: self.images, style: self.style)
    }
    return cell
  }

  public override init(frame: CGRect) {
    super.init(frame: frame)
    clipsToBounds = true
    collection.backgroundColor = .clear
    collection.alwaysBounceVertical = true
    collection.delegate = self
    collection.register(GridCell.self, forCellWithReuseIdentifier: GridCell.identifier)
    collection.addGestureRecognizer(UIPinchGestureRecognizer(target: self, action: #selector(pinched)))
    addSubview(collection)
    filterBar.addTarget(self, action: #selector(filterChanged), for: .valueChanged)
    filterBox.addSubview(filterBar)
    filterBox.isHidden = true
    addSubview(filterBox)
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("Not used") }

  public func show(files: [[String: Any]], headers: [String: String]) {
    images.headers = headers
    var copies: [String: Int] = [:]
    let items = files.map { file -> GridItem in
      let uri = file["uri"] as? String ?? ""
      copies[uri, default: 0] += 1
      let fileName = file["fileName"] as? String ?? ""
      return GridItem(
        uri: uri,
        fileName: fileName.isEmpty ? nil : fileName,
        image: file["image"] as? String ?? "",
        name: file["name"] as? String ?? "",
        detail: file["detail"] as? String ?? "",
        label: file["label"] as? String ?? "",
        isVideo: file["video"] as? Bool ?? false,
        copy: copies[uri]!)
    }
    let animated = window != nil && source.snapshot().numberOfItems > 0 && !UIAccessibility.isReduceMotionEnabled
    var snapshot = NSDiffableDataSourceSnapshot<Int, GridItem>()
    snapshot.appendSections([0])
    snapshot.appendItems(items)
    if items.count < endCount { endCount = 0 }
    source.apply(snapshot, animatingDifferences: animated) { [weak self] in self?.checkEnd() }
    if startsAtTop {
      startsAtTop = false
      collection.setContentOffset(.zero, animated: false)
    }
  }

  public func arrange(
    layout: String, columns: Int, spacing: CGFloat, cornerRadius: CGFloat, tileColor: UIColor?
  ) {
    let arrangement = GridArrangement(rawValue: layout) ?? .grid
    let style = GridCell.Style(
      color: tileColor ?? .secondarySystemBackground, cornerRadius: cornerRadius, isList: arrangement == .list)
    if style != self.style {
      self.style = style
      collection.visibleCells.forEach { ($0 as? GridCell)?.apply(style) }
    }
    // Only when the app changes it, so other updates don't undo a pinch.
    let next = columns == requestedColumns ? self.columns : columns
    requestedColumns = columns
    guard next != self.columns || arrangement != self.arrangement || spacing != self.spacing else { return }
    self.columns = next
    self.arrangement = arrangement
    self.spacing = spacing
    applyLayout()
  }

  public func setMenu(_ entries: [[String: Any]]) {
    menu = entries.map(FileMenuEntry.init)
  }

  public func setFilters(_ titles: [String], selected: Int) {
    if titles != filterTitles {
      filterTitles = titles
      filterBar.removeAllSegments()
      titles.enumerated().forEach { filterBar.insertSegment(withTitle: $1, at: $0, animated: false) }
      filterBox.isHidden = titles.isEmpty
      setNeedsLayout()
    }
    if selected != selectedFilter {
      selectedFilter = selected
      startsAtTop = true
    }
    filterBar.selectedSegmentIndex = titles.indices.contains(selected) ? selected : UISegmentedControl.noSegment
  }

  public override func layoutSubviews() {
    super.layoutSubviews()
    let height: CGFloat = filterBox.isHidden ? 0 : 48
    filterBox.frame = CGRect(x: 0, y: 0, width: bounds.width, height: height)
    filterBar.frame = filterBox.bounds.insetBy(dx: 12, dy: 8)
    let frame = CGRect(x: 0, y: height, width: bounds.width, height: bounds.height - height)
    if frame != collection.frame {
      collection.frame = frame
      DispatchQueue.main.async { [weak self] in self?.checkEnd() }
    }
  }

  // MARK: - The gallery's zoom

  /// The grid whose tile was tapped to open this gallery, if there is one.
  static func takeOrigin(index: Int, rect: CGRect) -> QuickviewGridImpl? {
    defer { tapped = nil }
    guard let tapped, tapped.index == index, !rect.isNull,
      abs(tapped.rect.minX - rect.minX) < 1, abs(tapped.rect.minY - rect.minY) < 1
    else { return nil }
    return tapped.grid.value
  }

  /// Scrolls just enough to show this tile, behind the gallery.
  func reveal(_ index: Int) {
    guard let frame = collection.layoutAttributesForItem(at: IndexPath(item: index, section: 0))?.frame,
      !collection.bounds.contains(frame)
    else { return }
    collection.scrollToItem(at: IndexPath(item: index, section: 0), at: .centeredVertically, animated: false)
    collection.layoutIfNeeded()
  }

  func tile(at index: Int) -> UIView? {
    guard window != nil else { return nil }
    return (collection.cellForItem(at: IndexPath(item: index, section: 0)) as? GridCell)?.thumbnail
  }

  // MARK: - Actions

  @objc private func filterChanged() {
    onFilter?(filterBar.selectedSegmentIndex)
  }

  /// Fingers moving apart make the tiles bigger.
  @objc private func pinched(_ gesture: UIPinchGestureRecognizer) {
    guard gesture.state == .changed, arrangement == .grid else { return }
    let change = gesture.scale > 1.35 ? -1 : gesture.scale < 0.74 ? 1 : 0
    let next = min(max(columns + change, 1), 8)
    guard change != 0 else { return }
    gesture.scale = 1
    guard next != columns else { return }
    columns = next
    UISelectionFeedbackGenerator().selectionChanged()
    applyLayout()
  }

  private func applyLayout() {
    let layout = GridLayout(columns: columns, spacing: spacing, arrangement: arrangement)
    let animated = window != nil && !UIAccessibility.isReduceMotionEnabled
    collection.setCollectionViewLayout(layout, animated: animated) { [weak self] _ in
      guard let self else { return }
      // Bigger tiles need sharper images.
      var snapshot = self.source.snapshot()
      let visible = self.collection.indexPathsForVisibleItems.compactMap(self.source.itemIdentifier)
      snapshot.reconfigureItems(visible)
      self.source.apply(snapshot, animatingDifferences: false)
      self.checkEnd()
    }
  }

  private func checkEnd() {
    let count = source.snapshot().numberOfItems
    guard count > 0, count != endCount, collection.bounds.height > 0 else { return }
    let left = collection.contentSize.height - collection.bounds.maxY
    if left < collection.bounds.height {
      endCount = count
      onEnd?()
    }
  }
}

extension QuickviewGridImpl: UICollectionViewDelegate {
  public func collectionView(_ collectionView: UICollectionView, didSelectItemAt indexPath: IndexPath) {
    collectionView.deselectItem(at: indexPath, animated: false)
    press(indexPath)
  }

  private func press(_ indexPath: IndexPath) {
    guard let tile = tile(at: indexPath.item) else { return }
    let rect = tile.convert(tile.bounds, to: nil)
    Self.tapped = (Weak(value: self), indexPath.item, rect)
    onPress?(indexPath.item, rect)
  }

  // MARK: - The menu of a long press

  public func collectionView(
    _ collectionView: UICollectionView, contextMenuConfigurationForItemAt indexPath: IndexPath, point: CGPoint
  ) -> UIContextMenuConfiguration? {
    guard !menu.isEmpty else { return nil }
    let image = (collectionView.cellForItem(at: indexPath) as? GridCell)?.image
    return UIContextMenuConfiguration(
      identifier: indexPath as NSIndexPath,
      previewProvider: image.map { image in { Self.largePreview(of: image) } }
    ) { [weak self, menu] _ in
      FileMenu.menu(menu) { self?.onMenu?(indexPath.item, $0) }
    }
  }

  /// The whole photo, because the tile shows only a part of it.
  private static func largePreview(of image: UIImage) -> UIViewController {
    let view = UIImageView(image: image)
    view.contentMode = .scaleAspectFill
    let controller = UIViewController()
    controller.view = view
    let screen = UIScreen.main.bounds
    let scale = min(screen.width * 0.9 / image.size.width, screen.height * 0.55 / image.size.height)
    controller.preferredContentSize = CGSize(width: image.size.width * scale, height: image.size.height * scale)
    return controller
  }

  private func lifted(_ configuration: UIContextMenuConfiguration) -> UITargetedPreview? {
    guard let indexPath = configuration.identifier as? IndexPath,
      let view = (collection.cellForItem(at: indexPath) as? GridCell)?.liftedView, view.window != nil
    else { return nil }
    let parameters = UIPreviewParameters()
    parameters.backgroundColor = .clear
    parameters.visiblePath = UIBezierPath(roundedRect: view.bounds, cornerRadius: max(view.layer.cornerRadius, 8))
    return UITargetedPreview(view: view, parameters: parameters)
  }

  public func collectionView(
    _ collectionView: UICollectionView,
    previewForHighlightingContextMenuWithConfiguration configuration: UIContextMenuConfiguration
  ) -> UITargetedPreview? {
    lifted(configuration)
  }

  public func collectionView(
    _ collectionView: UICollectionView,
    previewForDismissingContextMenuWithConfiguration configuration: UIContextMenuConfiguration
  ) -> UITargetedPreview? {
    lifted(configuration)
  }

  /// Tapping the lifted photo opens it, like in Photos.
  public func collectionView(
    _ collectionView: UICollectionView,
    willPerformPreviewActionForMenuWith configuration: UIContextMenuConfiguration,
    animator: UIContextMenuInteractionCommitAnimating
  ) {
    guard let indexPath = configuration.identifier as? IndexPath else { return }
    animator.addCompletion { [weak self] in self?.press(indexPath) }
  }

  public func scrollViewDidScroll(_ scrollView: UIScrollView) {
    checkEnd()
  }
}
