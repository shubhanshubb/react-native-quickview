import UIKit

/// How a type of file is drawn. Keep in sync with FileIcon.kt.
enum FileGlyph {
  case lines, image, audio, video, table, braces, word, richText, folder, link

  static func style(for fileExtension: String) -> (glyph: FileGlyph, color: UInt32) {
    switch fileExtension.lowercased() {
    case "pdf": return (.lines, 0xD93A32)
    case "doc", "docx", "docm", "dotx": return (.word, 0x2360C5)
    case "pages", "odt": return (.lines, 0x2360C5)
    case "rtf", "rtfd": return (.richText, 0x7049C2)
    case "ppt", "pptx", "key", "odp": return (.lines, 0xC4471C)
    case "xls", "xlsx", "xlsm", "csv", "tsv", "numbers", "ods": return (.table, 0x1E8A4F)
    case "json", "xml", "yaml", "yml", "html", "htm", "css", "scss", "js", "jsx", "ts", "tsx", "kt", "java", "swift",
      "m", "mm", "h", "c", "cpp", "cs", "go", "rs", "py", "rb", "php", "sh", "sql":
      return (.braces, 0x9A6B00)
    case "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "tif", "tiff", "avif", "dng":
      return (.image, 0x1F7F9E)
    case "mp4", "m4v", "mov", "3gp", "webm", "avi", "mkv": return (.video, 0x7A3FC0)
    case "mp3", "m4a", "aac", "wav", "ogg", "flac", "aif", "aiff", "caf": return (.audio, 0xCF5A17)
    case "zip", "folder": return (.folder, 0xE0A021)
    case "link": return (.link, 0x2F6FDE)
    default: return (.lines, 0x5B6B7A)
    }
  }
}

/// A page with its extension on it, or a folder. Drawn, so any type has one.
final class FileIconView: UIView {
  var fileExtension = "" {
    didSet { if fileExtension != oldValue { setNeedsDisplay() } }
  }

  override init(frame: CGRect) {
    super.init(frame: frame)
    isOpaque = false
    contentMode = .redraw
    isUserInteractionEnabled = false
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("Not used") }

  override func draw(_ rect: CGRect) {
    guard let context = UIGraphicsGetCurrentContext() else { return }
    let scale = min(bounds.width / 66, bounds.height / 84)
    context.translateBy(x: (bounds.width - 66 * scale) / 2, y: (bounds.height - 84 * scale) / 2)
    context.scaleBy(x: scale, y: scale)

    let style = FileGlyph.style(for: fileExtension)
    let color = Self.color(style.color)
    if style.glyph == .folder {
      drawFolder(color)
      return
    }
    let edge = Self.color(0xC3CCD4)
    let page = UIBezierPath()
    page.move(to: CGPoint(x: 7, y: 1))
    page.addLine(to: CGPoint(x: 43, y: 1))
    page.addLine(to: CGPoint(x: 65, y: 23))
    page.addLine(to: CGPoint(x: 65, y: 77))
    page.addQuadCurve(to: CGPoint(x: 59, y: 83), controlPoint: CGPoint(x: 65, y: 83))
    page.addLine(to: CGPoint(x: 7, y: 83))
    page.addQuadCurve(to: CGPoint(x: 1, y: 77), controlPoint: CGPoint(x: 1, y: 83))
    page.addLine(to: CGPoint(x: 1, y: 7))
    page.addQuadCurve(to: CGPoint(x: 7, y: 1), controlPoint: CGPoint(x: 1, y: 1))
    page.close()
    fill(page, .white)
    stroke(page, edge, 1)

    draw(style.glyph, color, context)

    let fold = UIBezierPath()
    fold.move(to: CGPoint(x: 43, y: 1))
    fold.addLine(to: CGPoint(x: 65, y: 23))
    fold.addLine(to: CGPoint(x: 48, y: 23))
    fold.addQuadCurve(to: CGPoint(x: 43, y: 18), controlPoint: CGPoint(x: 43, y: 23))
    fold.close()
    fill(fold, Self.color(0xDCE3E9))
    stroke(fold, edge, 1)

    fill(
      UIBezierPath(
        roundedRect: CGRect(x: 1, y: 57, width: 64, height: 26), byRoundingCorners: [.bottomLeft, .bottomRight],
        cornerRadii: CGSize(width: 6, height: 6)), color)
    drawLabel(fileExtension.isEmpty ? "FILE" : fileExtension.uppercased(), centerY: 70)
  }

