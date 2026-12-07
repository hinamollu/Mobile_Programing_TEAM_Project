package com.mobileprograming.teamproject.data

import com.mobileprograming.teamproject.feature.placement.FixtureType
import com.mobileprograming.teamproject.feature.placement.RoomFixture
import com.mobileprograming.teamproject.feature.placement.RoomWall
import com.mobileprograming.teamproject.feature.placement.toFixture
import com.mobileprograming.teamproject.feature.placement.toOpeningRequest
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.UUID

/**
 * 실제 서버와 앱의 요청/응답 형식이 맞는지 확인하는 통합 테스트. 기본으로는 건너뛴다.
 *
 * 실행: (server) bun run dev  →  API_CONTRACT_URL=http://localhost:3000/api/v1/ ./gradlew :app:testDebugUnitTest
 */
class ApiContractTest {
    private val baseUrl: String? = System.getenv("API_CONTRACT_URL")

    private fun api(token: () -> String?): ApiService = Retrofit.Builder()
        .baseUrl(baseUrl!!)
        .client(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request().newBuilder()
            token()?.let { request.header("Authorization", "Bearer $it") }
            chain.proceed(request.build())
        }.build())
        .addConverterFactory(Backend.json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(ApiService::class.java)

    @Test
    fun fullFlowMatchesServer() = runBlocking {
        assumeTrue("API_CONTRACT_URL not set", baseUrl != null)
        var token: String? = null
        val api = api { token }

        val email = "contract-${UUID.randomUUID()}@example.com"
        val auth = api.signup(SignupRequest(email, "password123", "계약 테스트"))
        token = auth.token
        assertEquals(email, api.me().email)

        // 방 / 가구
        val room = api.createRoom(RoomRequest("침실", 3_050, 4_000))
        assertEquals(3_050, api.updateRoom(room.id, RoomRequest("침실", 3_050, 4_000)).width)
        assertEquals(listOf(room.id), api.rooms().map { it.id })
        val bed = api.createFurniture(FurnitureRequest("침대", "침대", 1_000, 2_000, 400))
        api.updateFurniture(bed.id, FurnitureRequest("침대", "침대", 1_100, 2_000, 400))
        assertEquals(1_100, api.furniture().single().width)

        // 프로젝트 / 배치안
        val snapshot = api.createProject(CreateProjectRequest("내 방", room.id))
        val projectId = snapshot.project.id
        assertEquals(ProjectRole.OWNER, api.projects().single().role)
        val layout = snapshot.layouts.single()
        val copy = api.duplicateLayout(layout.id)
        api.renameLayout(copy.id, NameRequest("Layout 1 (복사 1)"))
        val extra = api.createLayout(projectId, NameRequest("창가 배치안"))
        api.deleteLayout(extra.id)

        // 배치: 클라이언트가 만든 id로 생성, 이동·회전, 삭제
        val placementId = UUID.randomUUID().toString()
        api.createPlacement(layout.id, CreatePlacementRequest(placementId, bed.id, 0, 0))
        val moved = api.movePlacement(placementId, PlacementPatch(500, 1_200, 90))
        assertEquals(90, moved.rotation)

        // 방 환경: 프로젝트 방 복사본에 문 추가/수정/삭제
        val projectRoomId = api.project(projectId).room!!.id
        val door = RoomFixture(UUID.randomUUID().toString(), FixtureType.DOOR, RoomWall.BOTTOM, 200, 900)
        api.createOpening(projectRoomId, door.toOpeningRequest(includeId = true))
        api.updateOpening(door.id, door.copy(offset = 400, hingeAtEnd = true).toOpeningRequest(includeId = false))
        val window = RoomFixture(UUID.randomUUID().toString(), FixtureType.WINDOW, RoomWall.TOP, 0, 1_200, height = 1_100, elevation = 800)
        api.createOpening(projectRoomId, window.toOpeningRequest(includeId = true))

        val reloaded = api.project(projectId)
        val fixtures = reloaded.room!!.openings.mapNotNull { it.toFixture() }.associateBy { it.id }
        assertEquals(400, fixtures.getValue(door.id).offset)
        assertTrue(fixtures.getValue(door.id).hingeAtEnd)
        assertEquals(800, fixtures.getValue(window.id).elevation)
        assertEquals(1_100, fixtures.getValue(window.id).height)
        val placed = reloaded.layouts.first { it.id == layout.id }.placements.single()
        assertEquals(Triple(500, 1_200, 90), Triple(placed.x, placed.y, placed.rotation))
        assertEquals(listOf("Layout 1", "Layout 1 (복사 1)"), reloaded.layouts.map { it.name })
        assertTrue(api.projectRevision(projectId).revision > 0)

        api.deleteOpening(door.id)
        api.deletePlacement(placementId)
        api.renameProject(projectId, NameRequest("새 이름"))
        api.deleteProject(projectId)
        api.deleteFurniture(bed.id)
        api.deleteRoom(room.id)
        assertTrue(api.projects().isEmpty())

        // 오류 형식
        val error = try {
            api.room(room.id); null
        } catch (e: HttpException) {
            Backend.json.decodeFromString<ErrorEnvelope>(e.response()!!.errorBody()!!.string()).error
        }
        assertEquals("not_found", error!!.code)

        api.logout()
    }
}
