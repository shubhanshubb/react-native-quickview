import UIKit

/// The system's own dialog for a password.
enum PasswordPrompt {
  /// `completion` gets nil if the user cancels.
  static func show(
    title: String, message: String, confirm: String, cancel: String, from controller: UIViewController,
    completion: @escaping (String?) -> Void
  ) {
    let alert = UIAlertController(title: title, message: message, preferredStyle: .alert)
    let open = UIAlertAction(title: confirm, style: .default) { [weak alert] _ in
      completion(alert?.textFields?.first?.text ?? "")
    }
    open.isEnabled = false
    alert.addTextField { field in
      field.isSecureTextEntry = true
      field.textContentType = .password
      field.accessibilityLabel = title
      field.addAction(UIAction { [weak field] _ in open.isEnabled = field?.text?.isEmpty == false }, for: .editingChanged)
    }
    alert.addAction(UIAlertAction(title: cancel, style: .cancel) { _ in completion(nil) })
    alert.addAction(open)
    alert.preferredAction = open
    controller.present(alert, animated: true)
  }
}