  private func draw(_ glyph: FileGlyph, _ color: UIColor, _ context: CGContext) {
    switch glyph {
    case .lines:
      let gray = Self.color(0xC9D2DA)
      fill(bar(14, 14, 20, 5, 2), color)
      fill(bar(14, 25, 38, 3.4, 1.7), gray)
      fill(bar(14, 32.5, 38, 3.4, 1.7), gray)
      fill(bar(14, 40, 24, 3.4, 1.7), gray)
      return
    case .image:
      fill(circle(22, 23, 5.5), Self.color(0xF2B632))
      let hills = line([(11, 47), (24, 34), (31, 41), (42, 27), (55, 47)], closed: true)
      fill(hills, color)
      stroke(hills, color, 3)
      return
    default:
      break
    }
    context.saveGState()
    context.translateBy(x: 5.9, y: 11.5)
    context.scaleBy(x: 0.82, y: 0.82)
    switch glyph {
    case .audio:
      let bars: [(CGFloat, CGFloat, CGFloat)] = [
        (14, 30, 36), (22, 24, 42), (30, 17, 49), (38, 25, 41), (46, 20, 46), (53.5, 30, 36),
      ]
      bars.forEach { stroke(line([($0.0, $0.1), ($0.0, $0.2)]), color, 4.2) }
    case .video:
      fill(circle(33, 33, 16), color)
      let play = line([(28.5, 25.5), (28.5, 40.5), (40.5, 33)], closed: true)
      fill(play, .white)
      stroke(play, .white, 2)
    case .table:
      fill(bar(13, 18, 40, 30, 3), Self.color(0xE3F2E9))
      fill(bar(13, 18, 40, 9, 3), color)
      [[(13, 27), (53, 27)], [(13, 37.5), (53, 37.5)], [(26.3, 27), (26.3, 48)], [(39.7, 27), (39.7, 48)]]
        .forEach { stroke(line($0), color, 2) }
      stroke(bar(13, 18, 40, 30, 3), color, 2.2)
    case .braces:
      // One side, and its mirror image.
      for side: CGFloat in [1, -1] {
        let x = { (value: CGFloat) in 33 + (value - 33) * side }
        let brace = UIBezierPath()
        brace.move(to: CGPoint(x: x(26), y: 18))
        brace.addQuadCurve(to: CGPoint(x: x(20), y: 24), controlPoint: CGPoint(x: x(20), y: 18))
        brace.addLine(to: CGPoint(x: x(20), y: 28))
        brace.addQuadCurve(to: CGPoint(x: x(15), y: 33), controlPoint: CGPoint(x: x(20), y: 33))
        brace.addQuadCurve(to: CGPoint(x: x(20), y: 38), controlPoint: CGPoint(x: x(20), y: 33))
        brace.addLine(to: CGPoint(x: x(20), y: 42))
        brace.addQuadCurve(to: CGPoint(x: x(26), y: 48), controlPoint: CGPoint(x: x(20), y: 48))
        stroke(brace, color, 4.2)
      }
    case .word:
      stroke(line([(16, 21), (22, 43), (33, 24), (44, 43), (50, 21)]), color, 5)
    case .richText:
      stroke(line([(14, 44), (24, 18), (34, 44)]), color, 4.6)
      stroke(line([(17.5, 35.5), (30.5, 35.5)]), color, 4.6)
      stroke(circle(45, 37, 6), color, 4.2)
      stroke(line([(52, 30.5), (52, 44)]), color, 4.2)
    case .link:
      // Two halves of a chain, and the bar that joins them.
      for side: CGFloat in [1, -1] {
        let x = { (value: CGFloat) in 33 + (value - 33) * side }
        let half = UIBezierPath()
        half.move(to: CGPoint(x: x(28), y: 23))
        half.addLine(to: CGPoint(x: x(23), y: 23))
        half.addCurve(
          to: CGPoint(x: x(23), y: 43), controlPoint1: CGPoint(x: x(9.7), y: 23),
          controlPoint2: CGPoint(x: x(9.7), y: 43))
        half.addLine(to: CGPoint(x: x(28), y: 43))
        stroke(half, color, 4.6)
      }
      stroke(line([(25, 33), (41, 33)]), color, 4.6)
    case .lines, .image, .folder:
      break
    }
    context.restoreGState()
  }

  private func drawFolder(_ color: UIColor) {
    fill(bar(1, 13, 30, 20, 5), color)
    fill(bar(1, 20, 64, 51, 6), color)
    fill(bar(1, 28, 64, 43, 6), Self.color(0xF7C64F))
    guard fileExtension.lowercased() != "folder" else { return }
    drawLabel(fileExtension.uppercased(), centerY: 50, color: Self.color(0x6B4700))
  }

  private func drawLabel(_ text: String, centerY: CGFloat, color: UIColor = .white) {
    // Long extensions get smaller letters.
    let text = String(text.prefix(8))
    let size = min(15, 60 / (CGFloat(max(text.count, 1)) * 0.75))
    let label = NSAttributedString(
      string: text, attributes: [.font: UIFont.systemFont(ofSize: size, weight: .heavy), .foregroundColor: color])
    let bounds = label.size()
    label.draw(at: CGPoint(x: 33 - bounds.width / 2, y: centerY - bounds.height / 2))
  }

  private func bar(_ x: CGFloat, _ y: CGFloat, _ width: CGFloat, _ height: CGFloat, _ radius: CGFloat) -> UIBezierPath {
    UIBezierPath(roundedRect: CGRect(x: x, y: y, width: width, height: height), cornerRadius: radius)
  }

  private func circle(_ x: CGFloat, _ y: CGFloat, _ radius: CGFloat) -> UIBezierPath {
    UIBezierPath(ovalIn: CGRect(x: x - radius, y: y - radius, width: radius * 2, height: radius * 2))
  }

  private func line(_ points: [(CGFloat, CGFloat)], closed: Bool = false) -> UIBezierPath {
    let path = UIBezierPath()
    points.enumerated().forEach { index, point in
      let point = CGPoint(x: point.0, y: point.1)
      if index == 0 { path.move(to: point) } else { path.addLine(to: point) }
    }
    if closed { path.close() }
    return path
  }

  private func fill(_ path: UIBezierPath, _ color: UIColor) {
    color.setFill()
    path.fill()
  }

  private func stroke(_ path: UIBezierPath, _ color: UIColor, _ width: CGFloat) {
    color.setStroke()
    path.lineWidth = width
    path.lineCapStyle = .round
    path.lineJoinStyle = .round
    path.stroke()
  }

  private static func color(_ hex: UInt32) -> UIColor {
    UIColor(
      red: CGFloat(hex >> 16 & 0xFF) / 255, green: CGFloat(hex >> 8 & 0xFF) / 255, blue: CGFloat(hex & 0xFF) / 255,
      alpha: 1)
  }
}
