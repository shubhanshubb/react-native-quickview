import ObjectiveC
import UIKit
import UniformTypeIdentifiers

#if SWIFT_PACKAGE
import QuickviewInterface
#endif

/// Adds Paste to the menu of a text box inside its view, for copied files.
///
/// React Native's text box takes text only, and its delegate isn't ours to
/// replace. So this changes how its class answers two questions, and only for
/// text boxes inside a QuickViewPaste. All others get the original answer.
@objc(QuickviewPasteImpl) public final class QuickviewPasteImpl: NSObject, QuickviewPasteInterface {
  public var onPaste: ((String, String, Double, String) -> Void)?
  public var onError: ((String, String) -> Void)?
  private weak var view: UIView?

  private static let all = NSHashTable<QuickviewPasteImpl>.weakObjects()
  private static var changedClasses = Set<ObjectIdentifier>()

  public func attach(to view: UIView) {
    self.view = view
    Self.all.add(self)
    // A text box must be active before it shows its menu.
    for name in [UITextView.textDidBeginEditingNotification, UITextField.textDidBeginEditingNotification] {
      NotificationCenter.default.addObserver(self, selector: #selector(began), name: name, object: nil)
    }
  }

  @objc private func began(_ notification: Notification) {
    guard let input = notification.object as? UIView, let view, input.isDescendant(of: view),
      let type = (input as NSObject).classForCoder as? NSObject.Type
    else { return }
    Self.change(type)
  }

  private static func owner(of input: UIView) -> QuickviewPasteImpl? {
    all.allObjects.first { $0.view.map(input.isDescendant) == true }
  }

  private static func change(_ type: NSObject.Type) {
    guard changedClasses.insert(ObjectIdentifier(type)).inserted else { return }
    let paste = #selector(UIResponderStandardEditActions.paste(_:))
    let canPerform = #selector(UIResponder.canPerformAction(_:withSender:))

    typealias CanPerform = @convention(c) (UIView, Selector, Selector, Any?) -> Bool
    replace(canPerform, of: type) { original in
      let original = unsafeBitCast(original, to: CanPerform.self)
      let block: @convention(block) (UIView, Selector, Any?) -> Bool = { input, action, sender in
        if original(input, canPerform, action, sender) { return true }
        guard action == paste, (input as? UITextView)?.isEditable != false else { return false }
        return owner(of: input) != nil && Clipboard.hasFile
      }
      return block
    }

    typealias Paste = @convention(c) (UIView, Selector, Any?) -> Void
    replace(paste, of: type) { original in
      let original = unsafeBitCast(original, to: Paste.self)
      let block: @convention(block) (UIView, Any?) -> Void = { input, sender in
        guard let owner = owner(of: input), Clipboard.hasFile else { return original(input, paste, sender) }
        owner.paste()
      }
      return block
    }
  }

  private static func replace(_ selector: Selector, of type: NSObject.Type, with block: (IMP) -> Any) {
    guard let method = class_getInstanceMethod(type, selector) else { return }
    let next = imp_implementationWithBlock(block(method_getImplementation(method)))
    // Only changes this class, even if the method belongs to its superclass.
    if !class_addMethod(type, selector, next, method_getTypeEncoding(method)) {
      method_setImplementation(method, next)
    }
  }

  private func paste() {
    Clipboard.read { result in
      DispatchQueue.main.async { [weak self] in
        switch result {
        case .success(let uri):
          guard let uri, let file = URL(string: uri), file.isFileURL else { return }
          let size = (try? file.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
          let mimeType = UTType(filenameExtension: file.pathExtension)?.preferredMIMEType ?? ""
          self?.onPaste?(uri, file.lastPathComponent, Double(size), mimeType)
        case .failure(let error):
          self?.onError?(error.code.rawValue, error.message)
        }
      }
    }
  }
}
