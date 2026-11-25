package com.mobileprograming.teamproject.feature.placement

data class SizeMm(val width: Int, val depth: Int) {
    init {
        require(width > 0 && depth > 0)
    }
}

data class FootprintMm(val origin: PointMm, val size: SizeMm) {
    val right: Long get() = origin.x.toLong() + size.width
    val bottom: Long get() = origin.y.toLong() + size.depth

    internal fun overlaps(other: FootprintMm): Boolean =
        origin.x < other.right && other.origin.x < right &&
            origin.y < other.bottom && other.origin.y < bottom
}

/** The position is the top-left corner of the rotated footprint and stays fixed on rotation. */
data class PlacedFurniture(
    val id: String,
    val position: PointMm,
    val size: SizeMm,
    val rotationDegrees: Int = 0,
) {
    init {
        require(id.isNotBlank())
        require(rotationDegrees in 0..270 && rotationDegrees % 90 == 0)
    }

    fun footprint(): FootprintMm {
        val rotatedSize = if (rotationDegrees % 180 == 0) size else SizeMm(size.depth, size.width)
        return FootprintMm(position, rotatedSize)
    }
}

enum class DoorSwingQuadrant(internal val xSign: Int, internal val ySign: Int) {
    UPPER_LEFT(-1, -1),
    UPPER_RIGHT(1, -1),
    LOWER_LEFT(-1, 1),
    LOWER_RIGHT(1, 1),
}

/** A 90-degree sweep with the door leaf's width as the radius. */
data class DoorSwing(
    val id: String,
    val hinge: PointMm,
    val radiusMm: Int,
    val quadrant: DoorSwingQuadrant,
) {
    init {
        require(id.isNotBlank())
        require(radiusMm > 0)
    }

    internal fun overlaps(footprint: FootprintMm): Boolean {
        val left = footprint.origin.x.toLong() - hinge.x
        val right = footprint.right - hinge.x
        val top = footprint.origin.y.toLong() - hinge.y
        val bottom = footprint.bottom - hinge.y

        // Reflect into the positive quadrant, then find the closest point to the hinge.
        val farX = if (quadrant.xSign > 0) right else -left
        val farY = if (quadrant.ySign > 0) bottom else -top
        if (farX <= 0 || farY <= 0) return false

        val nearX = (if (quadrant.xSign > 0) left else -right).coerceAtLeast(0)
        val nearY = (if (quadrant.ySign > 0) top else -bottom).coerceAtLeast(0)
        val radius = radiusMm.toLong()
        if (nearX >= radius || nearY >= radius) return false
        return nearX * nearX + nearY * nearY < radius * radius
    }
}

sealed interface PlacementConflict {
    data class FurnitureOverlap(val firstId: String, val secondId: String) : PlacementConflict
    data class OutsideRoom(val furnitureId: String) : PlacementConflict
    data class DoorSwingOverlap(val furnitureId: String, val doorId: String) : PlacementConflict
}

object PlacementCollision {
    /**
     * Pass the complete layout with each placement ID once, including any preview position.
     * The result contains each overlapping pair once. Edge or arc contact alone is allowed.
     */
    fun check(
        room: SizeMm,
        furniture: List<PlacedFurniture>,
        doors: List<DoorSwing> = emptyList(),
    ): List<PlacementConflict> {
        require(furniture.map { it.id }.toSet().size == furniture.size)
        require(doors.map { it.id }.toSet().size == doors.size)
        val footprints = furniture.map { it.footprint() }

        return buildList {
            for ((index, item) in furniture.withIndex()) {
                val footprint = footprints[index]
                if (footprint.origin.x < 0 || footprint.origin.y < 0 ||
                    footprint.right > room.width || footprint.bottom > room.depth
                ) {
                    add(PlacementConflict.OutsideRoom(item.id))
                }
                for (door in doors) {
                    if (door.overlaps(footprint)) {
                        add(PlacementConflict.DoorSwingOverlap(item.id, door.id))
                    }
                }
                for (otherIndex in index + 1 until furniture.size) {
                    if (footprint.overlaps(footprints[otherIndex])) {
                        add(PlacementConflict.FurnitureOverlap(item.id, furniture[otherIndex].id))
                    }
                }
            }
        }
    }
}
