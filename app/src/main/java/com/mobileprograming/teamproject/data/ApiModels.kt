package com.mobileprograming.teamproject.data

import kotlinx.serialization.Serializable

/*
 * 서버(server/src/routes) 응답·요청과 1:1로 대응하는 모델.
 * 길이는 모두 정수 밀리미터(mm), 시간은 Unix 밀리초.
 */

// ---- 인증 ----

@Serializable
data class User(val id: String, val email: String, val displayName: String)

@Serializable
data class AuthResponse(val token: String, val user: User)

@Serializable
data class SignupRequest(val email: String, val password: String, val displayName: String)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class DisplayNameRequest(val displayName: String)

// ---- 방 ----

object OpeningKind {
    const val DOOR = "door"
    const val WINDOW = "window"
    const val OUTLET = "outlet"
}

/** 방 벽에 붙은 문·창문·콘센트. wall은 n/e/s/w(위/오른쪽/아래/왼쪽). */
@Serializable
data class Opening(
    val id: String,
    val kind: String,
    val wall: String,
    val offset: Int,
    val width: Int,
    val height: Int? = null,
    val sillHeight: Int? = null,
    val hinge: String? = null,
    val swing: String? = null,
    /** 쓰기 응답에만 있다: 저장 후 프로젝트 revision (라이브러리 방이면 null). */
    val revision: Int? = null,
)

@Serializable
data class OpeningRequest(
    val id: String? = null,
    val kind: String,
    val wall: String,
    val offset: Int,
    val width: Int,
    val height: Int? = null,
    val sillHeight: Int? = null,
    val hinge: String? = null,
    val swing: String? = null,
)

@Serializable
data class Room(
    val id: String,
    val name: String,
    val width: Int,
    val length: Int,
    val projectId: String? = null,
    val openings: List<Opening> = emptyList(),
)

@Serializable
data class RoomRequest(val name: String, val width: Int, val length: Int)

// ---- 가구 ----

@Serializable
data class Furniture(
    val id: String,
    val name: String,
    val type: String,
    val width: Int,
    val length: Int,
    val height: Int,
    val door: String? = null,
)

@Serializable
data class FurnitureRequest(
    val name: String,
    val type: String,
    val width: Int,
    val length: Int,
    val height: Int,
    val door: String? = null,
)

// ---- 프로젝트 · 배치안 · 배치 ----

object ProjectRole {
    const val OWNER = "owner"
    const val EDITOR = "editor"
}

@Serializable
data class ProjectSummary(
    val id: String,
    val ownerId: String,
    val name: String,
    val revision: Int,
    val role: String,
    val memberCount: Int,
    val layoutCount: Int,
)

@Serializable
data class Project(
    val id: String,
    val ownerId: String,
    val name: String,
    val revision: Int,
    val role: String,
)

@Serializable
data class ProjectMember(
    val user: User,
    val role: String,
    val status: String,
    val invitedBy: String? = null,
)

@Serializable
data class Placement(
    val id: String,
    val layoutId: String,
    /** 원본 가구. 가구가 삭제되면 null이 되지만 배치는 복사된 치수로 남는다. */
    val furnitureId: String? = null,
    val name: String,
    val type: String,
    val width: Int,
    val length: Int,
    val height: Int,
    val x: Int,
    val y: Int,
    val rotation: Int,
    /** 쓰기 응답에만 있다: 저장 후 프로젝트 revision. */
    val revision: Int? = null,
    val door: String? = null,
)

@Serializable
data class Layout(
    val id: String,
    val projectId: String,
    val name: String,
    val placements: List<Placement> = emptyList(),
)

@Serializable
data class ProjectSnapshot(
    val project: Project,
    val room: Room? = null,
    val members: List<ProjectMember> = emptyList(),
    val layouts: List<Layout> = emptyList(),
)

@Serializable
data class CreateProjectRequest(val name: String, val baseRoomId: String)

@Serializable
data class NameRequest(val name: String)

@Serializable
data class CreatePlacementRequest(
    val id: String? = null,
    val furnitureId: String,
    val x: Int,
    val y: Int,
    val rotation: Int = 0,
)

@Serializable
data class PlacementPatch(val x: Int, val y: Int, val rotation: Int)

@Serializable
data class RevisionResponse(val revision: Int)

// ---- 친구 · 초대 ----

@Serializable
data class FriendsResponse(
    val friends: List<User> = emptyList(),
    val incoming: List<User> = emptyList(),
    val outgoing: List<User> = emptyList(),
)

@Serializable
data class FriendRequest(val email: String)

@Serializable
data class FriendResult(val status: String, val user: User? = null)

@Serializable
data class InviteRequest(val userId: String)

@Serializable
data class Invite(
    val projectId: String,
    val projectName: String,
    val invitedBy: User? = null,
    val createdAt: Long,
)

@Serializable
data class MembershipResult(
    val projectId: String,
    val userId: String,
    val role: String,
    val status: String,
)

// ---- 오류 ----

@Serializable
data class ErrorEnvelope(val error: ErrorDetail)

@Serializable
data class ErrorDetail(val code: String, val message: String)
