package com.mobileprograming.teamproject.feature.placement

import android.content.Context
import android.text.InputType
import android.view.Menu
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

/** 종류마다 "<종류> 추가" 항목을 넣는다. [onPick]은 기본 벽 가운데에 놓인 새 요소를 받는다. */
internal fun Menu.addNewFixtureItems(room: SizeMm, onPick: (RoomFixture) -> Unit) {
    for (type in FixtureType.entries) {
        add("${type.label} 추가").setOnMenuItemClickListener {
            onPick(RoomFixture.centeredOnWall(type, room))
            true
        }
    }
}

internal fun Context.showRoomFixtureEditor(
    fixture: RoomFixture,
    room: SizeMm,
    existing: Boolean,
    onSave: (RoomFixture) -> Unit,
    onDelete: () -> Unit,
) {
    val inset = (24 * resources.displayMetrics.density).toInt()
    val form = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(inset, 0, inset, 0)
    }

    fun label(text: String) {
        form.addView(TextView(this).apply { this.text = text })
    }

    fun choice(title: String, labels: List<String>, selected: Int): Spinner {
        label(title)
        return Spinner(this).apply {
            adapter = ArrayAdapter(this@showRoomFixtureEditor, android.R.layout.simple_spinner_dropdown_item, labels)
            setSelection(selected)
            form.addView(this)
        }
    }

    fun number(title: String, value: Int): EditText {
        label("$title (mm)")
        return EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setText(value.toString())
            form.addView(this)
        }
    }

    fun EditText.readSize(minimum: Int): Int? {
        val value = text.toString().toIntOrNull()
        if (value == null || value < minimum) {
            error = "${minimum}mm 이상을 입력해 주세요."
            return null
        }
        return value
    }

    val wall = choice("설치할 벽", RoomWall.entries.map { it.label }, fixture.wall.ordinal)
    val offset = number("벽 시작점에서 거리", fixture.offset)
    val width = number("너비", fixture.width)
    val height = if (fixture.type == FixtureType.WINDOW) number("창문 높이", fixture.height) else null
    val elevation = when (fixture.type) {
        FixtureType.DOOR -> null
        FixtureType.WINDOW -> number("바닥에서 창틀 아래까지 높이", fixture.elevation)
        FixtureType.OUTLET -> number("콘센트 설치 높이", fixture.elevation)
    }
    val hinge = if (fixture.type == FixtureType.DOOR) {
        choice("경첩 위치", listOf("벽 시작점 쪽", "벽 끝점 쪽"), if (fixture.hingeAtEnd) 1 else 0)
    } else null
    val direction = if (fixture.type == FixtureType.DOOR) {
        choice("열리는 방향", listOf("방 안쪽", "방 바깥쪽"), if (fixture.opensInward) 0 else 1)
    } else null

    val builder = AlertDialog.Builder(this)
        .setTitle("${fixture.type.label} ${if (existing) "수정" else "추가"}")
        .setView(ScrollView(this).apply { addView(form) })
        .setNegativeButton("취소", null)
        .setPositiveButton("저장", null)
    if (existing) builder.setNeutralButton("삭제") { _, _ ->
        AlertDialog.Builder(this)
            .setMessage("${fixture.type.label}을(를) 삭제할까요?")
            .setNegativeButton("취소", null)
            .setPositiveButton("삭제") { _, _ -> onDelete() }
            .show()
    }
    val dialog = builder.show()
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val selectedWall = RoomWall.entries[wall.selectedItemPosition]
        val selectedWidth = width.readSize(1) ?: return@setOnClickListener
        val selectedOffset = offset.readSize(0) ?: return@setOnClickListener
        val selectedHeight = if (height != null) height.readSize(1) ?: return@setOnClickListener else fixture.height
        val selectedElevation = if (elevation != null) {
            elevation.readSize(0) ?: return@setOnClickListener
        } else fixture.elevation
        if (selectedWidth > selectedWall.length(room)) {
            width.error = "벽 길이 이내로 입력해 주세요."
            return@setOnClickListener
        }
        if (selectedOffset > selectedWall.length(room) - selectedWidth) {
            offset.error = "요소 전체가 벽에 들어오도록 조정해 주세요."
            return@setOnClickListener
        }
        onSave(
            fixture.copy(
                wall = selectedWall, offset = selectedOffset, width = selectedWidth,
                height = selectedHeight, elevation = selectedElevation,
                hingeAtEnd = hinge?.selectedItemPosition == 1,
                opensInward = direction?.selectedItemPosition != 1,
            ),
        )
        dialog.dismiss()
    }
}
