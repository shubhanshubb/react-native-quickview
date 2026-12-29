import Photos
import UIKit
import UniformTypeIdentifiers

/// Saves photos and videos to Photos, and other files to where the user
/// chooses. Main thread only.
final class FileSaver: NSObject {
  /// False if the user cancelled.
  typealias Completion = (Result<Bool, QuickviewError>) -> Void

  // The picker holds its delegate weakly.
  private static var active: FileSaver?

  private let picker: UIDocumentPickerViewController
  private var completion: Completion?

  private init(file: URL, completion: @escaping Completion) {
    picker = UIDocumentPickerViewController(forExporting: [file], asCopy: true)
    self.completion = completion
  }

  static func save(
    _ file: URL, from controller: @escaping () throws -> UIViewController, completion: @escaping Completion
  ) {
    // iOS ends the app if it asks without this text in the Info.plist.
    let mayAsk = Bundle.main.object(forInfoDictionaryKey: "NSPhotoLibraryAddUsageDescription") != nil
    guard mayAsk, let type = resourceType(of: file) else {
      return export(file, from: controller, completion: completion)
    }
    PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
      guard status == .authorized || status == .limited else {
        DispatchQueue.main.async {
          completion(.failure(QuickviewError(.permission, "The app may not add to the photo library.")))
        }
        return
      }
      PHPhotoLibrary.shared().performChanges {
        PHAssetCreationRequest.forAsset().addResource(with: type, fileURL: file, options: nil)
      } completionHandler: { saved, _ in
        DispatchQueue.main.async {
          if saved {
            completion(.success(true))
          } else {
            // Photos can't hold every kind of image and video.
            export(file, from: controller, completion: completion)
          }
        }
      }
    }
  }

  private static func resourceType(of file: URL) -> PHAssetResourceType? {
    guard let type = UTType(filenameExtension: file.pathExtension), !type.conforms(to: .svg) else { return nil }
    if type.conforms(to: .image) { return .photo }
    return type.conforms(to: .movie) ? .video : nil
  }

  private static func export(
    _ file: URL, from controller: () throws -> UIViewController, completion: @escaping Completion
  ) {
    do {
      let controller = try controller()
      let saver = FileSaver(file: file, completion: completion)
      saver.picker.delegate = saver
      active = saver
      controller.present(saver.picker, animated: true)
      saver.picker.presentationController?.delegate = saver
    } catch {
      completion(.failure(error as? QuickviewError ?? QuickviewError(.io, error.localizedDescription)))
    }
  }

  private func finish(_ saved: Bool) {
    let done = completion
    completion = nil
    Self.active = nil
    done?(.success(saved))
  }
}

extension FileSaver: UIDocumentPickerDelegate, UIAdaptivePresentationControllerDelegate {
  func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
    finish(!urls.isEmpty)
  }

  func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
    finish(false)
  }

  func presentationControllerDidDismiss(_ presentationController: UIPresentationController) {
    finish(false)
  }
}
