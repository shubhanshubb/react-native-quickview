import UIKit

final class GridCell: UICollectionViewCell {
  static let identifier = "GridCell"
  static var rowHeight: CGFloat { UIFontMetrics(forTextStyle: .body).scaledValue(for: 64) }

  struct Style: Equatable {
    var color = UIColor.secondarySystemBackground
    var cornerRadius: CGFloat = 0
    var isList = false
  }

  /// What the gallery zooms out of: the tile, or the small image in a row.
  let thumbnail = UIView()
  /// The image it shows, if it has loaded.
  var image: UIImage? { picture.image }
  /// What a long press lifts up.
  var liftedView: UIView { style.isList ? contentView : thumbnail }

  private let icon = FileIconView()
  private let picture = UIImageView()
  private let play = UIImageView(image: UIImage(systemName: "play.fill"))
  private let title = UILabel()
  /// The tile, and the two lines of text in a row.
  private let skeletons = [SkeletonView(), SkeletonView(), SkeletonView()]
  private var isLoading = false
  /// The file is there, but its image is still loading.
  private var isWaiting = false {
    didSet { skeletons[0].isHidden = !isLoading && !isWaiting }
  }
  private let detail = UILabel()
  private var style = Style()
  private var load: GridImages.Load?

  override init(frame: CGRect) {
    super.init(frame: frame)
    thumbnail.clipsToBounds = true
    thumbnail.layer.cornerCurve = .continuous
    picture.contentMode = .scaleAspectFill
    picture.clipsToBounds = true
    play.tintColor = .white
    play.contentMode = .scaleAspectFit
    play.layer.shadowOpacity = 0.45
    play.layer.shadowRadius = 3
    play.layer.shadowOffset = .zero

    title.font = .preferredFont(forTextStyle: .body)
    title.textColor = .label
    title.lineBreakMode = .byTruncatingMiddle
    detail.font = .preferredFont(forTextStyle: .footnote)
    detail.textColor = .secondaryLabel
    [title, detail].forEach { $0.adjustsFontForContentSizeCategory = true }

    [icon, picture, play, skeletons[0]].forEach(thumbnail.addSubview)
    [thumbnail, title, detail, skeletons[1], skeletons[2]].forEach(contentView.addSubview)
    skeletons.forEach { $0.isHidden = true }
    skeletons[1...].forEach { $0.layer.cornerRadius = 5 }
    isAccessibilityElement = true
    accessibilityTraits = .button
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("Not used") }

  override var isHighlighted: Bool {
    didSet {
      UIView.animate(withDuration: isHighlighted ? 0.08 : 0.25) {
        self.contentView.alpha = self.isHighlighted ? 0.7 : 1
      }
    }
  }

  override func layoutSubviews() {
    super.layoutSubviews()
    let bounds = contentView.bounds
    if style.isList {
      let side = bounds.height - 16
      thumbnail.frame = CGRect(x: 16, y: 8, width: side, height: side)
      let x = thumbnail.frame.maxX + 14
      let width = max(bounds.width - x - 16, 0)
      let titleHeight = title.font.lineHeight
      let detailHeight = detail.text?.isEmpty == false ? detail.font.lineHeight + 2 : 0
      let top = (bounds.height - titleHeight - detailHeight) / 2
      title.frame = CGRect(x: x, y: top, width: width, height: titleHeight)
      detail.frame = CGRect(x: x, y: top + titleHeight, width: width, height: detailHeight)
      icon.frame = thumbnail.bounds
      play.frame = CGRect(x: side / 2 - 8, y: side / 2 - 8, width: 16, height: 16)
      skeletons[1].frame = CGRect(x: x, y: bounds.height / 2 - 16, width: width * 0.6, height: 14)
      skeletons[2].frame = CGRect(x: x, y: bounds.height / 2 + 6, width: width * 0.3, height: 10)
    } else {
      thumbnail.frame = bounds
      let height = min(bounds.height * 0.62, 96)
      icon.frame = CGRect(x: 0, y: (bounds.height - height) / 2, width: bounds.width, height: height)
      play.frame = CGRect(x: 8, y: bounds.height - 24, width: 16, height: 16)
    }
    picture.frame = thumbnail.bounds
    skeletons[0].frame = thumbnail.bounds
    let half = min(thumbnail.bounds.width, thumbnail.bounds.height) / 2
    // Circles stay circles in a list. Other shapes are too small to see there.
    let radius = style.isList && style.cornerRadius < 1000 ? 8 : style.cornerRadius
    thumbnail.layer.cornerRadius = min(radius, half)
    thumbnail.layer.cornerCurve = radius >= half ? .circular : .continuous
  }

  func show(_ file: GridItem, images: GridImages, style: Style) {
    load?.cancel()
    load = nil
    picture.image = nil
    icon.fileExtension = file.label
    isLoading = file.isLoading
    isWaiting = false
    icon.isHidden = isLoading || !file.image.isEmpty
    isAccessibilityElement = !isLoading
    play.isHidden = !file.isVideo || file.image.isEmpty
    title.text = file.name
    detail.text = file.detail
    setNeedsLayout()
    accessibilityLabel = file.name
    apply(style)
    guard !file.image.isEmpty else { return }

    var immediate = true
    let side = style.isList ? Self.rowHeight : max(bounds.width, bounds.height)
    load = images.load(
      file.image, fileName: file.image == file.uri ? file.fileName : nil, side: side
    ) { [weak self] image in
      guard let self else { return }
      self.isWaiting = false
      self.icon.isHidden = image != nil
      self.play.isHidden = !file.isVideo || image == nil
      guard !immediate, image != nil else {
        self.picture.image = image
        self.updateBackground()
        return
      }
      UIView.transition(with: self.picture, duration: 0.2, options: .transitionCrossDissolve) {
        self.picture.image = image
      }
    }
    immediate = false
    isWaiting = load != nil
  }

  func apply(_ style: Style) {
    self.style = style
    title.isHidden = !style.isList
    detail.isHidden = !style.isList
    skeletons.forEach { $0.color = style.color }
    skeletons[0].isHidden = !isLoading && !isWaiting
    skeletons[1...].forEach { $0.isHidden = !isLoading || !style.isList }
    updateBackground()
    setNeedsLayout()
  }

  /// A row's icon needs no box around it.
  private func updateBackground() {
    thumbnail.backgroundColor = style.isList && !icon.isHidden ? .clear : style.color
  }

  override func prepareForReuse() {
    super.prepareForReuse()
    load?.cancel()
    load = nil
    picture.image = nil
  }
}
