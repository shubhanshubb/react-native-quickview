package com.quickview

import org.junit.Assert.assertEquals
import org.junit.Test

class GridSlotsTest {
  private fun cells(slots: List<GridSlot>) = slots.flatMap { slot ->
    (0 until slot.width).flatMap { x -> (0 until slot.height).map { y -> slot.column + x to slot.row + y } }
  }

  @Test fun `the mosaic never overlaps, and has gaps in its last row only`() {
    for (count in 0..60) {
      val slots = GridSlots.mosaic(count)
      assertEquals(count, slots.size)
      val cells = cells(slots)
      assertEquals("overlap with $count", cells.size, cells.toSet().size)
      val rows = cells.groupBy({ it.second }, { it.first })
      rows.keys.sorted().dropLast(1).forEach { assertEquals("gap with $count", setOf(0, 1, 2), rows[it]!!.toSet()) }
    }
  }

  @Test fun `squares fill each row from the left`() {
    assertEquals(listOf(GridSlot(0, 0), GridSlot(1, 0), GridSlot(0, 1)), GridSlots.squares(3, 2))
  }
}
