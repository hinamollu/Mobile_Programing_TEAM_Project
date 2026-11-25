package com.mobileprograming.teamproject.feature.placement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementIntegrationTest {
    @Test
    fun roundedGridFootprintsDriveWarningsAfterRotation() {
        val room = GridRoom(GridUnits.roomCells(549.0), GridUnits.roomCells(400.0))
        val furniture = PlacedItem(
            "desk", "Desk", GridUnits.furnitureCells(101.0), GridUnits.furnitureCells(320.0),
            101.0, 320.0, col = 2,
        )
        val other = PlacedItem("chair", "Chair", 1, 1, 100.0, 100.0, col = 1, row = 1)
        val checker = GridCollisionChecker()
        assertTrue(checker.check(room, listOf(furniture, other)).isClear)

        furniture.rotateClockwise(room)
        val report = checker.check(room, listOf(furniture, other))
        assertEquals(listOf("desk" to "chair"), report.overlaps)
        assertTrue(report.outOfBounds.isEmpty())
    }

    @Test
    fun layoutPosesRestoreIndependentlyAndEmptyLayoutsClearThem() {
        val item = PlacedItem("desk", "Desk", 2, 1, 200.0, 100.0, 3, 2, 90)
        val key = "test-project/test-plan"
        try {
            PlacementStore.save(key, listOf(item))
            val reopened = PlacedItem("desk", "Desk", 2, 1, 200.0, 100.0)
            PlacementArranger.arrange(GridRoom(10, 10), listOf(reopened), PlacementStore.load(key))
            assertEquals(Pose(3, 2, 90), Pose(reopened.col, reopened.row, reopened.rotation))
            assertTrue(PlacementStore.load("test-project/other-plan").isEmpty())

            PlacementStore.save(key, emptyList())
            assertTrue(PlacementStore.load(key).isEmpty())
        } finally {
            PlacementStore.save(key, emptyList())
        }
    }
}
