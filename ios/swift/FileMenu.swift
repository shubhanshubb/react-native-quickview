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

  init(_ entry: [String: Any]) {
    id = entry["id"] as? String ?? ""
    title = entry["title"] as? String ?? ""
    icon = entry["icon"] as? String ?? ""
    isDestructive = entry["destructive"] as? Bool ?? false
    group = entry["group"] as? Int ?? 0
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

  public func attach(to view: UIView) {
    view.addInteraction(UIContextMenuInteraction(delegate: self))
  }

  public func setMenu(_ entries: [[String: Any]]) {
    self.entries = entries.map(FileMenuEntry.init)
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
    guard !entries.isEmpty else { return nil }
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
