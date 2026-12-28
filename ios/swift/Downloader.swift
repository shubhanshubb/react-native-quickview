import Foundation

struct DownloadRequest {
  let id: String
  let url: URL
  var fileName: String?
  var headers: [String: String] = [:]
  /// Seconds without receiving data. nil uses the system default.
  var timeout: TimeInterval?
  /// Bytes. nil means no limit.
  var maxSize: Int64?
  var useCache = true
  /// Fail with .webPage instead of saving a web page.
  var skipWebPages = false
}

final class Downloader: NSObject, URLSessionDownloadDelegate {
  /// The total is -1 when the server does not report a size.
  typealias Progress = (_ bytesWritten: Int64, _ totalBytes: Int64) -> Void
  typealias Completion = (Result<URL, QuickviewError>) -> Void

  private final class Job {
    let request: DownloadRequest
    let task: URLSessionDownloadTask
    let progress: Progress
    let completion: Completion
    var result: Result<URL, QuickviewError>?
    var lastProgress: TimeInterval = 0

    init(request: DownloadRequest, task: URLSessionDownloadTask, progress: @escaping Progress, completion: @escaping Completion) {
      self.request = request
      self.task = task
      self.progress = progress
      self.completion = completion
    }

    /// The completion runs later, from didCompleteWithError.
    func stop(_ error: QuickviewError) {
      if result == nil {
        result = .failure(error)
      }
      task.cancel()
    }
  }

  private let queue: OperationQueue = {
    let queue = OperationQueue()
    queue.maxConcurrentOperationCount = 1
    return queue
  }()

  private lazy var session: URLSession = {
    let configuration = URLSessionConfiguration.default
    // We keep our own copy of each file, so don't store it twice.
    configuration.urlCache = nil
    return URLSession(configuration: configuration, delegate: self, delegateQueue: queue)
  }()

  // Only touched on `queue`, which is serial. So is `session`.
  private var jobs: [Int: Job] = [:]

  func download(_ request: DownloadRequest, progress: @escaping Progress, completion: @escaping Completion) {
    queue.addOperation { [self] in
      if request.useCache, let cached = DownloadCache.file(for: request) {
        completion(.success(cached))
        return
      }
      var urlRequest = URLRequest(url: request.url)
      for (name, value) in request.headers {
        urlRequest.setValue(value, forHTTPHeaderField: name)
      }
      if let timeout = request.timeout {
        urlRequest.timeoutInterval = timeout
      }
      let task = session.downloadTask(with: urlRequest)
      jobs[task.taskIdentifier] = Job(request: request, task: task, progress: progress, completion: completion)
      task.resume()
    }
  }

  func cancel(id: String) {
    queue.addOperation { [self] in
      jobs.values.first { $0.request.id == id }?.stop(.cancelled)
    }
  }

  /// URLSession retains its delegate until this is called.
  func invalidate() {
    queue.addOperation { [self] in
      session.invalidateAndCancel()
    }
  }

  static func fileName(for request: DownloadRequest, response: URLResponse?) -> String {
    let suggested = request.fileName ?? response?.suggestedFilename ?? request.url.lastPathComponent
    // lastPathComponent keeps a server or caller from choosing another folder.
    var name = (suggested as NSString).lastPathComponent
    if ["", "/", ".", ".."].contains(name) {
      name = "file"
    }
    if (name as NSString).pathExtension.isEmpty {
      let urlExtension = request.url.pathExtension
      let fileExtension = urlExtension.isEmpty
        ? LocalFile.fileExtension(forMimeType: response?.mimeType)
        : urlExtension
      if let fileExtension {
        name += ".\(fileExtension)"
      }
    }
    return name
  }

  // MARK: - URLSessionDownloadDelegate

  func urlSession(
    _ session: URLSession,
    task: URLSessionTask,
    willPerformHTTPRedirection response: HTTPURLResponse,
    newRequest request: URLRequest,
    completionHandler: @escaping (URLRequest?) -> Void
  ) {
    let from = task.originalRequest?.url
    let to = request.url
    if from?.scheme == to?.scheme, from?.host == to?.host, from?.port == to?.port {
      completionHandler(request)
      return
    }
    // Don't hand the caller's credentials to a different server.
    var stripped = request
    for name in (jobs[task.taskIdentifier]?.request.headers ?? [:]).keys {
      stripped.setValue(nil, forHTTPHeaderField: name)
    }
    completionHandler(stripped)
  }

  func urlSession(
    _ session: URLSession,
    downloadTask: URLSessionDownloadTask,
    didWriteData bytesWritten: Int64,
    totalBytesWritten: Int64,
    totalBytesExpectedToWrite: Int64
  ) {
    guard let job = jobs[downloadTask.taskIdentifier], job.result == nil else {
      return
    }
    if job.request.skipWebPages, WebPage.isPage(downloadTask.response, for: job.request) {
      job.stop(.webPage)
      return
    }
    if let maxSize = job.request.maxSize, max(totalBytesWritten, totalBytesExpectedToWrite) > maxSize {
      job.stop(tooLarge(maxSize))
      return
    }
    // Limit how often we cross into JS, but always report the last chunk.
    let now = ProcessInfo.processInfo.systemUptime
    if now - job.lastProgress >= 0.1 || totalBytesWritten == totalBytesExpectedToWrite {
      job.lastProgress = now
      job.progress(totalBytesWritten, totalBytesExpectedToWrite > 0 ? totalBytesExpectedToWrite : -1)
    }
  }

  func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
    guard let job = jobs[downloadTask.taskIdentifier], job.result == nil else {
      return
    }
    // `location` is deleted when this method returns, so store the file now.
    job.result = finish(job.request, response: downloadTask.response, location: location)
  }

  func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
    guard let job = jobs.removeValue(forKey: task.taskIdentifier) else {
      return
    }
    if let result = job.result {
      job.completion(result)
    } else if (error as? URLError)?.code == .cancelled {
      job.completion(.failure(.cancelled))
    } else {
      job.completion(.failure(QuickviewError(.network, error?.localizedDescription ?? "The download failed.")))
    }
  }

  private func finish(_ request: DownloadRequest, response: URLResponse?, location: URL) -> Result<URL, QuickviewError> {
    let isPage = WebPage.isPage(response, for: request)
    if request.skipWebPages, isPage {
      return .failure(.webPage)
    }
    if let status = (response as? HTTPURLResponse)?.statusCode, !(200...299).contains(status) {
      return .failure(QuickviewError(.http, "The server responded with status \(status)."))
    }
    do {
      if let maxSize = request.maxSize,
        let size = try location.resourceValues(forKeys: [.fileSizeKey]).fileSize, Int64(size) > maxSize {
        return .failure(tooLarge(maxSize))
      }
      let name = Self.fileName(for: request, response: response)
      return .success(try DownloadCache.store(location, named: name, for: request, webPage: isPage))
    } catch {
      return .failure(QuickviewError(.io, error.localizedDescription))
    }
  }

  private func tooLarge(_ maxSize: Int64) -> QuickviewError {
    QuickviewError(.tooLarge, "The file is larger than the \(maxSize) byte limit.")
  }
}
