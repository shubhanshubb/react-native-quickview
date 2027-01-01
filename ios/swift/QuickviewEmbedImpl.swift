import QuickLook
import UIKit

#if SWIFT_PACKAGE
import QuickviewInterface
#endif

/// Hosts QLPreviewController inside another screen.
@objc(QuickviewEmbedImpl) public final class QuickviewEmbedImpl: UIView, QuickviewEmbedInterface {
  public var onLoad: (() -> Void)?
  public var onError: ((String, String) -> Void)?

  private var item: PreviewItem?
  private var preview: QLPreviewController?
  private var reportedLoad = false

  public func show(uri: String?) {
    detach()
    item = nil
    reportedLoad = false
    guard let uri else { return }
    do {
      let file = try LocalFile.existing(uri)
      guard PreviewPresenter.canPreview(file) else {
        throw QuickviewError(.unsupported, "QuickLook can't preview \(file.lastPathComponent)")
      }
      item = PreviewItem(url: file, title: nil)
      attach()
      DamagedFile.check(file) { [weak self] in
        guard self?.item?.previewItemURL == file else { return }
        Toast.show(DamagedFile.message)
        self?.onError?(QuickviewError.Code.io.rawValue, DamagedFile.message)
      }
    } catch {
      let error = error as? QuickviewError ?? QuickviewError(.io, error.localizedDescription)
      onError?(error.code.rawValue, error.message)
    }
  }

  /// Leaving the window also has to stop a video that is playing.
  public override func didMoveToWindow() {
    super.didMoveToWindow()
    if window == nil {
      detach()
    } else {
      attach()
    }
  }

  public override func layoutSubviews() {
    super.layoutSubviews()
    preview?.view.frame = bounds
  }

  private func attach() {
    guard window != nil, preview == nil, item != nil, let parent = parentViewController else { return }
    let preview = QLPreviewController()
    preview.dataSource = self
    self.preview = preview
    parent.addChild(preview)
    preview.view.frame = bounds
    addSubview(preview.view)
    preview.didMove(toParent: parent)
    if !reportedLoad {
      reportedLoad = true
      onLoad?()
    }
  }

  private func detach() {
    guard let preview else { return }
    self.preview = nil
    preview.willMove(toParent: nil)
    preview.view.removeFromSuperview()
    preview.removeFromParent()
  }

  private var parentViewController: UIViewController? {
    var responder = next
    while let current = responder {
      if let controller = current as? UIViewController {
        return controller
      }
      responder = current.next
    }
    return nil
  }
}

extension QuickviewEmbedImpl: QLPreviewControllerDataSource {
  public func numberOfPreviewItems(in controller: QLPreviewController) -> Int { item == nil ? 0 : 1 }

  public func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem {
    item ?? PreviewItem(url: nil, title: nil)
  }
}
