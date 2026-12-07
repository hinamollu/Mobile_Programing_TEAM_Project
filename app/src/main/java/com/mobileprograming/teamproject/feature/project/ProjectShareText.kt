package com.mobileprograming.teamproject.feature.project

import com.mobileprograming.teamproject.data.OpeningKind
import com.mobileprograming.teamproject.data.ProjectSnapshot
import com.mobileprograming.teamproject.data.formatMeters

/** 다른 앱으로 보낼 프로젝트 요약: 방 크기, 문·창문·콘센트 수, 배치안별 가구 목록. */
fun ProjectSnapshot.shareText(): String = buildString {
    appendLine("[아워룸] ${project.name}")
    room?.let { room ->
        fun count(kind: String) = room.openings.count { it.kind == kind }
        appendLine(
            "방: ${room.name} ${formatMeters(room.width)} × ${formatMeters(room.length)}m " +
                "(문 ${count(OpeningKind.DOOR)} · 창문 ${count(OpeningKind.WINDOW)} · 콘센트 ${count(OpeningKind.OUTLET)})"
        )
    }
    append("배치안 ${layouts.size}개")
    for (layout in layouts) {
        appendLine()
        append("- ${layout.name}: 가구 ${layout.placements.size}개")
        if (layout.placements.isNotEmpty()) append(" (${layout.placements.joinToString(", ") { it.name }})")
    }
}
