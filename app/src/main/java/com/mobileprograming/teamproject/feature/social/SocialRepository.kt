package com.mobileprograming.teamproject.feature.social

/*
 * 마이페이지 / 친구 / 초대 / 알림 화면이 함께 쓰는 "샘플 데이터" 저장소.
 *
 * - 안드로이드 클래스를 하나도 쓰지 않는 순수 Kotlin이라 화면 없이도 규칙을 시험할 수 있다.
 * - 규칙은 서버(friends.ts / invites.ts)와 같게 맞춰 두었다.
 *     친구 추가: 자기 자신 400, 없는 이메일 404, 이미 친구/이미 요청 409, 상대가 먼저 보낸 요청이 있으면 바로 친구
 *     초대: 프로젝트 소유자만, 친구에게만, 이미 초대/참여 중이면 409
 * - 나중에 서버 연결할 때는 이 클래스의 함수 안쪽만 API 호출로 바꾸면 화면 코드는 그대로 쓸 수 있다.
 */

data class SocialUser(val id: String, val email: String, val displayName: String)

data class ProjectInvite(
    val projectId: String,
    val projectName: String,
    val invitedBy: SocialUser,
    val createdAt: Long,
)

enum class NotificationKind { FRIEND_REQUEST, PROJECT_INVITE, INFO }

data class SocialNotification(
    val id: Long,
    val kind: NotificationKind,
    val message: String,
    val createdAt: Long,
    val read: Boolean,
)

enum class ProjectRole { OWNER, EDITOR }

/** 마이페이지 "공유 프로젝트"와 프로젝트 목록에 보여줄 요약 */
data class SharedProjectInfo(
    val id: String,
    val name: String,
    val ownerName: String,
    val myRole: ProjectRole,
    val memberCount: Int,
    val pendingInviteCount: Int,
)

enum class AddFriendResult { REQUESTED, BECAME_FRIENDS, INVALID_EMAIL, SELF, NOT_FOUND, ALREADY_FRIEND, ALREADY_REQUESTED }

enum class InviteResult { INVITED, NOT_OWNER, NOT_FRIEND, ALREADY_INVITED, ALREADY_MEMBER, UNKNOWN_PROJECT }

/** 프로젝트 하나의 참여 정보 (내부용) */
private class ProjectMembers(
    var name: String,
    val ownerId: String,
    val active: MutableList<String>,
    val invited: MutableList<String> = mutableListOf(),
)

