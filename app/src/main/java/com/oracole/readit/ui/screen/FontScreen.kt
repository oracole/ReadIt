package com.oracole.readit.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oracole.readit.data.FontRepository
import com.oracole.readit.ui.theme.UiFont
import com.oracole.readit.ui.theme.UiFonts
import com.oracole.readit.util.Notify
import kotlinx.coroutines.launch

/**
 * 字体
 *
 * 顶部不再区分界面/阅读，整个页面只做两件事：点字体看预览，再点底部按钮设为界面或阅读字体。
 * 进入页面不显示底部操作条；选中候选字体后按词汇多选底栏的弹簧参数滑入，设置成功后 Snackbar 提示。
 * 当前已应用的界面/阅读字体在对应行右侧用小标签标出，导入字体自动成为候选，删除时同步清理。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontScreen(
    uiFont: UiFont,
    readingFont: UiFont,
    onPickUi: (UiFont) -> Unit,
    onPickReading: (UiFont) -> Unit,
    onFontsChanged: (List<UiFont.Custom>) -> Unit,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val repo = remember { FontRepository(ctx) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var customs by remember {
        mutableStateOf(repo.list().map { UiFont.Custom(it.fileName, it.displayName) })
    }
    var candidate by remember { mutableStateOf<UiFont?>(null) }
    // 退出动画期间 candidate 已置空，仍要用上一次选中的名字撑住内容
    var lastSelected by remember { mutableStateOf<UiFont?>(null) }
    var importing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<UiFont.Custom?>(null) }

    val previewFont = candidate ?: uiFont
    val family: FontFamily? = remember(previewFont, customs) {
        UiFonts.familyOf(ctx, previewFont)
    }

    fun selectFont(f: UiFont) {
        candidate = f
        lastSelected = f
    }

    fun notifyApplied(kind: String, f: UiFont) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = "已设为${kind}字体：" + f.label,
                duration = SnackbarDuration.Short
            )
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            val r = repo.import(uri)
            importing = false
            r.fold(
                onSuccess = { f ->
                    UiFonts.invalidate()
                    customs = repo.list().map { UiFont.Custom(it.fileName, it.displayName) }
                    onFontsChanged(customs)
                    // 导入后自动成为候选，再由底部按钮决定设为哪一档
                    selectFont(UiFont.Custom(f.fileName, f.displayName))
                    Notify.show("已导入 " + f.displayName)
                },
                onFailure = { Notify.show(it.message ?: "导入失败") }
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars.only(WindowInsetsSides.Top),
        topBar = {
            TopAppBar(
                title = { Text("字体") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) { data ->
                Snackbar(
                    shape = RoundedCornerShape(8.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            data.visuals.message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        bottomBar = {
            // 与词汇页多选底栏一致：位移不过冲，淡入淡出略快
            val sp = spring<IntOffset>(dampingRatio = 1f, stiffness = 700f)
            val fade = spring<Float>(dampingRatio = 1f, stiffness = 900f)
            AnimatedVisibility(
                visible = candidate != null,
                enter = slideInVertically(sp) { h -> h } + fadeIn(fade),
                exit = slideOutVertically(sp) { h -> h } + fadeOut(fade)
            ) {
                val shown = candidate ?: lastSelected
                if (shown != null) {
                    FontSetBar(
                        selected = shown,
                        uiFont = uiFont,
                        readingFont = readingFont,
                        actionsEnabled = candidate != null,
                        onSetUi = {
                            val f = candidate
                            if (f != null && f != uiFont) {
                                onPickUi(f)
                                notifyApplied("界面", f)
                            }
                        },
                        onSetReading = {
                            val f = candidate
                            if (f != null && f != readingFont) {
                                onPickReading(f)
                                notifyApplied("阅读", f)
                            }
                        }
                    )
                }
            }
        }
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            FontPreview(family, previewFont.label)

            Spacer(Modifier.height(20.dp))
            SectionLabel("系统与内置")
            FontBlock {
                UiFont.builtIn.forEachIndexed { i, f ->
                    if (i > 0) BlockDivider()
                    FontRow(
                        font = f,
                        selected = candidate == f,
                        isUiFont = f == uiFont,
                        isReadingFont = f == readingFont,
                        onClick = { selectFont(f) }
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionLabel("我的字体")
            FontBlock {
                customs.forEachIndexed { i, f ->
                    if (i > 0) BlockDivider()
                    FontRow(
                        font = f,
                        selected = candidate == f,
                        isUiFont = f == uiFont,
                        isReadingFont = f == readingFont,
                        onClick = { selectFont(f) },
                        onDelete = { pendingDelete = f }
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Surface(
                onClick = {
                    picker.launch(arrayOf(
                        "font/ttf", "font/otf", "application/x-font-ttf",
                        "application/x-font-opentype", "*/*"
                    ))
                },
                enabled = !importing,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth().height(40.dp)
            ) {
                Row(
                    Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (importing) {
                        CircularProgressIndicator(
                            Modifier.size(18.dp), strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "导入中",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "导入字体",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "支持 .ttf 和 .otf 文件",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除字体") },
            text = { Text("删除后这个字体文件也会一起删掉，确定删除「" + target.displayName + "」？") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repo.remove(target.fileName)
                        UiFonts.invalidate()
                        customs = repo.list().map { UiFont.Custom(it.fileName, it.displayName) }
                        onFontsChanged(customs)
                        if (candidate == target) candidate = null
                        if (uiFont == target) onPickUi(UiFont.System)
                        if (readingFont == target) onPickReading(UiFont.Serif)
                        pendingDelete = null
                    }
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}

/** 底部操作条：把当前候选字体设为界面字体或阅读字体。 */
@Composable
private fun FontSetBar(
    selected: UiFont,
    uiFont: UiFont,
    readingFont: UiFont,
    actionsEnabled: Boolean,
    onSetUi: () -> Unit,
    onSetReading: () -> Unit
) {
    val uiSame = selected == uiFont
    val readingSame = selected == readingFont
    val cp = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    Surface(tonalElevation = 3.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onSetUi,
                enabled = actionsEnabled && !uiSame,
                modifier = Modifier.weight(1f),
                contentPadding = cp
            ) {
                Text(
                    if (uiSame) "已是界面字体" else "设为界面字体",
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelLarge
                )
            }
            FilledTonalButton(
                onClick = onSetReading,
                enabled = actionsEnabled && !readingSame,
                modifier = Modifier.weight(1f),
                contentPadding = cp
            ) {
                Text(
                    if (readingSame) "已是阅读字体" else "设为阅读字体",
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

/**
 * 字体样张
 *
 * 无边框展示当前字体效果；固定每一行的高度，切换字体只换字形不改变排版尺寸。
 * 第一行放大，因为骨、关、直、令在日文和简体里差别只有几个像素。
 */
@Composable
private fun FontPreview(family: FontFamily?, fontName: String) {
    val colors = MaterialTheme.colorScheme
    val secondary = colors.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().height(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("预览", style = MaterialTheme.typography.labelSmall, color = secondary)
            Text(
                fontName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                "关令直骨",
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 40.sp,
                    lineHeight = 48.sp,
                    fontFamily = family,
                    letterSpacing = 2.sp
                ),
                color = colors.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(7.dp))
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
        Spacer(Modifier.height(9.dp))
        Text(
            "The quick brown fox jumps over the lazy dog",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp, lineHeight = 20.sp, fontFamily = family
            ),
            color = secondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(20.dp)
        )
        Spacer(Modifier.height(5.dp))
        Text(
            "無邊落木蕭蕭下，不盡長江滾滾來。",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.5.sp, lineHeight = 22.sp, fontFamily = family
            ),
            color = colors.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(22.dp)
        )
        Text(
            "萬里悲秋常作客，百年多病獨登臺。",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.5.sp, lineHeight = 22.sp, fontFamily = family
            ),
            color = secondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(22.dp)
        )
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
    )
}

/** 整块字体列表容器：圆角、统一底色，行间用细横线分隔 */
@Composable
private fun FontBlock(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        content = content
    )
}

@Composable
private fun BlockDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 18.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

/**
 * 一行字体选项
 *
 * 左侧用该字体的 Aa 缩略预览，行右侧「界面」「阅读」标出当前已应用的字体；
 * 选中态用透明度渐变的 secondaryContainer 底色（避免向 Transparent 动画时闪黑），
 * 勾号用 Canvas 描边逐笔画出；标签切换用横向展开/收起 + 淡入淡出。
 */
@Composable
private fun FontRow(
    font: UiFont,
    selected: Boolean,
    isUiFont: Boolean,
    isReadingFont: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val sampleFamily = remember(font) {
        when (font) {
            UiFont.System -> FontFamily.SansSerif
            UiFont.FiraCode -> FontFamily.Monospace
            UiFont.Serif -> FontFamily.Serif
            is UiFont.Custom -> UiFonts.familyOf(ctx, font)
        }
    }
    // 用 0→1 的进度同时驱动底色透明度和文字颜色，避免 Color.Transparent 插值经过黑色
    val sel by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "fontRowSel"
    )
    val bg = colors.secondaryContainer.copy(alpha = sel)
    val nameColor = lerp(colors.onSurface, colors.onSecondaryContainer, sel)
    val contentColor = lerp(colors.onSurfaceVariant, colors.onSecondaryContainer, sel)
    val descColor = contentColor.copy(alpha = 1f - 0.22f * sel)
    Row(
        Modifier
            .fillMaxWidth()
            .height(66.dp)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(36.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Aa",
                fontFamily = sampleFamily,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = if (font == UiFont.FiraCode) FontWeight.Normal else FontWeight.Medium,
                color = contentColor,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                font.label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = nameColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                font.desc,
                style = MaterialTheme.typography.bodySmall,
                color = descColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // 标签常驻组合，显隐时横向伸缩 + 淡入淡出，切换后不再整块闪现
        // 右侧留 4dp，避免 tag 贴到卡片边缘太靠右
        Row(
            modifier = Modifier.padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = isUiFont,
                enter = fadeIn(tween(160)) + expandHorizontally(
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.End
                ) + scaleIn(
                    initialScale = 0.8f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ),
                exit = fadeOut(tween(120)) + shrinkHorizontally(
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.End
                ) + scaleOut(targetScale = 0.8f, animationSpec = tween(120))
            ) {
                Box(Modifier.padding(start = 6.dp)) {
                    FontTag("界面")
                }
            }
            AnimatedVisibility(
                visible = isReadingFont,
                enter = fadeIn(tween(160)) + expandHorizontally(
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.End
                ) + scaleIn(
                    initialScale = 0.8f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ),
                exit = fadeOut(tween(120)) + shrinkHorizontally(
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.End
                ) + scaleOut(targetScale = 0.8f, animationSpec = tween(120))
            ) {
                Box(Modifier.padding(start = 4.dp)) {
                    FontTag("阅读")
                }
            }
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除",
                    modifier = Modifier.size(20.dp),
                    tint = colors.error
                )
            }
        }
        // 勾号：先横向让出位置，再在内部逐笔画出
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(tween(120)) + expandHorizontally(
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                expandFrom = Alignment.End
            ) + scaleIn(
                initialScale = 0.8f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ),
            exit = fadeOut(tween(100)) + shrinkHorizontally(
                animationSpec = tween(160, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.End
            ) + scaleOut(targetScale = 0.8f, animationSpec = tween(100))
        ) {
            Box(
                Modifier.padding(start = 4.dp).size(22.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedCheck(tint = colors.primary)
            }
        }
    }
}

