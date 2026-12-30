import UIKit

/// The options of an open file. ViewerMenu from viewerMenu.ts.
struct ViewerMenu {
  let isFooter: Bool
  /// For photos and videos.
  private let media: [FileMenuEntry]
  private let other: [FileMenuEntry]

  init(_ menu: [String: Any]) {
    func entries(_ key: String) -> [FileMenuEntry] {
      (menu[key] as? [[String: Any]] ?? []).map(FileMenuEntry.init)
    }
    isFooter = menu["footer"] as? Bool ?? false
    media = entries("media")
    other = entries("other")
  }

  var isEmpty: Bool { media.isEmpty && other.isEmpty }

  func entries(isMedia: Bool) -> [FileMenuEntry] { isMedia ? media : other }
}

/// One round button with a menu, or a row of buttons.
final class ViewerMenuBar: UIView {
  static let height: CGFloat = 48

  private let isFooter: Bool
  private let onSelect: (FileMenuEntry) -> Void
  private let stack = UIStackView()
  private var entries: [FileMenuEntry]?
  private var maxButtons = 0

  init(isFooter: Bool, onSelect: @escaping (FileMenuEntry) -> Void) {
    self.isFooter = isFooter
    self.onSelect = onSelect
    super.init(frame: .zero)
    stack.spacing = 10
    stack.translatesAutoresizingMaskIntoConstraints = false
    addSubview(stack)
    NSLayoutConstraint.activate([
      stack.leadingAnchor.constraint(equalTo: leadingAnchor),
      stack.trailingAnchor.constraint(equalTo: trailingAnchor),
      stack.topAnchor.constraint(equalTo: topAnchor),
      stack.bottomAnchor.constraint(equalTo: bottomAnchor),
    ])
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("Not used") }

  /// `maxButtons` fit between QuickLook's own buttons, together with a separate one.
  func show(_ next: [FileMenuEntry], maxButtons: Int) {
    guard next != entries || maxButtons != self.maxButtons else { return }
    entries = next
    self.maxButtons = maxButtons
    stack.arrangedSubviews.forEach { $0.removeFromSuperview() }
    guard !next.isEmpty else { return }
    guard isFooter else {
      stack.addArrangedSubview(glass(around: [menuButton(next)]))
      return
    }
    // Delete is on its own, so that nobody hits it by accident.
    let separate = next.count > 1 ? next.last(where: \.isDestructive) : nil
    // The options of the app come first.
    let rest = (next.filter { $0.group > 0 } + next.filter { $0.group == 0 }).filter { $0 != separate }
    let fits = rest.count <= maxButtons
    let visible = fits ? rest : Array(rest.prefix(maxButtons - 1))
    var buttons = visible.map(button)
    if !fits { buttons.append(menuButton(Array(rest.dropFirst(visible.count)))) }
    stack.addArrangedSubview(glass(around: buttons))
    if let separate { stack.addArrangedSubview(glass(around: [button(separate)])) }
  }

  private func glass(around buttons: [UIButton]) -> UIView {
    let glass = UIVisualEffectView(effect: ThumbnailStrip.effect)
    ThumbnailStrip.round(glass, radius: Self.height / 2)
    let row = UIStackView(arrangedSubviews: buttons)
    row.translatesAutoresizingMaskIntoConstraints = false
    glass.contentView.addSubview(row)
    NSLayoutConstraint.activate([
      row.leadingAnchor.constraint(equalTo: glass.contentView.leadingAnchor),
      row.trailingAnchor.constraint(equalTo: glass.contentView.trailingAnchor),
      row.topAnchor.constraint(equalTo: glass.contentView.topAnchor),
      row.bottomAnchor.constraint(equalTo: glass.contentView.bottomAnchor),
    ])
    return glass
  }

  private func menuButton(_ entries: [FileMenuEntry]) -> UIButton {
    let button = round(UIImage(systemName: "ellipsis"), label: "More")
    button.showsMenuAsPrimaryAction = true
    button.menu = FileMenu.menu(entries) { [weak self] id in
      if let entry = entries.first(where: { $0.id == id }) { self?.onSelect(entry) }
    }
    return button
  }

  private func button(_ entry: FileMenuEntry) -> UIButton {
    // Without an icon, its first letter.
    let image = UIImage(systemName: entry.icon)
      ?? UIImage(systemName: "\(entry.title.prefix(1).lowercased()).circle")
      ?? UIImage(systemName: "circle")
    let button = round(image, label: entry.title)
    if entry.isDestructive { button.configuration?.baseForegroundColor = .systemRed }
    button.addAction(UIAction { [weak self] _ in self?.onSelect(entry) }, for: .primaryActionTriggered)
    return button
  }

  private func round(_ image: UIImage?, label: String) -> UIButton {
    let button = UIButton(configuration: .plain())
    button.configuration?.image = image
    button.configuration?.baseForegroundColor = .label
    button.configuration?.preferredSymbolConfigurationForImage = UIImage.SymbolConfiguration(pointSize: 17, weight: .medium)
    button.accessibilityLabel = label
    button.widthAnchor.constraint(equalToConstant: Self.height).isActive = true
    button.heightAnchor.constraint(equalToConstant: Self.height).isActive = true
    return button
  }
}
