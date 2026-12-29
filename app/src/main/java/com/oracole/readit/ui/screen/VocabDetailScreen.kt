package com.oracole.readit.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import kotlinx.coroutines.launch
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oracole.readit.data.VocabItem
import com.oracole.readit.ui.component.AiRootBlock
import com.oracole.readit.ui.component.AiColloBlock
import com.oracole.readit.ui.component.AiExampleBlock
import com.oracole.readit.ui.component.AiPhoneticBlock
import com.oracole.readit.ui.component.AiAnswerCard
import androidx.compose.material.icons.outlined.ContentCopy
import com.oracole.readit.util.Notify
import com.oracole.readit.util.formatRelative

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun VocabDetailScreen(
    item: VocabItem,
    onBack: () -> Unit,
    onToggleKnown: () -> Unit,
    onRemove: () -> Unit,
    onSpeak: () -> Unit,
    onOpenContext: (articleId: Long, sentence: String, word: String) -> Unit,
    /** 问 AI：传入问题，返回回答；null 表示失败 */
    /** 四项返回 String；自由输入返回 SearchAnswer */
    onAsk: suspend (question: String) -> Any? = { null },
    /** 读这个词的问 AI 历史，最新的在前 */
    loadAsks: suspend (word: String)
        -> List<com.oracole.readit.data.VocabRepository.AskRecord> = { emptyList() },
    /** 存一条问答，返回新记录 id */
    addAsk: suspend (word: String, question: String, answer: String) -> Long =
        { _, _, _ -> 0L },
    /** 删一条 */
    deleteAsk: suspend (id: Long) -> Unit = { }
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    // 问 AI
    var asking by remember { mutableStateOf(false) }
    var askInput by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    // 问答历史：最新的在最前，默认全部折叠
    var asks by remember { mutableStateOf<List<com.oracole.readit.data.VocabRepository.AskRecord>>(emptyList()) }
    var expandedAsk by remember { mutableStateOf<Long?>(null) }
    var pendingDeleteAsk by remember {
        mutableStateOf<com.oracole.readit.data.VocabRepository.AskRecord?>(null)
    }
    LaunchedEffect(item.displayWord) { asks = loadAsks(item.displayWord) }

    fun runAsk(q: String) {
        if (q.isBlank() || asking) return
        asking = true
        scope.launch {
            val r = onAsk(q)
            // 拿到回答就落库。存的是渲染后的纯文本
            // 下次进来直接显示，不用重新解析结构化对象
            val text = askToPlain(r)
            if (text != null) {
                // addAsk 返回新记录 id，用它把这条展开，
                // 刚问完就该看到答案，不该再点一下
                val newId = addAsk(item.displayWord, askLabel(q), text)
                // 新记录先以折叠态进入列表，下一帧再展开，
                // 否则首帧就是展开态，展开动画不会播放，答案会瞬间闪现
                expandedAsk = null
                asks = loadAsks(item.displayWord)
                asking = false
                withFrameNanos { }
                expandedAsk = newId
            } else {
                // 失败不入库，给个提示，静默失败会让人以为没反应
                Notify.show("没有拿到回答，请稍后再试")
                asking = false
            }
        }
    }

    // edge-to-edge 下键盘不会自动避让，必须显式加，否则问 AI 的输入框被盖住
    Scaffold(
        modifier = Modifier.imePadding(),
        contentWindowInsets = WindowInsets.statusBars.only(WindowInsetsSides.Top),
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, "删除", tint = MaterialTheme.colorScheme.error)
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            // 词头
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    // FlowRow：复制按钮紧跟词尾，宽度不够时自己换到下一行
                    // 用 Row 的话长词组会把按钮挤出屏幕
                    FlowRow(verticalArrangement = Arrangement.Center) {
                        Text(
                            item.displayWord,
                            style = MaterialTheme.typography.displaySmall,
                            fontFamily = FontFamily.Serif
                        )
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(item.displayWord))
                                Notify.show("已复制")
                            },
                            // 图标本身视觉重心偏上，往下压 1.5dp 才和文字齐
                            modifier = Modifier.size(40.dp).offset(y = 1.5.dp)
                        ) {
                            Icon(
                                Icons.Outlined.ContentCopy, "复制单词",
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item.phonetic?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "/$it/",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onSpeak) {
                    Icon(Icons.Outlined.VolumeUp, "发音",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // 见过的其他形态。收藏 went 时归到 go 那条，这里把 went 列出来
            // 否则用户会疑惑我明明收的是 went，怎么变成 go 了
            if (item.formList.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "已收藏：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        item.formList.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontFamily = FontFamily.Serif
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                item.translation,
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = 27.sp
            )
            // 释义下方一个圆角按钮，靠左。释义是多行文字，纯图标不好认
            // 带文字更明确；左对齐和正文起头对齐
            Spacer(Modifier.height(10.dp))
            Surface(
                onClick = {
                    clipboard.setText(AnnotatedString(item.translation))
                    Notify.show("已复制释义")
                },
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy, null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "复制释义",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---- 问 AI ----
            Spacer(Modifier.height(24.dp))
            Column(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                    .padding(start = 12.dp, top = 16.dp, end = 12.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("问 AI", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(12.dp))
                AskPanel(
                    input = askInput,
                    onInput = { askInput = it },
                    asking = asking,
                    onPreset = { runAsk(it) },
                    onSend = {
                        if (askInput.isNotBlank() && !asking) {
                            runAsk(askInput)
                            askInput = ""
                        }
                    }
                )

                // 只在有问答内容时显示卡片内部的分隔线。
                if (asking || asks.isNotEmpty()) {
                    val historyInset = 9.dp
                    val historyIconSize = 20.dp
                    val historySpacing = Arrangement.spacedBy(8.dp)
                    Spacer(Modifier.height(4.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    AnimatedVisibility(
                        visible = asking,
                        enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                        exit = fadeOut(tween(140)) + shrinkVertically(tween(200))
                    ) {
                        Row(
                            Modifier.padding(start = historyInset, top = 12.dp, end = historyInset, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = historySpacing
                        ) {
                            Box(Modifier.width(historyIconSize), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    Modifier.size(13.dp), strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                "思考中…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    asks.forEach { rec ->
                        // 按记录 id 做 key：新问答插到最前时，折叠/展开动画状态跟着记录走
                        key(rec.id) {
                            val open = expandedAsk == rec.id
                            val arrowRotation by animateFloatAsState(
                                targetValue = if (open) 180f else 0f,
                                animationSpec = tween(durationMillis = 240),
                                label = "askArrow"
                            )
                            val titlePresses = remember { MutableInteractionSource() }
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .combinedClickable(
                                            interactionSource = titlePresses,
                                            indication = null,
                                            role = Role.Button,
                                            onClickLabel = if (open) "收起回答" else "展开回答",
                                            onClick = { expandedAsk = if (open) null else rec.id },
                                            onLongClickLabel = "删除记录",
                                            onLongClick = { pendingDeleteAsk = rec }
                                        )
                                        .padding(vertical = 7.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .indication(titlePresses, ripple(color = MaterialTheme.colorScheme.onSurfaceVariant))
                                        // 在涟漪内部为时钟和展开箭头保留相同的安全边距。
                                        .heightIn(min = 35.dp)
                                        .padding(horizontal = historyInset),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = historySpacing
                                ) {
                                    Icon(Icons.Outlined.Schedule, null, Modifier.size(historyIconSize),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        rec.question,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = if (open) 3 else 1,
                                        overflow = TextOverflow.Ellipsis,
                                        // 标题从 1 行变 3 行时跟着内容区一起平滑变高，避免瞬间跳一下
                                        modifier = Modifier.weight(1f).animateContentSize(tween(260))
                                    )
                                    Icon(
                                        Icons.Filled.ExpandMore,
                                        null,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .rotate(arrowRotation),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AnimatedVisibility(
                                    visible = open,
                                    enter = expandVertically(tween(260)) + fadeIn(tween(220)),
                                    exit = shrinkVertically(tween(220)) + fadeOut(tween(160))
                                ) {
                                    // 正文只接收长按删除，不参与标题的点击和涟漪。
                                    Column(
                                        Modifier.fillMaxWidth()
                                            .pointerInput(rec) {
                                                detectTapGestures(onLongPress = { pendingDeleteAsk = rec })
                                            }
                                            .semantics {
                                                onLongClick(label = "删除记录") {
                                                    pendingDeleteAsk = rec
                                                    true
                                                }
                                            }
                                            .padding(start = 28.dp, bottom = 8.dp)
                                    ) {
                                        Text(
                                            rec.answer,
                                            style = MaterialTheme.typography.bodyMedium,
                                            lineHeight = 24.sp
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            "长按可删除",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 状态
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("状态", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(64.dp))
                Text(
                    if (item.isKnown) "熟词" else "生词",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (item.isKnown) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                FilledTonalButton(onClick = onToggleKnown) {
                    Text(if (item.isKnown) "退回生词" else "标为熟词")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row {
                Text("收藏于", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(64.dp))
                Text(formatRelative(item.createdAt), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // 出处
            // collect() 每次都会写一条 vocab_context（查词页收藏写的是空句子）
            // 只有词汇表导入的词一条都没有。所以这里为空就说明来源是导入
            if (item.contexts.isEmpty()) {
                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
                Text(
                    "从词汇表导入",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
                Text(
                    "出处（${item.contexts.size} 处）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                item.contexts.forEach { c ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        // 跳回原文用当时点的那个形态，不是原形
// 收藏 running 归到 run 之后，item.displayWord 是 run
// 但原文里写的是 running，用 run 去定位会找不到
onClick = {
    c.articleId?.let {
        onOpenContext(it, c.sentence, c.wordForm ?: item.displayWord)
    }
}
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            // 查词页收藏没有出处句子，sentence 是空串
                            // 直接渲染会出现一张空卡片，所以给个说明
                            if (c.sentence.isBlank()) {
                                Text(
                                    "在查词页收藏",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    c.sentence,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.Serif,
                                        fontStyle = FontStyle.Italic
                                    ),
                                    lineHeight = 22.sp
                                )
                            }
                            c.articleTitle?.let { title ->
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.MenuBook, null, Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "《$title》",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(40.dp))
        }
    }

    // 历史删除确认
    pendingDeleteAsk?.let { rec ->
        AlertDialog(
            onDismissRequest = { pendingDeleteAsk = null },
            title = { Text("删除这条记录？") },
            text = { Text(rec.question, maxLines = 3, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                TextButton(onClick = {
                    val id = rec.id
                    pendingDeleteAsk = null
                    if (expandedAsk == id) expandedAsk = null
                    scope.launch {
                        deleteAsk(id)
                        asks = loadAsks(item.displayWord)
                    }
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAsk = null }) { Text("取消") }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这个单词？") },
            text = { Text("收藏记录和 ${item.contexts.size} 处出处会一起删除。") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onRemove() }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            }
        )
    }

}

/** 输入框与快捷词分行显示，点快捷词时保留正在编辑的草稿。 */
@Composable
private fun AskPanel(
    input: String,
    onInput: (String) -> Unit,
    asking: Boolean,
    onPreset: (String) -> Unit,
    onSend: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val canSend = input.isNotBlank() && !asking
    val inputStyle = MaterialTheme.typography.bodyMedium
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = colors.background
    ) {
        Row(
            modifier = Modifier.padding(end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = input,
                onValueChange = onInput,
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = inputStyle.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                decorationBox = { editor ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 22.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (input.isEmpty()) {
                            Text(
                                "输入你想问的…", style = inputStyle,
                                color = colors.onSurfaceVariant, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        editor()
                    }
                }
            )
            // 48dp 点击区居中放 32dp 圆，右边 2 + 8dp，与上下留白一致。
            FilledIconButton(
                onClick = onSend,
                enabled = canSend,
                modifier = Modifier.size(48.dp).wrapContentSize().size(32.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    disabledContainerColor = Color.Transparent,
                    disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.8f)
                )
            ) {
                Icon(Icons.Filled.ArrowUpward, "提问", Modifier.size(20.dp))
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        listOf("ROOT", "DERIVE", "COLLO", "EXAMPLE", "PHONETIC").forEachIndexed { index, key ->
            if (index > 0) {
                VerticalDivider(Modifier.height(13.dp), color = colors.outlineVariant)
            }
            val presses = remember { MutableInteractionSource() }
            Box(
                Modifier.weight(1f)
                    .clickable(
                        interactionSource = presses, indication = null,
                        enabled = !asking, role = Role.Button
                    ) { onPreset(key) }
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    askLabel(key),
                    modifier = Modifier.clip(RoundedCornerShape(12.1.dp))
                        .indication(presses, ripple(color = colors.primary))
                        .sizeIn(minWidth = 52.03.dp, minHeight = 36.74.dp)
                        .wrapContentSize(),
                    style = MaterialTheme.typography.labelMedium, lineHeight = 16.sp,
                    color = if (asking) colors.onSurface.copy(alpha = .38f) else colors.primary
                )
            }
        }
    }
}

/** tab key 转成人话，存历史时用 */
private fun askLabel(key: String): String = when (key) {
    "ROOT" -> "词根"
    "DERIVE" -> "派生"
    "COLLO" -> "搭配"
    "EXAMPLE" -> "例句"
    "PHONETIC" -> "音标"
    else -> key
}

/**
 * 把结构化回答压成纯文本，用于存历史
 * 存文本而不是 JSON：历史只用来回看，不需要再解析成组件
 */
private fun askToPlain(r: Any?): String? = when (r) {
    null -> null
    is String -> r.takeIf { it.isNotBlank() }
    is com.oracole.readit.data.ai.RootResult -> buildString {
        r.parts.forEach { append(it.part).append("  ").append(it.meaning).append('\n') }
        if (r.origin.isNotBlank()) append('\n').append(r.origin)
        if (r.memo.isNotBlank()) append('\n').append(r.memo)
    }.trim().takeIf { it.isNotBlank() }
    is com.oracole.readit.data.ai.DerivationResult ->
        // 一个派生词一行；词性跟在词形后面用空格隔开，不用分号
        r.items.joinToString("\n") { x ->
            if (x.pos.isBlank()) {
                if (x.meaning.isBlank()) x.word else "${x.word}  ${x.meaning}"
            } else {
                if (x.meaning.isBlank()) "${x.word}  ${x.pos}"
                else "${x.word}  ${x.pos}  ${x.meaning}"
            }
        }.takeIf { it.isNotBlank() }
    is com.oracole.readit.data.ai.CollocationResult ->
        r.items.joinToString("\n") { "${it.phrase}  ${it.meaning}" }.takeIf { it.isNotBlank() }
    is com.oracole.readit.data.ai.ExampleResult ->
        r.items.joinToString("\n\n") { "${it.en}\n${it.zh}" }.takeIf { it.isNotBlank() }
    is com.oracole.readit.data.ai.PhoneticResult -> buildString {
        // 英美两行固定都写，一边为空用另一边补
        val uk = r.uk.ifBlank { r.us }
        val us = r.us.ifBlank { r.uk }
        if (uk.isNotBlank()) append("英 /").append(uk).append("/\n")
        if (us.isNotBlank()) append("美 /").append(us).append("/")
    }.trim().takeIf { it.isNotBlank() }
    is com.oracole.readit.data.ai.AskResult ->
        r.answer.takeIf { it.isNotBlank() }
    is com.oracole.readit.data.ai.SearchAnswer ->
        // 和词表、收藏走同一套归并规则，否则同一条回答在列表里是n. 甲；乙
        // 在历史里是两行n. 甲 / n. 乙，同一个人看到两种排版
        if (r.isWord) com.oracole.readit.data.ai.senseSummary(r.senses)
            .takeIf { it.isNotBlank() }
        else r.text.takeIf { it.isNotBlank() }
    else -> null
}
