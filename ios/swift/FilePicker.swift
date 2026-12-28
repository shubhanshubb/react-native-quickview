import PhotosUI
import UIKit
import UniformTypeIdentifiers

struct PickedFile {
  let url: URL
  let size: Int
  let mimeType: String?
}

/// Shows the system's file or photo picker. Both run outside the app, so
/// neither needs a permission. Main thread only.
final class FilePicker: NSObject {
  typealias Completion = (Result<[PickedFile], QuickviewError>) -> Void

  // The pickers hold their delegate weakly.
  private static var active: FilePicker?

  static var isPresenting: Bool { active != nil }

  private let picker: UIViewController
  private var completion: Completion?

  private init(picker: UIViewController, completion: @escaping Completion) {
    self.picker = picker
    self.completion = completion
  }

  /// Completes with an empty list if the user cancels.
  static func present(
    media: Bool,
    multiple: Bool,
    mimeTypes: [String],
    from controller: UIViewController,
    completion: @escaping Completion
  ) {
    let types = mimeTypes.compactMap(type(forMimeType:))
    if media {
      var configuration = PHPickerConfiguration()
      configuration.selectionLimit = multiple ? 0 : 1
      // The original file. The default may convert it, which is slow for videos.
      configuration.preferredAssetRepresentationMode = .current
      let images = types.contains { $0.conforms(to: .image) }
      let videos = types.contains { $0.conforms(to: .audiovisualContent) }
      if images != videos {
        configuration.filter = images ? .images : .videos
      } else {
        configuration.filter = .any(of: [.images, .videos])
      }
      let picker = PHPickerViewController(configuration: configuration)
      let handler = FilePicker(picker: picker, completion: completion)
      picker.delegate = handler
      handler.present(from: controller)
    } else {
      let picker = UIDocumentPickerViewController(forOpeningContentTypes: types.isEmpty ? [.item] : types, asCopy: true)
      picker.allowsMultipleSelection = multiple
      let handler = FilePicker(picker: picker, completion: completion)
      picker.delegate = handler
      handler.present(from: controller)
    }
  }

  private static func type(forMimeType mimeType: String) -> UTType? {
    switch mimeType.lowercased() {
    case "*/*": return .item
    case "image/*": return .image
    case "video/*": return .movie
    case "audio/*": return .audio
    case "text/*": return .text
    default: return UTType(mimeType: mimeType)
    }
  }

  private func present(from controller: UIViewController) {
    Self.active = self
    controller.present(picker, animated: true)
    // Neither delegate promises to say when the sheet is swiped away.
    picker.presentationController?.delegate = self
  }

  /// Waits for the picker to leave the screen, so the app can open a preview
  /// right after this.
  private func finish(_ result: Result<[PickedFile], QuickviewError>) {
    guard completion != nil else { return }
    if picker.presentingViewController != nil {
      DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { self.finish(result) }
      return
    }
    let done = completion
    completion = nil
    Self.active = nil
    done?(result)
  }

  /// Moves or copies a file into a folder of its own in our cache.
  private static func keep(_ source: URL, move: Bool) -> Result<PickedFile, QuickviewError> {
    do {
      let file = try DownloadCache.newDirectory(prefix: "picked").appendingPathComponent(source.lastPathComponent)
      if move {
        try FileManager.default.moveItem(at: source, to: file)
      } else {
        try FileManager.default.copyItem(at: source, to: file)
      }
      return .success(PickedFile(
        url: file,
        size: try file.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0,
        mimeType: UTType(filenameExtension: file.pathExtension)?.preferredMIMEType))
    } catch {
      return .failure(QuickviewError(.io, error.localizedDescription))
    }
  }

  /// All of the files, or the first error.
  private static func combine(_ results: [Result<PickedFile, QuickviewError>]) -> Result<[PickedFile], QuickviewError> {
    var files = [PickedFile]()
    for result in results {
      switch result {
      case .success(let file): files.append(file)
      case .failure(let error): return .failure(error)
      }
    }
    return .success(files)
  }
}

extension FilePicker: UIDocumentPickerDelegate {
  func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
    DispatchQueue.global(qos: .userInitiated).async {
      // These are already copies made for us.
      let result = Self.combine(urls.map { Self.keep($0, move: true) })
      DispatchQueue.main.async { self.finish(result) }
    }
  }

  func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
    finish(.success([]))
  }
}

extension FilePicker: PHPickerViewControllerDelegate {
  func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
    // Whatever is chosen from here on is final, even if the sheet is dismissed.
    picker.presentationController?.delegate = nil
    picker.dismiss(animated: true)
    var files = [Result<PickedFile, QuickviewError>?](repeating: nil, count: results.count)
    let group = DispatchGroup()
    for (index, provider) in results.map(\.itemProvider).enumerated() {
      let types = provider.registeredTypeIdentifiers.compactMap { UTType($0) }
      // A Live Photo has both. Its picture is what the user saw.
      guard let type = types.first(where: { $0.conforms(to: .image) })
        ?? types.first(where: { $0.conforms(to: .audiovisualContent) })
      else {
        files[index] = .failure(QuickviewError(.unsupported, "The picked item is not a photo or video."))
        continue
      }
      group.enter()
      provider.loadFileRepresentation(forTypeIdentifier: type.identifier) { url, error in
        // The file is deleted as soon as this returns.
        let file = url.map { Self.keep($0, move: false) }
          ?? .failure(QuickviewError(.io, error?.localizedDescription ?? "Could not read the picked item."))
        DispatchQueue.main.async {
          files[index] = file
          group.leave()
        }
      }
    }
    group.notify(queue: .main) { self.finish(Self.combine(files.compactMap { $0 })) }
  }
}

extension FilePicker: UIAdaptivePresentationControllerDelegate {
  func presentationControllerDidDismiss(_ presentationController: UIPresentationController) {
    finish(.success([]))
  }
}
