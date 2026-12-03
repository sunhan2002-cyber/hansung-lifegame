package com.example.lifegame.ui.interaction

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.lifegame.domain.interaction.*
import com.example.lifegame.ui.DecisionUi
import com.example.lifegame.ui.components.FilmShot
import com.example.lifegame.ui.components.SceneImage
import com.example.lifegame.ui.components.rememberReduceMotion
import com.example.lifegame.ui.images.ImageCandidate
import com.example.lifegame.ui.images.PixelAssetLoader
import com.example.lifegame.ui.images.ScenePresentation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Foreground props have their own hit boxes, so background Crop never moves a touch target away from its prop. */
@Composable
fun SpecialSceneOverlay(
    decision: DecisionUi,
    scene: SpecialScene,
    onChoose: (String) -> Unit,
    onDismiss: () -> Unit,
    hardwareOverride: SceneHardware? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val activeHardware = remember { AtomicReference<AutoCloseable?>(null) }
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var listening by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var message by remember { mutableStateOf<String?>(null) }
    val available = decision.choices.filter { it.available }.map { it.choiceId }.toSet()
    var selected by rememberSaveable(decision.eventId) {
        mutableStateOf(scene.actions.firstOrNull { it.choiceId in available }?.choiceId)
    }
    var pending by remember { mutableStateOf<String?>(null) }
    val gate = remember(decision.eventId) { SceneSubmissionGate() }
    val reduceMotion = rememberReduceMotion()
    val finish: (String) -> Unit = { id ->
        if (gate.submit(SpecialScenes.canChoose(scene, id, available))) {
            listening = false
            progress = 1f
            pending = id
        }
    }
    val currentFinish by rememberUpdatedState(finish)
    val currentSelection by rememberUpdatedState(selected)
    val hardware = remember(scene.input, hardwareOverride) { hardwareOverride ?: AndroidSceneHardware(context, scene.input) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (pending == null) {
            listening = granted
            if (!granted) message = "마이크 권한을 허용하지 않아도 버튼으로 촛불을 끌 수 있어요"
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!resumed) {
                // Paused activities may not get another frame. Release immediately, not on the next recomposition.
                activeHardware.getAndSet(null)?.close()
                listening = false; progress = 0f
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(listening, resumed, hardware) {
        val raw = if (listening && resumed) hardware.start(
            { value -> scope.launch {
                if (listening && resumed && pending == null) {
                    progress = value.coerceIn(0f, 1f)
                    if (value >= 1f) currentSelection?.let(currentFinish)
                }
            } },
            { error -> scope.launch { message = error; listening = false; progress = 0f } },
        ) else null
        val closed = AtomicBoolean(false)
        val handle = raw?.let { AutoCloseable { if (closed.compareAndSet(false, true)) it.close() } }
        activeHardware.set(handle)
        onDispose { activeHardware.compareAndSet(handle, null); handle?.close() }
    }
    LaunchedEffect(listening, resumed) {
        if (listening && resumed) {
            delay(12_000)
            listening = false; progress = 0f
            message = "입력을 확인하지 못했어요. 다시 시도하거나 버튼으로 선택해 주세요"
        }
    }
    LaunchedEffect(pending, resumed) {
        val id = pending ?: return@LaunchedEffect
        if (!resumed) return@LaunchedEffect
        delay(if (reduceMotion) 0 else 650)
        onChoose(id)
    }
    val animation by animateFloatAsState(if (pending != null) 1f else progress, tween(if (reduceMotion) 0 else 300), label = "sceneAction")
    val hardwareInput = scene.input in setOf(SceneInput.BLOW, SceneInput.SHAKE, SceneInput.TILT)
    val directObjects = scene.input in setOf(SceneInput.TOUCH, SceneInput.WEDDING)
    Dialog(onDismissRequest = { if (pending == null) onDismiss() }, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        Box(Modifier.fillMaxSize().background(Color(0xFF17201E)).testTag("special_scene")) {
            if (scene.input != SceneInput.TOUCH) SceneImage(FilmShot(key = decision.eventId, imageId = decision.imageId, imageFile = decision.imageFile,
                candidates = decision.images, isSpecial = false), Modifier.fillMaxSize(), fitWholeImage = false)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(.6f), Color.Black.copy(.25f), Color.Black.copy(.8f)))))
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(decision.title, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text(scene.instruction, color = Color.White, fontSize = 17.sp, lineHeight = 25.sp)
                if (!directObjects && scene.actions.size > 1) {
                    scene.actions.forEach { action ->
                        val choice = decision.choices.firstOrNull { it.choiceId == action.choiceId }
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp)
                            .border(1.dp, if (selected == action.choiceId) Color(0xFFE6C77F) else Color.White.copy(.3f), RoundedCornerShape(8.dp))
                            .clickable(enabled = pending == null && !listening && choice?.available == true,
                                role = Role.RadioButton) { selected = action.choiceId; progress = 0f }
                            .semantics { this.selected = selected == action.choiceId }
                            .padding(12.dp).testTag("scene_select_${action.choiceId}")) {
                            Text(choice?.label ?: action.objectLabel, color = if (choice?.available == true) Color.White else Color.LightGray)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (scene.input == SceneInput.TOUCH) {
                    DoljabiPicture(decision, pending, finish)
                } else if (directObjects) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        scene.actions.forEach { action ->
                            val choice = decision.choices.firstOrNull { it.choiceId == action.choiceId }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                SceneProp(action.prop, if (pending == action.choiceId) animation else 0f,
                                    Modifier.fillMaxWidth().height(175.dp)
                                        .clickable(enabled = pending == null && choice?.available == true, role = Role.Button) { finish(action.choiceId) }
                                        .semantics { contentDescription = "${action.objectLabel}. ${choice?.label.orEmpty()}" }
                                        .testTag("scene_object_${action.choiceId}"))
                                Text(action.objectLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                if (choice?.available == false) Text(choice.lockReason ?: "현재 선택할 수 없어요", color = Color(0xFFFFCCAA), fontSize = 13.sp)
                            }
                        }
                    }
                } else {
                    val prop = scene.actions.firstOrNull { it.choiceId == selected }?.prop ?: scene.actions.first().prop
                    var dx by remember { mutableFloatStateOf(0f) }
                    var dy by remember { mutableFloatStateOf(0f) }
                    val gestureInput = scene.input in setOf(SceneInput.DIPLOMA, SceneInput.DOOR, SceneInput.BOX)
                    SceneProp(prop, animation, Modifier.size(250.dp)
                        .then(if (gestureInput && pending == null) Modifier.pointerInput(scene.input, selected) {
                            detectDragGestures(onDragStart = { dx = 0f; dy = 0f }, onDragCancel = { progress = 0f },
                                onDragEnd = { if (progress >= 1f) selected?.let(finish) else progress = 0f }) { change, amount ->
                                change.consume(); dx += amount.x; dy += amount.y
                                progress = gestureProgress(scene.input, dx, dy, size.width.toFloat(), size.height.toFloat())
                            }
                        } else Modifier)
                        .then(if (scene.input in setOf(SceneInput.LETTER, SceneInput.BOX, SceneInput.DIPLOMA)) Modifier.clickable(
                            enabled = pending == null, role = Role.Button) { selected?.let(finish) } else Modifier)
                        .semantics { contentDescription = scene.instruction }
                        .testTag("scene_gesture"))
                    if (hardwareInput) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(8.dp).testTag("scene_input_progress"))
                        Text(if (listening) if (scene.input == SceneInput.BLOW) "주변 소리 확인 후 불어 주세요" else "움직임을 기다리는 중" else "원할 때 입력을 시작할 수 있어요",
                            color = Color.White, modifier = Modifier.padding(top = 8.dp))
                        Button(enabled = pending == null, onClick = {
                            message = null; progress = 0f
                            if (listening) listening = false
                            else if (scene.input == SceneInput.BLOW && hardwareOverride == null && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                                permission.launch(Manifest.permission.RECORD_AUDIO)
                            else listening = true
                        }, modifier = Modifier.testTag("scene_start_input")) {
                            Text(if (listening) "입력 중지" else if (scene.input == SceneInput.BLOW) "마이크로 불기" else "움직임 감지 시작")
                        }
                    }
                    if (message != null) Text(message!!, color = Color(0xFFFFD49C), modifier = Modifier.padding(10.dp).semantics { liveRegion = LiveRegionMode.Polite })
                    // Same action through an accessible button, always present even without hardware or gesture support.
                    Button(onClick = { selected?.let(finish) }, enabled = pending == null && selected in available,
                        modifier = Modifier.fillMaxWidth().testTag("scene_action_button")) {
                        Text(if (scene.input == SceneInput.BLOW) "버튼으로 촛불 끄기" else "버튼으로 같은 행동 하기")
                    }
                }
                if (pending != null) Text("선택한 행동을 이어갑니다", color = Color(0xFFE6C77F), modifier = Modifier.padding(16.dp).testTag("scene_completed"))
                TextButton(onClick = onDismiss, enabled = pending == null, modifier = Modifier.testTag("scene_fallback")) {
                    Text("기존 선택지로 선택", color = Color.White, fontSize = 16.sp)
                }
            }
        }
    }
}

