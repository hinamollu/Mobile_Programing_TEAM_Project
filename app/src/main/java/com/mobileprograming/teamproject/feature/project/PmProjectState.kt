package com.mobileprograming.teamproject.feature.project

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mobileprograming.teamproject.data.ApiException
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.CreatePlacementRequest
import com.mobileprograming.teamproject.data.CreateProjectRequest
import com.mobileprograming.teamproject.data.Furniture
import com.mobileprograming.teamproject.data.Invite
import com.mobileprograming.teamproject.data.NameRequest
import com.mobileprograming.teamproject.data.ProjectRole
import com.mobileprograming.teamproject.data.ProjectSnapshot
import com.mobileprograming.teamproject.data.ProjectSummary
import com.mobileprograming.teamproject.feature.placement.arrangeNewItems
import com.mobileprograming.teamproject.feature.placement.gridRoomOf
import com.mobileprograming.teamproject.feature.placement.toPatch
import com.mobileprograming.teamproject.feature.placement.toPlacedItem
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** 배치안에 놓인 가구 하나. id는 서버 placement id, furnitureId는 원본 가구 (삭제됐으면 null). */
data class PmFurnitureUiModel(val id: String, val furnitureId: String?, val name: String, val category: String)
data class PmLayoutPlanUiModel(val id: String, val name: String, val furniture: List<PmFurnitureUiModel>)
data class PmProjectUiModel(
    val id: String,
    val name: String,
    /** 다른 사람과 함께 쓰는 프로젝트 (멤버 2명 이상이거나 초대받아 참여). */
    val shared: Boolean,
    val planCount: Int,
    val owner: Boolean,
    val plans: List<PmLayoutPlanUiModel> = emptyList(),
)

/** Only external destinations. Implement on an ancestor Fragment or the Activity. */
interface PmProjectNavigation {
    fun onPmPlaceFurniture(projectId: String, planId: String)
    fun onPmShareProject(projectId: String)
}

/**
 * 프로젝트 목록 → 프로젝트(배치안 목록) → 배치안(놓인 가구) 화면 상태.
 * 서버가 원본이고, 변경 후에는 해당 화면 데이터를 다시 불러온다.
 */
class PmProjectState : ViewModel() {
    var projects = emptyList<PmProjectUiModel>()
        private set
    /** 아직 답하지 않은 프로젝트 초대. 목록 화면에서만 갱신한다. */
    var invites = emptyList<Invite>()
        private set
    var projectsLoaded = false
        private set
    var projectId: String? = null
        private set
    var planId: String? = null
    private var snapshot: ProjectSnapshot? = null

    private val _changes = MutableStateFlow(0)
    /** 값이 바뀌면 화면을 다시 그린다. */
    val changes: StateFlow<Int> = _changes.asStateFlow()
    private val _errors = Channel<ApiException>(Channel.BUFFERED)
    val errors: Flow<ApiException> = _errors.receiveAsFlow()

    /** 열린 프로젝트. 스냅샷이 오기 전에는 목록의 요약 정보를 쓴다. */
    fun project(): PmProjectUiModel? {
        val id = projectId ?: return null
        snapshot?.takeIf { it.project.id == id }?.let { return it.toUi() }
        return projects.find { it.id == id }
    }

    fun plan() = project()?.plans?.find { it.id == planId }

    fun refresh() = task { if (projectId == null) loadProjects() else loadSnapshot() }

    fun open(id: String) {
        projectId = id
        planId = null
        notifyChanged()
        refresh()
    }

    fun back() {
        if (planId != null) {
            planId = null
        } else {
            projectId = null
            snapshot = null
            refresh()
        }
        notifyChanged()
    }

    // ---- 프로젝트 ----

    fun createProject(name: String, baseRoomId: String) = task {
        Backend.call { createProject(CreateProjectRequest(name, baseRoomId)) }
        loadProjects()
    }

    fun renameProject(id: String, name: String) = task {
        Backend.call { renameProject(id, NameRequest(name)) }
        loadProjects()
    }

    fun duplicateProject(id: String) = task {
        Backend.call { duplicateProject(id) }
        loadProjects()
    }

    fun deleteProject(id: String) = task {
        Backend.call { deleteProject(id) }
        loadProjects()
    }

    fun acceptInvite(projectId: String) = task {
        Backend.call { acceptInvite(projectId) }
        loadProjects()
    }

    fun declineInvite(projectId: String) = task {
        Backend.call { declineInvite(projectId) }
        loadProjects()
    }

