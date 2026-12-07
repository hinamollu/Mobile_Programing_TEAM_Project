package com.example.ourroom

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.mobileprograming.teamproject.R
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.RoomRequest
import com.mobileprograming.teamproject.data.formatMeters
import com.mobileprograming.teamproject.data.launchApi
import com.mobileprograming.teamproject.data.parseMetersToMm

/** 방 추가/수정. 화면은 미터로 입력받고 서버에는 mm로 저장한다. */
class RoomEditActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_room_edit)
        findViewById<android.view.View>(R.id.roomEditForm).applyEditorInsets()

        val roomId = intent.getStringExtra(EXTRA_ROOM_ID)
        val name = findViewById<EditText>(R.id.etRoomName)
        val width = findViewById<EditText>(R.id.etWidth)
        val length = findViewById<EditText>(R.id.etHeight)
        val save = findViewById<Button>(R.id.btnSave)
        val nameError = findViewById<TextView>(R.id.roomNameError).apply { hideOnEdit(name) }
        val sizeError = findViewById<TextView>(R.id.roomSizeError).apply { hideOnEdit(width, length) }
        bindEditorToolbar(if (roomId == null) R.string.room_add_title else R.string.room_edit_title)
        save.setText(if (roomId == null) R.string.room_form_create else R.string.form_save)

        if (roomId != null && savedInstanceState == null) {
            save.isEnabled = false
            launchApi {
                val room = Backend.call { room(roomId) }
                name.setText(room.name)
                width.setText(formatMeters(room.width))
                length.setText(formatMeters(room.length))
                save.isEnabled = true
            }
        }

        save.setOnClickListener {
            val roomName = name.text.toString().trim()
            val widthMm = parseMetersToMm(width.text.toString())
            val lengthMm = parseMetersToMm(length.text.toString())
            when {
                roomName.isEmpty() -> name.showFieldError(nameError, "방 이름을 입력해 주세요.")
                widthMm == null -> width.showFieldError(sizeError, "0보다 크고 100m 이하인 가로 길이를 입력해 주세요.")
                lengthMm == null -> length.showFieldError(sizeError, "0보다 크고 100m 이하인 세로 길이를 입력해 주세요.")
                else -> {
                    save.isEnabled = false
                    val body = RoomRequest(roomName.take(100), widthMm, lengthMm)
                    launchApi {
                        try {
                            Backend.call { if (roomId == null) createRoom(body) else updateRoom(roomId, body) }
                            finish()
                        } finally {
                            save.isEnabled = true
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_ROOM_ID = "room_id"
    }
}
