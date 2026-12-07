package com.mobileprograming.teamproject.feature.social

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.mobileprograming.teamproject.R

/** 받은 프로젝트 초대 수락 / 거절 */
class InvitesActivity : AppCompatActivity() {
    private val repo get() = SocialRepository.shared
    private lateinit var adapter: SocialListAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adapter = setUpSocialList(getString(R.string.social_invites_title))
        render()
    }

    private fun render() {
        val now = System.currentTimeMillis()
        val invites = repo.invites()
        val rows: List<SocialRow> =
            if (invites.isEmpty()) listOf(SocialRow.Hint(getString(R.string.social_invites_empty)))
            else invites.map { invite ->
                SocialRow.Item(
                    invite.projectName,
                    getString(R.string.social_invite_from, invite.invitedBy.displayName, SocialRepository.timeAgo(now, invite.createdAt)),
                    primary = getString(R.string.social_accept), secondary = getString(R.string.social_decline),
                    onPrimary = {
                        repo.acceptInvite(invite.projectId)
                        Toast.makeText(this, getString(R.string.social_toast_joined, invite.projectName), Toast.LENGTH_SHORT).show()
                        render()
                    },
                    onSecondary = { repo.declineInvite(invite.projectId); render() })
            }
        adapter.submit(rows)
    }
}
