import UIKit

/// Small images of every file in the gallery. The current one is in the middle,
/// and sliding the row goes through the files.
final class ThumbnailStrip: UIView, UICollectionViewDataSource, UICollectionViewDelegate, UIGestureRecognizerDelegate {
  static let height: CGFloat = 64
  private static let tile = CGSize(width: 40, height: 52)
  private static let gap: CGFloat = 4

  private var items: [PreviewItem]
  private let images = GridImages()
  private let collection: UICollectionView
  /// Keeps the images readable on a page. Photos and videos don't need it.
  private let glass = UIVisualEffectView(effect: ThumbnailStrip.effect)
  /// Lets the images fade out at both ends.
  private let fade = UIView()
  private let fadeMask = CAGradientLayer()
  private let onSelect: (Int) -> Void
  private var selected: Int
  /// True from the first touch until the row stops.
  private var isSliding = false
  private var pendingOpen: DispatchWorkItem?
  private let feedback = UISelectionFeedbackGenerator()

  init(items: [PreviewItem], selected: Int, onSelect: @escaping (Int) -> Void) {
    self.items = items
    self.selected = selected
    self.onSelect = onSelect
    let layout = UICollectionViewFlowLayout()
    layout.scrollDirection = .horizontal
    layout.itemSize = Self.tile
    layout.minimumLineSpacing = Self.gap
    collection = UICollectionView(frame: .zero, collectionViewLayout: layout)
    super.init(frame: .zero)
    collection.backgroundColor = .clear
    collection.showsHorizontalScrollIndicator = false
    collection.dataSource = self
    collection.delegate = self
    collection.register(Cell.self, forCellWithReuseIdentifier: "Cell")
    // Cells prepared outside the screen would keep an old highlight.
    collection.isPrefetchingEnabled = false
    collection.decelerationRate = .fast
    Self.round(glass, radius: 18)
    fadeMask.colors = [UIColor.clear, .black, .black, .clear].map(\.cgColor)
    fadeMask.locations = [0, 0.08, 0.92, 1]
    fadeMask.startPoint = CGPoint(x: 0, y: 0.5)
    fadeMask.endPoint = CGPoint(x: 1, y: 0.5)
    fade.layer.mask = fadeMask
    fade.addSubview(collection)
    glass.contentView.addSubview(fade)
    addSubview(glass)
    let tap = UITapGestureRecognizer(target: self, action: #selector(tapped))
    tap.delegate = self
    addGestureRecognizer(tap)
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("Not used") }

  override func layoutSubviews() {
    super.layoutSubviews()
    guard glass.frame != bounds else { return }
    glass.frame = bounds
    fade.frame = glass.contentView.bounds
    fadeMask.frame = fade.bounds
    collection.frame = fade.bounds
    // Lets the first and the last one reach the middle too.
    let side = max(0, (bounds.width - Self.tile.width) / 2)
    collection.contentInset = UIEdgeInsets(top: 0, left: side, bottom: 0, right: side)
    collection.layoutIfNeeded()
    center(animated: false)
  }

  static var effect: UIVisualEffect {
    #if compiler(>=6.2)
      if #available(iOS 26.0, *) {
        let glass = UIGlassEffect(style: .regular)
        glass.isInteractive = true
        return glass
      }
    #endif
    return UIBlurEffect(style: .systemThinMaterial)
  }

