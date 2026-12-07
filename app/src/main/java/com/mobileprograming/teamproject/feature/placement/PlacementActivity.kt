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
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.example.ourroom.applyEditorInsets
import com.example.ourroom.applyProjectButtonColor
import com.mobileprograming.teamproject.R
import com.mobileprograming.teamproject.data.ApiException
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.Furniture
import com.mobileprograming.teamproject.data.Layout
import com.mobileprograming.teamproject.data.Room
import com.mobileprograming.teamproject.data.handleApiError
import com.mobileprograming.teamproject.data.launchApi
import com.mobileprograming.teamproject.data.pollWhileStarted
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToLong

/** 저장 요청과 다시 불러오기를 한 줄로 세운다 (화면 회전 중에도 순서 보장). */
private val syncLock = Mutex()

/**
 * 2D 격자 배치 화면. 프로젝트 화면의 "배치하기"에서 열린다 (MainActivity.onPmPlaceFurniture).
 * 서버의 프로젝트 스냅샷(방 + 배치안)을 불러오고, 가구 이동·회전과 방 환경(문·창문·콘센트) 변경은
 * 조작이 멈춘 뒤 바뀐 것만 서버에 저장한다.
 */
class PlacementActivity : AppCompatActivity() {

    private lateinit var projectId: String
    private lateinit var layoutId: String
    private lateinit var placementView: PlacementView
    private lateinit var warningBanner: TextView
    private lateinit var warningRegion: ScrollView
    private lateinit var infoTitle: TextView
    private lateinit var infoDetail: TextView
    private lateinit var rotateButton: Button
    private lateinit var environmentModeButton: Button
    private lateinit var environmentMenu: ImageButton
    private lateinit var addFurnitureButton: View
    private var roomId: String? = null
    private var gridRoom = gridRoomOf(null)
    private var roomSize = gridRoom.sizeMm()
    private var fixtures = emptyList<RoomFixture>()
    private var editingEnvironment = false
    private var selectedFixtureId: String? = null

