package com.mobileprograming.teamproject.feature.social

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.mobileprograming.teamproject.R

/** 알림 목록. 새 알림은 "새 알림" 배지로 표시하고, 요청/초대 알림은 해당 화면으로 바로 갈 수 있다. */
class NotificationsActivity : AppCompatActivity() {
    private val repo get() = SocialRepository.shared
    private lateinit var adapter: SocialListAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adapter = setUpSocialList(getString(R.string.social_notifications_title), getString(R.string.social_read_all)) {
            repo.markAllNotificationsRead(); render()
        }
        render()
    }

    override fun onResume() {
        super.onResume()
        render() // 요청/초대 화면에서 돌아오면 읽음 상태가 바뀌어 있을 수 있다.
    }

    private fun render() {
        val now = System.currentTimeMillis()
        val items = repo.notifications()
        val rows: List<SocialRow> =
            if (items.isEmpty()) listOf(SocialRow.Hint(getString(R.string.social_notifications_empty)))
            else items.map { n ->
                val goLabel = when (n.kind) {
                    NotificationKind.FRIEND_REQUEST -> getString(R.string.social_go_friends)
                    NotificationKind.PROJECT_INVITE -> getString(R.string.social_go_invites)
                    NotificationKind.INFO -> null
                }
                SocialRow.Item(
                    n.message, SocialRepository.timeAgo(now, n.createdAt),
                    badge = if (n.read) null else getString(R.string.social_new),
                    primary = goLabel,
                    onPrimary = {
                        repo.markNotificationRead(n.id)
                        val target = if (n.kind == NotificationKind.FRIEND_REQUEST) FriendsActivity::class.java else InvitesActivity::class.java
                        startActivity(Intent(this, target))
                    },
                    onClick = { repo.markNotificationRead(n.id); render() })
            }
        adapter.submit(rows)
    }
}
