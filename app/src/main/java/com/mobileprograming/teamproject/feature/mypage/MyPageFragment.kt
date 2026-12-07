package com.mobileprograming.teamproject.feature.mypage

import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.core.view.updatePaddingRelative
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.ourroom.applyProjectButtonColor
import com.example.ourroom.hideOnEdit
import com.example.ourroom.showFieldError
import com.mobileprograming.teamproject.R
import com.mobileprograming.teamproject.data.ApiException
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.FriendRequest
import com.mobileprograming.teamproject.data.FriendsResponse
import com.mobileprograming.teamproject.data.User
import com.mobileprograming.teamproject.data.handleApiError
import com.mobileprograming.teamproject.data.launchApi
import com.mobileprograming.teamproject.data.openLogin
import com.mobileprograming.teamproject.ui.bindEmptyState
import kotlinx.coroutines.launch

/** 내 정보, 친구 목록·요청, 로그아웃. */
class MyPageFragment : Fragment(R.layout.fragment_my_page) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.findViewById<TextView>(R.id.myPageServer).text = getString(R.string.auth_server, Backend.baseUrl)
        Backend.session.user?.let(::show)
        view.findViewById<View>(R.id.myPageAddFriend).setOnClickListener { addFriend() }
        view.findViewById<View>(R.id.myPageFriendsEmpty).bindEmptyState(
            R.drawable.pm_person, R.string.empty_friends_title, R.string.empty_friends_message,
            R.string.empty_friends_action, ::addFriend)
        view.findViewById<View>(R.id.myPageLogout).setOnClickListener { button ->
            button.isEnabled = false
            val app = requireContext().applicationContext
            // 서버 세션 삭제가 실패해도(오프라인 등) 기기에서는 로그아웃한다.
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    Backend.call { logout() }
                } catch (_: ApiException) {
                }
                app.openLogin()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        launchApi {
            val user = Backend.call { me() }
            Backend.session.saveUser(user)
            show(user)
        }
        refreshFriends()
        refreshSocialOverview()
    }

    private fun refreshSocialOverview() {
        launchApi {
            val projects = Backend.call { projects() }
            val invites = Backend.call { invites() }
            val root = view ?: return@launchApi
            val shared = root.findViewById<ViewGroup>(R.id.myPageSharedProjects)
            shared.removeAllViews()
            projects.filter { it.role != "owner" || it.memberCount > 1 }.forEach { project ->
                shared.addView(socialRow(shared, project.name,
                    getString(R.string.social_plan_and_members, project.layoutCount, project.memberCount)))
            }
            root.findViewById<View>(R.id.myPageSharedEmpty).isVisible = shared.childCount == 0

            val pending = root.findViewById<ViewGroup>(R.id.myPagePendingInvites)
            pending.removeAllViews()
            invites.forEach { invite ->
                val row = socialRow(pending, invite.projectName, invite.invitedBy?.displayName.orEmpty())
                val accept = row.findViewById<Button>(R.id.social_primary)
                val decline = row.findViewById<Button>(R.id.social_secondary)
                accept.setText(R.string.pm_invite_accept)
                decline.setText(R.string.pm_invite_decline)
                accept.isVisible = true
                decline.isVisible = true
                fun respond(accepted: Boolean) {
                    accept.isEnabled = false
                    decline.isEnabled = false
                    launchApi {
                        try {
                            Backend.call {
                                if (accepted) acceptInvite(invite.projectId) else declineInvite(invite.projectId)
                            }
                            refreshSocialOverview()
                        } finally {
                            accept.isEnabled = true
                            decline.isEnabled = true
                        }
                    }
                }
                accept.setOnClickListener { respond(true) }
                decline.setOnClickListener { respond(false) }
                pending.addView(row)
            }
            root.findViewById<View>(R.id.myPageInvitesEmpty).isVisible = invites.isEmpty()
        }
    }

    private fun socialRow(parent: ViewGroup, title: String, detail: String): View =
        layoutInflater.inflate(R.layout.social_item_row, parent, false).apply {
            findViewById<TextView>(R.id.social_avatar).text = title.take(1)
            findViewById<TextView>(R.id.social_name).text = title
            findViewById<TextView>(R.id.social_info).text = detail
        }

    private fun refreshFriends() {
        launchApi { showFriends(Backend.call { friends() }) }
    }

    private fun show(user: User) {
        val root = view ?: return
        root.findViewById<TextView>(R.id.myPageName).text = user.displayName
        root.findViewById<TextView>(R.id.myPageEmail).text = user.email
    }

    private fun showFriends(result: FriendsResponse) {
        val root = view ?: return
        val list = root.findViewById<ViewGroup>(R.id.myPageFriends)
        list.removeAllViews()
        if (result.incoming.isNotEmpty()) {
            list.addSection(R.string.friends_incoming)
            result.incoming.forEach { user -> list.addFriendRow(user).showAccept(user) }
        }
        if (result.outgoing.isNotEmpty()) {
            list.addSection(R.string.friends_outgoing)
            result.outgoing.forEach { user ->
                list.addFriendRow(user).findViewById<View>(R.id.friendStatus).isVisible = true
            }
        }
        if (result.friends.isNotEmpty()) {
            if (list.childCount > 0) list.addSection(R.string.friends_title)
            result.friends.forEach { user -> list.addFriendRow(user).showMenu(user) }
        }
        val empty = list.childCount == 0
        list.isVisible = !empty
        root.findViewById<View>(R.id.myPageFriendsEmpty).isVisible = empty
        root.findViewById<View>(R.id.myPageAddFriend).isVisible = !empty
    }

    private fun ViewGroup.addSection(title: Int) {
        val section = layoutInflater.inflate(R.layout.pm_item_section, this, false) as TextView
        section.setText(title)
        section.updatePaddingRelative(start = 0, end = 0)
        addView(section)
    }

    private fun ViewGroup.addFriendRow(user: User): View {
        val row = layoutInflater.inflate(R.layout.item_friend, this, false)
        row.findViewById<TextView>(R.id.friendName).text = user.displayName
        row.findViewById<TextView>(R.id.friendEmail).text = user.email
        addView(row)
        return row
    }

    private fun View.showAccept(user: User) {
        findViewById<Button>(R.id.friendAction).apply {
            isVisible = true
            setOnClickListener {
                launchApi {
                    Backend.call { acceptFriend(user.id) }
                    toast(getString(R.string.friends_accepted, user.displayName))
                    refreshFriends()
                }
            }
        }
    }

    private fun View.showMenu(user: User) {
        findViewById<View>(R.id.friendMore).apply {
            isVisible = true
            setOnClickListener { anchor ->
                PopupMenu(anchor.context, anchor).apply {
                    menu.add(R.string.friends_remove).setOnMenuItemClickListener { confirmRemove(user); true }
                    show()
                }
            }
        }
    }

    private fun confirmRemove(user: User) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.friends_remove_title)
            .setMessage(getString(R.string.friends_remove_message, user.displayName))
            .setNegativeButton(R.string.pm_cancel, null)
            .setPositiveButton(R.string.pm_delete) { _, _ ->
                launchApi {
                    Backend.call { removeFriend(user.id) }
                    refreshFriends()
                }
            }
            .show().apply { applyProjectButtonColor() }
    }

    private fun addFriend() {
        val form = layoutInflater.inflate(R.layout.dialog_friend_email, null)
        val input = form.findViewById<EditText>(R.id.friendEmailInput)
        val error = form.findViewById<TextView>(R.id.friendEmailError).apply { hideOnEdit(input) }
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.friends_add)
            .setView(form)
            .setNegativeButton(R.string.pm_cancel, null)
            .setPositiveButton(R.string.friends_send, null)
            .show().apply { applyProjectButtonColor() }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val email = input.text.toString().trim()
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                input.showFieldError(error, getString(R.string.auth_email_error))
                return@setOnClickListener
            }
            dialog.dismiss()
            sendFriendRequest(email)
        }
    }

    private fun sendFriendRequest(email: String) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = Backend.call { requestFriend(FriendRequest(email)) }
                val name = result.user?.displayName ?: email
                toast(getString(
                    if (result.status == "accepted") R.string.friends_accepted else R.string.friends_requested, name))
                refreshFriends()
            } catch (e: ApiException) {
                when (e.code) {
                    "not_found" -> toast(getString(R.string.friends_not_found))
                    "bad_request" -> toast(getString(R.string.friends_self))
                    "conflict" -> toast(getString(R.string.friends_exists))
                    else -> context.handleApiError(e)
                }
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }
}
