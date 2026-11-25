package com.mobileprograming.teamproject.feature.placement

internal enum class FixtureType(val label: String, val defaultWidth: Int) {
    DOOR("방문", 800), WINDOW("창문", 1_200), OUTLET("콘센트", 100),
}

internal enum class RoomWall(val label: String, val horizontal: Boolean, val inward: Int) {
    TOP("위쪽", true, 1), RIGHT("오른쪽", false, -1),
    BOTTOM("아래쪽", true, -1), LEFT("왼쪽", false, 1);

    fun length(room: SizeMm): Int = if (horizontal) room.width else room.depth

    fun point(room: SizeMm, offset: Int): PointMm = when (this) {
        TOP -> PointMm(offset, 0)
        RIGHT -> PointMm(room.width, offset)
        BOTTOM -> PointMm(offset, room.depth)
        LEFT -> PointMm(0, offset)
    }
}

internal data class RoomFixture(
    val id: String,
    val type: FixtureType,
    val wall: RoomWall,
    val offset: Int,
    val width: Int,
    val height: Int = 1_000,
    val elevation: Int = 900,
    val hingeAtEnd: Boolean = false,
    val opensInward: Boolean = true,
) {
    fun fittedTo(room: SizeMm): RoomFixture {
        val wallLength = wall.length(room)
        val fittedWidth = width.coerceIn(1, wallLength)
        return copy(offset = offset.coerceIn(0, wallLength - fittedWidth), width = fittedWidth)
    }

    fun swing(room: SizeMm): DoorSwing {
        val along = if (hingeAtEnd) -1 else 1
        val across = if (opensInward) wall.inward else -wall.inward
        val x = if (wall.horizontal) along else across
        val y = if (wall.horizontal) across else along
        val quadrant = DoorSwingQuadrant.entries.first { it.xSign == x && it.ySign == y }
        return DoorSwing(id, wall.point(room, offset + if (hingeAtEnd) width else 0), width, quadrant)
    }

    fun wallZone(room: SizeMm): FootprintMm {
        val margin = minOf(GridUnits.CELL_MM, if (wall.horizontal) room.depth else room.width)
        val point = wall.point(room, offset)
        return if (wall.horizontal) {
            FootprintMm(point.copy(y = point.y - if (wall.inward < 0) margin else 0), SizeMm(width, margin))
        } else {
            FootprintMm(point.copy(x = point.x - if (wall.inward < 0) margin else 0), SizeMm(margin, width))
        }
    }
}

/** Matches the lifetime of the existing local room catalog. */
internal object RoomEnvironmentStore {
    private val rooms = mutableMapOf<String, List<RoomFixture>>()
    fun load(key: String): List<RoomFixture> = rooms[key].orEmpty()
    fun save(key: String, fixtures: List<RoomFixture>) {
        rooms[key] = fixtures.toList()
    }
}
