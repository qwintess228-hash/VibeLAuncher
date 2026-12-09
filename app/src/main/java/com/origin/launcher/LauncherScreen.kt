package com.origin.launcher

import android.app.Activity
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val motion = spring<Float>(dampingRatio = 0.85f, stiffness = 450f)

@Composable
fun LauncherRoot(vm: LauncherViewModel, homeSignal: Int) {
    val ctx = LocalContext.current
    val activity = ctx as ComponentActivity
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val apps by vm.apps.collectAsState()
    val layout = vm.layout
    val resolved = remember(apps, layout) { resolveLayout(apps, layout) }
    val circle = vm.shape == IconShape.CIRCLE

    var isDefault by remember { mutableStateOf(isDefaultLauncher(ctx)) }
    var skipped by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }
    var menuFolder by remember { mutableStateOf<Folder?>(null) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    val welcomeP = remember { Animatable(0f) }
    val openP = remember { Animatable(0f) }
    val drawerP = remember { Animatable(0f) }
    val folderP = remember { Animatable(0f) }
    var openApp by remember { mutableStateOf<AppInfo?>(null) }
    var openRect by remember { mutableStateOf(Rect.Zero) }
    var openJob by remember { mutableStateOf<Job?>(null) }
    var folderId by remember { mutableStateOf<String?>(null) }
    var folderRect by remember { mutableStateOf(Rect.Zero) }
    var folderJob by remember { mutableStateOf<Job?>(null) }

    val showWelcome = !isDefault && !skipped
    LaunchedEffect(showWelcome) { welcomeP.animateTo(if (showWelcome) 1f else 0f, motion) }
    LaunchedEffect(apps) { vm.ensureLayout(apps) }

    fun blurDp(): Float = max(max(welcomeP.value * 20f, openP.value * 24f), max(drawerP.value * 16f, folderP.value * 18f))

    LaunchedEffect(Unit) {
        snapshotFlow { blurDp() }.collect { dp ->
            if (Build.VERSION.SDK_INT >= 31) {
                activity.window.setBackgroundBlurRadius((dp * density.density).toInt().coerceAtLeast(0))
            }
        }
    }

    fun showFolder(id: String, rect: Rect) {
        folderJob?.cancel()
        folderId = id
        folderRect = rect
        folderJob = scope.launch { folderP.animateTo(1f, motion) }
    }

    fun hideFolder() {
        if (folderId == null) return
        folderJob?.cancel()
        folderJob = scope.launch {
            folderP.animateTo(0f, motion)
            folderId = null
        }
    }

    val folderItem = resolved.items.filterIsInstance<HomeItem.FolderItem>().firstOrNull { it.folder.id == folderId }
    LaunchedEffect(folderItem, folderId) {
        if (folderId != null && folderItem == null) {
            folderJob?.cancel()
            folderP.snapTo(0f)
            folderId = null
        }
    }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                isDefault = isDefaultLauncher(ctx)
                if (openP.value > 0f) {
                    openJob?.cancel()
                    openJob = scope.launch { openP.animateTo(0f, motion) }
                }
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(homeSignal) {
        if (homeSignal > 0) {
            quick = false
            menuApp = null
            menuFolder = null
            hideFolder()
            drawerP.animateTo(0f, motion)
        }
    }

    BackHandler(enabled = drawerP.value > 0.05f || quick || menuApp != null || menuFolder != null || folderId != null) {
        when {
            menuApp != null -> menuApp = null
            menuFolder != null -> menuFolder = null
            quick -> quick = false
            folderId != null -> hideFolder()
            else -> scope.launch { drawerP.animateTo(0f, motion) }
        }
        Unit
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        isDefault = isDefaultLauncher(ctx)
        if (!isDefault && res.resultCode != Activity.RESULT_OK) openHomeSettings(ctx)
    }

    fun startOpen(app: AppInfo, rect: Rect) {
        openJob?.cancel()
        openApp = app
        openRect = rect
        openJob = scope.launch {
            var launched = false
            openP.animateTo(1f, motion) {
                if (!launched && value >= 0.65f) {
                    launched = true
                    launchApp(ctx, app)
                }
            }
        }
    }

    val h = rootSize.height.toFloat().coerceAtLeast(1f)
    val tracker = remember { VelocityTracker() }

    Box(Modifier.fillMaxSize().onSizeChanged { rootSize = it }) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = mix(1f, 0.92f, openP.value) * mix(1f, 0.95f, folderP.value.coerceIn(0f, 1f))
                    scaleX = s
                    scaleY = s
                }
                .blur(blurDp().dp)
                .pointerInput(h) {
                    var p = 0f
                    var total = 0f
                    fun finish() {
                        val v = tracker.calculateVelocity().y
                        if (total > 80f && drawerP.value < 0.05f) {
                            expandNotifications(ctx)
                            return
                        }
                        if (total >= 0f && drawerP.value < 0.01f) return
                        val open = v < -700f || (v < 700f && drawerP.value > 0.4f)
                        scope.launch { drawerP.animateTo(if (open) 1f else 0f, motion, initialVelocity = -v / h) }
                    }
                    detectVerticalDragGestures(
                        onDragStart = {
                            tracker.resetTracking()
                            total = 0f
                            p = drawerP.value
                        },
                        onDragEnd = { finish() },
                        onDragCancel = { finish() },
                        onVerticalDrag = { c, dy ->
                            tracker.addPosition(c.uptimeMillis, c.position)
                            total += dy
                            if (total < 0f || p > 0f) {
                                p = (p - dy / h).coerceIn(0f, 1f)
                                val target = p
                                scope.launch { drawerP.snapTo(target) }
                            }
                            c.consume()
                        }
                    )
                }
        ) {
            Desktop(
                res = resolved,
                circle = circle,
                onOpen = { a, r -> startOpen(a, r) },
                onFolder = { item, r -> showFolder(item.folder.id, r) },
                onLongApp = { menuApp = it },
                onLongFolder = { menuFolder = it },
                onQuick = { quick = !quick }
            )
        }

        AppDrawer(
            apps = apps,
            progress = { drawerP.value },
            onClose = { scope.launch { drawerP.animateTo(0f, motion) } },
            onOpen = { a, r -> startOpen(a, r) },
            onLong = { menuApp = it }
        )

        if (folderItem != null && folderP.value > 0.001f) {
            FolderOverlay(
                folder = folderItem.folder,
                apps = folderItem.apps,
                from = folderRect,
                progress = { folderP.value },
                root = rootSize,
                circle = circle,
                onClose = { hideFolder() },
                onOpen = { a, r -> startOpen(a, r) },
                onLong = { menuApp = it },
                onRename = { vm.rename(folderItem.folder.id, it) }
            )
        }

        val app = openApp
        if (app != null && openP.value > 0.001f) {
            val p = openP.value
            val r = openRect
            val l = mix(r.left, 0f, p)
            val t = mix(r.top, 0f, p)
            val w = mix(r.width, rootSize.width.toFloat(), p)
            val hh = mix(r.height, h, p)
            val startRadius = if (circle) min(r.width, r.height) / 2f else r.width * 0.26f
            val rad = mix(startRadius, 0f, p).coerceAtLeast(0f)
            Box(
                Modifier
                    .offset { IntOffset(l.roundToInt(), t.roundToInt()) }
                    .size(with(density) { w.coerceAtLeast(1f).toDp() }, with(density) { hh.coerceAtLeast(1f).toDp() })
                    .clip(RoundedCornerShape(with(density) { rad.toDp() }))
                    .background(Color(app.dominantColor))
            ) {
                Image(
                    bitmap = app.icon.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.Center).size(56.dp).alpha((1f - p * 1.6f).coerceIn(0f, 1f))
                )
            }
        }

        if (quick) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { quick = false }
            ) {
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp).widthIn(max = 320.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ) {
                    Box(Modifier.padding(16.dp)) {
                        StyleControls(vm.shape, vm.autoTint, { vm.update(newShape = it) }, { vm.update(newTint = it) })
                    }
                }
            }
        }

        val ma = menuApp
        if (ma != null) {
            val inFolder = layout.folders.any { ma.key in it.keys }
            val extra = ArrayList<Pair<String, () -> Unit>>()
            if (inFolder) {
                extra.add(Pair<String, () -> Unit>("Убрать из папки", { vm.removeFromFolder(ma.key) }))
            } else {
                extra.add(Pair<String, () -> Unit>("В новую папку", { vm.addToFolder(ma.key, null) }))
                layout.folders.take(3).forEach { f ->
                    extra.add(Pair<String, () -> Unit>("В папку «" + f.name + "»", { vm.addToFolder(ma.key, f.id) }))
                }
            }
            AppMenu(ma, extra) { menuApp = null }
        }

        val mf = menuFolder
        if (mf != null) {
            ActionMenu(mf.name, listOf(Pair<String, () -> Unit>("Расформировать папку", { vm.dissolve(mf.id) }))) { menuFolder = null }
        }

        if (showWelcome || welcomeP.value > 0.01f) {
            WelcomeCard(
                visible = showWelcome,
                shape = vm.shape,
                tint = vm.autoTint,
                onShape = { vm.update(newShape = it) },
                onTint = { vm.update(newTint = it) },
                onMakeDefault = {
                    val i = buildRoleIntent(ctx)
                    if (i != null) {
                        try {
                            roleLauncher.launch(i)
                        } catch (e: Exception) {
                            openHomeSettings(ctx)
                        }
                    } else {
                        openHomeSettings(ctx)
                    }
                },
                onSkip = { skipped = true }
            )
        }
    }
}

