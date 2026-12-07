package com.mobileprograming.teamproject.feature.placement

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 배치 화면이 쓰는 순수 Kotlin 모델. Android 의존성이 없어서 단위 테스트가 쉽다.
 *
 * PlacementStore는 앱 프로세스 안에서 배치안별 좌표와 회전을 보관한다.
 */

/** 실제 치수(mm)를 격자 칸으로 바꾸는 규칙. 1칸 = 100mm(10cm). */
object GridUnits {
    const val CELL_MM = 100
    private const val EPS = 1e-6
    private const val MAX_CELLS = 500
    private val grid = PlacementGrid(CELL_MM)

    /** 가구: 실제 크기를 모두 덮는 최소 칸 수(올림). 최소 1칸. */
    fun furnitureCells(mm: Double): Int = cells(ceil(grid.toGrid(mm) - EPS))

    /** 방: 온전히 들어가는 칸 수(내림). 최소 1칸. */
    fun roomCells(mm: Double): Int = cells(floor(grid.toGrid(mm) + EPS))

    fun cellsToMm(cells: Int): Int = grid.toMillimeters(cells.toDouble())

    private fun cells(value: Double): Int =
        if (value.isNaN()) 1 else value.coerceIn(1.0, MAX_CELLS.toDouble()).toInt()
}

enum class FurnitureDoor { NONE, LEFT, RIGHT, DOUBLE }

data class GridRoom(val cols: Int, val rows: Int)

