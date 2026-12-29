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

    [icon, picture, play].forEach(thumbnail.addSubview)
    [thumbnail, title, detail].forEach(contentView.addSubview)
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
    } else {
      thumbnail.frame = bounds
      let height = min(bounds.height * 0.62, 96)
      icon.frame = CGRect(x: 0, y: (bounds.height - height) / 2, width: bounds.width, height: height)
      play.frame = CGRect(x: 8, y: bounds.height - 24, width: 16, height: 16)
    }
    picture.frame = thumbnail.bounds
  }

  func show(_ file: GridItem, images: GridImages, style: Style) {
    load?.cancel()
    load = nil
    picture.image = nil
    icon.fileExtension = file.label
    icon.isHidden = !file.image.isEmpty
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
  }

  func apply(_ style: Style) {
    self.style = style
    title.isHidden = !style.isList
    detail.isHidden = !style.isList
    thumbnail.layer.cornerRadius = style.isList ? 8 : style.cornerRadius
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
