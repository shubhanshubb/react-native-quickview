import UIKit

/// Where each tile goes, in columns and rows. Keep in sync with GridSlots.kt.
struct GridSlot: Equatable {
  var column: Int
  var row: Int
  var width = 1
  var height = 1
}

enum GridSlots {
  static let mosaicColumns = 3

  /// Each block fills 3 columns and 2 rows, so there are never any gaps.
  private static let blocks: [[GridSlot]] = [
    [
      GridSlot(column: 0, row: 0), GridSlot(column: 1, row: 0), GridSlot(column: 2, row: 0, height: 2),
      GridSlot(column: 0, row: 1), GridSlot(column: 1, row: 1),
    ],
    [GridSlot(column: 0, row: 0, width: 2, height: 2), GridSlot(column: 2, row: 0), GridSlot(column: 2, row: 1)],
    [
      GridSlot(column: 0, row: 0, height: 2), GridSlot(column: 1, row: 0), GridSlot(column: 2, row: 0),
      GridSlot(column: 1, row: 1), GridSlot(column: 2, row: 1),
    ],
    [GridSlot(column: 0, row: 0), GridSlot(column: 1, row: 0, width: 2, height: 2), GridSlot(column: 0, row: 1)],
  ]

  static func squares(count: Int, columns: Int, firstRow: Int = 0) -> [GridSlot] {
    (0..<count).map { GridSlot(column: $0 % columns, row: firstRow + $0 / columns) }
  }

  static func mosaic(count: Int) -> [GridSlot] {
    var slots: [GridSlot] = []
    var row = 0
    var block = 0
    while count - slots.count >= blocks[block % blocks.count].count {
      slots += blocks[block % blocks.count].map {
        var slot = $0
        slot.row += row
        return slot
      }
      row += 2
      block += 1
    }
    // Too few for another block.
    return slots + squares(count: count - slots.count, columns: mosaicColumns, firstRow: row)
  }
}

enum GridArrangement: String {
  case grid, mosaic, list
}

final class GridLayout: UICollectionViewLayout {
  let columns: Int
  let spacing: CGFloat
  let arrangement: GridArrangement
  private var attributes: [UICollectionViewLayoutAttributes] = []
  private var size = CGSize.zero

  init(columns: Int, spacing: CGFloat, arrangement: GridArrangement) {
    switch arrangement {
    case .grid: self.columns = columns
    case .mosaic: self.columns = GridSlots.mosaicColumns
    case .list: self.columns = 1
    }
    self.spacing = arrangement == .list ? 0 : spacing
    self.arrangement = arrangement
    super.init()
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("Not used") }

  override var collectionViewContentSize: CGSize { size }

  override func prepare() {
    super.prepare()
    guard let collectionView else { return }
    let inset = collectionView.adjustedContentInset
    let width = max(collectionView.bounds.width - inset.left - inset.right, 0)
    let side = max((width - spacing * CGFloat(columns - 1)) / CGFloat(columns), 0)
    let count = collectionView.numberOfSections > 0 ? collectionView.numberOfItems(inSection: 0) : 0
    let slots = arrangement == .mosaic ? GridSlots.mosaic(count: count) : GridSlots.squares(count: count, columns: columns)
    let step = side + spacing
    let rowStep = arrangement == .list ? GridCell.rowHeight : step
    attributes = slots.enumerated().map { index, slot in
      let item = UICollectionViewLayoutAttributes(forCellWith: IndexPath(item: index, section: 0))
      item.frame = CGRect(
        x: CGFloat(slot.column) * step, y: CGFloat(slot.row) * rowStep,
        width: CGFloat(slot.width) * step - spacing, height: CGFloat(slot.height) * rowStep - spacing)
      return item
    }
    size = CGSize(width: width, height: attributes.map(\.frame.maxY).max() ?? 0)
  }

  override func layoutAttributesForElements(in rect: CGRect) -> [UICollectionViewLayoutAttributes]? {
    attributes.filter { $0.frame.intersects(rect) }
  }

  override func layoutAttributesForItem(at indexPath: IndexPath) -> UICollectionViewLayoutAttributes? {
    attributes.indices.contains(indexPath.item) ? attributes[indexPath.item] : nil
  }

  override func shouldInvalidateLayout(forBoundsChange newBounds: CGRect) -> Bool {
    newBounds.width != collectionView?.bounds.width
  }
}
