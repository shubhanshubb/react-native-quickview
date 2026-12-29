import UIKit

struct GridDate: Equatable {
  /// The first file of the group.
  let index: Int
  let title: String
}

/// Labels such as "May 2026" over the grid. The one of the files at the top
/// stays there until the next one pushes it away. Keep in sync with GridDates.kt.
final class GridDates: UIView {
  var dates: [GridDate] = []
  private var pills: [Pill] = []

  override init(frame: CGRect) {
    super.init(frame: frame)
    isUserInteractionEnabled = false
    clipsToBounds = true
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("Not used") }

  /// `frameOf` is where a tile is, relative to this view.
  func update(frameOf: (Int) -> CGRect?) {
    var used = 0
    if !isHidden, !dates.isEmpty {
      let margin: CGFloat = 8
      let height = Pill.height
      let tops = dates.map { frameOf($0.index)?.minY }
      // The last group that begins above the edge is the pinned one.
      let pinned = tops.lastIndex { ($0 ?? .infinity) <= 0 } ?? 0
      var free = -CGFloat.infinity
      for index in pinned..<dates.count {
        guard let top = tops[index] else { break }
        if top > bounds.height { break }
        var y = top + margin
        if y < margin {
          y = margin
          if index + 1 < tops.count, let next = tops[index + 1] { y = min(y, next + margin - height - 4) }
        }
        // Too close to the one before.
        if y < free { continue }
        free = y + height + 4
        if used == pills.count {
          pills.append(Pill())
          addSubview(pills[used])
        }
        pills[used].show(dates[index].title, at: CGPoint(x: margin, y: y), in: bounds)
        used += 1
      }
    }
    for (index, pill) in pills.enumerated() { pill.isHidden = index >= used }
  }

  private final class Pill: UILabel {
    static var height: CGFloat { UIFontMetrics(forTextStyle: .subheadline).scaledValue(for: 28) }

    init() {
      super.init(frame: .zero)
      font = .preferredFont(forTextStyle: .subheadline).withWeight(.semibold)
      textColor = .white
      textAlignment = .center
      backgroundColor = UIColor(white: 0.05, alpha: 0.78)
      layer.cornerRadius = 8
      layer.cornerCurve = .continuous
      clipsToBounds = true
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Not used") }

    func show(_ title: String, at origin: CGPoint, in area: CGRect) {
      if text != title { text = title }
      let width = min(sizeThatFits(area.size).width + 20, area.width - 16)
      let x = effectiveUserInterfaceLayoutDirection == .rightToLeft ? area.width - origin.x - width : origin.x
      frame = CGRect(x: x, y: origin.y, width: width, height: Self.height)
    }
  }
}

private extension UIFont {
  func withWeight(_ weight: UIFont.Weight) -> UIFont {
    let descriptor = fontDescriptor.addingAttributes([.traits: [UIFontDescriptor.TraitKey.weight: weight]])
    return UIFont(descriptor: descriptor, size: 0)
  }
}
