import UIKit

#if SWIFT_PACKAGE
import QuickviewInterface
#endif

struct FileMenuEntry: Equatable {
  let id: String
  let title: String
  let icon: String
  let isDestructive: Bool
  let group: Int
  /// In the viewer: closes it first.
  let closes: Bool

  init(_ entry: [String: Any]) {
    id = entry["id"] as? String ?? ""
    title = entry["title"] as? String ?? ""
    icon = entry["icon"] as? String ?? ""
    isDestructive = entry["destructive"] as? Bool ?? false
    group = entry["group"] as? Int ?? 0
    closes = entry["closes"] as? Bool ?? false
  }
}

enum FileMenu {
  /// Each group is a section with a line around it.
  static func menu(_ entries: [FileMenuEntry], onSelect: @escaping (String) -> Void) -> UIMenu {
    let groups = Dictionary(grouping: entries, by: \.group).sorted { $0.key < $1.key }
    return UIMenu(children: groups.map { _, entries in
      UIMenu(options: .displayInline, children: entries.map { entry in
        UIAction(
          title: entry.title,
          image: entry.icon.isEmpty ? nil : UIImage(systemName: entry.icon),
          attributes: entry.isDestructive ? .destructive : []
        ) { _ in onSelect(entry.id) }
      })
    })
  }
}

/// Adds the menu to a view of React Native.
@objc(QuickviewMenuImpl) public final class QuickviewMenuImpl: NSObject, QuickviewMenuInterface {
  public var onSelect: ((String) -> Void)?
  private var entries: [FileMenuEntry] = []
  private weak var content: UIView?
  private weak var button: MenuButton?

  public func attach(to view: UIView) {
    content = view
    view.addInteraction(UIContextMenuInteraction(delegate: self))
  }

  /// Only a button can open its menu on a tap, so this puts one on top.
  public var opensOnPress = false {
    didSet {
      guard opensOnPress != oldValue else { return }
      button?.removeFromSuperview()
      guard opensOnPress, let content, let box = content.superview else { return }
      let button = MenuButton(frame: box.bounds)
      button.content = content
      button.autoresizingMask = [.flexibleWidth, .flexibleHeight]
      button.showsMenuAsPrimaryAction = true
      box.addSubview(button)
      self.button = button
      updateButton()
    }
  }

  private func updateButton() {
    button?.menu = entries.isEmpty ? nil : FileMenu.menu(entries) { [weak self] in self?.onSelect?($0) }
  }

  public func setMenu(_ entries: [[String: Any]]) {
    let next = entries.map(FileMenuEntry.init)
    guard next != self.entries else { return }
    self.entries = next
    updateButton()
  }

  private func preview(_ interaction: UIContextMenuInteraction) -> UITargetedPreview? {
    guard let view = interaction.view, view.window != nil else { return nil }
    let parameters = UIPreviewParameters()
    parameters.backgroundColor = .clear
    parameters.visiblePath = UIBezierPath(roundedRect: view.bounds, cornerRadius: 12)
    return UITargetedPreview(view: view, parameters: parameters)
  }
}

extension QuickviewMenuImpl: UIContextMenuInteractionDelegate {
  public func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction, configurationForMenuAtLocation location: CGPoint
  ) -> UIContextMenuConfiguration? {
    guard !entries.isEmpty, !opensOnPress else { return nil }
    return UIContextMenuConfiguration(identifier: nil, previewProvider: nil) { [weak self, entries] _ in
      FileMenu.menu(entries) { self?.onSelect?($0) }
    }
  }

  public func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction,
    previewForHighlightingMenuWithConfiguration configuration: UIContextMenuConfiguration
  ) -> UITargetedPreview? {
    preview(interaction)
  }

  public func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction,
    previewForDismissingMenuWithConfiguration configuration: UIContextMenuConfiguration
  ) -> UITargetedPreview? {
    preview(interaction)
  }
}

private final class MenuButton: UIButton {
  weak var content: UIView?

  override var isHighlighted: Bool {
    didSet {
      UIView.animate(withDuration: 0.15) { self.content?.alpha = self.isHighlighted ? 0.55 : 1 }
    }
  }
}
