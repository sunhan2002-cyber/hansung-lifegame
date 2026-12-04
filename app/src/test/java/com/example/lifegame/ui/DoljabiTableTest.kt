package com.example.lifegame.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.lifegame.data.V4ContentParser
import com.example.lifegame.domain.interaction.SpecialScenes
import com.example.lifegame.ui.screens.DOLJABI_EVENT_ID
import com.example.lifegame.ui.screens.DOLJABI_HOST_SPEAKER
import com.example.lifegame.ui.screens.DoljabiHostLine
import com.example.lifegame.ui.screens.DoljabiSpot
import com.example.lifegame.ui.screens.DoljabiSpots
import com.example.lifegame.ui.screens.DoljabiTable
import com.example.lifegame.ui.screens.DoljabiTableArt
import com.example.lifegame.ui.screens.doljabiHostLine
import com.example.lifegame.ui.screens.doljabiItems
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 돌잡이 그림 위 물건 자리와 터치 판정, 그림에서만 고르는 화면의 규칙(2026-12-03 돌잡이 고르기). */
class DoljabiTableTest {
    // 360dp 폭 화면(좌우 14dp 여백)의 4:3 그림 카드, 밀도 3 → 332 × 249dp. 최소 터치 48dp.
    private val width = 996f
    private val height = 747f
    private val minTouch = 144f
    private val ids = DoljabiSpots.map { it.choiceId }

    private fun spot(id: String) = DoljabiSpots.single { it.choiceId == id }
    private fun objectRect(id: String) = DoljabiTable.objectRect(spot(id), width, height)
    private fun touchRect(id: String) = DoljabiTable.touchRect(spot(id), width, height, minTouch)
    private fun hit(at: Offset, spots: List<DoljabiSpot> = DoljabiSpots) =
        DoljabiTable.hit(spots, at.x, at.y, width, height, minTouch)

    private fun choice(id: String, label: String, available: Boolean = true, lockReason: String? = null) =
        DecisionChoiceUi(choiceId = id, key = id, label = label, hint = "지력", available = available, lockReason = lockReason)

    private val doljabiEvent by lazy {
        V4ContentParser.parseDecisionEvents(File("src/main/assets/events.sample.json").readText())
            .single { it.eventId == DOLJABI_EVENT_ID }
    }

    // ---- 물건 자리 ----

    @Test
    fun `spots have unique choice ids and names and lie inside the picture`() {
        assertTrue("물건이 있다", DoljabiSpots.isNotEmpty())
        assertEquals("선택지 ID는 한 번씩", ids.distinct(), ids)
        DoljabiSpots.forEach { (id, label, unit) ->
            assertTrue("$id 이름", label.isNotBlank())
            assertTrue("$id $unit", unit.left >= 0f && unit.top >= 0f && unit.right <= 1f && unit.bottom <= 1f)
            assertTrue("$id $unit", unit.left < unit.right && unit.top < unit.bottom)
        }
    }

    @Test
    fun `the table holds the seven items measured on the picture`() {
        assertEquals(
            listOf(
                DoljabiSpot("A", "피아노 장난감", Rect(0.125f, 0.512f, 0.314f, 0.683f)),
                DoljabiSpot("B", "판사봉", Rect(0.370f, 0.518f, 0.557f, 0.650f)),
                DoljabiSpot("C", "5만 원권", Rect(0.609f, 0.556f, 0.791f, 0.634f)),
                DoljabiSpot("D", "실", Rect(0.101f, 0.725f, 0.238f, 0.806f)),
                DoljabiSpot("E", "연필", Rect(0.298f, 0.700f, 0.480f, 0.808f)),
                DoljabiSpot("F", "마이크", Rect(0.509f, 0.698f, 0.663f, 0.813f)),
                DoljabiSpot("G", "청진기", Rect(0.714f, 0.655f, 0.900f, 0.837f)),
            ),
            DoljabiSpots,
        )
    }

    @Test
    fun `objects on the table do not overlap each other`() {
        // 물건 자리끼리는 떨어져 있다. 최소 터치 크기로 넓힌 자리만 겹칠 수 있고, 그곳은 가까운 물건이 가져간다.
        DoljabiSpots.forEach { a ->
            DoljabiSpots.filter { it.choiceId > a.choiceId }.forEach { b ->
                assertTrue("${a.choiceId}/${b.choiceId}", a.rect.intersect(b.rect).isEmpty)
            }
        }
    }

    @Test
    fun `every doljabi choice in the content has a spot so it can be picked in the picture`() {
        // 단추가 없으므로 자리가 없는 선택지는 고를 길이 없다(그림을 읽지 못한 경우의 목록 말고는).
        val missing = doljabiEvent.choices.map { it.choiceId }.filterNot { it in ids }
        assertTrue("그림에 자리가 없는 선택지 $missing", missing.isEmpty())
    }

