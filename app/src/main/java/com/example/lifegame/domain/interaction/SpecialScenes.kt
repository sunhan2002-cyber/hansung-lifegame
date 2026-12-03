package com.example.lifegame.domain.interaction

import kotlin.math.abs
import kotlin.math.sqrt

/** Opt-in authored scenes only. The same choice IDs and engine handle all input methods. */
enum class SceneInput { TOUCH, BLOW, DIPLOMA, WEDDING, LETTER, DOOR, BOX, SHAKE, TILT }

data class SceneAction(val choiceId: String, val objectLabel: String, val prop: String)
data class SpecialScene(val input: SceneInput, val instruction: String, val actions: List<SceneAction>)

object SpecialScenes {
    private fun action(id: String, label: String, prop: String) = SceneAction(id, label, prop)
    val scenes: Map<String, SpecialScene> = mapOf(
        "infant_007" to SpecialScene(SceneInput.TOUCH, "잡고 싶은 물건을 직접 눌러 보세요", listOf(
            action("A", "피아노 장난감", "piano"), action("B", "판사봉", "gavel"), action("C", "5만 원권", "money"))),
        "infant_028" to SpecialScene(SceneInput.BLOW, "먼저 불기로 했다면 마이크를 켜고 촛불을 향해 불어 보세요", listOf(action("B", "몰래 먼저 분다", "cake"))),
        "adult_052" to SpecialScene(SceneInput.BLOW, "소원을 고르고 촛불을 불어 보세요", listOf(
            action("A", "새 꿈에 도전", "cake"), action("B", "지금에 감사", "cake"), action("C", "초 40개 꽂기", "cake"))),
        "adult_065" to SpecialScene(SceneInput.BLOW, "소원을 고르고 촛불을 불어 보세요", listOf(
            action("A", "하고 싶은 일", "cake"), action("B", "가족과 사진", "cake"), action("C", "앞으로 50년 더", "cake"))),
        "teen_039" to SpecialScene(SceneInput.DIPLOMA, "졸업 후 할 일을 고른 뒤 졸업장을 누르거나 아래로 당겨 받아 보세요", listOf(
            action("A", "친구들한테 간다", "diploma"), action("B", "가족과 식사", "diploma"), action("C", "친구들도 초대", "diploma"))),
        "love_wedding_01" to wedding("함께 입장", "서약서 읽기", "하객들과 춤"),
        "love_wedding_music" to wedding("입장곡에 맞춰 입장", "둘의 노래로 서약", "드럼 연주에 합류"),
        "love_wedding_first_love" to wedding("나란히 입장", "추억으로 서약", "동창과 사진"),
        "love_wedding_book" to wedding("책갈피 길로 입장", "문장으로 서약", "책 선물"),
        "love_letter_01" to SpecialScene(SceneInput.LETTER, "답할 방법을 고르고 편지 봉투를 눌러 열어 보세요", listOf(
            action("A", "만나자고 한다", "letter"), action("B", "편지로 답장", "letter"), action("C", "맞춤법 이야기", "letter"))),
        "adult_055" to SpecialScene(SceneInput.DOOR, "문을 오른쪽으로 밀어 대화를 청해 보세요", listOf(action("B", "문을 두드리고 대화", "door"))),
        "adult_042" to SpecialScene(SceneInput.BOX, "상자 뚜껑을 위로 밀거나 눌러 열어 보세요", listOf(action("A", "상자를 열어 본다", "box"))),
        "path_luk_15" to SpecialScene(SceneInput.SHAKE, "휴대폰을 가볍게 두 번 흔들어 손주와 뽑기 손잡이를 돌려 보세요", listOf(action("A", "같이 한 번씩 뽑기", "capsule"))),
        "child_042" to SpecialScene(SceneInput.TILT, "휴대폰을 왼쪽과 오른쪽으로 천천히 기울여 자전거 균형을 잡아 보세요", listOf(action("A", "힘껏 페달 밟기", "bicycle"))),
    )
    private fun wedding(a: String, b: String, c: String) = SpecialScene(SceneInput.WEDDING,
        "반지·서약서·축하 꽃 중 원하는 물건을 직접 눌러 보세요",
        listOf(action("A", a, "rings"), action("B", b, "vow"), action("C", c, "flowers")))

    fun forEvent(eventId: String): SpecialScene? = scenes[eventId]
    fun canChoose(scene: SpecialScene, choiceId: String, availableIds: Set<String>) =
        choiceId in availableIds && scene.actions.any { it.choiceId == choiceId }
}

/** Scene-local, reset on interruption. Samples outside RESUMED are never supplied. */
class BlowDetector {
    private var baseline = 0f
    private var calibrated = 0
    private var sustained = 0
    fun sample(rms: Float): Float {
        if (!rms.isFinite() || rms < 0) return 0f
        if (calibrated < 8) { baseline += rms / 8f; calibrated++; return 0f }
        val threshold = maxOf(1800f, baseline * 2.5f)
        sustained = if (rms > threshold) sustained + 1 else maxOf(0, sustained - 1)
        return (sustained / 6f).coerceIn(0f, 1f)
    }
}

class MotionDetector(private val input: SceneInput) {
    private var lastPeakMs = Long.MIN_VALUE
    private var peaks = 0
    private var left = false
    private var right = false
    fun sample(x: Float, y: Float, z: Float, timeMs: Long): Float {
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return 0f
        return when (input) {
            SceneInput.SHAKE -> {
                val g = sqrt(x * x + y * y + z * z) / 9.80665f
                if (g > 1.8f && (lastPeakMs == Long.MIN_VALUE || timeMs - lastPeakMs >= 450)) {
                    peaks++; lastPeakMs = timeMs
                }
                (peaks / 2f).coerceIn(0f, 1f)
            }
            SceneInput.TILT -> {
                // Gravity must be plausible. A single jolt must not count as a tilt.
                val g = sqrt(x * x + y * y + z * z)
                if (g in 7f..12f && abs(y) < 9.5f) {
                    if (x < -3.5f) left = true
                    if (x > 3.5f) right = true
                }
                ((if (left) 1 else 0) + (if (right) 1 else 0)) / 2f
            }
            else -> 0f
        }
    }
}

/** Directional gestures: swiping the wrong way never selects a choice. */
fun gestureProgress(input: SceneInput, dx: Float, dy: Float, width: Float, height: Float): Float {
    if (width <= 0f || height <= 0f || !width.isFinite() || !height.isFinite() || !dx.isFinite() || !dy.isFinite()) return 0f
    val distance = when (input) {
        SceneInput.DIPLOMA -> dy / (height * .30f)
        SceneInput.DOOR -> dx / (width * .40f)
        SceneInput.BOX -> -dy / (height * .25f)
        else -> 0f
    }
    return distance.coerceIn(0f, 1f)
}

/** A single visible scene can submit at most once, even through simultaneous input sources. */
class SceneSubmissionGate {
    private var submitted = false
    @Synchronized fun submit(available: Boolean): Boolean {
        if (submitted || !available) return false
        submitted = true
        return true
    }
}
