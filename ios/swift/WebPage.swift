import Foundation

enum WebPage {
  private static let mimeTypes = ["text/html", "application/xhtml+xml"]
  private static let extensions = ["html", "htm", "xhtml"]

  /// Keep in sync with WebPage.kt.
  static func isPage(_ response: URLResponse?, for request: DownloadRequest) -> Bool {
    guard request.fileName == nil, let response = response as? HTTPURLResponse,
      mimeTypes.contains(response.mimeType?.lowercased() ?? "")
    else { return false }
    let disposition = response.value(forHTTPHeaderField: "Content-Disposition") ?? ""
    if disposition.lowercased().hasPrefix("attachment") {
      return false
    }
    if (200...299).contains(response.statusCode) {
      return true
    }
    // Many sites turn away anything that isn't a browser, so let one try. For a
    // link to a file, this is a real error.
    return [403, 429, 503].contains(response.statusCode)
      && ([""] + extensions).contains(request.url.pathExtension.lowercased())
  }
}