/** Inspected original 4:3 artwork and its object bounds share one viewport. No portrait crop or invented prop. */
@Composable
private fun DoljabiPicture(decision: DecisionUi, pending: String?, choose: (String) -> Unit) {
    val context=LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null) {
        value=withContext(Dispatchers.IO) { PixelAssetLoader.load(context,
            listOf(ImageCandidate("img_infant_toys_001","followup_20261120/img_infant_toys_001.png")),
            1448,1086,presentationOverride=ScenePresentation.EMPTY)?.bitmap }
    }
    val bounds=mapOf("A" to listOf(.32f,.43f,.18f,.20f), "B" to listOf(.38f,.62f,.25f,.20f), "C" to listOf(.51f,.43f,.18f,.20f))
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(4f/3f).testTag("doljabi_artwork")) {
            bitmap?.let { Image(it.asImageBitmap(),"돌상 위의 피아노 장난감, 판사봉, 5만 원권",Modifier.fillMaxSize()) }
            bounds.forEach { (id,b) ->
                val choice=decision.choices.firstOrNull{it.choiceId==id}
                Box(Modifier.offset(maxWidth*b[0],maxHeight*b[1]).width(maxWidth*b[2]).height(maxHeight*b[3]).heightIn(min=48.dp)
                    .border(2.dp,if(choice?.available==true) Color(0xFFE6C77F) else Color.Gray,RoundedCornerShape(6.dp))
                    .background(Color.White.copy(if(pending==id) .3f else .06f))
                    .clickable(enabled=bitmap!=null && pending==null && choice?.available==true,role=Role.Button){choose(id)}
                    .semantics{contentDescription=choice?.label.orEmpty()}.testTag("scene_object_$id"))
            }
        }
        if(bitmap==null) Text("그림을 준비 중이에요. 아래 버튼으로도 선택할 수 있어요",color=Color.White)
        decision.choices.forEach { choice ->
            TextButton(onClick={choose(choice.choiceId)},enabled=pending==null && choice.available,
                modifier=Modifier.fillMaxWidth().testTag("scene_object_button_${choice.choiceId}")) {
                Text(choice.label + if(!choice.available) " · ${choice.lockReason ?: "조건 미충족"}" else "",color=if(choice.available) Color.White else Color.LightGray)
            }
        }
    }
}

