package com.mobileprograming.teamproject.feature.placement

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import com.example.ourroom.FurnitureCatalog
import com.example.ourroom.RoomCatalog
import com.example.ourroom.applyEditorInsets
import com.mobileprograming.teamproject.R
import java.util.UUID
import kotlin.math.roundToLong

/**
 * 2D 격자 배치 화면. 프로젝트 화면의 "배치하기"에서 열린다 (MainActivity.onPmPlaceFurniture).
 * 기존 방·가구 목록은 미터, 배치 화면의 치수는 밀리미터를 사용한다.
 */
class PlacementActivity : AppCompatActivity() {

    private lateinit var planKey: String
    private lateinit var placementView: PlacementView
    private lateinit var warningBanner: TextView
    private lateinit var warningRegion: ScrollView
    private lateinit var infoTitle: TextView
    private lateinit var infoDetail: TextView
    private lateinit var rotateButton: Button
    private lateinit var environmentModeButton: Button
    private lateinit var environmentMenu: ImageButton
    private lateinit var roomKey: String
    private lateinit var roomSize: SizeMm
    private var fixtures = emptyList<RoomFixture>()
    private var editingEnvironment = false
    private var selectedFixtureId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_placement)
        findViewById<View>(R.id.placementRoot).applyEditorInsets()

        val projectId = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()
        val planId = intent.getStringExtra(EXTRA_PLAN_ID).orEmpty()
        planKey = "$projectId/$planId"
        val furnitureIds = intent.getStringArrayListExtra(EXTRA_FURNITURE_IDS).orEmpty()

        // 방: 프로젝트의 기본 방 id가 넘어오면 그 방, 아니면 첫 번째 방, 방이 하나도 없으면 4000mm x 3000mm 임시 방
        val room = RoomCatalog.find(intent.getIntExtra(EXTRA_ROOM_ID, NO_ROOM))
            ?: RoomCatalog.snapshot().firstOrNull()
        val roomName = room?.name ?: "임시 방"
        val roomWidthMm = (room?.width?.toDouble() ?: 4.0) * 1_000
        val roomDepthMm = (room?.height?.toDouble() ?: 3.0) * 1_000
        val gridRoom = GridRoom(GridUnits.roomCells(roomWidthMm), GridUnits.roomCells(roomDepthMm))
        roomSize = SizeMm(GridUnits.cellsToMm(gridRoom.cols), GridUnits.cellsToMm(gridRoom.rows))
        roomKey = room?.let { "room/${it.id}" } ?: "project/$projectId"
        fixtures = RoomEnvironmentStore.load(roomKey).map { it.fittedTo(roomSize) }
        editingEnvironment = savedInstanceState?.getBoolean("environmentMode") ?: false
        selectedFixtureId = savedInstanceState?.getString("selectedFixture")

        findViewById<ImageButton>(R.id.placementBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.placementTitle).text = "$roomName 배치"
        findViewById<TextView>(R.id.placementSubtitle).text =
            "${roomWidthMm.roundToLong()}mm × ${roomDepthMm.roundToLong()}mm · 1칸 = ${GridUnits.CELL_MM}mm"
        warningBanner = findViewById(R.id.placementWarning)
        warningRegion = findViewById(R.id.placementWarningRegion)
        infoTitle = findViewById(R.id.placementInfoTitle)
        infoDetail = findViewById(R.id.placementInfoDetail)
        rotateButton = findViewById(R.id.placementRotate)
        environmentModeButton = findViewById(R.id.placementEnvironmentMode)
        environmentMenu = findViewById(R.id.placementEnvironmentMenu)
        placementView = findViewById(R.id.placementView)

        val items = furnitureIds.distinct().mapNotNull { FurnitureCatalog.find(it) }.map { f ->
            val widthMm = f.width * 1_000
            val depthMm = f.depth * 1_000
            PlacedItem(
                id = f.id,
                name = f.name,
                baseCols = GridUnits.furnitureCells(widthMm),
                baseRows = GridUnits.furnitureCells(depthMm),
                baseWidthMm = widthMm,
                baseDepthMm = depthMm,
                heightMm = f.height?.times(1_000),
            )
        }
        PlacementArranger.arrange(gridRoom, items, PlacementStore.load(planKey))

        rotateButton.setOnClickListener {
            if (editingEnvironment) {
                val fixture = fixtures.find { it.id == selectedFixtureId }
                if (fixture != null) editFixture(fixture) else showEnvironmentMenu(rotateButton)
            } else placementView.rotateSelected()
        }
        environmentModeButton.setOnClickListener {
            editingEnvironment = !editingEnvironment
            updateEnvironment()
        }
        environmentMenu.setOnClickListener { showEnvironmentMenu(environmentMenu) }
        placementView.onFixtureSelected = {
            selectedFixtureId = it
            updateEnvironment()
        }
        placementView.onFixtureMoved = { moved ->
            val current = fixtures.find { it.id == moved.id }
            if (moved != current) saveFixture(moved)
        }
        placementView.setRoom(gridRoom)
        updateEnvironment()
        placementView.onStateChanged = {
            val current = placementView.itemsSnapshot()
            PlacementStore.save(planKey, current)
            render()
        }
        placementView.setItems(items)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("environmentMode", editingEnvironment)
        outState.putString("selectedFixture", selectedFixtureId)
        super.onSaveInstanceState(outState)
    }

    private fun updateEnvironment() {
        placementView.setEnvironment(fixtures, editingEnvironment, selectedFixtureId.takeIf { editingEnvironment })
        render()
    }

    private fun saveFixture(fixture: RoomFixture) {
        fixtures = if (fixtures.any { it.id == fixture.id }) {
            fixtures.map { if (it.id == fixture.id) fixture else it }
        } else fixtures + fixture
        selectedFixtureId = fixture.id
        RoomEnvironmentStore.save(roomKey, fixtures)
        updateEnvironment()
    }

    private fun showEnvironmentMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        for (type in FixtureType.entries) {
            menu.menu.add("${type.label} 추가").setOnMenuItemClickListener {
                val wall = if (type == FixtureType.DOOR) RoomWall.BOTTOM else RoomWall.TOP
                val fixture = RoomFixture(
                    UUID.randomUUID().toString(), type, wall,
                    (wall.length(roomSize) - type.defaultWidth) / 2, type.defaultWidth,
                    elevation = if (type == FixtureType.OUTLET) 300 else 900,
                ).fittedTo(roomSize)
                editFixture(fixture)
                true
            }
        }
        for ((index, fixture) in fixtures.withIndex()) {
            menu.menu.add("${fixture.type.label} ${index + 1} · ${fixture.wall.label} 수정")
                .setOnMenuItemClickListener {
                    editFixture(fixture)
                    true
                }
        }
        menu.show()
    }

    private fun editFixture(fixture: RoomFixture) {
        val existing = fixtures.any { it.id == fixture.id }
        showRoomFixtureEditor(
            fixture, roomSize, existing,
            onSave = {
                editingEnvironment = true
                saveFixture(it)
            },
            onDelete = {
                fixtures = fixtures.filterNot { it.id == fixture.id }
                selectedFixtureId = null
                RoomEnvironmentStore.save(roomKey, fixtures)
                updateEnvironment()
            },
        )
    }

    private fun render() {
        val report = placementView.report
        if (report.isClear) {
            warningRegion.visibility = View.INVISIBLE
            warningRegion.scrollTo(0, 0)
        } else {
            val warning = warningText(report)
            if (warningBanner.text.toString() != warning.toString()) {
                warningBanner.text = warning
                warningRegion.scrollTo(0, 0)
            }
            warningRegion.visibility = View.VISIBLE
        }

        environmentModeButton.text = if (editingEnvironment) "환경 설정 완료" else "⚙ 방 환경 설정"
        if (editingEnvironment) {
            val fixture = fixtures.find { it.id == selectedFixtureId }
            rotateButton.isEnabled = true
            rotateButton.alpha = 1f
            rotateButton.text = if (fixture == null) "요소 추가" else "수정"
            infoTitle.text = fixture?.type?.label ?: "방 환경 설정"
            infoDetail.text = if (fixture == null) {
                "벽의 요소를 누르거나 끌어서 위치를 조정하세요."
            } else {
                "${fixture.wall.label} 벽 · 너비 ${fixture.width}mm\n끌어서 위치를 조정할 수 있어요."
            }
            return
        }
        val item = placementView.selected
        rotateButton.text = "90° 회전"
        rotateButton.isEnabled = item != null
        rotateButton.alpha = if (item != null) 1f else 0.4f
        if (item == null) {
            val hasItems = placementView.itemsSnapshot().isNotEmpty()
            infoTitle.text = if (hasItems) "가구를 눌러 선택하세요" else "배치할 가구가 없습니다"
            infoDetail.text = if (hasItems) {
                "끌어서 옮기고, 회전 버튼으로 90°씩 돌릴 수 있어요."
            } else {
                "프로젝트 화면의 배치안에서 가구를 먼저 선택해 주세요."
            }
        } else {
            infoTitle.text = item.name
            infoDetail.text = "크기 가로 ${item.widthMm.roundToLong()}mm × 세로 ${item.depthMm.roundToLong()}mm (${item.cols}×${item.rows}칸)\n" +
                "위치 ${GridUnits.cellsToMm(item.col)}mm, ${GridUnits.cellsToMm(item.row)}mm · 회전 ${item.rotation}°"
        }
    }

    private fun warningText(report: CollisionReport): CharSequence {
        val names = placementView.itemsSnapshot().associate { it.id to it.name }
        fun label(ids: Collection<String>): String {
            val list = ids.map { names[it] ?: it }
            return if (list.size <= 3) list.joinToString(", ")
            else list.take(3).joinToString(", ") + " 외 ${list.size - 3}개"
        }
        val lines = SpannableStringBuilder()
        fun warning(text: String, color: String) {
            if (lines.isNotEmpty()) lines.append('\n')
            val start = lines.length
            lines.append(text)
            lines.setSpan(ForegroundColorSpan(Color.parseColor(color)), start, lines.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (report.overlaps.isNotEmpty()) {
            warning("⚠ 가구가 겹칩니다: " + label(report.overlaps.flatMap { listOf(it.first, it.second) }.distinct()), "#7A4B00")
        }
        if (report.outOfBounds.isNotEmpty()) {
            warning("⚠ 방 밖으로 나갔습니다: " + label(report.outOfBounds), "#7A4B00")
        }
        if (report.doorOverlaps.isNotEmpty()) {
            warning("⚠ 문 개폐 범위를 가립니다: " + label(report.doorOverlaps), "#A51E24")
        }
        if (report.windowOverlaps.isNotEmpty()) {
            warning("⚠ 창문을 가립니다: " + label(report.windowOverlaps), "#7A4B00")
        }
        if (report.outletObstructions.isNotEmpty()) {
            warning("⚠ 콘센트를 이용 가능한 배치인지 확인해 주세요: " + label(report.outletObstructions), "#7A4B00")
        }
        return lines
    }

    companion object {
        const val NO_ROOM = -1
        private const val EXTRA_PROJECT_ID = "project_id"
        private const val EXTRA_PLAN_ID = "plan_id"
        private const val EXTRA_FURNITURE_IDS = "furniture_ids"
        private const val EXTRA_ROOM_ID = "room_id"

        fun createIntent(
            context: Context,
            projectId: String,
            planId: String,
            furnitureIds: List<String>,
            roomId: Int?
        ): Intent = Intent(context, PlacementActivity::class.java)
            .putExtra(EXTRA_PROJECT_ID, projectId)
            .putExtra(EXTRA_PLAN_ID, planId)
            .putStringArrayListExtra(EXTRA_FURNITURE_IDS, ArrayList(furnitureIds))
            .putExtra(EXTRA_ROOM_ID, roomId ?: NO_ROOM)
    }
}