    /** 서버에 저장된 것으로 간주하는 상태. 현재 상태와 비교해 바뀐 것만 보낸다. */
    private var loaded = false
    private var syncedPoses = mutableMapOf<String, Pose>()
    private var syncedFixtures = mutableMapOf<String, RoomFixture>()
    private var syncJob: Job? = null
    private var revision = -1
    private var placedFurnitureIds = emptySet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_placement)
        findViewById<View>(R.id.placementRoot).applyEditorInsets()

        projectId = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()
        layoutId = intent.getStringExtra(EXTRA_LAYOUT_ID).orEmpty()
        editingEnvironment = savedInstanceState?.getBoolean("environmentMode") ?: false
        selectedFixtureId = savedInstanceState?.getString("selectedFixture")

        findViewById<ImageButton>(R.id.placementBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.placementTitle).text = "불러오는 중…"
        warningBanner = findViewById(R.id.placementWarning)
        warningRegion = findViewById(R.id.placementWarningRegion)
        infoTitle = findViewById(R.id.placementInfoTitle)
        infoDetail = findViewById(R.id.placementInfoDetail)
        rotateButton = findViewById(R.id.placementRotate)
        environmentModeButton = findViewById(R.id.placementEnvironmentMode)
        environmentMenu = findViewById(R.id.placementEnvironmentMenu)
        placementView = findViewById(R.id.placementView)

        rotateButton.setOnClickListener {
            if (!loaded) return@setOnClickListener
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
        addFurnitureButton = findViewById(R.id.placementAddFurniture)
        addFurnitureButton.setOnClickListener { if (loaded) pickFurniture() }
        placementView.onFixtureSelected = {
            selectedFixtureId = it
            updateEnvironment()
        }
        placementView.onFixtureMoved = { moved ->
            val current = fixtures.find { it.id == moved.id }
            if (moved != current) saveFixture(moved)
        }
        placementView.onStateChanged = {
            render()
            scheduleSync()
        }
        environmentModeButton.isEnabled = false
        environmentMenu.isEnabled = false
        render()
        launchApi { load(initial = true) }
        pollWhileStarted { pollRevision() }
    }

    private suspend fun load(initial: Boolean) {
        // 기다리던 저장이 끝난 뒤에 불러오므로 내 변경이 먼저 서버에 반영된다.
        val snapshot = syncLock.withLock { Backend.call { project(projectId) } }
        val layout = snapshot.layouts.find { it.id == layoutId }
        if (layout == null) {
            Toast.makeText(this, "배치안을 찾을 수 없습니다.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (!initial && hasLocalChanges()) return
        revision = snapshot.project.revision
        show(snapshot.room, layout)
    }

    /** 다른 멤버가 프로젝트를 바꿨으면 다시 불러온다. 내가 조작 중이면 다음 확인으로 미룬다. */
    private suspend fun pollRevision() {
        if (!loaded || hasLocalChanges()) return
        try {
            val latest = Backend.call { projectRevision(projectId) }.revision
            if (latest > revision) load(initial = false)
        } catch (_: ApiException) {
            // 백그라운드 확인이므로 오류는 알리지 않고 다음 주기에 다시 시도한다.
        }
    }

    /** 내 저장이 바로 다음 revision이면 따라가서, 내 변경 때문에 다시 불러오지 않게 한다. */
    private fun noteOwnRevision(saved: Int?) {
        if (saved == revision + 1) revision = saved
    }

    private fun hasLocalChanges(): Boolean =
        syncJob?.isActive == true || placementView.isDragging ||
            placementView.itemsSnapshot().any { syncedPoses[it.id] != it.pose() } ||
            fixtures.associateBy { it.id } != syncedFixtures

    private fun show(room: Room?, layout: Layout) {
        roomId = room?.id
        gridRoom = gridRoomOf(room)
        roomSize = gridRoom.sizeMm()
        val roomName = room?.name ?: "임시 방"
        val widthMm = room?.width ?: FALLBACK_ROOM_WIDTH_MM
        val lengthMm = room?.length ?: FALLBACK_ROOM_LENGTH_MM
        findViewById<TextView>(R.id.placementTitle).text = "$roomName · ${layout.name}"
        findViewById<TextView>(R.id.placementSubtitle).text =
            "${widthMm}mm × ${lengthMm}mm · 1칸 = ${GridUnits.CELL_MM}mm"

        fixtures = room?.openings.orEmpty().mapNotNull { it.toFixture()?.fittedTo(roomSize) }
        if (fixtures.none { it.id == selectedFixtureId }) selectedFixtureId = null
        syncedFixtures = fixtures.associateBy { it.id }.toMutableMap()
        // 방이 없으면 문·창문을 저장할 곳이 없으므로 환경 설정을 막는다.
        environmentModeButton.isEnabled = roomId != null
        environmentMenu.isEnabled = roomId != null
        if (roomId == null) editingEnvironment = false

        placedFurnitureIds = layout.placements.mapNotNull { it.furnitureId }.toSet()
        loaded = false
        placementView.setRoom(gridRoom)
        val doors = FurnitureDoorPreferences(this)
        placementView.setItems(layout.placements.map { it.toPlacedItem(doors.get(it.furnitureId)) })
        // 방 밖 좌표는 setItems가 안쪽으로 밀어 넣으므로, 그 결과를 기준으로 삼아 열기만 해도 저장되지 않게 한다.
        syncedPoses = placementView.itemsSnapshot().associate { it.id to it.pose() }.toMutableMap()
        loaded = true
        updateEnvironment()
    }

    override fun onStop() {
        super.onStop()
        // 화면을 떠나면 기다리지 않고 바로 저장한다. 요청은 앱 스코프에서 끝까지 진행된다.
        syncJob?.cancel()
        flush()
    }

    private fun scheduleSync() {
        if (!loaded) return
        syncJob?.cancel()
        syncJob = lifecycleScope.launch {
            delay(SYNC_DELAY_MS)
            flush()
        }
    }

    /** 마지막 저장 이후 바뀐 가구 자세와 방 환경을 서버에 보낸다. */
    private fun flush() {
        if (!loaded) return
        val poses = placementView.itemsSnapshot().associate { it.id to it.pose() }
        val moved = poses.filter { (id, pose) -> syncedPoses[id] != pose }
        val current = fixtures.associateBy { it.id }
        val created = current.values.filter { it.id !in syncedFixtures }
        val updated = current.values.filter { it.id in syncedFixtures && syncedFixtures[it.id] != it }
        val deleted = syncedFixtures.filterKeys { it !in current }
        val room = roomId
        if (moved.isEmpty() && created.isEmpty() && updated.isEmpty() && deleted.isEmpty()) return

        // 먼저 저장된 것으로 표시하고, 실패한 것만 되돌려 다음 저장 때 다시 보낸다.
        val previousPoses = moved.keys.associateWith { syncedPoses[it] }
        val previousFixtures = (updated.map { it.id } + deleted.keys).associateWith { syncedFixtures[it] }
        syncedPoses.putAll(moved)
        current.values.forEach { syncedFixtures[it.id] = it }
        deleted.keys.forEach { syncedFixtures.remove(it) }

        val app = applicationContext
        Backend.appScope.launch {
            syncLock.withLock {
                var failure: ApiException? = null
                suspend fun attempt(onFailure: () -> Unit, block: suspend () -> Unit) {
                    try {
                        block()
                    } catch (e: ApiException) {
                        // 이미 삭제된 대상(404)은 다시 보내도 소용없으므로 되돌리지 않는다.
                        if (e.status != 404) onFailure()
                        if (failure == null && e.status != 404) failure = e
                    }
                }
                for ((id, pose) in moved) {
                    attempt({ previousPoses[id]?.let { syncedPoses[id] = it } ?: syncedPoses.remove(id) }) {
                        noteOwnRevision(Backend.call { movePlacement(id, pose.toPatch()) }.revision)
                    }
                }
                if (room != null) {
                    for (fixture in created) {
                        attempt({ syncedFixtures.remove(fixture.id) }) {
                            noteOwnRevision(Backend.call { createOpening(room, fixture.toOpeningRequest(includeId = true)) }.revision)
                        }
                    }
                }
                for (fixture in updated) {
                    attempt({ previousFixtures[fixture.id]?.let { syncedFixtures[fixture.id] = it } }) {
                        noteOwnRevision(Backend.call { updateOpening(fixture.id, fixture.toOpeningRequest(includeId = false)) }.revision)
                    }
                }
                for (id in deleted.keys) {
                    attempt({ previousFixtures[id]?.let { syncedFixtures[id] = it } }) {
                        Backend.call { deleteOpening(id) }
                    }
                }
                failure?.let { app.handleApiError(it) }
            }
        }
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
        updateEnvironment()
        scheduleSync()
    }

    /** 내 가구 중 이 배치안에 아직 없는 것을 골라 빈자리에 놓는다. */
    private fun pickFurniture() {
        launchApi {
            val available = Backend.call { furniture() }.filterNot { it.id in placedFurnitureIds }
            if (available.isEmpty()) {
                Toast.makeText(this@PlacementActivity, R.string.pm_catalog_empty, Toast.LENGTH_SHORT).show()
                return@launchApi
            }
            val checked = BooleanArray(available.size)
            AlertDialog.Builder(this@PlacementActivity)
                .setTitle(R.string.pm_catalog)
                .setMultiChoiceItems(available.map { "${it.name} · ${it.type}" }.toTypedArray(), checked) { _, index, value ->
                    checked[index] = value
                }
                .setNegativeButton(R.string.pm_cancel, null)
                .setPositiveButton(R.string.pm_save) { _, _ ->
                    val selected = available.filterIndexed { index, _ -> checked[index] }
                    if (selected.isNotEmpty()) addFurniture(selected)
                }
                .show()
                .applyProjectButtonColor()
        }
    }

    private fun addFurniture(items: List<Furniture>) {
        // 옮기던 위치를 먼저 저장해야 빈자리 계산과 다시 불러온 화면이 그 위치를 반영한다.
        syncJob?.cancel()
        flush()
        launchApi {
            try {
                syncLock.withLock {
                    val snapshot = Backend.call { project(projectId) }
                    val layout = snapshot.layouts.find { it.id == layoutId }
                    if (layout != null) placeNewFurniture(snapshot.room, layout, items)
                }
            } finally {
                load(initial = true)
            }
        }
    }

    private fun showEnvironmentMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        menu.menu.addNewFixtureItems(roomSize, ::editFixture)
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
                updateEnvironment()
                scheduleSync()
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
        addFurnitureButton.isVisible = !editingEnvironment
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
        if (!loaded) {
            rotateButton.isEnabled = false
            rotateButton.alpha = 0.4f
            infoTitle.text = "배치안을 불러오는 중입니다"
            infoDetail.text = ""
            return
        }
        rotateButton.isEnabled = item != null
        rotateButton.alpha = if (item != null) 1f else 0.4f
        if (item == null) {
            val hasItems = placementView.itemsSnapshot().isNotEmpty()
            infoTitle.text = if (hasItems) "가구를 눌러 선택하세요" else "배치할 가구가 없습니다"
            infoDetail.text = if (hasItems) {
                "끌어서 옮기고, 회전 버튼으로 90°씩 돌릴 수 있어요."
            } else {
                "위의 '가구 추가'로 내 가구를 놓아 보세요."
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
        if (report.roomAndFurnitureDoorOverlaps.isNotEmpty()) {
            warning("⚠ 방문과 가구 문의 개폐 범위가 겹칩니다: " + label(report.roomAndFurnitureDoorOverlaps), "#7A4B00")
        }
        if (report.furnitureDoorOverlaps.isNotEmpty()) {
            val blockedDoors = report.furnitureDoorOverlaps.joinToString(", ") { (owner, obstruction) ->
                "${label(listOf(owner))} (${label(listOf(obstruction))})"
            }
            warning("⚠ 가구 문 개폐 범위가 막힙니다: " + blockedDoors, "#7A4B00")
        }
        if (report.outletObstructions.isNotEmpty()) {
            warning("⚠ 콘센트를 이용 가능한 배치인지 확인해 주세요: " + label(report.outletObstructions), "#7A4B00")
        }
        return lines
    }

    companion object {
        private const val EXTRA_PROJECT_ID = "project_id"
        private const val EXTRA_LAYOUT_ID = "layout_id"
        private const val SYNC_DELAY_MS = 600L

        fun createIntent(context: Context, projectId: String, layoutId: String): Intent =
            Intent(context, PlacementActivity::class.java)
                .putExtra(EXTRA_PROJECT_ID, projectId)
                .putExtra(EXTRA_LAYOUT_ID, layoutId)
    }
}
