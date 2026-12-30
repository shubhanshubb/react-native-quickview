import Foundation

struct QuickviewError: Error {
  /// Keep in sync with src/errors.ts.
  enum Code: String {
    case busy = "E_BUSY"
    case cancelled = "E_CANCELLED"
    case fileNotFound = "E_FILE_NOT_FOUND"
    case http = "E_HTTP"
    case invalidUri = "E_INVALID_URI"
    case io = "E_IO"
    case network = "E_NETWORK"
    case noViewController = "E_NO_VIEW_CONTROLLER"
    case password = "E_PASSWORD"
    case permission = "E_PERMISSION"
    case tooLarge = "E_TOO_LARGE"
    case unsupported = "E_UNSUPPORTED"
    /// Internal. Never reaches JS.
    case webPage = "E_WEB_PAGE"
  }

  let code: Code
  let message: String

  init(_ code: Code, _ message: String) {
    self.code = code
    self.message = message
  }

  static let webPage = QuickviewError(.webPage, "The link is a web page.")
  static let cancelled = QuickviewError(.cancelled, "The download was cancelled.")
}
