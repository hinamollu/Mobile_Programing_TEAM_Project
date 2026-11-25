package com.mobileprograming.teamproject.feature.placement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementCollisionTest {
    private val room = SizeMm(4_000, 3_000)
    private val bed = PlacedFurniture("bed", PointMm(500, 500), SizeMm(1_400, 2_000))

    @Test
    fun meterAndFractionalGridConversionsRoundTrip() {
        val grid = PlacementGrid(100)
        val point = PointMm(PlacementGrid.metersToMillimeters(1.275), -35)
        assertEquals(GridPoint(12.75, -0.35), grid.toGrid(point))
        assertEquals(point, grid.toMillimeters(grid.toGrid(point)))
        assertEquals(1.275, PlacementGrid.millimetersToMeters(point.x), 0.0)
        val edge = PointMm(Int.MIN_VALUE, Int.MAX_VALUE)
        assertEquals(edge, grid.toMillimeters(grid.toGrid(edge)))
    }

    @Test
    fun rejectsInvalidGeometry() {
        assertThrows(IllegalArgumentException::class.java) { PlacementGrid(0) }
        assertThrows(IllegalArgumentException::class.java) {
            PlacementGrid(100).toMillimeters(GridPoint(Double.NaN, 0.0))
        }
        assertThrows(IllegalArgumentException::class.java) { bed.copy(rotationDegrees = 45) }
        assertThrows(IllegalArgumentException::class.java) { SizeMm(0, 1_000) }
    }

    @Test
    fun rotationPreservesAnchorAndSwapsDimensionsOnOddQuarterTurns() {
        val footprints = listOf(0, 90, 180, 270).map { bed.copy(rotationDegrees = it).footprint() }
        assertTrue(footprints.all { it.origin == bed.position })
        assertEquals(listOf(bed.size, SizeMm(2_000, 1_400), bed.size, SizeMm(2_000, 1_400)),
            footprints.map { it.size })
    }

    @Test
    fun rotationCreatesOneFurnitureConflictAfterEdgeContact() {
        val desk = PlacedFurniture("desk", PointMm(1_900, 500), SizeMm(500, 500))
        assertTrue(PlacementCollision.check(room, listOf(bed, desk)).isEmpty())
        assertEquals(
            listOf(PlacementConflict.FurnitureOverlap("bed", "desk")),
            PlacementCollision.check(room, listOf(bed.copy(rotationDegrees = 90), desk)),
        )
    }

    @Test
    fun roomAllowsExactFitAndRejectsOverflowInEitherDirection() {
        val againstWalls = bed.copy(position = PointMm(2_600, 1_000))
        assertTrue(PlacementCollision.check(room, listOf(againstWalls)).isEmpty())
        val outside = listOf(
            againstWalls.copy(rotationDegrees = 90),
            bed.copy(position = PointMm(-1, 0)),
            bed.copy(position = PointMm(0, -1)),
            bed.copy(position = PointMm(0, 1_001)),
            bed.copy(position = PointMm(Int.MAX_VALUE, 0)),
        )
        for (item in outside) {
            assertEquals(listOf(PlacementConflict.OutsideRoom("bed")),
                PlacementCollision.check(room, listOf(item)))
        }
    }

    @Test
    fun doorSweepAllowsArcTangencyAndRejectsPositiveAreaOverlap() {
        val door = DoorSwing("door", PointMm(0, 0), 1_000, DoorSwingQuadrant.LOWER_RIGHT)
        val cabinet = PlacedFurniture("cabinet", PointMm(600, 800), SizeMm(200, 200))
        assertTrue(PlacementCollision.check(room, listOf(cabinet), listOf(door)).isEmpty())
        assertEquals(
            listOf(PlacementConflict.DoorSwingOverlap("cabinet", "door")),
            PlacementCollision.check(
                room, listOf(cabinet.copy(position = PointMm(600, 799))), listOf(door),
            ),
        )
    }

    @Test
    fun doorSweepHandlesAllQuadrantsAndDetectsOnlyTheOpeningSide() {
        val hinge = PointMm(1_000, 1_000)
        val items = listOf(
            bed.copy(id = "upperLeft", position = PointMm(800, 800), size = SizeMm(200, 200)),
            bed.copy(id = "upperRight", position = PointMm(1_000, 800), size = SizeMm(200, 200)),
            bed.copy(id = "lowerLeft", position = PointMm(800, 1_000), size = SizeMm(200, 200)),
            bed.copy(id = "lowerRight", position = PointMm(1_000, 1_000), size = SizeMm(200, 200)),
        )
        for ((index, quadrant) in DoorSwingQuadrant.entries.withIndex()) {
            val door = DoorSwing("door", hinge, 500, quadrant)
            assertEquals(
                listOf(PlacementConflict.DoorSwingOverlap(items[index].id, door.id)),
                PlacementCollision.check(room, items, listOf(door)),
            )
        }
        val outward = DoorSwing("outside", PointMm(1_000, 0), 500, DoorSwingQuadrant.UPPER_RIGHT)
        assertTrue(PlacementCollision.check(room, items, listOf(outward)).isEmpty())
    }

    @Test
    fun previewReturnsAllConflictTypesAfterConvertingCatalogAndGridValues() {
        val grid = PlacementGrid(100)
        val preview = PlacedFurniture(
            id = "preview",
            position = grid.toMillimeters(GridPoint(34.0, 0.0)),
            size = SizeMm(
                PlacementGrid.metersToMillimeters(0.4),
                PlacementGrid.metersToMillimeters(0.7),
            ),
            rotationDegrees = 90,
        )
        val desk = PlacedFurniture("desk", PointMm(3_300, 0), SizeMm(200, 200))
        val door = DoorSwing("entry", PointMm(4_000, 0), 500, DoorSwingQuadrant.LOWER_LEFT)

        assertEquals(
            setOf(
                PlacementConflict.OutsideRoom("preview"),
                PlacementConflict.DoorSwingOverlap("preview", "entry"),
                PlacementConflict.FurnitureOverlap("preview", "desk"),
            ),
            PlacementCollision.check(room, listOf(preview, desk), listOf(door)).toSet(),
        )
    }
}
