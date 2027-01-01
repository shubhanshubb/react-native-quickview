import UIKit

/// A short message above everything else. iOS has none of its own.
enum Toast {
  private static weak var current: UIView?

  static func show(_ message: String) {
    let windows = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap(\.windows)
    guard !message.isEmpty, let window = windows.first(where: \.isKeyWindow) ?? windows.first else { return }
    current?.removeFromSuperview()

    let label = UILabel()
    label.text = message
    label.font = .preferredFont(forTextStyle: .subheadline)
    label.adjustsFontForContentSizeCategory = true
    label.textColor = .white
    label.textAlignment = .center
    label.numberOfLines = 3
    label.translatesAutoresizingMaskIntoConstraints = false

    let box = UIView()
    box.backgroundColor = UIColor(white: 0.13, alpha: 0.96)
    box.layer.cornerRadius = 20
    box.layer.cornerCurve = .continuous
    box.layer.borderWidth = 0.5
    box.layer.borderColor = UIColor(white: 1, alpha: 0.18).cgColor
    // Never in the way of a tap.
    box.isUserInteractionEnabled = false
    box.translatesAutoresizingMaskIntoConstraints = false
    box.addSubview(label)
    window.addSubview(box)
    NSLayoutConstraint.activate([
      label.topAnchor.constraint(equalTo: box.topAnchor, constant: 11),
      label.bottomAnchor.constraint(equalTo: box.bottomAnchor, constant: -11),
      label.leadingAnchor.constraint(equalTo: box.leadingAnchor, constant: 18),
      label.trailingAnchor.constraint(equalTo: box.trailingAnchor, constant: -18),
      box.centerXAnchor.constraint(equalTo: window.centerXAnchor),
      box.bottomAnchor.constraint(equalTo: window.safeAreaLayoutGuide.bottomAnchor, constant: -72),
      box.widthAnchor.constraint(lessThanOrEqualTo: window.widthAnchor, constant: -48),
    ])
    current = box
    UIAccessibility.post(notification: .announcement, argument: message)

    box.alpha = 0
    UIView.animate(withDuration: 0.2) { box.alpha = 1 }
    UIView.animate(withDuration: 0.3, delay: 3, options: []) {
      box.alpha = 0
    } completion: { _ in
      box.removeFromSuperview()
    }
  }
}
