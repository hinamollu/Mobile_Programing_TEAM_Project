package com.mobileprograming.teamproject.data

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/** 서버 REST API (`/api/v1`). 경로는 BuildConfig.API_BASE_URL 기준 상대 경로. */
interface ApiService {
    // 인증
    @POST("auth/signup") suspend fun signup(@Body body: SignupRequest): AuthResponse
    @POST("auth/login") suspend fun login(@Body body: LoginRequest): AuthResponse
    @POST("auth/logout") suspend fun logout()
    @GET("me") suspend fun me(): User
    @PATCH("me") suspend fun updateMe(@Body body: DisplayNameRequest): User

    // 방 (내 라이브러리)
    @GET("rooms") suspend fun rooms(): List<Room>
    @GET("rooms/{id}") suspend fun room(@Path("id") id: String): Room
    @POST("rooms") suspend fun createRoom(@Body body: RoomRequest): Room
    @PATCH("rooms/{id}") suspend fun updateRoom(@Path("id") id: String, @Body body: RoomRequest): Room
    @DELETE("rooms/{id}") suspend fun deleteRoom(@Path("id") id: String)

    // 방 문·창문·콘센트 (라이브러리 방과 프로젝트 방 모두)
    @POST("rooms/{roomId}/openings")
    suspend fun createOpening(@Path("roomId") roomId: String, @Body body: OpeningRequest): Opening
    @PATCH("openings/{id}") suspend fun updateOpening(@Path("id") id: String, @Body body: OpeningRequest): Opening
    @DELETE("openings/{id}") suspend fun deleteOpening(@Path("id") id: String)

    // 가구
    @GET("furniture") suspend fun furniture(): List<Furniture>
    @POST("furniture") suspend fun createFurniture(@Body body: FurnitureRequest): Furniture
    @PATCH("furniture/{id}") suspend fun updateFurniture(@Path("id") id: String, @Body body: FurnitureRequest): Furniture
    @DELETE("furniture/{id}") suspend fun deleteFurniture(@Path("id") id: String)
    @POST("furniture/{id}/duplicate") suspend fun duplicateFurniture(@Path("id") id: String): Furniture

    // 프로젝트
    @GET("projects") suspend fun projects(): List<ProjectSummary>
    @POST("projects") suspend fun createProject(@Body body: CreateProjectRequest): ProjectSnapshot
    @GET("projects/{id}") suspend fun project(@Path("id") id: String): ProjectSnapshot
    @GET("projects/{id}/revision") suspend fun projectRevision(@Path("id") id: String): RevisionResponse
    @PATCH("projects/{id}") suspend fun renameProject(@Path("id") id: String, @Body body: NameRequest): Project
    @DELETE("projects/{id}") suspend fun deleteProject(@Path("id") id: String)
    @POST("projects/{id}/duplicate") suspend fun duplicateProject(@Path("id") id: String): ProjectSnapshot
    @DELETE("projects/{id}/members/{userId}")
    suspend fun removeMember(@Path("id") projectId: String, @Path("userId") userId: String)

    // 배치안
    @POST("projects/{id}/layouts") suspend fun createLayout(@Path("id") projectId: String, @Body body: NameRequest): Layout
    @PATCH("layouts/{id}") suspend fun renameLayout(@Path("id") id: String, @Body body: NameRequest): Layout
    @DELETE("layouts/{id}") suspend fun deleteLayout(@Path("id") id: String)
    @POST("layouts/{id}/duplicate") suspend fun duplicateLayout(@Path("id") id: String): Layout

    // 배치된 가구
    @POST("layouts/{id}/placements")
    suspend fun createPlacement(@Path("id") layoutId: String, @Body body: CreatePlacementRequest): Placement
    @PATCH("placements/{id}") suspend fun movePlacement(@Path("id") id: String, @Body body: PlacementPatch): Placement
    @DELETE("placements/{id}") suspend fun deletePlacement(@Path("id") id: String)

    // 친구 · 초대 (UI 미구현)
    @GET("friends") suspend fun friends(): FriendsResponse
    @POST("friends/requests") suspend fun requestFriend(@Body body: FriendRequest): FriendResult
    @POST("friends/requests/{userId}/accept") suspend fun acceptFriend(@Path("userId") userId: String): FriendResult
    @DELETE("friends/{userId}") suspend fun removeFriend(@Path("userId") userId: String)
    @POST("projects/{id}/invites")
    suspend fun invite(@Path("id") projectId: String, @Body body: InviteRequest): MembershipResult
    @GET("invites") suspend fun invites(): List<Invite>
    @POST("invites/{projectId}/accept") suspend fun acceptInvite(@Path("projectId") projectId: String): MembershipResult
    @POST("invites/{projectId}/decline") suspend fun declineInvite(@Path("projectId") projectId: String)
}