    /** 초대받아 참여한 프로젝트에서 나간다. */
    fun leaveProject(id: String) = task {
        val me = Backend.session.user?.id ?: return@task
        Backend.call { removeMember(id, me) }
        loadProjects()
    }

    // ---- 배치안 ----

    fun createPlan(name: String) = task {
        val id = projectId ?: return@task
        Backend.call { createLayout(id, NameRequest(name)) }
        loadSnapshot()
    }

    fun duplicatePlan(id: String) = task {
        val plans = project()?.plans.orEmpty()
        val source = plans.find { it.id == id } ?: return@task
        val copy = Backend.call { duplicateLayout(id) }
        // 서버는 "(copy)"를 붙이므로 기존 화면 규칙대로 "(복사 N)"으로 바꾼다.
        var suffix = 1
        while (plans.any { it.name == "${source.name} (복사 $suffix)" }) suffix++
        Backend.call { renameLayout(copy.id, NameRequest("${source.name} (복사 $suffix)".take(100))) }
        loadSnapshot()
    }

    fun renamePlan(id: String, name: String) = task {
        Backend.call { renameLayout(id, NameRequest(name)) }
        loadSnapshot()
    }

    fun deletePlan(id: String) = task {
        Backend.call { deleteLayout(id) }
        if (planId == id) planId = null
        loadSnapshot()
    }

    // ---- 배치안의 가구 ----

    /** 가구를 배치안에 추가한다. 기존 가구와 겹치지 않는 빈자리에 놓는다. */
    fun addFurniture(items: List<Furniture>) = task {
        val current = snapshot ?: return@task
        val layout = current.layouts.find { it.id == planId } ?: return@task
        val added = items.map { it to it.toPlacedItem(UUID.randomUUID().toString()) }
        val poses = arrangeNewItems(gridRoomOf(current.room), layout.placements, added.map { it.second })
        try {
            for ((furniture, item) in added) {
                val patch = poses.getValue(item.id).toPatch()
                Backend.call {
                    createPlacement(
                        layout.id,
                        CreatePlacementRequest(item.id, furniture.id, patch.x, patch.y, patch.rotation),
                    )
                }
            }
        } finally {
            loadSnapshot()
        }
    }

    fun removeFurniture(placementId: String) = task {
        Backend.call { deletePlacement(placementId) }
        loadSnapshot()
    }

    /** 열린 프로젝트를 다른 멤버가 바꿨으면 스냅샷을 다시 불러온다. 오류는 알리지 않는다. */
    suspend fun pollRevision() {
        val id = projectId ?: return
        val known = snapshot?.project?.revision ?: return
        try {
            val latest = Backend.call { projectRevision(id) }.revision
            if (latest <= known || projectId != id) return
            loadSnapshot()
            notifyChanged()
        } catch (_: ApiException) {
        }
    }

    // ---- 내부 ----

    private suspend fun loadProjects() {
        coroutineScope {
            val loadedInvites = async { Backend.call { invites() } }
            projects = Backend.call { projects() }.map { it.toUi() }
            invites = loadedInvites.await()
        }
        projectsLoaded = true
    }

    private suspend fun loadSnapshot() {
        val id = projectId ?: return
        try {
            val loaded = Backend.call { project(id) }
            if (projectId == id) snapshot = loaded
            if (planId != null && loaded.layouts.none { it.id == planId }) planId = null
        } catch (e: ApiException) {
            // 프로젝트가 삭제됐거나 내보내졌으면 목록으로 돌아간다.
            if (e.status == 404 && projectId == id) {
                projectId = null
                planId = null
                snapshot = null
                loadProjects()
            }
            throw e
        }
    }

    private fun task(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: ApiException) {
                _errors.send(e)
            } finally {
                notifyChanged()
            }
        }
    }

    private fun notifyChanged() {
        _changes.value++
    }
}

private fun ProjectSummary.toUi() = PmProjectUiModel(
    id = id,
    name = name,
    shared = memberCount > 1 || role != ProjectRole.OWNER,
    planCount = layoutCount,
    owner = role == ProjectRole.OWNER,
)

private fun ProjectSnapshot.toUi(): PmProjectUiModel {
    val activeMembers = members.count { it.status == "active" }
    return PmProjectUiModel(
        id = project.id,
        name = project.name,
        shared = activeMembers > 1 || project.role != ProjectRole.OWNER,
        planCount = layouts.size,
        owner = project.role == ProjectRole.OWNER,
        plans = layouts.map { layout ->
            PmLayoutPlanUiModel(layout.id, layout.name, layout.placements.map {
                PmFurnitureUiModel(it.id, it.furnitureId, it.name, it.type)
            })
        },
    )
}
