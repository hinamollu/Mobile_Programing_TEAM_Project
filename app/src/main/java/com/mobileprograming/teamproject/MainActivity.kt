package com.mobileprograming.teamproject

import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.ourroom.FurnitureFragment
import com.example.ourroom.RoomFragment
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.openLogin
import com.mobileprograming.teamproject.databinding.ActivityMainBinding
import com.mobileprograming.teamproject.feature.mypage.MyPageFragment
import com.mobileprograming.teamproject.feature.placement.PlacementActivity
import com.mobileprograming.teamproject.feature.project.PmFurnitureUiModel
import com.mobileprograming.teamproject.feature.project.PmProjectNavigation
import com.mobileprograming.teamproject.feature.project.PmWorkspaceDestinations
import com.mobileprograming.teamproject.feature.project.PmWorkspaceFragment
import com.mobileprograming.teamproject.feature.project.PmWorkspaceTab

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
    }

    override fun createPmTab(tab: PmWorkspaceTab) = when (tab) {
        PmWorkspaceTab.ROOM -> RoomFragment()
        PmWorkspaceTab.FURNITURE -> FurnitureFragment()
        PmWorkspaceTab.MY_PAGE -> MyPageFragment()
        PmWorkspaceTab.PROJECTS -> null
    }

    override fun onPmPlaceFurniture(
        projectId: String,
        planId: String,
        furniture: List<PmFurnitureUiModel>,
        baseRoomId: Int?,
    ) {
        startActivity(PlacementActivity.createIntent(this, projectId, planId, furniture.map { it.id }, baseRoomId))
    }

    override fun onPmShareProject(projectId: String) {
        Toast.makeText(this, R.string.pm_unavailable, Toast.LENGTH_SHORT).show()
    }
}