  /// Clipping would cut off the light at the edge of the glass.
  static func round(_ glass: UIVisualEffectView, radius: CGFloat) {
    #if compiler(>=6.2)
      if #available(iOS 26.0, *) {
        glass.cornerConfiguration = .corners(radius: .fixed(Double(radius)))
        return
      }
    #endif
    glass.clipsToBounds = true
    glass.layer.cornerRadius = radius
    glass.layer.cornerCurve = .continuous
  }

  func setGlass(_ visible: Bool) {
    guard visible != (glass.effect != nil) else { return }
    UIView.animate(withDuration: 0.25) { self.glass.effect = visible ? Self.effect : nil }
  }

  func add(_ more: [PreviewItem]) {
    let first = items.count
    items += more
    collection.insertItems(at: more.indices.map { IndexPath(item: first + $0, section: 0) })
  }

  func select(_ index: Int) {
    // The row is ahead of the pages while it slides.
    guard !isSliding, index != selected else { return }
    highlight(index)
    center(animated: !UIAccessibility.isReduceMotionEnabled)
  }

  private func highlight(_ index: Int) {
    let previous = selected
    selected = index
    for changed in [previous, index] {
      (collection.cellForItem(at: IndexPath(item: changed, section: 0)) as? Cell)?.setCurrent(changed == index)
    }
  }

  @objc private func tapped(_ tap: UITapGestureRecognizer) {
    guard let index = collection.indexPathForItem(at: tap.location(in: collection))?.item else { return }
    select(index)
    onSelect(index)
  }

  /// QuickLook's own tap, which hides the bars, has to wait for ours to fail.
  func gestureRecognizer(
    _ gestureRecognizer: UIGestureRecognizer, shouldBeRequiredToFailBy other: UIGestureRecognizer
  ) -> Bool {
    guard other is UITapGestureRecognizer, let view = other.view else { return false }
    return !view.isDescendant(of: self)
  }

  // MARK: Sliding

  func scrollViewWillBeginDragging(_ scrollView: UIScrollView) {
    isSliding = true
    feedback.prepare()
  }

  func scrollViewDidScroll(_ scrollView: UIScrollView) {
    guard isSliding else { return }
    let index = nearest(to: scrollView.contentOffset.x)
    guard index != selected else { return }
    highlight(index)
    feedback.selectionChanged()
    // A fast slide shouldn't open, or download, every file on the way.
    pendingOpen?.cancel()
    let open = DispatchWorkItem { [weak self] in self?.onSelect(index) }
    pendingOpen = open
    DispatchQueue.main.asyncAfter(deadline: .now() + 0.1, execute: open)
  }

  /// Stops with a file in the middle, not between two.
  func scrollViewWillEndDragging(
    _ scrollView: UIScrollView, withVelocity velocity: CGPoint, targetContentOffset: UnsafeMutablePointer<CGPoint>
  ) {
    let index = nearest(to: targetContentOffset.pointee.x)
    targetContentOffset.pointee.x = CGFloat(index) * (Self.tile.width + Self.gap) - scrollView.contentInset.left
  }

  func scrollViewDidEndDragging(_ scrollView: UIScrollView, willDecelerate decelerate: Bool) {
    if !decelerate { stopSliding() }
  }

  func scrollViewDidEndDecelerating(_ scrollView: UIScrollView) { stopSliding() }

  private func stopSliding() {
    guard isSliding else { return }
    isSliding = false
    pendingOpen?.cancel()
    onSelect(selected)
    center(animated: true)
  }

  private func nearest(to offset: CGFloat) -> Int {
    let index = ((offset + collection.contentInset.left) / (Self.tile.width + Self.gap)).rounded()
    return min(max(Int(index), 0), items.count - 1)
  }

  func update(_ index: Int) {
    guard let cell = collection.cellForItem(at: IndexPath(item: index, section: 0)) as? Cell else { return }
    cell.show(items[index], images: images)
  }

  private func center(animated: Bool) {
    collection.scrollToItem(at: IndexPath(item: selected, section: 0), at: .centeredHorizontally, animated: animated)
  }

  func collectionView(_ collectionView: UICollectionView, numberOfItemsInSection section: Int) -> Int { items.count }

  func collectionView(_ collectionView: UICollectionView, cellForItemAt indexPath: IndexPath) -> UICollectionViewCell {
    let cell = collectionView.dequeueReusableCell(withReuseIdentifier: "Cell", for: indexPath)
    if let cell = cell as? Cell {
      cell.show(items[indexPath.item], images: images)
      cell.setCurrent(indexPath.item == selected)
    }
    return cell
  }

  private final class Cell: UICollectionViewCell {
    /// A page of text is too small to recognize, so these keep their icon.
    private static let texts: Set = ["TXT", "CSV", "TSV", "JSON", "MD", "LOG", "XML", "HTML", "RTF", "YML", "YAML"]

    private let icon = FileIconView()
    private let picture = UIImageView()
    private var load: GridImages.Load?

    override init(frame: CGRect) {
      super.init(frame: frame)
      picture.contentMode = .scaleAspectFill
      picture.clipsToBounds = true
      picture.layer.cornerRadius = 6
      picture.layer.cornerCurve = .continuous
      // So that a white page is visible on a white background.
      picture.layer.borderWidth = 1 / UIScreen.main.scale
      [icon, picture].forEach(contentView.addSubview)
      isAccessibilityElement = true
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Not used") }

    override func layoutSubviews() {
      super.layoutSubviews()
      icon.frame = contentView.bounds.insetBy(dx: 2, dy: 4)
      picture.frame = contentView.bounds
    }

    func show(_ item: PreviewItem, images: GridImages) {
      load?.cancel()
      picture.image = nil
      picture.layer.borderColor = UIColor.clear.cgColor
      icon.isHidden = false
      icon.fileExtension = item.label
      accessibilityLabel = item.previewItemTitle ?? (item.isUnavailable ? item.label : item.previewItemURL?.lastPathComponent)
      let source = item.image.isEmpty ? item.previewItemURL?.absoluteString ?? "" : item.image
      guard !source.isEmpty, !item.isUnavailable, !Self.texts.contains(item.label) else { return }
      load = images.load(source, fileName: nil, side: ThumbnailStrip.height) { [weak self] image in
        self?.picture.image = image
        self?.icon.isHidden = image != nil
        if image != nil { self?.picture.layer.borderColor = UIColor.gray.withAlphaComponent(0.5).cgColor }
      }
    }

    func setCurrent(_ current: Bool) {
      contentView.alpha = current ? 1 : 0.55
      contentView.transform = current ? .identity : CGAffineTransform(scaleX: 0.86, y: 0.86)
      accessibilityTraits = current ? [.button, .selected] : .button
    }
  }
}