class SocialRepository(
    val me: SocialUser,
    private val directory: List<SocialUser>,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val friendIds = mutableListOf<String>()
    private val incomingIds = mutableListOf<String>()
    private val outgoingIds = mutableListOf<String>()
    private val receivedInvites = mutableListOf<ProjectInvite>()
    private val notifications = mutableListOf<SocialNotification>()
    private val projects = linkedMapOf<String, ProjectMembers>()
    private var nextNotificationId = 1L

    // ---------------- 조회 ----------------
    fun friends(): List<SocialUser> = friendIds.mapNotNull(::userOrNull)
    fun incomingRequests(): List<SocialUser> = incomingIds.mapNotNull(::userOrNull)
    fun outgoingRequests(): List<SocialUser> = outgoingIds.mapNotNull(::userOrNull)
    fun invites(): List<ProjectInvite> = receivedInvites.toList()
    fun notifications(): List<SocialNotification> = notifications.sortedByDescending { it.createdAt }
    fun unreadNotificationCount(): Int = notifications.count { !it.read }

    /** 내가 소유자이거나(공유 중일 때), 초대받아 참여 중인 프로젝트 */
    fun sharedProjects(): List<SharedProjectInfo> = projects.entries
        .filter { (_, p) -> p.ownerId != me.id || p.active.size > 1 || p.invited.isNotEmpty() }
        .filter { (_, p) -> me.id in p.active }
        .map { (id, p) -> info(id, p) }

    fun memberCount(projectId: String): Int = projects[projectId]?.active?.size ?: 0

    fun isOwner(projectId: String): Boolean = projects[projectId]?.ownerId == me.id

    fun projectName(projectId: String): String? = projects[projectId]?.name

    fun participants(projectId: String): List<SocialUser> =
        projects[projectId]?.active?.mapNotNull(::userOrNull).orEmpty()

    fun invitedUsers(projectId: String): List<SocialUser> =
        projects[projectId]?.invited?.mapNotNull(::userOrNull).orEmpty()

    // ---------------- 친구 ----------------
    fun addFriendByEmail(rawEmail: String): AddFriendResult {
        val email = rawEmail.trim().lowercase()
        if (!EMAIL.matches(email)) return AddFriendResult.INVALID_EMAIL
        if (email == me.email.lowercase()) return AddFriendResult.SELF
        val target = directory.find { it.email.lowercase() == email } ?: return AddFriendResult.NOT_FOUND
        return when {
            target.id in friendIds -> AddFriendResult.ALREADY_FRIEND
            target.id in outgoingIds -> AddFriendResult.ALREADY_REQUESTED
            target.id in incomingIds -> { acceptFriendRequest(target.id); AddFriendResult.BECAME_FRIENDS }
            else -> { outgoingIds += target.id; AddFriendResult.REQUESTED }
        }
    }

    fun acceptFriendRequest(userId: String): Boolean {
        if (!incomingIds.remove(userId)) return false
        if (userId !in friendIds) friendIds += userId
        // 이 사람이 보낸 "친구 요청" 알림은 처리된 것이므로 읽음 처리한다.
        markKindReadFor(NotificationKind.FRIEND_REQUEST, userOrNull(userId)?.displayName)
        userOrNull(userId)?.let { addNotification(NotificationKind.INFO, "${it.displayName}님과 친구가 되었어요.") }
        return true
    }

    fun declineFriendRequest(userId: String): Boolean {
        val removed = incomingIds.remove(userId)
        if (removed) markKindReadFor(NotificationKind.FRIEND_REQUEST, userOrNull(userId)?.displayName)
        return removed
    }

    fun cancelFriendRequest(userId: String): Boolean = outgoingIds.remove(userId)

    /** 친구를 지우면 내가 소유한 프로젝트에서 보낸 대기 중 초대도 함께 취소한다. */
    fun removeFriend(userId: String): Boolean {
        if (!friendIds.remove(userId)) return false
        projects.values.filter { it.ownerId == me.id }.forEach { it.invited.remove(userId) }
        return true
    }

    // ---------------- 프로젝트 / 초대 ----------------
    /** 프로젝트 화면에서 "공유"를 누를 때, 내 프로젝트를 저장소에 알려준다. 이미 있으면 이름만 갱신. */
    fun ensureOwnedProject(projectId: String, name: String) {
        val existing = projects[projectId]
        if (existing == null) projects[projectId] = ProjectMembers(name, me.id, mutableListOf(me.id))
        else if (existing.ownerId == me.id) existing.name = name
    }

    /** 프로젝트를 지웠을 때(소유자) 또는 나갔을 때(참여자). */
    fun removeProject(projectId: String) {
        projects.remove(projectId)
    }

    fun inviteFriend(projectId: String, friendId: String): InviteResult {
        val project = projects[projectId] ?: return InviteResult.UNKNOWN_PROJECT
        if (project.ownerId != me.id) return InviteResult.NOT_OWNER
        if (friendId !in friendIds) return InviteResult.NOT_FRIEND
        if (friendId in project.active) return InviteResult.ALREADY_MEMBER
        if (friendId in project.invited) return InviteResult.ALREADY_INVITED
        project.invited += friendId
        return InviteResult.INVITED
    }

    fun cancelInvite(projectId: String, userId: String): Boolean =
        projects[projectId]?.takeIf { it.ownerId == me.id }?.invited?.remove(userId) ?: false

    fun acceptInvite(projectId: String): Boolean {
        val invite = receivedInvites.find { it.projectId == projectId } ?: return false
        receivedInvites.remove(invite)
        val project = projects.getOrPut(projectId) {
            ProjectMembers(invite.projectName, invite.invitedBy.id, mutableListOf(invite.invitedBy.id))
        }
        if (me.id !in project.active) project.active += me.id
        markKindReadFor(NotificationKind.PROJECT_INVITE, invite.projectName)
        addNotification(NotificationKind.INFO, "'${invite.projectName}' 프로젝트에 참여했어요.")
        return true
    }

    fun declineInvite(projectId: String): Boolean {
        val invite = receivedInvites.find { it.projectId == projectId } ?: return false
        receivedInvites.remove(invite)
        markKindReadFor(NotificationKind.PROJECT_INVITE, invite.projectName)
        return true
    }

    // ---------------- 알림 ----------------
    fun markNotificationRead(id: Long) {
        val index = notifications.indexOfFirst { it.id == id }
        if (index >= 0) notifications[index] = notifications[index].copy(read = true)
    }

    fun markAllNotificationsRead() {
        for (i in notifications.indices) notifications[i] = notifications[i].copy(read = true)
    }

    // ---------------- 샘플 데이터 넣기 (생성 직후 한 번) ----------------
    fun seed(
        friends: List<String> = emptyList(),
        incoming: List<String> = emptyList(),
        outgoing: List<String> = emptyList(),
        sharedProject: Triple<String, String, List<String>>? = null,
        invite: Triple<String, String, String>? = null,
    ) {
        friendIds += friends
        incomingIds += incoming
        outgoingIds += outgoing
        sharedProject?.let { (id, name, others) ->
            projects[id] = ProjectMembers(name, me.id, (listOf(me.id) + others).toMutableList())
        }
        invite?.let { (projectId, projectName, fromId) ->
            userOrNull(fromId)?.let { receivedInvites += ProjectInvite(projectId, projectName, it, clock() - 3 * HOUR) }
        }
        incoming.forEach { id ->
            userOrNull(id)?.let { addNotification(NotificationKind.FRIEND_REQUEST, "${it.displayName}님이 친구 요청을 보냈어요.", clock() - 25 * MINUTE) }
        }
        invite?.let { (_, projectName, fromId) ->
            userOrNull(fromId)?.let { addNotification(NotificationKind.PROJECT_INVITE, "${it.displayName}님이 '$projectName' 프로젝트에 초대했어요.", clock() - 3 * HOUR) }
        }
        sharedProject?.let { (_, name, others) ->
            others.firstOrNull()?.let(::userOrNull)?.let {
                addNotification(NotificationKind.INFO, "${it.displayName}님이 '$name' 프로젝트에 배치안을 추가했어요.", clock() - 26 * HOUR, read = true)
            }
        }
    }

    // ---------------- 내부 ----------------
    private fun userOrNull(id: String): SocialUser? =
        if (id == me.id) me else directory.find { it.id == id }

    private fun info(id: String, p: ProjectMembers) = SharedProjectInfo(
        id = id,
        name = p.name,
        ownerName = userOrNull(p.ownerId)?.displayName ?: "알 수 없음",
        myRole = if (p.ownerId == me.id) ProjectRole.OWNER else ProjectRole.EDITOR,
        memberCount = p.active.size,
        pendingInviteCount = p.invited.size,
    )

    private fun addNotification(kind: NotificationKind, message: String, at: Long = clock(), read: Boolean = false) {
        notifications += SocialNotification(nextNotificationId++, kind, message, at, read)
    }

    /** 요청/초대가 처리되면 그에 해당하는 알림을 읽음으로 바꾼다. (문구에 이름이 들어 있는 알림만) */
    private fun markKindReadFor(kind: NotificationKind, keyword: String?) {
        if (keyword == null) return
        for (i in notifications.indices) {
            val n = notifications[i]
            if (n.kind == kind && n.message.contains(keyword)) notifications[i] = n.copy(read = true)
        }
    }

    companion object {
        private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR

        /** 앱이 실제로 쓰는 하나뿐인 저장소 (샘플 데이터 포함, 앱을 끄면 초기화) */
        val shared: SocialRepository by lazy { sample() }

        fun sample(clock: () -> Long = { System.currentTimeMillis() }): SocialRepository {
            val me = SocialUser("me", "yunseok@example.com", "오윤석")
            val directory = listOf(
                SocialUser("u-minji", "minji@example.com", "김민지"),
                SocialUser("u-junha", "junha@example.com", "박준하"),
                SocialUser("u-seoyeon", "seoyeon@example.com", "이서연"),
                SocialUser("u-doyun", "doyun@example.com", "최도윤"),
                SocialUser("u-haneul", "haneul@example.com", "정하늘"),
            )
            return SocialRepository(me, directory, clock).apply {
                seed(
                    friends = listOf("u-minji", "u-junha"),
                    incoming = listOf("u-seoyeon"),
                    outgoing = listOf("u-doyun"),
                    // 프로젝트 화면의 샘플 공유 프로젝트("small")와 id를 맞춘다.
                    sharedProject = Triple("small", "작은방", listOf("u-minji")),
                    invite = Triple("invite-living", "거실 리모델링", "u-seoyeon"),
                )
            }
        }

        /** "방금 전 / N분 전 / N시간 전 / N일 전" */
        fun timeAgo(now: Long, then: Long): String {
            val diff = (now - then).coerceAtLeast(0)
            return when {
                diff < MINUTE -> "방금 전"
                diff < HOUR -> "${diff / MINUTE}분 전"
                diff < DAY -> "${diff / HOUR}시간 전"
                else -> "${diff / DAY}일 전"
            }
        }
    }
}