/** Code-drawn foreground layers. These are game objects, not fabricated app screenshots. */
@Composable
private fun SceneProp(kind: String, progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.graphicsLayer {
        if (kind == "diploma") translationY = progress * size.height * .25f
        if (kind == "capsule") rotationZ = kotlin.math.sin(progress * 12f) * 14f
        if (kind == "bicycle") rotationZ = (progress - .5f) * 18f
        if (kind in setOf("piano", "gavel", "money", "rings", "vow", "flowers")) {
            scaleX = 1f + progress * .18f; scaleY = scaleX
        }
    }) {
        val s = minOf(size.width, size.height) / 200f
        translate((size.width - 200*s)/2, (size.height - 200*s)/2) { scale(s, s, Offset.Zero) {
            val ink = Color(0xFF332C24); val paper = Color(0xFFFFF4D9); val gold = Color(0xFFE8BE60)
            fun rect(color: Color, x: Float, y: Float, w: Float, h: Float) = drawRect(color, Offset(x,y), Size(w,h))
            fun line(color: Color, a: Offset, b: Offset, width: Float = 4f) = drawLine(color,a,b,width)
            drawOval(Color.Black.copy(.3f), Offset(15f,175f), Size(170f,14f))
            when (kind) {
                "piano" -> {
                    rect(ink,12f,70f,176f,96f);rect(Color(0xFF984A38),16f,50f,168f,45f)
                    for (i in 0..6) rect(paper,18f+i*24,96f,21f,62f)
                    for (i in listOf(0,1,3,4,5)) rect(ink,33f+i*24,96f,12f,35f)
                }
                "gavel" -> {
                    rect(Color(0xFF835338),35f,152f,135f,18f)
                    rotate(-25f,Offset(105f,105f)) {
                        rect(Color(0xFF72432D),96f,64f,16f,95f);rect(Color(0xFFB38053),52f,44f,104f,45f)
                        rect(gold,60f,44f,9f,45f);rect(gold,139f,44f,9f,45f)
                    }
                }
                "money" -> {
                    rect(Color(0xFF9C8D43),8f,55f,184f,105f);rect(Color(0xFFF3DF9E),14f,61f,172f,93f)
                    drawCircle(Color(0xFFBB9B55),27f,Offset(130f,105f))
                    for(i in 0..3) line(Color(0xFF9C8D43),Offset(28f,80f+i*14),Offset(85f,80f+i*14),3f)
                }
                "cake" -> {
                    rect(Color(0xFFDC997F),25f,102f,150f,64f);rect(paper,25f,99f,150f,16f)
                    for(i in 0..4) {
                        rect(gold,44f+i*25,66f,7f,35f)
                        if(progress < 1f) drawOval(Color(0xFFFFAB37).copy(alpha=1-progress),Offset(40f+i*25,44f),Size(15f,24f))
                        else line(Color.LightGray,Offset(47f+i*25,61f),Offset(40f+i*25,45f),2f)
                    }
                }
                "diploma", "vow" -> {
                    rect(ink,35f,27f,135f,146f);rect(paper,39f,23f,127f,146f)
                    for(i in 0..4) line(Color(0xFFAF9C77),Offset(57f,53f+i*15),Offset(148f,53f+i*15),3f)
                    drawCircle(Color(0xFFB54343),14f,Offset(101f,139f))
                    if(kind=="diploma") { rect(Color(0xFFB54343),91f,145f,9f,36f);rect(gold,103f,145f,9f,36f) }
                }
                "rings" -> {
                    drawCircle(gold,43f,Offset(78f,115f),style=Stroke(10f));drawCircle(gold,43f,Offset(128f,115f),style=Stroke(10f))
                    val diamond=Path().apply{moveTo(128f,39f);lineTo(145f,58f);lineTo(128f,78f);lineTo(111f,58f);close()}
                    drawPath(diamond,paper)
                }
                "flowers" -> {
                    for(i in 0..4) {
                        val x=42f+i*29; line(Color(0xFF7C9C69),Offset(x,80f),Offset(100f,169f),5f)
                        drawCircle(Color(0xFFE8A1AA),22f,Offset(x,67f+(i%2)*18));drawCircle(gold,7f,Offset(x,67f+(i%2)*18))
                    }
                }
                "letter" -> {
                    rect(paper,20f,70f,160f,96f)
                    val flap=Path().apply{moveTo(20f,70f);lineTo(100f,if(progress>0)70f-progress*65 else 122f);lineTo(180f,70f);close()}
                    drawPath(flap,Color(0xFFE3CBA2));line(ink,Offset(20f,70f),Offset(100f,122f),2f)
                }
                "door" -> {
                    rect(ink,35f,15f,135f,165f)
                    rect(Color(0xFFAE7C50),40f+progress*110,20f,125f*(1-progress*.85f),155f)
                    drawCircle(gold,7f,Offset(141f+progress*20,103f))
                }
                "box" -> {
                    rect(Color(0xFFAC7849),25f,83f,150f,88f);rect(Color(0xFFC9955C),25f,80f-progress*65,150f,22f)
                    rect(paper,75f,115f,50f,25f)
                }
                "capsule" -> {
                    rect(Color(0xFF993F38),40f,95f,120f,75f)
                    drawCircle(Color(0xFFBFD8CF),58f,Offset(100f,75f));drawCircle(gold,15f,Offset(85f,77f));drawCircle(paper,13f,Offset(121f,64f))
                    line(ink,Offset(75f,128f),Offset(125f,128f),10f)
                }
                "bicycle" -> {
                    drawCircle(ink,33f,Offset(46f,138f),style=Stroke(6f));drawCircle(ink,33f,Offset(156f,138f),style=Stroke(6f))
                    val frame=Path().apply{moveTo(46f,138f);lineTo(80f,85f);lineTo(110f,138f);close();moveTo(80f,85f);lineTo(134f,85f);lineTo(110f,138f);moveTo(134f,85f);lineTo(156f,138f)}
                    drawPath(frame,Color(0xFFD2964F),style=Stroke(7f));line(ink,Offset(122f,64f),Offset(140f,68f));line(ink,Offset(63f,77f),Offset(86f,77f))
                }
            }
        } }
    }
}
