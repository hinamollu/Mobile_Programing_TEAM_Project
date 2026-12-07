package com.example.ourroom

import com.mobileprograming.teamproject.R
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.EditText
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.FurnitureRequest
import com.mobileprograming.teamproject.data.formatMeters
import com.mobileprograming.teamproject.data.launchApi
import com.mobileprograming.teamproject.data.parseMetersToMm
import com.mobileprograming.teamproject.feature.placement.FurnitureDoor
import com.mobileprograming.teamproject.feature.placement.FurnitureDoorPreferences
import com.mobileprograming.teamproject.feature.placement.toFurnitureDoor

/** 가구 추가/수정. 화면은 미터로 입력받고 서버에는 mm로 저장한다. */
class FurnitureEditActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_furniture_edit)
        findViewById<android.view.View>(R.id.furnitureEditForm).applyEditorInsets()
        val furnitureId = intent.getStringExtra(EXTRA_FURNITURE_ID)

        val etFurnitureName = findViewById<EditText>(R.id.etFurnitureName)
        val etFurnitureWidth = findViewById<EditText>(R.id.etFurnitureWidth)
        val etFurnitureHeight = findViewById<EditText>(R.id.etFurnitureHeight)
        val btnSaveFurniture = findViewById<Button>(R.id.btnSaveFurniture)
        val verticalHeight = findViewById<EditText>(R.id.etFurnitureVerticalHeight)
        val type = findViewById<EditText>(R.id.etFurnitureType)
        val doorTypes = FurnitureDoor.entries
        val doorType = findViewById<Spinner>(R.id.furnitureDoorType)
        val doors = FurnitureDoorPreferences(this)
        doorType.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item,
            listOf("없음", "단방향 (좌)", "단방향 (우)", "양방향"),
        ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        if (savedInstanceState == null) doorType.setSelection(doors.get(furnitureId).ordinal)
        val nameError = findViewById<TextView>(R.id.furnitureNameError).apply { hideOnEdit(etFurnitureName) }
        val sizeError = findViewById<TextView>(R.id.furnitureSizeError)
            .apply { hideOnEdit(etFurnitureWidth, etFurnitureHeight, verticalHeight) }
        bindEditorToolbar(if (furnitureId == null) R.string.furniture_add_title else R.string.furniture_edit_title)
        btnSaveFurniture.setText(if (furnitureId == null) R.string.furniture_form_create else R.string.form_save)
        findViewById<ChipGroup>(R.id.furnitureTypeChips).children.forEach { chip ->
            chip.setOnClickListener { type.setText((chip as Chip).text) }
        }

        if (furnitureId != null && savedInstanceState == null) {
            btnSaveFurniture.isEnabled = false
            launchApi {
                // 단건 조회 API가 없으므로 목록에서 찾는다.
                val current = Backend.call { furniture() }.find { it.id == furnitureId }
                if (current == null) {
                    finish()
                    return@launchApi
                }
                etFurnitureName.setText(current.name)
                etFurnitureWidth.setText(formatMeters(current.width))
                etFurnitureHeight.setText(formatMeters(current.length))
                verticalHeight.setText(formatMeters(current.height))
                type.setText(current.type.takeUnless { it == DEFAULT_TYPE })
                current.door?.let { doorType.setSelection(it.toFurnitureDoor().ordinal) }
                btnSaveFurniture.isEnabled = true
            }
        }

        // 저장하기 버튼 클릭 시
        btnSaveFurniture.setOnClickListener {
            val name = etFurnitureName.text.toString().trim()
            val width = parseMetersToMm(etFurnitureWidth.text.toString())
            val depth = parseMetersToMm(etFurnitureHeight.text.toString())
            val height = parseMetersToMm(verticalHeight.text.toString())
            val typeText = type.text.toString().trim().ifEmpty { DEFAULT_TYPE }
            when {
                name.isEmpty() -> etFurnitureName.showFieldError(nameError, "가구 이름을 입력해 주세요.")
                width == null -> etFurnitureWidth.showFieldError(sizeError, "0보다 크고 100m 이하인 가로 크기를 입력해 주세요.")
                depth == null -> etFurnitureHeight.showFieldError(sizeError, "0보다 크고 100m 이하인 세로 크기를 입력해 주세요.")
                height == null -> verticalHeight.showFieldError(sizeError, "0보다 크고 100m 이하인 높이를 입력해 주세요.")
                else -> {
                    btnSaveFurniture.isEnabled = false
                    val door = doorTypes[doorType.selectedItemPosition]
                    val body = FurnitureRequest(name.take(100), typeText, width, depth, height, door.name.lowercase())
                    launchApi {
                        try {
                            Backend.call {
                                if (furnitureId == null) createFurniture(body) else updateFurniture(furnitureId, body)
                            }
                            furnitureId?.let(doors::clear)
                            finish()
                        } finally {
                            btnSaveFurniture.isEnabled = true
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_FURNITURE_ID = "furniture_id"
        const val DEFAULT_TYPE = "기타"
    }
}