/** 칸 단위 사각형. right/bottom은 포함하지 않는다. */
data class CellRect(val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * 방 안에 놓인 가구 하나.
 * rotation은 시계 방향 0/90/180/270도이고, 90/270일 때 가로·세로 칸이 서로 바뀐다.
 */
class PlacedItem(
    val id: String,
    val name: String,
    val baseCols: Int,
    val baseRows: Int,
    val baseWidthMm: Double,
    val baseDepthMm: Double,
    var col: Int = 0,
    var row: Int = 0,
    var rotation: Int = 0,
    val heightMm: Double? = null,
    val door: FurnitureDoor = FurnitureDoor.NONE,
) {
    private val turned: Boolean get() = rotation % 180 != 0

    /** 현재 방향에서 차지하는 칸 수 */
    val cols: Int get() = if (turned) baseRows else baseCols
    val rows: Int get() = if (turned) baseCols else baseRows

    /** 현재 방향 기준 실제 크기(mm) */
    val widthMm: Double get() = if (turned) baseDepthMm else baseWidthMm
    val depthMm: Double get() = if (turned) baseWidthMm else baseDepthMm

    internal fun doorSwings(): List<DoorSwing> {
        if (door == FurnitureDoor.NONE) return emptyList()
        val left = GridUnits.cellsToMm(col)
        val top = GridUnits.cellsToMm(row)
        val right = left + GridUnits.cellsToMm(cols)
        val bottom = top + GridUnits.cellsToMm(rows)
        val width = GridUnits.cellsToMm(baseCols)
        val radius = if (door == FurnitureDoor.DOUBLE) width / 2 else width

        // The front faces down at 0°. Track each hinge and its sweep through the same rotation.
        val (leftHinge, rightHinge, leftQuadrant, rightQuadrant) = when (rotation) {
            0 -> FrontDoorGeometry(PointMm(left, bottom), PointMm(right, bottom),
                DoorSwingQuadrant.LOWER_RIGHT, DoorSwingQuadrant.LOWER_LEFT)
            90 -> FrontDoorGeometry(PointMm(left, top), PointMm(left, bottom),
                DoorSwingQuadrant.LOWER_LEFT, DoorSwingQuadrant.UPPER_LEFT)
            180 -> FrontDoorGeometry(PointMm(right, top), PointMm(left, top),
                DoorSwingQuadrant.UPPER_LEFT, DoorSwingQuadrant.UPPER_RIGHT)
            else -> FrontDoorGeometry(PointMm(right, bottom), PointMm(right, top),
                DoorSwingQuadrant.UPPER_RIGHT, DoorSwingQuadrant.LOWER_RIGHT)
        }
        return buildList {
            if (door != FurnitureDoor.RIGHT) add(DoorSwing(id, leftHinge, radius, leftQuadrant))
            if (door != FurnitureDoor.LEFT) add(DoorSwing(id, rightHinge, radius, rightQuadrant))
        }
    }

    private data class FrontDoorGeometry(
        val leftHinge: PointMm,
        val rightHinge: PointMm,
        val leftQuadrant: DoorSwingQuadrant,
        val rightQuadrant: DoorSwingQuadrant,
    )

    fun intersection(other: PlacedItem): CellRect? {
        val l = max(col, other.col)
        val t = max(row, other.row)
        val r = min(col + cols, other.col + other.cols)
        val b = min(row + rows, other.row + other.rows)
        return if (l < r && t < b) CellRect(l, t, r, b) else null
    }

    fun overlaps(other: PlacedItem): Boolean = intersection(other) != null

    /** 방 안에 다 들어오도록 위치를 밀어 넣는다. 방보다 큰 가구는 (0,0)에 두고 경고 대상으로 남긴다. */
    fun clampInto(room: GridRoom) {
        col = col.coerceIn(0, (room.cols - cols).coerceAtLeast(0))
        row = row.coerceIn(0, (room.rows - rows).coerceAtLeast(0))
    }

    /** 중심을 유지한 채 시계 방향으로 90도 회전. */
    fun rotateClockwise(room: GridRoom) {
        val centerX2 = 2 * col + cols
        val centerY2 = 2 * row + rows
        rotation = (rotation + 90) % 360
        col = Math.floorDiv(centerX2 - cols, 2)
        row = Math.floorDiv(centerY2 - rows, 2)
        clampInto(room)
    }
}

data class CollisionReport(
    /** 서로 겹치는 가구 id 쌍 */
    val overlaps: List<Pair<String, String>>,
    /** 방 밖으로 나간 가구 id */
    val outOfBounds: Set<String>,
    val doorOverlaps: Set<String> = emptySet(),
    val windowOverlaps: Set<String> = emptySet(),
    val outletObstructions: Set<String> = emptySet(),
    val furnitureDoorOverlaps: Set<Pair<String, String>> = emptySet(),
    val roomAndFurnitureDoorOverlaps: Set<String> = emptySet(),
) {
    val hasEnvironmentCollision: Boolean get() = doorOverlaps.isNotEmpty() || windowOverlaps.isNotEmpty()
    val isClear: Boolean get() = overlaps.isEmpty() && outOfBounds.isEmpty() &&
        !hasEnvironmentCollision && outletObstructions.isEmpty() && furnitureDoorOverlaps.isEmpty() &&
        roomAndFurnitureDoorOverlaps.isEmpty()

    fun involves(id: String): Boolean = hasHardConflict(id) || id in windowOverlaps || hasFurnitureDoorConflict(id)

    internal fun hasFurnitureDoorConflict(id: String): Boolean =
        id in roomAndFurnitureDoorOverlaps ||
            furnitureDoorOverlaps.any { (owner, obstruction) -> id == owner || id == obstruction }

    internal fun hasHardConflict(id: String): Boolean =
        id in outOfBounds || id in doorOverlaps ||
            overlaps.any { it.first == id || it.second == id }

    companion object {
        val CLEAR = CollisionReport(emptyList(), emptySet())
    }
}

fun interface CollisionChecker {
    fun check(room: GridRoom, items: List<PlacedItem>): CollisionReport
}

/** 판정에 화면과 동일한 격자 점유 영역을 사용한다. */
internal class GridCollisionChecker(private val fixtures: List<RoomFixture> = emptyList()) : CollisionChecker {
    override fun check(room: GridRoom, items: List<PlacedItem>): CollisionReport {
        val roomSize = SizeMm(GridUnits.cellsToMm(room.cols), GridUnits.cellsToMm(room.rows))
        val furniture = items.map { item ->
            PlacedFurniture(
                item.id,
                PointMm(GridUnits.cellsToMm(item.col), GridUnits.cellsToMm(item.row)),
                SizeMm(GridUnits.cellsToMm(item.baseCols), GridUnits.cellsToMm(item.baseRows)),
                item.rotation,
            )
        }
        val overlaps = mutableListOf<Pair<String, String>>()
        val outOfBounds = linkedSetOf<String>()
        val doorOverlaps = linkedSetOf<String>()
        val doors = fixtures.filter { it.type == FixtureType.DOOR }.map { it.swing(roomSize) }
        for (conflict in PlacementCollision.check(roomSize, furniture, doors)) {
            when (conflict) {
                is PlacementConflict.FurnitureOverlap -> overlaps += conflict.firstId to conflict.secondId
                is PlacementConflict.OutsideRoom -> outOfBounds += conflict.furnitureId
                is PlacementConflict.DoorSwingOverlap -> doorOverlaps += conflict.furnitureId
            }
        }
        val windowOverlaps = linkedSetOf<String>()
        val outletObstructions = linkedSetOf<String>()
        for (fixture in fixtures) {
            if (fixture.type == FixtureType.DOOR) continue
            val zone = fixture.wallZone(roomSize)
            for ((index, placed) in furniture.withIndex()) {
                if (!zone.overlaps(placed.footprint())) continue
                val height = items[index].heightMm
                if (fixture.type == FixtureType.WINDOW && height != null && height > fixture.elevation) {
                    windowOverlaps += placed.id
                }
                if (fixture.type == FixtureType.OUTLET && (height == null || height >= fixture.elevation)) {
                    outletObstructions += placed.id
                }
            }
        }
        val footprints = furniture.map { it.footprint() }
        val roomAndFurnitureDoorOverlaps = linkedSetOf<String>()
        val furnitureDoorOverlaps = buildSet {
            for ((ownerIndex, owner) in items.withIndex()) {
                val swings = owner.doorSwings()
                if (swings.isEmpty()) continue
                if (doors.any { door -> swings.any { it.overlaps(door, roomSize) } }) {
                    roomAndFurnitureDoorOverlaps += owner.id
                }
                for ((index, footprint) in footprints.withIndex()) {
                    if (index != ownerIndex && swings.any { it.overlaps(footprint) }) {
                        add(owner.id to items[index].id)
                    }
                }
            }
        }
        return CollisionReport(
            overlaps, outOfBounds, doorOverlaps, windowOverlaps, outletObstructions,
            furnitureDoorOverlaps, roomAndFurnitureDoorOverlaps,
        )
    }
}

data class Pose(val col: Int, val row: Int, val rotation: Int)

/** 앱이 켜져 있는 동안만 배치를 기억한다. BE의 저장소가 나오면 교체. 키는 "프로젝트/배치안". */
object PlacementStore {
    private val saved = HashMap<String, Map<String, Pose>>()

    fun load(planKey: String): Map<String, Pose> = saved[planKey].orEmpty()

    fun save(planKey: String, items: List<PlacedItem>) {
        if (items.isEmpty()) saved.remove(planKey)
        else saved[planKey] = items.associate { it.id to Pose(it.col, it.row, it.rotation) }
    }
}

object PlacementArranger {
    /** 저장된 자세가 있으면 복원하고, 없는 가구는 겹치지 않는 첫 빈자리(왼쪽 위부터)에 놓는다. */
    fun arrange(room: GridRoom, items: List<PlacedItem>, saved: Map<String, Pose>) {
        val placed = ArrayList<PlacedItem>()
        val fresh = ArrayList<PlacedItem>()
        for (item in items) {
            val pose = saved[item.id]
            if (pose == null) {
                fresh += item
                continue
            }
            item.rotation = pose.rotation
            item.col = pose.col
            item.row = pose.row
            item.clampInto(room)
            placed += item
        }
        for (item in fresh) {
            placeInFirstFreeSpot(room, item, placed)
            placed += item
        }
    }

    private fun placeInFirstFreeSpot(room: GridRoom, item: PlacedItem, others: List<PlacedItem>) {
        for (r in 0..(room.rows - item.rows)) {
            for (c in 0..(room.cols - item.cols)) {
                item.col = c
                item.row = r
                if (others.none { item.overlaps(it) }) return
            }
        }
        item.col = 0
        item.row = 0
    }
}
