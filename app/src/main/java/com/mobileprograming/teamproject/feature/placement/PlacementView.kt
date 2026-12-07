package com.mobileprograming.teamproject.feature.placement

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.mobileprograming.teamproject.R
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 2D 격자 배치 화면. 방을 격자로 그리고 가구를 끌어서 옮긴다(칸에 맞춰 스냅).
 * 상태가 바뀔 때마다(선택, 이동, 회전) onStateChanged가 불리고, 충돌 결과는 report에 있다.
 */
class PlacementView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var checker: CollisionChecker = GridCollisionChecker()
        set(value) {
            field = value
            recheck()
        }

    var onStateChanged: (() -> Unit)? = null

    var selected: PlacedItem? = null
        private set

    var report: CollisionReport = CollisionReport.CLEAR
        private set

    private var room = GridRoom(40, 30)
    private val items = mutableListOf<PlacedItem>()

    private var cellPx = 0f
    private var originX = 0f
    private var originY = 0f

    private var dragging: PlacedItem? = null
    private var fixtures = emptyList<RoomFixture>()
    private var environmentMode = false
    private var selectedFixtureId: String? = null
    private var draggingFixture: RoomFixture? = null
    private var fixtureGrabMm = 0f
    internal var onFixtureSelected: ((String?) -> Unit)? = null
    internal var onFixtureMoved: ((RoomFixture) -> Unit)? = null
    private var grabDx = 0f
    private var grabDy = 0f

    private val ink = ContextCompat.getColor(context, R.color.pm_ink)
    private val teal = ContextCompat.getColor(context, R.color.pm_teal)

    private val floorPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val minorGridPaint = Paint().apply { color = Color.parseColor("#E6EAF0"); strokeWidth = dp(0.6f) }
    private val majorGridPaint = Paint().apply { color = Color.parseColor("#C3CBD6"); strokeWidth = dp(1.2f) }
    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; style = Paint.Style.STROKE; strokeWidth = dp(3f)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val overlapPaint = Paint().apply { color = Color.parseColor("#B3FFD60A"); style = Paint.Style.FILL }
    private val fixturePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val swingPath = Path()
    private val frontPaint = Paint().apply { color = Color.parseColor("#6623323B"); style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; textAlign = Paint.Align.CENTER; isFakeBoldText = true
    }

    // ---- 공개 API ----

    fun setRoom(newRoom: GridRoom) {
        room = newRoom
        recomputeLayout()
        items.forEach { it.clampInto(room) }
        recheck()
    }

    /** 사용자가 가구나 문·창문을 끌고 있는 중. */
    val isDragging: Boolean get() = dragging != null || draggingFixture != null

    /** 같은 id의 가구가 남아 있으면 선택을 유지한다 (다른 멤버의 변경을 다시 불러올 때). */
    fun setItems(newItems: List<PlacedItem>) {
        val selectedId = selected?.id
        items.clear()
        items.addAll(newItems)
        items.forEach { it.clampInto(room) }
        selected = items.find { it.id == selectedId }
        dragging = null
        recheck()
    }

    fun itemsSnapshot(): List<PlacedItem> = items.toList()

    internal fun setEnvironment(items: List<RoomFixture>, editing: Boolean, selectedId: String?) {
        val changed = fixtures != items
        fixtures = items
        environmentMode = editing
        selectedFixtureId = selectedId
        if (!editing) draggingFixture = null
        if (changed) checker = GridCollisionChecker(items)
        invalidate()
    }

    fun rotateSelected() {
        val item = selected ?: return
        item.rotateClockwise(room)
        recheck()
    }

    // ---- 상태 ----

    private fun recheck() {
        report = checker.check(room, items)
        invalidate()
        onStateChanged?.invoke()
    }

    private fun select(item: PlacedItem?) {
        if (selected === item) return
        selected = item
        if (item != null) {
            // 선택한 가구를 맨 위로 올린다
            items.remove(item)
            items.add(item)
        }
        invalidate()
        onStateChanged?.invoke()
    }

    // ---- 좌표 ----

    private fun dp(value: Float) = value * resources.displayMetrics.density

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeLayout()
    }

    private fun recomputeLayout() {
        val pad = dp(16f)
        val availW = width - 2 * pad
        val availH = height - 2 * pad
        if (availW <= 0f || availH <= 0f) {
            cellPx = 0f
            return
        }
        cellPx = min(availW / room.cols, availH / room.rows)
        originX = (width - cellPx * room.cols) / 2f
        originY = (height - cellPx * room.rows) / 2f
        invalidate()
    }

    private fun cellRect(col: Int, row: Int, cols: Int, rows: Int) = RectF(
        originX + col * cellPx,
        originY + row * cellPx,
        originX + (col + cols) * cellPx,
        originY + (row + rows) * cellPx
    )

    // ---- 그리기 ----

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (cellPx <= 0f) return
        val roomRect = cellRect(0, 0, room.cols, room.rows)
        canvas.drawRect(roomRect, floorPaint)
        drawGrid(canvas, roomRect)
        items.forEach { drawItem(canvas, it) }
        canvas.save()
        canvas.clipRect(roomRect)
        for (item in items) {
            for (swing in item.doorSwings()) {
                drawDoorSwing(canvas, swing, 0x66FFCB37, WARN_AMBER)
            }
        }
        canvas.restore()
        drawOverlaps(canvas)
        canvas.drawRect(roomRect, wallPaint)
        drawFixtures(canvas)
    }

    private fun drawFixtures(canvas: Canvas) {
        val size = SizeMm(GridUnits.cellsToMm(room.cols), GridUnits.cellsToMm(room.rows))
        val scale = cellPx / GridUnits.CELL_MM
        for (fixture in fixtures) {
            val start = fixture.wall.point(size, fixture.offset)
            val end = fixture.wall.point(size, fixture.offset + fixture.width)
            val x1 = originX + start.x * scale
            val y1 = originY + start.y * scale
            val x2 = originX + end.x * scale
            val y2 = originY + end.y * scale
            fixturePaint.strokeCap = Paint.Cap.BUTT
            fixturePaint.style = Paint.Style.STROKE
            fixturePaint.strokeWidth = dp(if (fixture.id == selectedFixtureId) 9f else 6f)
            fixturePaint.color = when (fixture.type) {
                FixtureType.DOOR -> Color.parseColor("#EFEAE2")
                FixtureType.WINDOW -> Color.parseColor("#9ACCE9")
                FixtureType.OUTLET -> Color.parseColor("#E5B14E")
            }
            if (fixture.type == FixtureType.OUTLET) {
                val x = (x1 + x2) / 2
                val y = (y1 + y2) / 2
                fixturePaint.style = Paint.Style.FILL
                canvas.drawRoundRect(x - dp(5f), y - dp(4f), x + dp(5f), y + dp(4f),
                    dp(2f), dp(2f), fixturePaint)
            } else {
                canvas.drawLine(x1, y1, x2, y2, fixturePaint)
            }
            if (fixture.type == FixtureType.DOOR) {
                drawDoorSwing(canvas, fixture.swing(size), 0x50E9DBCA, 0xFF687581.toInt())
            }
        }
    }

    private fun drawDoorSwing(canvas: Canvas, swing: DoorSwing, fill: Int, outline: Int) {
        val scale = cellPx / GridUnits.CELL_MM
        val x = originX + swing.hinge.x * scale
        val y = originY + swing.hinge.y * scale
        val radius = swing.radiusMm * scale
        val bounds = RectF(x - radius, y - radius, x + radius, y + radius)
        val angle = when (swing.quadrant) {
            DoorSwingQuadrant.LOWER_RIGHT -> 0f
            DoorSwingQuadrant.LOWER_LEFT -> 90f
            DoorSwingQuadrant.UPPER_LEFT -> 180f
            DoorSwingQuadrant.UPPER_RIGHT -> 270f
        }
        swingPath.rewind()
        swingPath.moveTo(x, y)
        swingPath.arcTo(bounds, angle, 90f)
        swingPath.close()
        fixturePaint.style = Paint.Style.FILL
        fixturePaint.color = fill
        canvas.drawPath(swingPath, fixturePaint)
        fixturePaint.style = Paint.Style.STROKE
        fixturePaint.strokeWidth = dp(1f)
        fixturePaint.strokeCap = Paint.Cap.BUTT
        fixturePaint.color = outline
        canvas.drawPath(swingPath, fixturePaint)
    }

    private fun drawGrid(canvas: Canvas, rect: RectF) {
        val showMinor = cellPx >= dp(6f)
        for (c in 0..room.cols) {
            val x = originX + c * cellPx
            if (c % 10 == 0) canvas.drawLine(x, rect.top, x, rect.bottom, majorGridPaint)
            else if (showMinor) canvas.drawLine(x, rect.top, x, rect.bottom, minorGridPaint)
        }
        for (r in 0..room.rows) {
            val y = originY + r * cellPx
            if (r % 10 == 0) canvas.drawLine(rect.left, y, rect.right, y, majorGridPaint)
            else if (showMinor) canvas.drawLine(rect.left, y, rect.right, y, minorGridPaint)
        }
    }

    private fun drawItem(canvas: Canvas, item: PlacedItem) {
        val r = cellRect(item.col, item.row, item.cols, item.rows)
        fillPaint.color = PALETTE[abs(item.id.hashCode() % PALETTE.size)]
        canvas.drawRect(r, fillPaint)
        drawFrontStrip(canvas, item, r)

        if (item === selected) {
            val o = dp(2.5f)
            strokePaint.color = teal
            strokePaint.strokeWidth = dp(2f)
            canvas.drawRect(r.left - o, r.top - o, r.right + o, r.bottom + o, strokePaint)
        }

        val bad = report.hasHardConflict(item.id)
        val softWarning = item.id in report.windowOverlaps || report.hasFurnitureDoorConflict(item.id)
        val w = if (bad || softWarning) dp(2f) else dp(1.2f)
        strokePaint.color = when {
            bad -> WARN_RED
            softWarning -> WARN_AMBER
            else -> ink
        }
        strokePaint.strokeWidth = w
        canvas.drawRect(r.left + w / 2, r.top + w / 2, r.right - w / 2, r.bottom - w / 2, strokePaint)

        drawLabel(canvas, item, r)
    }

    /** 회전 방향을 알아볼 수 있게 가구의 앞면(0도일 때 아래쪽)에 띠를 그린다. */
    private fun drawFrontStrip(canvas: Canvas, item: PlacedItem, r: RectF) {
        val t = dp(4f)
        when ((item.rotation / 90) % 4) {
            0 -> canvas.drawRect(r.left, r.bottom - t, r.right, r.bottom, frontPaint)
            1 -> canvas.drawRect(r.left, r.top, r.left + t, r.bottom, frontPaint)
            2 -> canvas.drawRect(r.left, r.top, r.right, r.top + t, frontPaint)
            else -> canvas.drawRect(r.right - t, r.top, r.right, r.bottom, frontPaint)
        }
    }

    private fun drawLabel(canvas: Canvas, item: PlacedItem, r: RectF) {
        val maxW = r.width() - dp(6f)
        if (maxW <= dp(8f)) return
        var size = (cellPx * 1.8f).coerceIn(dp(9f), dp(14f))
        textPaint.textSize = size
        val w = textPaint.measureText(item.name)
        if (w > maxW) {
            size = (size * maxW / w).coerceAtLeast(dp(8f))
            textPaint.textSize = size
        }
        val fm = textPaint.fontMetrics
        val y = r.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.save()
        canvas.clipRect(r)
        canvas.drawText(item.name, r.centerX(), y, textPaint)
        canvas.restore()
    }

    /** 겹치는 칸만 노랗게 표시한다. */
    private fun drawOverlaps(canvas: Canvas) {
        for ((idA, idB) in report.overlaps) {
            val a = items.firstOrNull { it.id == idA } ?: continue
            val b = items.firstOrNull { it.id == idB } ?: continue
            val area = a.intersection(b) ?: continue
            canvas.drawRect(
                cellRect(area.left, area.top, area.right - area.left, area.bottom - area.top),
                overlapPaint
            )
        }
    }

    // ---- 터치 ----

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (cellPx <= 0f) return false
        if (environmentMode) return onEnvironmentTouch(event)
        val gx = (event.x - originX) / cellPx
        val gy = (event.y - originY) / cellPx
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val hit = items.lastOrNull {
                    gx >= it.col && gx < it.col + it.cols && gy >= it.row && gy < it.row + it.rows
                }
                select(hit)
                dragging = hit
                if (hit != null) {
                    grabDx = gx - hit.col
                    grabDy = gy - hit.row
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val item = dragging ?: return true
                moveTo(item, (gx - grabDx).roundToInt(), (gy - grabDy).roundToInt())
            }
            MotionEvent.ACTION_UP -> {
                dragging = null
                parent?.requestDisallowInterceptTouchEvent(false)
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = null
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    private fun onEnvironmentTouch(event: MotionEvent): Boolean {
        val x = (event.x - originX) / cellPx * GridUnits.CELL_MM
        val y = (event.y - originY) / cellPx * GridUnits.CELL_MM
        val size = SizeMm(GridUnits.cellsToMm(room.cols), GridUnits.cellsToMm(room.rows))
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val tolerance = dp(18f) / cellPx * GridUnits.CELL_MM
                val hit = fixtures.asReversed().firstOrNull { fixture ->
                    val point = fixture.wall.point(size, fixture.offset)
                    val along = if (fixture.wall.horizontal) x else y
                    val distance = if (fixture.wall.horizontal) abs(y - point.y) else abs(x - point.x)
                    distance <= tolerance && along >= fixture.offset - tolerance &&
                        along <= fixture.offset + fixture.width + tolerance
                }
                draggingFixture = hit
                if (hit != null) {
                    val along = if (hit.wall.horizontal) x else y
                    fixtureGrabMm = (along - hit.offset).coerceIn(0f, hit.width.toFloat())
                }
                onFixtureSelected?.invoke(hit?.id)
            }
            MotionEvent.ACTION_MOVE -> {
                val fixture = draggingFixture ?: return true
                val wall = RoomWall.entries.filter { it.length(size) >= fixture.width }.minBy { wall ->
                    val p = wall.point(size, 0)
                    if (wall.horizontal) abs(y - p.y) else abs(x - p.x)
                }
                val along = if (wall.horizontal) x else y
                val offset = ((along - fixtureGrabMm) / GridUnits.CELL_MM).roundToInt()
                val moved = fixture.copy(wall = wall, offset = GridUnits.cellsToMm(offset)).fittedTo(size)
                onFixtureMoved?.invoke(moved)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                draggingFixture = null
                parent?.requestDisallowInterceptTouchEvent(false)
                if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun moveTo(item: PlacedItem, col: Int, row: Int) {
        val oldCol = item.col
        val oldRow = item.row
        item.col = col
        item.row = row
        item.clampInto(room)
        if (item.col != oldCol || item.row != oldRow) recheck()
    }

    private companion object {
        val WARN_RED = Color.parseColor("#D93025")
        val WARN_AMBER = Color.parseColor("#B47708")
        val PALETTE = intArrayOf(
            Color.parseColor("#BFE3DC"), Color.parseColor("#F7D6B5"),
            Color.parseColor("#CFD8F6"), Color.parseColor("#F4C9D6"),
            Color.parseColor("#DCE9B5"), Color.parseColor("#E5D0F0"),
            Color.parseColor("#FBE7A1"), Color.parseColor("#C9E4F2")
        )
    }
}
