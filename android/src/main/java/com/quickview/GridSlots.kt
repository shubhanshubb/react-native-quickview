package com.quickview

/** Where a tile goes, in columns and rows. */
data class GridSlot(val column: Int, val row: Int, val width: Int = 1, val height: Int = 1)

/** Keep in sync with GridLayout.swift. */
object GridSlots {
  const val MOSAIC_COLUMNS = 3

  /** Each block fills 3 columns and 2 rows, so there are never any gaps. */
  private val BLOCKS = listOf(
    listOf(GridSlot(0, 0), GridSlot(1, 0), GridSlot(2, 0, height = 2), GridSlot(0, 1), GridSlot(1, 1)),
    listOf(GridSlot(0, 0, 2, 2), GridSlot(2, 0), GridSlot(2, 1)),
    listOf(GridSlot(0, 0, height = 2), GridSlot(1, 0), GridSlot(2, 0), GridSlot(1, 1), GridSlot(2, 1)),
    listOf(GridSlot(0, 0), GridSlot(1, 0, 2, 2), GridSlot(0, 1))
  )

  fun squares(count: Int, columns: Int, firstRow: Int = 0) =
    List(count) { GridSlot(it % columns, firstRow + it / columns) }

  fun mosaic(count: Int): List<GridSlot> {
    val slots = ArrayList<GridSlot>(count)
    var block = 0
    while (count - slots.size >= BLOCKS[block % BLOCKS.size].size) {
      BLOCKS[block % BLOCKS.size].mapTo(slots) { it.copy(row = it.row + block * 2) }
      block++
    }
    // Too few for another block.
    return slots + squares(count - slots.size, MOSAIC_COLUMNS, block * 2)
  }
}
