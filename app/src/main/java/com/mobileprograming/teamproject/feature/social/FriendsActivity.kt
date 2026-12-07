package com.mobileprograming.teamproject.feature.social

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.mobileprograming.teamproject.R

/** 친구 목록 + 받은/보낸 요청 + 이메일로 친구 추가 */
class FriendsActivity : AppCompatActivity() {
    private val repo get() = SocialRepository.shared
    private lateinit var adapter: SocialListAdapter
    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adapter = setUpSocialList(getString(R.string.social_friends_title), getString(R.string.social_friend_add)) { showAddDialog() }
        render()
    }

    private fun render() {
        val rows = mutableListOf<SocialRow>()

        rows += SocialRow.Section(getString(R.string.social_section_incoming))
        val incoming = repo.incomingRequests()
        if (incoming.isEmpty()) rows += SocialRow.Hint(getString(R.string.social_no_incoming))
        incoming.forEach { user ->
            rows += SocialRow.Item(user.displayName, user.email,
                primary = getString(R.string.social_accept), secondary = getString(R.string.social_decline),
                onPrimary = {
                    repo.acceptFriendRequest(user.id)
                    Toast.makeText(this, getString(R.string.social_toast_accepted, user.displayName), Toast.LENGTH_SHORT).show()
                    render()
                },
                onSecondary = { repo.declineFriendRequest(user.id); render() })
        }

        rows += SocialRow.Section(getString(R.string.social_section_outgoing))
        val outgoing = repo.outgoingRequests()
        if (outgoing.isEmpty()) rows += SocialRow.Hint(getString(R.string.social_no_outgoing))
        outgoing.forEach { user ->
            rows += SocialRow.Item(user.displayName, "${user.email} · ${getString(R.string.social_pending)}",
                primary = getString(R.string.social_cancel_request),
                onPrimary = { repo.cancelFriendRequest(user.id); render() })
        }

        rows += SocialRow.Section(getString(R.string.social_section_friends))
        val friends = repo.friends()
        if (friends.isEmpty()) rows += SocialRow.Hint(getString(R.string.social_no_friends))
        friends.forEach { user ->
            rows += SocialRow.Item(user.displayName, user.email,
                secondary = getString(R.string.social_remove),
                onSecondary = { confirmRemove(user) })
        }
        adapter.submit(rows)
    }

    private fun confirmRemove(user: SocialUser) {
        AlertDialog.Builder(this)
            .setTitle(R.string.social_remove_title)
            .setMessage(getString(R.string.social_remove_message, user.displayName))
            .setNegativeButton(R.string.pm_cancel, null)
            .setPositiveButton(R.string.social_remove) { _, _ -> repo.removeFriend(user.id); render() }
            .create().also { it.show(); it.tintButtons() }
    }

    private fun showAddDialog() {
        val form = layoutInflater.inflate(R.layout.social_dialog_add_friend, null)
        val input = form.findViewById<EditText>(R.id.social_email)
        val created = AlertDialog.Builder(this)
            .setTitle(R.string.social_friend_add_title)
            .setView(form)
            .setNegativeButton(R.string.pm_cancel, null)
            .setPositiveButton(R.string.social_friend_send, null)
            .create()
        dialog = created
        created.setOnDismissListener { dialog = null }
        created.show()
        created.tintButtons()
        // 오류일 때 창이 닫히지 않도록 버튼 동작을 직접 연결한다.
        created.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val email = input.text.toString().trim()
            when (repo.addFriendByEmail(email)) {
                AddFriendResult.REQUESTED -> done(getString(R.string.social_toast_requested, email), created)
                AddFriendResult.BECAME_FRIENDS -> done(getString(R.string.social_toast_became_friends), created)
                AddFriendResult.INVALID_EMAIL -> input.error = getString(R.string.social_err_invalid)
                AddFriendResult.SELF -> input.error = getString(R.string.social_err_self)
                AddFriendResult.NOT_FOUND -> input.error = getString(R.string.social_err_not_found)
                AddFriendResult.ALREADY_FRIEND -> input.error = getString(R.string.social_err_already_friend)
                AddFriendResult.ALREADY_REQUESTED -> input.error = getString(R.string.social_err_already_requested)
            }
        }
    }

    private fun done(message: String, created: AlertDialog) {
        created.dismiss()
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        render()
    }

    override fun onDestroy() {
        dialog?.dismiss()
        super.onDestroy()
    }
}
