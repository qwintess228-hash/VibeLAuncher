package com.origin.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: AppInfo,
    onClick: (Rect) -> Unit,
    onLong: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Int = 56,
    label: Boolean = true
) {
    var rect by remember { mutableStateOf(Rect.Zero) }
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = { onClick(rect) }, onLongClick = onLong)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            bitmap = app.icon.asImageBitmap(),
            contentDescription = app.label,
            modifier = Modifier.size(iconSize.dp).onGloballyPositioned { rect = it.boundsInRoot() }
        )
        if (label) {
            Text(
                app.label,
                modifier = Modifier.padding(top = 4.dp),
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 6f))
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderIcon(
    item: HomeItem.FolderItem,
    circle: Boolean,
    onClick: (Rect) -> Unit,
    onLong: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rect by remember { mutableStateOf(Rect.Zero) }
    val shape = if (circle) CircleShape else RoundedCornerShape(26)
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = { onClick(rect) }, onLongClick = onLong)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(56.dp)
                .onGloballyPositioned { rect = it.boundsInRoot() }
                .clip(shape)
                .background(Color.White.copy(alpha = 0.28f))
                .padding(6.dp)
        ) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                item.apps.take(9).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { a ->
                            Image(bitmap = a.icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
        Text(
            item.folder.name,
            modifier = Modifier.padding(top = 4.dp),
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 6f))
        )
    }
}

@Composable
fun FolderOverlay(
    folder: Folder,
    apps: List<AppInfo>,
    from: Rect,
    progress: () -> Float,
    root: IntSize,
    circle: Boolean,
    onClose: () -> Unit,
    onOpen: (AppInfo, Rect) -> Unit,
    onLong: (AppInfo) -> Unit,
    onRename: (String) -> Unit
) {
    val d = LocalDensity.current
    val dens = d.density
    val rootHdp = root.height / dens
    val rows = ceil(apps.size / 3.0).toInt().coerceAtLeast(1)
    val panelW = (root.width / dens) * 0.88f
    val panelH = min(76f + rows * 104f + 16f, rootHdp * 0.7f)
    val toL = (root.width - panelW * dens) / 2f
    val toT = (root.height - panelH * dens) / 2f

    val raw = progress()
    val p = raw.coerceIn(0f, 1f)
    val l = mix(from.left, toL, raw)
    val t = mix(from.top, toT, raw)
    val w = mix(from.width, panelW * dens, raw).coerceAtLeast(1f)
    val h = mix(from.height, panelH * dens, raw).coerceAtLeast(1f)
    val startRadius = if (circle) min(from.width, from.height) / 2f else from.width * 0.26f
    val radius = mix(startRadius, 32f * dens, raw).coerceAtLeast(0f)

    var name by remember(folder.id) { mutableStateOf(folder.name) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.3f * p))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
    ) {
        Box(
            Modifier
                .offset { IntOffset(l.roundToInt(), t.roundToInt()) }
                .size(with(d) { w.toDp() }, with(d) { h.toDp() })
                .clip(RoundedCornerShape(with(d) { radius.toDp() }))
                .background(Color(0xFF2B2B30).copy(alpha = 0.55f + 0.3f * p))
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .requiredSize(panelW.dp, panelH.dp)
                    .graphicsLayer {
                        val s = mix(0.6f, 1f, p)
                        scaleX = s
                        scaleY = s
                        alpha = ((p - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    }
                    .padding(16.dp)
            ) {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it; onRename(it) },
                    singleLine = true,
                    cursorBrush = SolidColor(Color.White),
                    textStyle = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    items(apps, key = { it.key }) { a ->
                        AppIcon(a, { r -> onOpen(a, r) }, { onLong(a) }, iconSize = 60)
                    }
                }
            }
        }
    }
}

@Composable
fun StyleControls(shape: IconShape, tint: Boolean, onShape: (IconShape) -> Unit, onTint: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = shape == IconShape.CIRCLE, onClick = { onShape(IconShape.CIRCLE) }, label = { Text("Круг") })
            FilterChip(selected = shape == IconShape.ROUNDED, onClick = { onShape(IconShape.ROUNDED) }, label = { Text("Скругленный квадрат") })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Автопокрас иконок", Modifier.weight(1f))
            Switch(checked = tint, onCheckedChange = onTint)
        }
    }
}

@Composable
fun WelcomeCard(
    visible: Boolean,
    shape: IconShape,
    tint: Boolean,
    onShape: (IconShape) -> Unit,
    onTint: (Boolean) -> Unit,
    onMakeDefault: () -> Unit,
    onSkip: () -> Unit
) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(visible) { a.animateTo(if (visible) 1f else 0f, spring(0.6f, 300f)) }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = a.value.coerceIn(0f, 1f) }
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.graphicsLayer {
                val s = 0.8f + 0.2f * a.value
                scaleX = s
                scaleY = s
            },
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            tonalElevation = 6.dp
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Привет", fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Text("Настрой стиль иконок и сделай Origin Launcher основным.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val samples = listOf(Color(0xFF4F8CFF) to "A", Color(0xFFFF7A59) to "B", Color(0xFF34C38F) to "C")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    samples.forEach { s ->
                        Box(
                            Modifier
                                .size(60.dp)
                                .clip(if (shape == IconShape.CIRCLE) CircleShape else RoundedCornerShape(26))
                                .background(if (tint) s.first.copy(alpha = 0.2f) else s.first),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(s.second, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = if (tint) s.first else Color.White)
                        }
                    }
                }
                StyleControls(shape, tint, onShape, onTint)
                Button(onClick = onMakeDefault, modifier = Modifier.fillMaxWidth()) { Text("Сделать основным лаунчером") }
                TextButton(onClick = onSkip, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Пропустить пока") }
            }
        }
    }
}

@Composable
fun ActionMenu(title: String, actions: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 300.dp).padding(24.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(title, Modifier.padding(12.dp), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                actions.forEach { act ->
                    TextButton(onClick = { act.second(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                        Text(act.first, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
fun AppMenu(app: AppInfo, extra: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val shortcuts = remember(app) { launchShortcuts(ctx, app) }
    val actions = ArrayList<Pair<String, () -> Unit>>()
    shortcuts.take(5).forEach { s ->
        val title = (s.shortLabel ?: s.id).toString()
        actions.add(Pair<String, () -> Unit>(title, { startShortcut(ctx, s) }))
    }
    actions.addAll(extra)
    actions.add(Pair<String, () -> Unit>("О приложении", { openAppInfo(ctx, app) }))
    ActionMenu(app.label, actions, onDismiss)
}
