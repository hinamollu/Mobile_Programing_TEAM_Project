package com.mobileprograming.teamproject.feature.placement

import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.CreatePlacementRequest
import com.mobileprograming.teamproject.data.Furniture
import com.mobileprograming.teamproject.data.Layout
import com.mobileprograming.teamproject.data.Room
import java.util.UUID

/** 가구를 배치안에 추가한다. 기존 가구와 겹치지 않는 빈자리에 놓는다. */
internal suspend fun placeNewFurniture(room: Room?, layout: Layout, items: List<Furniture>) {
    val added = items.map { it to it.toPlacedItem(UUID.randomUUID().toString()) }
    val poses = arrangeNewItems(gridRoomOf(room), layout.placements, added.map { it.second })
    for ((furniture, item) in added) {
        val patch = poses.getValue(item.id).toPatch()
        Backend.call {
            createPlacement(layout.id, CreatePlacementRequest(item.id, furniture.id, patch.x, patch.y, patch.rotation))
        }
    }
}
