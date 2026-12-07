package com.mobileprograming.teamproject.feature.social

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.mobileprograming.teamproject.R

/** 마이페이지 탭: 프로필, 친구/초대/알림 바로가기, 공유 프로젝트 목록 */
class MyPageFragment : Fragment(R.layout.social_fragment_mypage) {
    private val repo get() = SocialRepository.shared

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val me = repo.me
        view.findViewById<TextView>(R.id.mp_avatar).text = me.displayName.take(1)
        view.findViewById<TextView>(R.id.mp_name).text = me.displayName
        view.findViewById<TextView>(R.id.mp_email).text = me.email
    }

    // 다른 화면에서 수락/거절/읽음 처리를 하고 돌아오면 숫자가 달라져 있으므로 보일 때마다 새로 그린다.
    override fun onResume() {
        super.onResume()
        val root = view ?: return
        val unread = repo.unreadNotificationCount()
        val shared = repo.sharedProjects()
        root.findViewById<TextView>(R.id.mp_stat_friends).text = repo.friends().size.toString()
        root.findViewById<TextView>(R.id.mp_stat_shared).text = shared.size.toString()
        root.findViewById<TextView>(R.id.mp_stat_unread).text = unread.toString()

        val menu = root.findViewById<LinearLayout>(R.id.mp_menu)
        menu.removeAllViews()
        addMenu(menu, R.string.social_menu_friends, repo.incomingRequests().size, FriendsActivity::class.java)
        addMenu(menu, R.string.social_menu_invites, repo.invites().size, InvitesActivity::class.java)
        addMenu(menu, R.string.social_menu_notifications, unread, NotificationsActivity::class.java)

        val list = root.findViewById<LinearLayout>(R.id.mp_shared)
        list.removeAllViews()
        if (shared.isEmpty()) {
            val hint = layoutInflater.inflate(R.layout.social_item_hint, list, false)
            hint.findViewById<TextView>(R.id.social_hint).setText(R.string.social_shared_empty)
            list.addView(hint)
        }
        shared.forEach { project -> list.addView(sharedRow(list, project)) }
    }

    private fun addMenu(parent: LinearLayout, label: Int, badge: Int, target: Class<*>) {
        val row = layoutInflater.inflate(R.layout.social_menu_row, parent, false)
        row.findViewById<TextView>(R.id.social_menu_label).setText(label)
        row.findViewById<TextView>(R.id.social_menu_badge).apply {
            text = badge.toString()
            visibility = if (badge > 0) View.VISIBLE else View.GONE
        }
        row.setOnClickListener { startActivity(Intent(requireContext(), target)) }
        parent.addView(row)
    }

    private fun sharedRow(parent: ViewGroup, project: SharedProjectInfo): View {
        val row = LayoutInflater.from(parent.context).inflate(R.layout.social_item_row, parent, false)
        val role = if (project.myRole == ProjectRole.OWNER) getString(R.string.social_role_owner)
        else getString(R.string.social_role_editor, project.ownerName)
        val members = if (project.pendingInviteCount > 0)
            getString(R.string.social_members_pending, project.memberCount, project.pendingInviteCount)
        else getString(R.string.social_members, project.memberCount)
        row.findViewById<TextView>(R.id.social_avatar).text = project.name.take(1)
        row.findViewById<TextView>(R.id.social_name).text = project.name
        row.findViewById<TextView>(R.id.social_info).text = "$role\n$members"
        return row
    }
}
