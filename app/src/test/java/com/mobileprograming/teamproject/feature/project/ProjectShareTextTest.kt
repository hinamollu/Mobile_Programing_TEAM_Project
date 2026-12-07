package com.mobileprograming.teamproject.feature.project

import com.mobileprograming.teamproject.data.Layout
import com.mobileprograming.teamproject.data.Opening
import com.mobileprograming.teamproject.data.Placement
import com.mobileprograming.teamproject.data.Project
import com.mobileprograming.teamproject.data.ProjectSnapshot
import com.mobileprograming.teamproject.data.Room
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectShareTextTest {
    private val project = Project("p", "owner", "우리 집", revision = 3, role = "owner")

    private fun placement(name: String) = Placement("id-$name", "l1", null, name, "기타", 1_000, 500, 700, 0, 0, 0)

    @Test
    fun summarizesRoomOpeningsAndLayouts() {
        val room = Room(
            "r", "거실", 4_500, 5_500, projectId = "p",
            openings = listOf(
                Opening("d", "door", "s", 100, 800),
                Opening("w1", "window", "n", 100, 1_200),
                Opening("w2", "window", "e", 100, 1_200),
            ),
        )
        val snapshot = ProjectSnapshot(
            project, room,
            layouts = listOf(
                Layout("l1", "p", "배치안 1", listOf(placement("소파"), placement("책상"))),
                Layout("l2", "p", "배치안 2"),
            ),
        )

        assertEquals(
            """
            [아워룸] 우리 집
            방: 거실 4.5 × 5.5m (문 1 · 창문 2 · 콘센트 0)
            배치안 2개
            - 배치안 1: 가구 2개 (소파, 책상)
            - 배치안 2: 가구 0개
            """.trimIndent(),
            snapshot.shareText(),
        )
    }

    @Test
    fun omitsRoomLineWithoutRoom() {
        assertEquals("[아워룸] 우리 집\n배치안 0개", ProjectSnapshot(project).shareText())
    }
}
