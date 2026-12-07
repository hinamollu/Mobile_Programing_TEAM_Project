package com.mobileprograming.teamproject

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.ourroom.FurnitureFragment
import com.example.ourroom.RoomFragment
import com.example.ourroom.applyProjectButtonColor
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.launchApi
import com.mobileprograming.teamproject.data.openLogin
import com.mobileprograming.teamproject.databinding.ActivityMainBinding
import com.mobileprograming.teamproject.feature.mypage.MyPageFragment
import com.mobileprograming.teamproject.feature.placement.PlacementActivity
import com.mobileprograming.teamproject.feature.project.PmProjectNavigation
import com.mobileprograming.teamproject.feature.project.PmWorkspaceDestinations
import com.mobileprograming.teamproject.feature.project.PmWorkspaceFragment
import com.mobileprograming.teamproject.feature.project.PmWorkspaceTab
import com.mobileprograming.teamproject.feature.project.shareText

class MainActivity : AppCompatActivity(), PmWorkspaceDestinations, PmProjectNavigation {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Backend.session.isLoggedIn) {
            openLogin()
            finish()
            return
        }
        enableEdgeToEdge()
        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, PmWorkspaceFragment())
                .commit()
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        if (savedInstanceState == null) showFirstRunHint()
    }

    /** 로그아웃해도 다시 보이지 않도록 세션과 다른 파일에 기록한다. */
    private fun showFirstRunHint() {
        val prefs = getSharedPreferences(ONBOARDING_PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(FIRST_RUN_HINT_SHOWN, false)) return
        prefs.edit { putBoolean(FIRST_RUN_HINT_SHOWN, true) }
        AlertDialog.Builder(this)
            .setTitle(R.string.first_run_title)
            .setMessage(R.string.first_run_message)
            .setPositiveButton(R.string.first_run_start, null)
            .show()
            .applyProjectButtonColor()
    }

    override fun createPmTab(tab: PmWorkspaceTab) = when (tab) {
        PmWorkspaceTab.ROOM -> RoomFragment()
        PmWorkspaceTab.FURNITURE -> FurnitureFragment()
        PmWorkspaceTab.MY_PAGE -> MyPageFragment()
        PmWorkspaceTab.PROJECTS -> null
    }

    override fun onPmPlaceFurniture(projectId: String, planId: String) {
        startActivity(PlacementActivity.createIntent(this, projectId, planId))
    }

    /** 프로젝트 요약을 텍스트로 만들어 시스템 공유 시트로 보낸다. */
    override fun onPmShareProject(projectId: String) {
        launchApi {
            val snapshot = Backend.call { project(projectId) }
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, snapshot.project.name)
                .putExtra(Intent.EXTRA_TEXT, snapshot.shareText())
            startActivity(Intent.createChooser(send, getString(R.string.pm_share)))
        }
    }

    private companion object {
        const val ONBOARDING_PREFS = "onboarding"
        const val FIRST_RUN_HINT_SHOWN = "first_run_hint_shown"
    }
}