/** 逐笔描出来的勾号：进入组合时从起点画到终点。 */
@Composable
private fun AnimatedCheck(tint: Color) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
        )
    }
    Canvas(Modifier.size(22.dp)) {
        val p = progress.value
        if (p <= 0f) return@Canvas
        val w = size.width
        val h = size.height
        val p0 = Offset(w * 0.20f, h * 0.52f)
        val p1 = Offset(w * 0.42f, h * 0.73f)
        val p2 = Offset(w * 0.82f, h * 0.28f)
        val len1 = (p1 - p0).getDistance()
        val len2 = (p2 - p1).getDistance()
        val drawn = (len1 + len2) * p.coerceIn(0f, 1f)
        val path = Path().apply {
            moveTo(p0.x, p0.y)
            if (drawn <= len1) {
                val f = if (len1 == 0f) 0f else drawn / len1
                lineTo(p0.x + (p1.x - p0.x) * f, p0.y + (p1.y - p0.y) * f)
            } else {
                lineTo(p1.x, p1.y)
                val f = if (len2 == 0f) 0f else ((drawn - len1) / len2).coerceIn(0f, 1f)
                lineTo(p1.x + (p2.x - p1.x) * f, p1.y + (p2.y - p1.y) * f)
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

/** 行内小标签：标出这一行当前是界面字体还是阅读字体，实心主色与选中行拉开对比。 */
@Composable
private fun FontTag(text: String) {
    val colors = MaterialTheme.colorScheme
    Text(
        text,
        fontSize = 10.5.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.onPrimary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(colors.primary)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}
