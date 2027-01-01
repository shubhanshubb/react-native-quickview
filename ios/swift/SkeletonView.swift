import UIKit

/// A grey box with a soft light passing over it, while something loads.
final class SkeletonView: UIView {
  override class var layerClass: AnyClass { CAGradientLayer.self }
  private var gradient: CAGradientLayer { layer as! CAGradientLayer }

  var color = UIColor.secondarySystemBackground {
    didSet { updateColors() }
  }

  override init(frame: CGRect) {
    super.init(frame: frame)
    isUserInteractionEnabled = false
    gradient.startPoint = CGPoint(x: 0, y: 0.4)
    gradient.endPoint = CGPoint(x: 1, y: 0.6)
    gradient.locations = [-1, -0.5, 0]
    updateColors()
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("Not used") }

  override var isHidden: Bool {
    didSet { animate() }
  }

  override func didMoveToWindow() {
    super.didMoveToWindow()
    animate()
  }

  override func traitCollectionDidChange(_ previous: UITraitCollection?) {
    super.traitCollectionDidChange(previous)
    updateColors()
  }

  private func updateColors() {
    let base = color.resolvedColor(with: traitCollection)
    let light = UIColor.label.resolvedColor(with: traitCollection).withAlphaComponent(0.07)
    backgroundColor = base
    gradient.colors = [UIColor.clear.cgColor, light.cgColor, UIColor.clear.cgColor]
  }

  private func animate() {
    gradient.removeAllAnimations()
    guard window != nil, !isHidden, !UIAccessibility.isReduceMotionEnabled else { return }
    let animation = CABasicAnimation(keyPath: "locations")
    animation.fromValue = [-1, -0.5, 0]
    animation.toValue = [1, 1.5, 2]
    animation.duration = 1.4
    animation.repeatCount = .infinity
    // The same moment for every tile, however late it appears.
    animation.beginTime = 1
    animation.isRemovedOnCompletion = false
    gradient.add(animation, forKey: "light")
  }
}
