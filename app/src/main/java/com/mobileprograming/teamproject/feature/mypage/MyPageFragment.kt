package com.mobileprograming.teamproject.feature.mypage

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.mobileprograming.teamproject.R
import com.mobileprograming.teamproject.data.ApiException
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.User
import com.mobileprograming.teamproject.data.launchApi
import com.mobileprograming.teamproject.data.openLogin
import kotlinx.coroutines.launch

/** 내 정보와 로그아웃. 친구·초대 화면은 이후 이 탭에 붙인다. */
class MyPageFragment : Fragment(R.layout.fragment_my_page) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.findViewById<TextView>(R.id.myPageServer).text = getString(R.string.auth_server, Backend.baseUrl)
        Backend.session.user?.let(::show)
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
    }

    private fun show(user: User) {
        val root = view ?: return
        root.findViewById<TextView>(R.id.myPageName).text = user.displayName
        root.findViewById<TextView>(R.id.myPageEmail).text = user.email
    }
}