    @Test
    fun `spot names match the special scene object names`() {
        // 김선한 님 체험형 사건의 돌잡이 물건 이름과 같게 둔다(그 항목이 정리되어 없어지면 비교할 것도 없다).
        SpecialScenes.forEvent(DOLJABI_EVENT_ID)?.actions.orEmpty().forEach { action ->
            assertEquals(action.choiceId, action.objectLabel, spot(action.choiceId).label)
        }
    }

    @Test
    fun `the table art is 4 by 3 so the spots map straight onto the card`() {
        val file = File("src/main/assets/images/${DoljabiTableArt.path}")
        val header = file.inputStream().use { it.readNBytes(24) }
        fun int(at: Int) = ((header[at].toInt() and 0xff) shl 24) or ((header[at + 1].toInt() and 0xff) shl 16) or
            ((header[at + 2].toInt() and 0xff) shl 8) or (header[at + 3].toInt() and 0xff)
        val (w, h) = int(16) to int(20)
        assertTrue("$w x $h", w > 0 && h > 0)
        assertEquals("4:3 ($w x $h)", w.toLong() * 3, h.toLong() * 4)
    }

    // ---- 터치 판정 ----

    @Test
    fun `each spot center hits that spot at every picture size`() {
        listOf(width to height, 1280f to 960f, 1448f to 1086f, 2048f to 1536f).forEach { (w, h) ->
            DoljabiSpots.forEach { spot ->
                val id = spot.choiceId
                val center = DoljabiTable.objectRect(spot, w, h).center
                assertEquals("$id at ${w}x$h", id, DoljabiTable.hit(DoljabiSpots, center.x, center.y, w, h, minTouch))
                // 투명 자리 가운데를 누르면(기기 테스트의 performClick) 같은 물건이 된다.
                val touch = DoljabiTable.touchRect(spot, w, h, minTouch).center
                assertEquals("$id touch at ${w}x$h", id, DoljabiTable.hit(DoljabiSpots, touch.x, touch.y, w, h, minTouch))
            }
        }
    }

    @Test
    fun `touch rects grow to the minimum around the object center and cover the object`() {
        DoljabiSpots.forEach { spot ->
            val id = spot.choiceId
            val target = objectRect(id)
            val touch = touchRect(id)
            assertTrue("$id width ${touch.width}", touch.width >= minTouch - 0.01f)
            assertTrue("$id height ${touch.height}", touch.height >= minTouch - 0.01f)
            assertTrue(
                "$id covers its object",
                touch.left <= target.left + 0.01f && touch.top <= target.top + 0.01f &&
                    touch.right >= target.right - 0.01f && touch.bottom >= target.bottom - 0.01f,
            )
            // 그림 가장자리에 밀리지 않았으면 물건 가운데를 기준으로 넓힌다.
            val pushed = touch.left <= 0.01f || touch.top <= 0.01f || touch.right >= width - 0.01f || touch.bottom >= height - 0.01f
            if (!pushed) {
                assertEquals("$id x", target.center.x, touch.center.x, 0.01f)
                assertEquals("$id y", target.center.y, touch.center.y, 0.01f)
            }
            // 이미 충분히 큰 쪽은 넓히지 않는다.
            if (target.width >= minTouch) assertEquals(id, target.width, touch.width, 0.01f)
            if (target.height >= minTouch) assertEquals(id, target.height, touch.height, 0.01f)
        }
    }

    @Test
    fun `touch rects stay inside a small picture`() {
        val w = 300f
        val h = 225f
        DoljabiSpots.forEach { spot ->
            val touch = DoljabiTable.touchRect(spot, w, h, minTouch)
            val id = spot.choiceId
            assertTrue("$id $touch", touch.left >= 0f && touch.top >= 0f && touch.right <= w + 0.01f && touch.bottom <= h + 0.01f)
            assertTrue("$id keeps the minimum size", touch.width >= minTouch - 0.01f && touch.height >= minTouch - 0.01f)
            // 그림보다 큰 최소 크기는 그림 크기로 줄인다.
            assertEquals(id, Rect(0f, 0f, 100f, 75f), DoljabiTable.touchRect(spot, 100f, 75f, minTouch))
        }
    }

