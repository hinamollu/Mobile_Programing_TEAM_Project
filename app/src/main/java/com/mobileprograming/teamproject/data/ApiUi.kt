package com.mobileprograming.teamproject.data

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.mobileprograming.teamproject.feature.auth.LoginActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import kotlin.math.roundToInt

/** 사용자에게 보여줄 한국어 오류 문구. */
fun ApiException.userMessage(): String = when {
    code == Backend.NETWORK_ERROR -> "서버에 연결할 수 없습니다. 서버 실행 상태와 주소(${Backend.baseUrl})를 확인해 주세요."
    isUnauthorized -> "로그인이 만료되었습니다. 다시 로그인해 주세요."
    code == "validation_error" -> "입력값을 확인해 주세요."
    code == "forbidden" -> "권한이 없습니다. 프로젝트 소유자만 할 수 있는 작업입니다."
    code == "not_found" -> "대상을 찾을 수 없습니다. 이미 삭제되었을 수 있습니다."
    code == "conflict" && message == "Email already registered" -> "이미 가입된 이메일입니다."
    code == "conflict" -> "이미 존재하는 항목입니다."
    else -> "서버 오류가 발생했습니다. ($code)"
}

/** 로그인을 지우고 로그인 화면만 남긴다. */
fun Context.openLogin() {
    Backend.session.clear()
    startActivity(
        Intent(this, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    )
}

/** 401이면 로그인 화면으로, 그 외에는 Toast. */
fun Context.handleApiError(error: ApiException) {
    if (error.isUnauthorized) openLogin()
    Toast.makeText(applicationContext, error.userMessage(), Toast.LENGTH_SHORT).show()
}

/** 화면 수명 동안 서버 작업을 실행하고, 실패하면 [handleApiError]로 알린다. */
fun Fragment.launchApi(block: suspend CoroutineScope.() -> Unit): Job {
    val context = requireContext().applicationContext
    return viewLifecycleOwner.lifecycleScope.launch {
        try {
            block()
        } catch (e: ApiException) {
            context.handleApiError(e)
        }
    }
}

fun AppCompatActivity.launchApi(block: suspend CoroutineScope.() -> Unit): Job = lifecycleScope.launch {
    try {
        block()
    } catch (e: ApiException) {
        handleApiError(e)
    }
}

/** 공유 프로젝트의 revision을 확인하는 간격. */
const val REVISION_POLL_MS = 5_000L

/** 화면이 STARTED인 동안 [REVISION_POLL_MS]마다 [poll]을 실행한다. */
fun LifecycleOwner.pollWhileStarted(poll: suspend () -> Unit): Job = lifecycleScope.launch {
    repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (true) {
            delay(REVISION_POLL_MS)
            poll()
        }
    }
}

// ---- 단위 변환: 화면은 미터, 서버는 정수 mm ----

const val MAX_LENGTH_MM = 100_000

/** "3.5" → 3500. 0 이하, 100m 초과, 숫자가 아니면 null. */
fun parseMetersToMm(text: String): Int? {
    val meters = text.trim().toDoubleOrNull() ?: return null
    if (!meters.isFinite()) return null
    val mm = (meters * 1_000).roundToInt()
    return mm.takeIf { it in 1..MAX_LENGTH_MM }
}

/** 3500 → "3.5", 4000 → "4". */
fun formatMeters(mm: Int): String =
    BigDecimal(mm).movePointLeft(3).stripTrailingZeros().toPlainString()
