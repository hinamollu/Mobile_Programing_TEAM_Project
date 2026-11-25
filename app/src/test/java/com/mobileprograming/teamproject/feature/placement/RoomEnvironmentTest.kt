package com.mobileprograming.teamproject.feature.placement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomEnvironmentTest {
    private val room = GridRoom(40, 30)
    private val size = SizeMm(4_000, 3_000)

    @Test
    fun doorWarningsFollowHingeAndOpeningDirection() {
        val door = RoomFixture("door", FixtureType.DOOR, RoomWall.BOTTOM, 500, 800)
        val item = PlacedItem("item", "가구", 2, 2, 200.0, 200.0, col = 6, row = 28)
        assertEquals(setOf("item"), GridCollisionChecker(listOf(door)).check(room, listOf(item)).doorOverlaps)
        assertTrue(GridCollisionChecker(listOf(door.copy(opensInward = false))).check(room, listOf(item)).isClear)
        val reverseHinge = door.copy(hingeAtEnd = true).swing(size)
        assertEquals(PointMm(1_300, 3_000), reverseHinge.hinge)
        assertEquals(DoorSwingQuadrant.UPPER_LEFT, reverseHinge.quadrant)
    }

    @Test
    fun windowRequiresWallProximityAndHeightAboveSill() {
        val window = RoomFixture("window", FixtureType.WINDOW, RoomWall.LEFT, 300, 900)
        fun check(height: Double?, col: Int = 0): Set<String> {
            val item = PlacedItem("item", "가구", 2, 3, 200.0, 300.0, col = col, row = 4, heightMm = height)
            return GridCollisionChecker(listOf(window)).check(room, listOf(item)).windowOverlaps
        }
        assertEquals(setOf("item"), check(901.0))
        assertTrue(check(900.0).isEmpty())
        assertTrue(check(901.0, col = 1).isEmpty())
        assertTrue(check(null).isEmpty())
        val tall = PlacedItem("tall", "가구", 2, 3, 200.0, 300.0, row = 4, heightMm = 901.0)
        val report = GridCollisionChecker(listOf(window)).check(room, listOf(tall))
        assertTrue(report.involves(tall.id))
        assertFalse(report.hasHardConflict(tall.id))
    }

    @Test
    fun blockedOutletIsAdvisoryAndOldFurnitureStillWorks() {
        val outlet = RoomFixture("outlet", FixtureType.OUTLET, RoomWall.RIGHT, 300, 100, elevation = 300)
        val item = PlacedItem("item", "가구", 2, 2, 200.0, 200.0, col = 38, row = 3)
        val report = GridCollisionChecker(listOf(outlet)).check(room, listOf(item))
        assertEquals(setOf("item"), report.outletObstructions)
        assertFalse(report.isClear)
        assertFalse(report.involves(item.id))
        assertFalse(report.hasEnvironmentCollision)
    }

    @Test
    fun offsetIsKeptWithinTheChosenWall() {
        val door = RoomFixture("door", FixtureType.DOOR, RoomWall.LEFT, 2_900, 800)
        assertEquals(2_200, door.fittedTo(size).offset)
        assertEquals(0, door.copy(offset = -100).fittedTo(size).offset)
    }
}