    @Test
    fun `overlapping touch rects go to the nearest object center`() {
        val pairs = listOf("A" to "D", "B" to "E", "C" to "G")
        pairs.forEach { (first, second) ->
            val overlap = touchRect(first).intersect(touchRect(second))
            assertFalse("$first and $second overlap at this size", overlap.isEmpty)
            listOf(first, second).forEach { id ->
                // 겹친 곳 안에서 이 물건 중심에 가장 가까운 점
                val center = objectRect(id).center
                val near = Offset(
                    center.x.coerceIn(overlap.left + 1f, overlap.right - 1f),
                    center.y.coerceIn(overlap.top + 1f, overlap.bottom - 1f),
                )
                assertEquals("$id near its center in the $first/$second overlap", id, hit(near))
            }
        }
        // 겹친 곳의 모든 점은 두 중심 가운데 더 가까운 쪽이다.
        val strip = touchRect("B").intersect(touchRect("C"))
        var x = strip.left + 0.5f
        while (x < strip.right) {
            var y = strip.top + 0.5f
            while (y < strip.bottom) {
                val at = Offset(x, y)
                val toB = (objectRect("B").center - at).getDistanceSquared()
                val toC = (objectRect("C").center - at).getDistanceSquared()
                if (toB != toC) assertEquals("$at", if (toB < toC) "B" else "C", hit(at))
                y += 4f
            }
            x += 4f
        }
    }

    @Test
    fun `only the given spots can be hit`() {
        val c = objectRect("C").center
        assertEquals("C", hit(c))
        assertNull("결정에 없는 물건은 자리가 없다", hit(c, DoljabiSpots.filter { it.choiceId != "C" }))
        assertNull(hit(c, emptyList()))
    }

    @Test
    fun `touches away from every object hit nothing`() {
        assertNull(hit(Offset(1f, 1f)))
        assertNull(hit(Offset(width - 1f, height - 1f)))
        assertNull("가족이 앉은 위쪽", hit(Offset(width / 2f, height * 0.2f)))
        assertNull("그림 밖", hit(Offset(-5f, height / 2f)))
        assertNull("크기가 없는 그림", DoljabiTable.hit(DoljabiSpots, 0f, 0f, 0f, 0f, minTouch))
    }

    // ---- 선택지와 짝짓기 · 사회자 대사 ----

    @Test
    fun `only choices present in the decision get a spot, in picture order`() {
        val items = doljabiItems(listOf(choice("C", "5만 원권을 잡는다"), choice("A", "피아노 장난감을 잡는다")))
        assertEquals(listOf("A", "C"), items.map { it.id })
        assertEquals("피아노 장난감. 피아노 장난감을 잡는다", items[0].description)
        assertEquals("5만 원권. 5만 원권을 잡는다", items[1].description)
        assertTrue(items.all { it.available })
        assertTrue("그림에 없는 선택지는 버린다", doljabiItems(listOf(choice("Z", "없는 물건"))).isEmpty())
    }

    @Test
    fun `a locked choice keeps its spot and says why`() {
        val locked = doljabiItems(listOf(choice("B", "판사봉을 잡는다", available = false, lockReason = "지력 60 필요"))).single()
        assertFalse(locked.available)
        assertEquals("판사봉. 판사봉을 잡는다. 지력 60 필요", locked.description)
        val noReason = doljabiItems(listOf(choice("B", "판사봉을 잡는다", available = false))).single()
        assertEquals("판사봉. 판사봉을 잡는다. 현재 선택할 수 없어요", noReason.description)
    }

    @Test
    fun `the host says only the quoted line and other text has no name tag`() {
        assertEquals(
            DoljabiHostLine(DOLJABI_HOST_SPEAKER, "자~ 지민 아기, 무엇을 잡을까요~?"),
            doljabiHostLine("사회자: \"자~ 지민 아기, 무엇을 잡을까요~?\" 앞에 피아노 장난감, 판사봉, 5만 원권이 놓여 있다."),
        )
        val plain = "돌상 앞에 피아노 장난감, 판사봉, 5만 원권이 놓여 있다."
        assertEquals(DoljabiHostLine(null, plain), doljabiHostLine(plain))
        val unclosed = "사회자: \"자~ 무엇을 잡을까요"
        assertEquals("닫는 따옴표가 없으면 글 전체", DoljabiHostLine(null, unclosed), doljabiHostLine(unclosed))
        val empty = "사회자: \"\" 박수!"
        assertEquals("대사가 비면 글 전체", DoljabiHostLine(null, empty), doljabiHostLine(empty))
    }

    @Test
    fun `the authored doljabi text gives the host line with the player name`() {
        val line = doljabiHostLine(doljabiEvent.text.withPlayerName("지민", nameCallOf("지민")))
        assertEquals(DoljabiHostLine(DOLJABI_HOST_SPEAKER, "자~ 지민 아기, 무엇을 잡을까요~?"), line)
    }
}
