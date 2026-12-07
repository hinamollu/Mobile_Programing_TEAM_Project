package com.mobileprograming.teamproject.feature.placement

import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.Furniture
import com.mobileprograming.teamproject.data.Opening
import com.mobileprograming.teamproject.data.OpeningRequest
import com.mobileprograming.teamproject.data.Placement
import com.mobileprograming.teamproject.data.ProjectSnapshot
import com.mobileprograming.teamproject.data.formatMeters
import com.mobileprograming.teamproject.data.parseMetersToMm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerMappingTest {
    private fun placement(id: String, x: Int, y: Int, width: Int = 1_000, length: Int = 500, rotation: Int = 0) =
        Placement(id, "layout", "f-$id", "가구 $id", "기타", width, length, 700, x, y, rotation)

    @Test
    fun placementConvertsMillimetresToCells() {
        val item = placement("a", x = 1_200, y = 300, width = 1_050, length = 500, rotation = 90).toPlacedItem()
        assertEquals(12, item.col)
        assertEquals(3, item.row)
        assertEquals(90, item.rotation)
        assertEquals(11, item.baseCols) // 1050mm는 11칸을 덮는다
        assertEquals(5, item.baseRows)
        assertEquals(700.0, item.heightMm!!, 0.0)
        assertEquals(Pose(12, 3, 90).toPatch(), item.pose().toPatch())
        assertEquals(1_200, item.pose().toPatch().x)
        assertEquals(300, item.pose().toPatch().y)
    }

    @Test
    fun newFurnitureAvoidsExistingPlacements() {
        val room = GridRoom(20, 10)
        val existing = listOf(placement("a", x = 0, y = 0, width = 1_000, length = 1_000))
        val added = listOf(
            Furniture("f1", "책상", "책상", 1_000, 500, 750).toPlacedItem("n1"),
            Furniture("f2", "의자", "의자", 500, 500, 900).toPlacedItem("n2"),
        )
        val poses = arrangeNewItems(room, existing, added)

        val all = existing.map { it.toPlacedItem() } + added.onEach { item ->
            val pose = poses.getValue(item.id)
            item.col = pose.col; item.row = pose.row; item.rotation = pose.rotation
        }
        for (i in all.indices) for (j in i + 1 until all.size) {
            assertFalse("${all[i].id} overlaps ${all[j].id}", all[i].overlaps(all[j]))
        }
        assertTrue(poses.values.all { it.col >= 0 && it.row >= 0 })
    }

    @Test
    fun fixtureRoundTripsThroughOpening() {
        val fixtures = listOf(
            RoomFixture("d", FixtureType.DOOR, RoomWall.BOTTOM, 200, 900, hingeAtEnd = true, opensInward = false),
            RoomFixture("w", FixtureType.WINDOW, RoomWall.TOP, 1_000, 1_200, height = 1_100, elevation = 800),
            RoomFixture("o", FixtureType.OUTLET, RoomWall.LEFT, 500, 100, elevation = 300),
        )
        for (fixture in fixtures) {
            val request = fixture.toOpeningRequest(includeId = true)
            val opening = request.toOpening()
            val back = opening.toFixture()!!
            // 문은 높이/창틀을 보내지 않으므로 그 두 값은 기본값으로 돌아온다.
            val expected = if (fixture.type == FixtureType.DOOR) fixture.copy(height = back.height, elevation = back.elevation) else fixture
            assertEquals(expected, back)
        }
    }

    @Test
    fun openingSendsOnlyRelevantFields() {
        val door = RoomFixture("d", FixtureType.DOOR, RoomWall.RIGHT, 0, 800).toOpeningRequest(includeId = false)
        assertNull(door.id)
        assertEquals("e", door.wall)
        assertEquals("left", door.hinge)
        assertEquals("in", door.swing)
        assertNull(door.height)
        assertNull(door.sillHeight)

        val outlet = RoomFixture("o", FixtureType.OUTLET, RoomWall.TOP, 0, 100, elevation = 300).toOpeningRequest(true)
        assertEquals("o", outlet.id)
        assertEquals("n", outlet.wall)
        assertEquals(300, outlet.sillHeight)
        assertNull(outlet.hinge)
    }

    @Test
    fun unknownOpeningKindIsIgnored() {
        assertNull(Opening("x", "skylight", "n", 0, 100).toFixture())
        assertNull(Opening("x", "door", "up", 0, 100).toFixture())
    }

    @Test
    fun missingRoomFallsBackToDefaultGrid() {
        assertEquals(GridRoom(40, 30), gridRoomOf(null))
    }

    @Test
    fun metresAndMillimetresConvert() {
        assertEquals(3_500, parseMetersToMm("3.5"))
        assertEquals(1, parseMetersToMm("0.001"))
        assertNull(parseMetersToMm("0"))
        assertNull(parseMetersToMm("-1"))
        assertNull(parseMetersToMm("101"))
        assertNull(parseMetersToMm("abc"))
        assertEquals("3.5", formatMeters(3_500))
        assertEquals("4", formatMeters(4_000))
        assertEquals("0.05", formatMeters(50))
    }

    @Test
    fun decodesServerSnapshotAndOmitsNullsWhenEncoding() {
        // server/src/services/projects.ts getSnapshot 응답 형태 (알 수 없는 필드 포함)
        val body = """
            {"project":{"id":"p","ownerId":"u","name":"내 방","revision":3,"createdAt":1,"updatedAt":2,"role":"owner"},
             "room":{"id":"r","ownerId":"u","projectId":"p","name":"침실","width":3000,"length":4000,"createdAt":1,"updatedAt":1,
                     "openings":[{"id":"o","roomId":"r","kind":"door","wall":"s","offset":200,"width":900,"height":null,
                                  "sillHeight":null,"hinge":null,"swing":null,"createdAt":1,"updatedAt":1}]},
             "members":[{"user":{"id":"u","email":"a@b.c","displayName":"A","createdAt":1,"updatedAt":1},
                         "role":"owner","status":"active","invitedBy":null}],
             "layouts":[{"id":"l","projectId":"p","name":"Layout 1","createdAt":1,"updatedAt":1,
                         "placements":[{"id":"pl","layoutId":"l","furnitureId":null,"name":"침대","type":"침대",
                                        "width":1000,"length":2000,"height":400,"x":0,"y":100,"rotation":0,
                                        "createdAt":1,"updatedAt":1}]}]}
        """.trimIndent()
        val snapshot = Backend.json.decodeFromString<ProjectSnapshot>(body)
        assertEquals("침실", snapshot.room!!.name)
        assertEquals(RoomWall.BOTTOM, snapshot.room!!.openings.single().toFixture()!!.wall)
        assertNull(snapshot.layouts.single().placements.single().furnitureId)

        val encoded = Backend.json.encodeToString(OpeningRequest.serializer(), OpeningRequest(kind = "door", wall = "s", offset = 0, width = 800))
        assertFalse(encoded.contains("null"))
        assertFalse(encoded.contains("\"id\""))
        assertNotEquals(-1, encoded.indexOf("\"kind\":\"door\""))
    }

    private fun OpeningRequest.toOpening() =
        Opening(id ?: "generated", kind, wall, offset, width, height, sillHeight, hinge, swing)
}
