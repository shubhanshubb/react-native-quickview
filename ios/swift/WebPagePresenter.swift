import SafariServices

/// Shows a web page in Safari's in-app view. Main thread only.
final class WebPagePresenter: NSObject, SFSafariViewControllerDelegate {
  // SFSafariViewController holds its delegate weakly.
  private static var active: WebPagePresenter?

  static var isPresenting: Bool { active != nil }

  private let onClose: () -> Void

  private init(onClose: @escaping () -> Void) {
    self.onClose = onClose
  }

  static func present(
    _ page: URL, from controller: UIViewController, onPresented: @escaping () -> Void, onClose: @escaping () -> Void
  ) {
    let presenter = WebPagePresenter(onClose: onClose)
    active = presenter
    let safari = SFSafariViewController(url: page)
    safari.delegate = presenter
    controller.present(safari, animated: true, completion: onPresented)
  }

  func safariViewControllerDidFinish(_ controller: SFSafariViewController) {
    Self.active = nil
    onClose()
  }
}
