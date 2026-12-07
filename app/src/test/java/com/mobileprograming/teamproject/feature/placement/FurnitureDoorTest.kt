package com.mobileprograming.teamproject.feature.placement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FurnitureDoorTest {
    private val room = GridRoom(30, 30)

    @Test
    fun handednessControlsWhichSideCanBeBlocked() {
        val obstruction = PlacedItem("block", "block", 1, 1, 100.0, 100.0, col = 5, row = 10)
        fun check(door: FurnitureDoor) =
            GridCollisionChecker().check(room, listOf(cabinet(door), obstruction))

        val blocked = check(FurnitureDoor.LEFT)
        assertEquals(setOf("cabinet" to "block"), blocked.furnitureDoorOverlaps)
        assertFalse(blocked.isClear)
        assertFalse(blocked.hasHardConflict("block"))
        assertTrue(check(FurnitureDoor.RIGHT).isClear)
        assertTrue(check(FurnitureDoor.NONE).isClear)
    }

    @Test
    fun doubleDoorsRotateWithTheCabinetAndReportEachBlockerOnce() {
        val cabinet = cabinet(FurnitureDoor.DOUBLE)
        val centered = PlacedItem("center", "center", 2, 1, 200.0, 100.0, col = 6, row = 7)
        assertEquals(setOf("cabinet" to "center"),
            GridCollisionChecker().check(room, listOf(cabinet, centered)).furnitureDoorOverlaps)

        val obstruction = PlacedItem("block", "block", 1, 1, 100.0, 100.0, col = 4, row = 6)
        assertTrue(GridCollisionChecker().check(room, listOf(cabinet, obstruction)).isClear)

        cabinet.rotation = 90
        val swings = cabinet.doorSwings()
        assertEquals(listOf(PointMm(500, 500), PointMm(500, 900)), swings.map { it.hinge })
        assertEquals(listOf(200, 200), swings.map { it.radiusMm })
        assertEquals(setOf("cabinet" to "block"),
            GridCollisionChecker().check(room, listOf(cabinet, obstruction)).furnitureDoorOverlaps)
    }

    @Test
    fun furnitureDoorSweepWarnsWhenItMeetsTheRoomDoorWithoutBlockingTheBody() {
        val door = RoomFixture("room-door", FixtureType.DOOR, RoomWall.BOTTOM, 1000, 800)
        val wardrobe = PlacedItem("wardrobe", "wardrobe", 10, 5, 1000.0, 500.0,
            col = 10, row = 16, door = FurnitureDoor.LEFT)
        val report = GridCollisionChecker(listOf(door)).check(room, listOf(wardrobe))
        assertEquals(setOf("wardrobe"), report.roomAndFurnitureDoorOverlaps)
        assertFalse(report.isClear)
        assertFalse(report.hasHardConflict("wardrobe"))

        val outward = GridCollisionChecker(listOf(door.copy(opensInward = false)))
        assertTrue(outward.check(room, listOf(wardrobe)).isClear)
        wardrobe.col = 0
        assertTrue(GridCollisionChecker(listOf(door)).check(room, listOf(wardrobe)).isClear)
    }

    @Test
    fun overlappingBoundsDoNotCountWhenTheSweepsOnlyTouchOrMiss() {
        val first = DoorSwing("first", PointMm(0, 0), 100, DoorSwingQuadrant.LOWER_RIGHT)
        val second = DoorSwing("second", PointMm(120, 160), 100, DoorSwingQuadrant.UPPER_LEFT)
        assertFalse(first.overlaps(second))
        assertFalse(first.overlaps(second.copy(hinge = PointMm(160, 160))))
        assertTrue(first.overlaps(second.copy(hinge = PointMm(119, 160))))
    }

    private fun cabinet(door: FurnitureDoor) =
        PlacedItem("cabinet", "cabinet", 4, 2, 400.0, 200.0, col = 5, row = 5, door = door)
}
