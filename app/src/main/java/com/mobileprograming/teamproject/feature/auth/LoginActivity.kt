package com.mobileprograming.teamproject.feature.auth

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.ourroom.applyEditorInsets
import com.mobileprograming.teamproject.MainActivity
import com.mobileprograming.teamproject.R
import com.mobileprograming.teamproject.data.ApiException
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.LoginRequest
import com.mobileprograming.teamproject.data.SignupRequest
import com.mobileprograming.teamproject.data.userMessage
import kotlinx.coroutines.launch

/** 로그인 / 회원가입. 성공하면 토큰을 저장하고 메인 화면으로 간다. */
class LoginActivity : AppCompatActivity() {
    private var signupMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Backend.session.isLoggedIn) {
            openMain()
            return
        }
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        findViewById<View>(R.id.loginRoot).applyEditorInsets()

        val email = findViewById<EditText>(R.id.loginEmail)
        val password = findViewById<EditText>(R.id.loginPassword)
        val displayName = findViewById<EditText>(R.id.loginDisplayName)
        val submit = findViewById<Button>(R.id.loginSubmit)
        val toggle = findViewById<Button>(R.id.loginToggle)
        val subtitle = findViewById<TextView>(R.id.loginSubtitle)
        findViewById<TextView>(R.id.loginServer).text = getString(R.string.auth_server, Backend.baseUrl)

        fun applyMode() {
            displayName.visibility = if (signupMode) View.VISIBLE else View.GONE
            submit.setText(if (signupMode) R.string.auth_signup else R.string.auth_login)
            toggle.setText(if (signupMode) R.string.auth_to_login else R.string.auth_to_signup)
            subtitle.setText(if (signupMode) R.string.auth_signup_subtitle else R.string.auth_login_subtitle)
        }
        signupMode = savedInstanceState?.getBoolean(STATE_SIGNUP) ?: false
        applyMode()
        toggle.setOnClickListener { signupMode = !signupMode; applyMode() }

        submit.setOnClickListener {
            val emailText = email.text.toString().trim()
            val passwordText = password.text.toString()
            val nameText = displayName.text.toString().trim()
            when {
                !Patterns.EMAIL_ADDRESS.matcher(emailText).matches() -> {
                    email.error = getString(R.string.auth_email_error); return@setOnClickListener
                }
                signupMode && passwordText.length < 8 -> {
                    password.error = getString(R.string.auth_password_error); return@setOnClickListener
                }
                passwordText.isEmpty() -> {
                    password.error = getString(R.string.auth_password_required); return@setOnClickListener
                }
                signupMode && nameText.isEmpty() -> {
                    displayName.error = getString(R.string.auth_display_name_error); return@setOnClickListener
                }
            }

            submit.isEnabled = false
            toggle.isEnabled = false
            lifecycleScope.launch {
                try {
                    val auth = Backend.call {
                        if (signupMode) signup(SignupRequest(emailText, passwordText, nameText))
                        else login(LoginRequest(emailText, passwordText))
                    }
                    Backend.session.save(auth)
                    openMain()
                } catch (e: ApiException) {
                    val message = if (e.isUnauthorized) getString(R.string.auth_invalid) else e.userMessage()
                    Toast.makeText(this@LoginActivity, message, Toast.LENGTH_SHORT).show()
                } finally {
                    submit.isEnabled = true
                    toggle.isEnabled = true
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_SIGNUP, signupMode)
        super.onSaveInstanceState(outState)
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private companion object {
        const val STATE_SIGNUP = "signup_mode"
    }
}
