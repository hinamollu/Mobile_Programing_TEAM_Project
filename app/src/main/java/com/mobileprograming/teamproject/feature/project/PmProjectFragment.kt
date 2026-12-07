package com.mobileprograming.teamproject.feature.project

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mobileprograming.teamproject.R
import com.mobileprograming.teamproject.data.ApiException
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.InviteRequest
import com.mobileprograming.teamproject.data.Room
import com.mobileprograming.teamproject.data.User
import com.mobileprograming.teamproject.data.handleApiError
import com.mobileprograming.teamproject.data.launchApi
import com.mobileprograming.teamproject.data.pollWhileStarted
import com.mobileprograming.teamproject.ui.bindEmptyState
import kotlinx.coroutines.launch

/** Entry point. 목록 → 프로젝트 → 배치안 화면을 한 Fragment 안에서 전환한다. 데이터는 서버에서 온다. */
class PmProjectFragment : Fragment(R.layout.pm_fragment_projects) {
    private val state: PmProjectState by viewModels()
    private var rows: RecyclerView? = null
    private val dialogs = mutableListOf<AlertDialog>()
    private lateinit var backHandler: OnBackPressedCallback

    private data class Row(
        val name: String,
        val info: String = "",
        val primary: String? = null,
        val secondary: String? = null,
        val tertiary: String? = null,
        val onPrimary: () -> Unit = {},
        val onSecondary: () -> Unit = {},
        val onTertiary: (View) -> Unit = {},
        val kind: String? = null,
        val layout: Int? = null
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        rows = view.findViewById<RecyclerView>(R.id.pm_list).apply {
            layoutManager = LinearLayoutManager(requireContext())
        }
        backHandler = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() { state.back(); render() }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backHandler)
        view.findViewById<View>(R.id.pm_back).setOnClickListener { state.back(); render() }
        view.findViewById<View>(R.id.pm_share).setOnClickListener {
            state.project()?.let { project -> external { onPmShareProject(project.id) } }
        }
        view.findViewById<View>(R.id.pm_empty_state).bindEmptyState(
            R.drawable.pm_grid, R.string.empty_project_title, R.string.empty_project_message,
            R.string.empty_project_action, ::createProject)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { state.changes.collect { render() } }
                launch { state.errors.collect { requireContext().handleApiError(it) } }
            }
        }
        viewLifecycleOwner.pollWhileStarted { state.pollRevision() }
        render()
    }

    override fun onResume() {
        super.onResume()
        // 탭 전환·배치 화면에서 돌아올 때 최신 상태로 갱신한다.
        state.refresh()
    }

    private fun navigation(): PmProjectNavigation? {
        var ancestor = parentFragment
        while (ancestor != null) {
            if (ancestor is PmProjectNavigation) return ancestor
            ancestor = ancestor.parentFragment
        }
        return activity as? PmProjectNavigation
    }

    private fun external(action: PmProjectNavigation.() -> Unit) {
        val target = navigation()
        if (target == null) Toast.makeText(requireContext(), R.string.pm_unavailable, Toast.LENGTH_SHORT).show()
        else target.action()
    }

    private fun render() {
        val root = view ?: return
        val project = state.project()
        val plan = state.plan()
        backHandler.isEnabled = project != null
        root.findViewById<View>(R.id.pm_back).visibility = if (project == null) View.GONE else View.VISIBLE
        root.findViewById<View>(R.id.pm_logo).visibility = if (project == null) View.VISIBLE else View.GONE
        root.findViewById<View>(R.id.pm_share).visibility = if (project != null && plan == null) View.VISIBLE else View.GONE
        // Activity owns its toolbar. This title is local to the feature's view.
        root.findViewById<TextView>(R.id.pm_title).text = when {
            plan != null -> getString(R.string.pm_furniture_title, plan.name)
            project != null -> getString(R.string.pm_project_title, project.name)
            else -> getString(R.string.pm_list_title)
        }
        val content = mutableListOf<Row>()
        val add = root.findViewById<View>(R.id.pm_add)
        when {
            plan != null -> {
                content += Row(getString(R.string.pm_selected_count, plan.furniture.size))
                content += plan.furniture.map { furniture ->
                    Row(furniture.name, furniture.category, getString(R.string.pm_remove), onPrimary = {
                        state.removeFurniture(furniture.id)
                    })
                }
                add.contentDescription = getString(R.string.pm_furniture_add)
                add.setOnClickListener { selectFurniture() }
            }
            project != null -> {
                content += project.plans.map { layout ->
                    val place = { external { onPmPlaceFurniture(project.id, layout.id) } }
                    Row(layout.name, getString(R.string.pm_furniture_count, layout.furniture.size),
                        tertiary = getString(R.string.pm_plan_manage),
                        onPrimary = place,
                        onTertiary = { anchor ->
                            PopupMenu(requireContext(), anchor).apply {
                                menu.add(R.string.pm_place).setOnMenuItemClickListener { place(); true }
                                menu.add(getString(R.string.pm_plan_select_furniture, layout.furniture.size))
                                    .setOnMenuItemClickListener { state.planId = layout.id; render(); true }
                                menu.add(R.string.pm_plan_rename).setOnMenuItemClickListener {
                                    nameDialog(R.string.pm_plan_rename, layout.name) { name, _ ->
                                        state.renamePlan(layout.id, name)
                                    }; true
                                }
                                menu.add(R.string.pm_duplicate).setOnMenuItemClickListener {
                                    state.duplicatePlan(layout.id); true
                                }
                                menu.add(R.string.pm_delete).setOnMenuItemClickListener {
                                    confirm { state.deletePlan(layout.id) }; true
                                }
                            }.show()
                        })
                }
                add.contentDescription = getString(R.string.pm_plan_add)
                add.setOnClickListener {
                    nameDialog(R.string.pm_plan_create) { name, _ -> state.createPlan(name) }
                }
            }
            else -> {
                if (state.invites.isNotEmpty()) {
                    content += Row(getString(R.string.pm_invites))
                    content += state.invites.map { invite ->
                        Row(invite.projectName,
                            invite.invitedBy?.let { getString(R.string.pm_invited_by, it.displayName) }.orEmpty(),
                            primary = getString(R.string.pm_invite_accept),
                            secondary = getString(R.string.pm_invite_decline),
                            onPrimary = { state.acceptInvite(invite.projectId) },
                            onSecondary = { state.declineInvite(invite.projectId) },
                            layout = R.layout.pm_item_invite)
                    }
                }
                if (state.projects.isNotEmpty()) listOf(false, true).forEach { shared ->
                    content += Row(getString(if (shared) R.string.pm_shared else R.string.pm_personal))
                    val projects = state.projects.filter { it.shared == shared }
                    if (projects.isEmpty()) content += Row(getString(R.string.pm_empty))
                    content += projects.map { item ->
                        Row(item.name, getString(R.string.pm_plan_count, item.planCount),
                            getString(R.string.pm_open_project), tertiary = getString(R.string.pm_manage),
                            kind = getString(if (item.shared) R.string.pm_shared else R.string.pm_personal),
                            onPrimary = { state.open(item.id) },
                            onTertiary = { anchor ->
                                PopupMenu(requireContext(), anchor).apply {
                                    menu.add(R.string.pm_open_project).setOnMenuItemClickListener {
                                        state.open(item.id); true
                                    }
                                    menu.add(R.string.pm_duplicate).setOnMenuItemClickListener {
                                        state.duplicateProject(item.id); true
                                    }
                                    if (item.owner) {
                                        menu.add(R.string.pm_invite).setOnMenuItemClickListener {
                                            inviteFriend(item.id); true
                                        }
                                        menu.add(R.string.pm_project_edit).setOnMenuItemClickListener {
                                            nameDialog(R.string.pm_project_edit, item.name) { name, _ ->
                                                state.renameProject(item.id, name)
                                            }; true
                                        }
                                        menu.add(R.string.pm_delete).setOnMenuItemClickListener {
                                            confirm { state.deleteProject(item.id) }; true
                                        }
                                    } else {
                                        menu.add(R.string.pm_leave).setOnMenuItemClickListener {
                                            confirm(R.string.pm_leave_title) { state.leaveProject(item.id) }; true
                                        }
                                    }
                                }.show()
                            })
                    }
                }
                add.contentDescription = getString(R.string.pm_project_add)
                add.setOnClickListener { createProject() }
            }
        }
        val noProjects = project == null && state.projects.isEmpty() && state.invites.isEmpty()
        root.findViewById<View>(R.id.pm_empty_state).isVisible = noProjects && state.projectsLoaded
        add.isVisible = !noProjects
        if (content.isEmpty() && !noProjects) content += Row(getString(R.string.pm_empty))
        rows?.adapter = Cards(content)
    }

    private fun track(dialog: AlertDialog) {
        dialogs += dialog
        dialog.setOnDismissListener { dialogs.remove(dialog) }
        dialog.show()
        val teal = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.pm_teal)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(teal)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(teal)
    }

    private fun confirm(title: Int = R.string.pm_delete_title, action: () -> Unit) {
        track(AlertDialog.Builder(requireContext()).setTitle(title)
            .setMessage(R.string.pm_delete_message).setNegativeButton(R.string.pm_cancel, null)
            .setPositiveButton(R.string.pm_delete) { _, _ -> action() }.create())
    }

    /** 프로젝트를 만들려면 기준 방이 필요하므로 방 목록을 먼저 불러온다. */
    private fun createProject() {
        launchApi {
            val rooms = Backend.call { rooms() }
            if (rooms.isEmpty()) {
                Toast.makeText(requireContext(), R.string.pm_need_room, Toast.LENGTH_LONG).show()
                return@launchApi
            }
            nameDialog(R.string.pm_project_create, rooms = rooms) { name, roomId ->
                if (roomId != null) state.createProject(name, roomId)
            }
        }
    }

    /** 이름 입력 대화상자. rooms가 있으면 기준 방 선택도 함께 받는다. */
    private fun nameDialog(
        title: Int, initialName: String = "", rooms: List<Room> = emptyList(),
        save: (String, String?) -> Unit
    ) {
        val form = layoutInflater.inflate(R.layout.pm_dialog_name, null)
        val input = form.findViewById<EditText>(R.id.pm_input)
        val roomPicker = form.findViewById<Spinner>(R.id.pm_base_room)
        // 공유 여부는 초대로 정해지므로 직접 고르지 않는다.
        form.findViewById<CheckBox>(R.id.pm_shared).visibility = View.GONE
        if (rooms.isNotEmpty()) {
            form.findViewById<View>(R.id.pm_base_room_label).visibility = View.VISIBLE
            roomPicker.visibility = View.VISIBLE
            roomPicker.adapter = ArrayAdapter(
                requireContext(), android.R.layout.simple_spinner_item, rooms.map { it.name }
            ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        }
        input.setText(initialName)
        val dialog = AlertDialog.Builder(requireContext()).setTitle(title).setView(form)
            .setNegativeButton(R.string.pm_cancel, null).setPositiveButton(R.string.pm_save, null).create()
        track(dialog)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name = input.text.toString().trim()
            if (name.isBlank()) input.error = getString(R.string.pm_name_error)
            else {
                save(name, rooms.getOrNull(roomPicker.selectedItemPosition)?.id)
                dialog.dismiss()
            }
        }
    }

    /** 친구 중 한 명을 골라 프로젝트에 초대한다. 친구가 없으면 마이페이지로 안내한다. */
    private fun inviteFriend(projectId: String) {
        launchApi {
            val friends = Backend.call { friends() }.friends
            if (friends.isEmpty()) {
                track(AlertDialog.Builder(requireContext()).setTitle(R.string.pm_invite_no_friends_title)
                    .setMessage(R.string.pm_invite_no_friends)
                    .setPositiveButton(android.R.string.ok, null).create())
                return@launchApi
            }
            var chosen = 0
            track(AlertDialog.Builder(requireContext()).setTitle(R.string.pm_invite_title)
                .setSingleChoiceItems(friends.map { "${it.displayName} · ${it.email}" }.toTypedArray(), chosen) { _, index ->
                    chosen = index
                }
                .setNegativeButton(R.string.pm_cancel, null)
                .setPositiveButton(R.string.pm_invite_send) { _, _ -> sendInvite(projectId, friends[chosen]) }
                .create())
        }
    }

    private fun sendInvite(projectId: String, friend: User) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val message = try {
                Backend.call { invite(projectId, InviteRequest(friend.id)) }
                state.refresh()
                getString(R.string.pm_invite_sent, friend.displayName)
            } catch (e: ApiException) {
                when (e.status) {
                    403 -> getString(R.string.pm_invite_not_friend)
                    409 -> getString(R.string.pm_invite_exists)
                    else -> { context.handleApiError(e); return@launch }
                }
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    /** 내 가구 목록에서 골라 배치안에 추가한다. 이미 놓인 가구는 목록에서 뺀다. */
    private fun selectFurniture() {
        val plan = state.plan() ?: return
        launchApi {
            val placed = plan.furniture.mapNotNull { it.furnitureId }.toSet()
            val available = Backend.call { furniture() }.filterNot { it.id in placed }
            if (available.isEmpty()) {
                Toast.makeText(requireContext(), R.string.pm_catalog_empty, Toast.LENGTH_SHORT).show()
                return@launchApi
            }
            val checked = BooleanArray(available.size)
            track(AlertDialog.Builder(requireContext()).setTitle(R.string.pm_catalog)
                .setMultiChoiceItems(available.map { item -> "${item.name} · ${item.type}" }.toTypedArray(), checked) { _, index, value ->
                    checked[index] = value
                }.setNegativeButton(R.string.pm_cancel, null)
                .setPositiveButton(R.string.pm_save) { _, _ ->
                    val selected = available.filterIndexed { index, _ -> checked[index] }
                    if (selected.isNotEmpty()) state.addFurniture(selected)
                }.create())
        }
    }

    private inner class Cards(private val items: List<Row>) : RecyclerView.Adapter<Cards.Holder>() {
        inner class Holder(val root: View) : RecyclerView.ViewHolder(root)
        override fun getItemViewType(position: Int): Int {
            val row = items[position]
            return when {
                row.layout != null -> row.layout
                row.tertiary != null -> R.layout.pm_item_project
                row.primary != null -> R.layout.pm_item_furniture
                else -> R.layout.pm_item_section
            }
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
            LayoutInflater.from(parent.context).inflate(viewType, parent, false))
        override fun getItemCount() = items.size
        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = items[position]
            val root = holder.root
            root.findViewById<TextView>(R.id.pm_name).text = row.name
            root.findViewById<TextView>(R.id.pm_info)?.text = row.info
            root.findViewById<TextView>(R.id.pm_kind)?.apply {
                text = row.kind
                visibility = if (row.kind == null) View.GONE else View.VISIBLE
            }
            fun button(id: Int, label: String?, action: (View) -> Unit) {
                val control = root.findViewById<View>(id) ?: return
                if (control is Button) control.text = label
                control.contentDescription = label
                control.visibility = if (label == null) View.GONE else View.VISIBLE
                control.setOnClickListener(action)
            }
            button(R.id.pm_primary, row.primary) { row.onPrimary() }
            button(R.id.pm_secondary, row.secondary) { row.onSecondary() }
            button(R.id.pm_tertiary, row.tertiary, row.onTertiary)
            if (getItemViewType(position) == R.layout.pm_item_project) {
                root.setOnClickListener { row.onPrimary() }
                root.isFocusable = true
            }
        }
    }

    override fun onDestroyView() {
        dialogs.toList().forEach { it.dismiss() }
        rows?.adapter = null
        rows = null
        super.onDestroyView()
    }
}