@Composable
private fun Desktop(
    res: Resolved,
    circle: Boolean,
    onOpen: (AppInfo, Rect) -> Unit,
    onFolder: (HomeItem.FolderItem, Rect) -> Unit,
    onLongApp: (AppInfo) -> Unit,
    onLongFolder: (Folder) -> Unit,
    onQuick: () -> Unit
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onQuick) {
                Icon(Icons.Default.Settings, contentDescription = "Быстрые настройки", tint = Color.White)
            }
        }
        HomeGrid(res.items, circle, onOpen, onFolder, onLongApp, onLongFolder, Modifier.weight(1f))
        Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            shape = RoundedCornerShape(32.dp),
            color = Color.White.copy(alpha = 0.22f)
        ) {
            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                res.dock.forEach { a ->
                    AppIcon(a, { r -> onOpen(a, r) }, { onLongApp(a) }, label = false)
                }
            }
        }
    }
}

@Composable
private fun HomeGrid(
    items: List<HomeItem>,
    circle: Boolean,
    onOpen: (AppInfo, Rect) -> Unit,
    onFolder: (HomeItem.FolderItem, Rect) -> Unit,
    onLongApp: (AppInfo) -> Unit,
    onLongFolder: (Folder) -> Unit,
    modifier: Modifier = Modifier
) {
    val cols = 4
    val rows = 5
    val perPage = cols * rows
    val pageCount = max(1, ceil(items.size / perPage.toDouble()).toInt())
    val pager = rememberPagerState(pageCount = { pageCount })
    Column(modifier) {
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            val slice = items.drop(page * perPage).take(perPage)
            Column(Modifier.fillMaxSize()) {
                for (r in 0 until rows) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        for (c in 0 until cols) {
                            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                val item = slice.getOrNull(r * cols + c)
                                if (item is HomeItem.AppItem) {
                                    AppIcon(item.app, { rect -> onOpen(item.app, rect) }, { onLongApp(item.app) })
                                } else if (item is HomeItem.FolderItem) {
                                    FolderIcon(item, circle, { rect -> onFolder(item, rect) }, { onLongFolder(item.folder) })
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.Center) {
            for (i in 0 until pageCount) {
                val sel = i == pager.currentPage
                Box(
                    Modifier
                        .padding(3.dp)
                        .size(if (sel) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (sel) 0.95f else 0.45f))
                )
            }
        }
    }
}

@Composable
private fun AppDrawer(
    apps: List<AppInfo>,
    progress: () -> Float,
    onClose: () -> Unit,
    onOpen: (AppInfo, Rect) -> Unit,
    onLong: (AppInfo) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    val kb = LocalSoftwareKeyboardController.current
    val opened by remember { derivedStateOf { progress() > 0.95f } }
    LaunchedEffect(opened) {
        if (opened) {
            try {
                focus.requestFocus()
            } catch (e: Exception) {
            }
        } else {
            query = ""
            fm.clearFocus()
            kb?.hide()
        }
    }
    val list = remember(apps, query) { apps.filter { it.label.contains(query, ignoreCase = true) } }
    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = (1f - progress()) * size.height
                alpha = progress().coerceIn(0f, 1f)
            }
            .background(Color.Black.copy(alpha = 0.35f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total > 120f) onClose() },
                    onVerticalDrag = { _, dy -> total += dy }
                )
            }
    ) {
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp).focusRequester(focus),
            placeholder = { Text("Поиск приложений") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = Color.White.copy(alpha = 0.8f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.7f),
                focusedTextColor = Color.Black,
                unfocusedTextColor = Color.Black
            )
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
        ) {
            items(list, key = { it.key }) { a ->
                AppIcon(a, { r -> onOpen(a, r) }, { onLong(a) })
            }
        }
    }
}
