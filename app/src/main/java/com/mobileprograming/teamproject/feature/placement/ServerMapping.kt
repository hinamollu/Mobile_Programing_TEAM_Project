package com.mobileprograming.teamproject.feature.placement

import com.mobileprograming.teamproject.data.Furniture
import com.mobileprograming.teamproject.data.Opening
import com.mobileprograming.teamproject.data.OpeningKind
import com.mobileprograming.teamproject.data.OpeningRequest
import com.mobileprograming.teamproject.data.Placement
import com.mobileprograming.teamproject.data.PlacementPatch
import com.mobileprograming.teamproject.data.Room

/*
 * 서버 모델(mm, 문자열 enum) ↔ 배치 엔진 모델(격자 칸, Kotlin enum) 변환.
 * 서버 x/y는 가구의 왼쪽 위 모서리 mm 좌표이고, 격자 1칸 = GridUnits.CELL_MM.
 */

/** 방이 없을 때 쓰는 임시 크기 (4m × 3m). */
internal const val FALLBACK_ROOM_WIDTH_MM = 4_000
internal const val FALLBACK_ROOM_LENGTH_MM = 3_000

internal fun gridRoomOf(room: Room?): GridRoom = GridRoom(
    GridUnits.roomCells((room?.width ?: FALLBACK_ROOM_WIDTH_MM).toDouble()),
    GridUnits.roomCells((room?.length ?: FALLBACK_ROOM_LENGTH_MM).toDouble()),
)

internal fun GridRoom.sizeMm() = SizeMm(GridUnits.cellsToMm(cols), GridUnits.cellsToMm(rows))

internal fun String.toFurnitureDoor(): FurnitureDoor =
    FurnitureDoor.entries.firstOrNull { it.name.equals(this, ignoreCase = true) } ?: FurnitureDoor.NONE

internal fun Placement.toPlacedItem(legacyDoor: FurnitureDoor = FurnitureDoor.NONE) = PlacedItem(
    id = id,
    name = name,
    baseCols = GridUnits.furnitureCells(width.toDouble()),
    baseRows = GridUnits.furnitureCells(length.toDouble()),
    baseWidthMm = width.toDouble(),
    baseDepthMm = length.toDouble(),
    col = x / GridUnits.CELL_MM,
    row = y / GridUnits.CELL_MM,
    rotation = rotation,
    heightMm = height.toDouble(),
    door = door?.toFurnitureDoor() ?: legacyDoor,
)

internal fun Furniture.toPlacedItem(id: String) = PlacedItem(
    id = id,
    name = name,
    baseCols = GridUnits.furnitureCells(width.toDouble()),
    baseRows = GridUnits.furnitureCells(length.toDouble()),
    baseWidthMm = width.toDouble(),
    baseDepthMm = length.toDouble(),
    heightMm = height.toDouble(),
    door = door?.toFurnitureDoor() ?: FurnitureDoor.NONE,
)

internal fun PlacedItem.pose() = Pose(col, row, rotation)

internal fun Pose.toPatch() = PlacementPatch(
    x = GridUnits.cellsToMm(col.coerceAtLeast(0)),
    y = GridUnits.cellsToMm(row.coerceAtLeast(0)),
    rotation = rotation,
)

/**
 * 새로 추가할 가구들의 첫 위치를 정한다. 기존 배치와 겹치지 않는 왼쪽 위 빈자리부터 채운다.
 * 반환: 새 아이템 id → 자세.
 */
internal fun arrangeNewItems(room: GridRoom, existing: List<Placement>, added: List<PlacedItem>): Map<String, Pose> {
    val placed = existing.map { it.toPlacedItem() }
    PlacementArranger.arrange(room, placed + added, placed.associate { it.id to it.pose() })
    return added.associate { it.id to it.pose() }
}

private val wallCodes = mapOf(
    RoomWall.TOP to "n", RoomWall.RIGHT to "e", RoomWall.BOTTOM to "s", RoomWall.LEFT to "w",
)

private val kindCodes = mapOf(
    FixtureType.DOOR to OpeningKind.DOOR,
    FixtureType.WINDOW to OpeningKind.WINDOW,
    FixtureType.OUTLET to OpeningKind.OUTLET,
)

private const val DEFAULT_SILL_MM = 900
private const val DEFAULT_OUTLET_MM = 300
private const val DEFAULT_WINDOW_HEIGHT_MM = 1_000

/** 알 수 없는 kind/wall이면 null (무시). hinge "right" = 벽 끝점 쪽 경첩, swing "out" = 바깥쪽으로 열림. */
internal fun Opening.toFixture(): RoomFixture? {
    val type = kindCodes.entries.firstOrNull { it.value == kind }?.key ?: return null
    val roomWall = wallCodes.entries.firstOrNull { it.value == wall }?.key ?: return null
    return RoomFixture(
        id = id,
        type = type,
        wall = roomWall,
        offset = offset,
        width = width,
        height = height ?: DEFAULT_WINDOW_HEIGHT_MM,
        elevation = sillHeight ?: if (type == FixtureType.OUTLET) DEFAULT_OUTLET_MM else DEFAULT_SILL_MM,
        hingeAtEnd = hinge == "right",
        opensInward = swing != "out",
    )
}

/** 종류별로 의미 있는 필드만 보낸다 (문: 경첩·개폐 방향, 창문: 높이·창틀 높이, 콘센트: 설치 높이). */
internal fun RoomFixture.toOpeningRequest(includeId: Boolean) = OpeningRequest(
    id = id.takeIf { includeId },
    kind = kindCodes.getValue(type),
    wall = wallCodes.getValue(wall),
    offset = offset.coerceAtLeast(0),
    width = width.coerceAtLeast(1),
    height = height.takeIf { type == FixtureType.WINDOW },
    sillHeight = elevation.coerceAtLeast(0).takeIf { type != FixtureType.DOOR },
    hinge = (if (hingeAtEnd) "right" else "left").takeIf { type == FixtureType.DOOR },
    swing = (if (opensInward) "in" else "out").takeIf { type == FixtureType.DOOR },
)
