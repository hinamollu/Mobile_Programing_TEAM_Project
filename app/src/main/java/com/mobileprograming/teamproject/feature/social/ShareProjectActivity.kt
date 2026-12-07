package com.mobileprograming.teamproject.feature.social

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.mobileprograming.teamproject.R

/** 프로젝트 공유: 참여자 보기 + 내 친구 중에서 초대 보내기 (소유자만 초대 가능) */
class ShareProjectActivity : AppCompatActivity() {
    private val repo get() = SocialRepository.shared
    private lateinit var adapter: SocialListAdapter
    private lateinit var projectId: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_PROJECT_ID)
        val name = id?.let(repo::projectName)
        if (id == null || name == null) {
            Toast.makeText(this, R.string.social_share_unknown, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        projectId = id
        adapter = setUpSocialList(getString(R.string.social_share_title, name))
        render()
    }

    private fun render() {
        val rows = mutableListOf<SocialRow>()
        val owner = repo.isOwner(projectId)

        rows += SocialRow.Section(getString(R.string.social_share_section_members))
        repo.participants(projectId).forEach { user ->
            val tag = if (user.id == repo.me.id && owner) getString(R.string.social_share_owner_tag) else null
            rows += SocialRow.Item(user.displayName, user.email, badge = tag)
        }

        rows += SocialRow.Section(getString(R.string.social_share_section_friends))
        if (!owner) {
            rows += SocialRow.Hint(getString(R.string.social_share_not_owner))
        } else {
            val memberIds = repo.participants(projectId).map { it.id }.toSet()
            val invitedIds = repo.invitedUsers(projectId).map { it.id }.toSet()
            val friends = repo.friends()
            if (friends.isEmpty()) rows += SocialRow.Hint(getString(R.string.social_share_no_friends))
            friends.forEach { user ->
                rows += when (user.id) {
                    in memberIds -> SocialRow.Item(user.displayName, user.email, badge = getString(R.string.social_share_member))
                    in invitedIds -> SocialRow.Item(user.displayName, user.email,
                        secondary = getString(R.string.social_share_invited),
                        onSecondary = { repo.cancelInvite(projectId, user.id); render() })
                    else -> SocialRow.Item(user.displayName, user.email,
                        primary = getString(R.string.social_share_invite),
                        onPrimary = { invite(user) })
                }
            }
        }
        adapter.submit(rows)
    }

    private fun invite(user: SocialUser) {
        val message = if (repo.inviteFriend(projectId, user.id) == InviteResult.INVITED)
            getString(R.string.social_toast_invited, user.displayName)
        else getString(R.string.social_toast_invite_failed)
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        render()
    }

    companion object {
        private const val EXTRA_PROJECT_ID = "project_id"
        fun createIntent(context: Context, projectId: String) =
            Intent(context, ShareProjectActivity::class.java).putExtra(EXTRA_PROJECT_ID, projectId)
    }
}
