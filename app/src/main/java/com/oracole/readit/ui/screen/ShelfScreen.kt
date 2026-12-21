package com.oracole.readit.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.*
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.outlined.Abc
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oracole.readit.ui.theme.Motion
import com.oracole.readit.data.Article
import com.oracole.readit.util.formatRelative
import com.oracole.readit.util.formatWords

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfScreen(
    articles: List<Article>,
    learningCount: Int,
    knownCount: Int,
    onImportClick: () -> Unit,
    onPaste: () -> Unit,
    onOpen: (Article) -> Unit,
    onToggleFavorite: (Article) -> Unit,
    onRename: (Article, String) -> Unit,
    onDelete: (Article) -> Unit,
    // 多选状态由外层持有，底栏要在dock和操作条之间二选一，只有外层知道
    selecting: Boolean = false,
    onSelectingChange: (Boolean) -> Unit = {},
    selected: MutableList<Long> = mutableStateListOf()
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    var menuTarget by remember { mutableStateOf<Article?>(null) }
    var renameTarget by remember { mutableStateOf<Article?>(null) }
    var deleteTarget by remember { mutableStateOf<Article?>(null) }
    var onlyFavorite by rememberSaveable { mutableStateOf(false) }
    // 排序：0=最近阅读（仓库默认序）1=导入时间 2=标题
    var sortMode by rememberSaveable { mutableStateOf(0) }
    var sortMenu by remember { mutableStateOf(false) }
    val favorited = articles.filter { it.isFavorite }

    fun exitSelect() { onSelectingChange(false); selected.clear() }

    // 多选期间只允许操作当前可见列表里的文章：一旦有选中项从当前分组消失
    // （如在「收藏」分组下批量取消收藏，或文章被删除），直接退出多选，
    // 避免隐藏的选中项继续被计数或被下一次批量操作带上
    LaunchedEffect(selecting, onlyFavorite, articles) {
        if (!selecting) return@LaunchedEffect
        val visibleIds = if (onlyFavorite) {
            articles.asSequence().filter { it.isFavorite }.map { it.id }.toHashSet()
        } else {
            articles.asSequence().map { it.id }.toHashSet()
        }
        if (selected.any { it !in visibleIds }) {
            onSelectingChange(false)
            selected.clear()
        }
    }

    // 进入多选时收起可能还开着的排序菜单，避免退出多选后自己弹回来
    LaunchedEffect(selecting) {
        if (selecting) sortMenu = false
    }

    androidx.activity.compose.BackHandler(enabled = selecting) { exitSelect() }

    val finishedCount = articles.count { it.isFinished || it.progressPercent >= 100 }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.statusBars.only(WindowInsetsSides.Top),
        topBar = {
            // 多选时沿用同一个大标题顶栏，高度和滚动行为不变，整页不会上下跳
            // 退出按钮放右侧，标题起点也和「书架」一致
            MediumTopAppBar(
                title = {
                    Text(if (selecting) {
                        if (selected.isEmpty()) "选择文章" else "已选 ${selected.size} 篇"
                    } else "书架")
                },
                actions = {
                    if (selecting) {
                        IconButton(onClick = { exitSelect() }) {
                            Icon(Icons.Filled.Close, "退出多选")
                        }
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            if (articles.isNotEmpty() && !selecting) {
                FloatingActionButton(onClick = onImportClick) {
                    Icon(Icons.Filled.Add, contentDescription = "导入文章")
                }
            }
        }
    ) { pad ->
        if (articles.isEmpty()) {
            EmptyShelf(onImportClick, onPaste, Modifier.padding(pad))
        } else {
            // 收起态顶栏填色区会压到统计条头上：随收起进度补呼吸间距
            val topGap = (4 + 8 * scrollBehavior.state.collapsedFraction).dp
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .padding(top = topGap, start = 16.dp, end = 16.dp)
            ) {
                StatsBar(
                    articleCount = articles.size,
                    finishedCount = finishedCount,
                    favoriteCount = favorited.size,
                    learningCount = learningCount
                )

                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 全圆pill：选中实底主色、未选中实底灰、无描边、显式涟漪
                    // 多选期间禁用筛选切换，避免选中项被切到另一分组后隐藏
                    ShelfFilterChip(!onlyFavorite, "全部", enabled = !selecting) { onlyFavorite = false }
                    ShelfFilterChip(onlyFavorite, "收藏", enabled = !selecting) { onlyFavorite = true }
                    Box(Modifier.weight(1f))
                    Box {
                        val sortEnabled = !selecting
                        val sortContentColor = if (sortEnabled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        }
                        TextButton(
                            onClick = { sortMenu = true },
                            enabled = sortEnabled
                        ) {
                            Text(
                                when (sortMode) { 1 -> "导入时间"; 2 -> "标题"; else -> "最近阅读" },
                                style = MaterialTheme.typography.labelMedium,
                                color = sortContentColor
                            )
                            Icon(Icons.Filled.ArrowDropDown, null, tint = sortContentColor)
                        }
                        DropdownMenu(
                            expanded = sortMenu && sortEnabled,
                            onDismissRequest = { sortMenu = false }
                        ) {
                            DropdownMenuItem(text = { Text("最近阅读") }, onClick = { sortMode = 0; sortMenu = false })
                            DropdownMenuItem(text = { Text("导入时间") }, onClick = { sortMode = 1; sortMenu = false })
                            DropdownMenuItem(text = { Text("标题") }, onClick = { sortMode = 2; sortMenu = false })
                        }
                    }
                }

                // 全部 / 收藏切换。和底部 tab、词汇页的筛选保持同一套参数：
                // 位移宽度三分之一，位移走 spatial 弹簧，透明度走 effects
                AnimatedContent(
                    targetState = onlyFavorite,
                    modifier = Modifier.weight(1f),
                    transitionSpec = {
                        val dir = if (targetState) 1 else -1
                        val sp = Motion.spatialNoBounce<androidx.compose.ui.unit.IntOffset>()
                        val fade = Motion.effects<Float>()
                        (slideInHorizontally(sp) { w -> dir * w / 3 } + fadeIn(fade))
                            .togetherWith(
                                slideOutHorizontally(sp) { w -> -dir * w / 3 } + fadeOut(fade)
                            )
                    },
                    label = "shelfFilter"
                ) { favOnly ->
                    val base = if (favOnly) favorited else articles
                    val list = when (sortMode) {
                        1 -> base.sortedByDescending { it.createdAt }
                        2 -> base.sortedBy { it.title }
                        else -> base
                    }
                    if (list.isEmpty()) {
                        Box(
                            Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "还没有收藏的文章",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            state = rememberLazyListState(),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 96.dp)
                        ) {
                            itemsIndexed(list, key = { _, a -> a.id }) { index, a ->
                                ArticleCard(
                                    a = a,
                                    selecting = selecting,
                                    checked = a.id in selected,
                                    shape = RoundedCornerShape(
                                        topStart = if (index == 0) 12.dp else 0.dp,
                                        topEnd = if (index == 0) 12.dp else 0.dp,
                                        bottomStart = if (index == list.lastIndex) 12.dp else 0.dp,
                                        bottomEnd = if (index == list.lastIndex) 12.dp else 0.dp
                                    ),
                                    showDivider = index < list.lastIndex,
                                    modifier = Modifier.animateItem(),
                                    onClick = {
                                        if (selecting) {
                                            if (a.id in selected) selected.remove(a.id)
                                            else selected.add(a.id)
                                        } else onOpen(a)
                                    },
                                    onLongClick = { if (!selecting) menuTarget = a },
                                    onToggleFavorite = { onToggleFavorite(a) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    menuTarget?.let { target ->
        ArticleActionSheet(
            article = target,
            onDismiss = { menuTarget = null },
            onOpen = { menuTarget = null; onOpen(target) },
            onRename = { menuTarget = null; renameTarget = target },
            onToggleFavorite = { menuTarget = null; onToggleFavorite(target) },
            onDelete = { menuTarget = null; deleteTarget = target },
            onSelect = {
                menuTarget = null
                exitSelect()
                onSelectingChange(true)
                selected.add(target.id)
            }
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            initial = target.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle -> onRename(target, newTitle); renameTarget = null }
        )
    }


    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除这篇文章？") },
            text = { Text("《${target.title}》将从书架移除。") },
            confirmButton = {
                TextButton(onClick = { onDelete(target); deleteTarget = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("取消") } }
        )
    }
}

/**
 * 书架“最近阅读”的显示顺序：按固定的文章 id 顺序排列；不在固定顺序里的新文章排在前面。
 * 固定的 id 顺序由 ReadItApp 维护，只在离开书架且不在阅读页时随最新阅读顺序更新。
 */
internal fun orderShelfArticles(articles: List<Article>, orderIds: List<Long>): List<Article> {
    if (orderIds.isEmpty()) return articles
    val byId = articles.associateBy { it.id }
    val known = HashSet<Long>(orderIds.size)
    val ordered = ArrayList<Article>(articles.size)
    for (id in orderIds) {
        val article = byId[id] ?: continue
        ordered.add(article)
        known.add(id)
    }
    val fresh = articles.filter { it.id !in known }
    return if (fresh.isEmpty()) ordered else fresh + ordered
}

/**
 * 书架筛选chip：全圆pill、无描边、显式涟漪。
 * material3 1.3 没有新涟漪API（material3-ripple 构件 1.4 才拆分出来），
 * 旧 rememberRipple 为 ERROR 级废弃但运行可用：显式压制，赛后升 material3>=1.4 换 ripple()。
 */
@Suppress("DEPRECATION_ERROR")
@Composable
private fun ShelfFilterChip(
    selected: Boolean,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val container = when {
        !enabled && selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.primary
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val labelColor = when {
        !enabled && selected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.onPrimary
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val rippleColor = if (selected) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = labelColor,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interaction,
                indication = rememberRipple(bounded = true, color = rippleColor),
                enabled = enabled,
                onClick = onClick
            )
    ) {
        Text(
            label,
            Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelLarge,
            color = labelColor
        )
    }
}

// FlowRow 按最小间距决定换行，每行有余量时再把间距放宽到 18dp。
private object StatsArrangement : Arrangement.Horizontal {
    override val spacing = 6.dp

    override fun Density.arrange(
        totalSize: Int, sizes: IntArray, layoutDirection: LayoutDirection, outPositions: IntArray
    ) {
        val free = totalSize - sizes.sum()
        val gap = (free / (sizes.size - 1).coerceAtLeast(1)).coerceIn(0, 18.dp.roundToPx())
        var x = 0
        for (i in sizes.indices) {
            outPositions[i] = if (layoutDirection == LayoutDirection.Ltr) x else totalSize - x - sizes[i]
            x += sizes[i] + gap
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsBar(
    articleCount: Int,
    finishedCount: Int,
    favoriteCount: Int,
    learningCount: Int
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 4.dp),
        horizontalArrangement = StatsArrangement,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val cell = Modifier.align(Alignment.CenterVertically)
        StatCell(articleCount, "文章", cell.heightIn(min = 32.dp))
        StatCell(finishedCount, "已读完", cell.heightIn(min = 32.dp))
        StatCell(favoriteCount, "收藏", cell.heightIn(min = 32.dp))
        StatCell(
            learningCount, "生词",
            cell.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            highlighted = true
        )
    }
}

@Composable
private fun StatCell(value: Int, label: String, modifier: Modifier, highlighted: Boolean = false) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            "$value",
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 18.sp),
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            label,
            style = if (highlighted) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArticleCard(
    a: Article,
    selecting: Boolean,
    checked: Boolean,
    shape: Shape,
    showDivider: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            Modifier
                .height(IntrinsicSize.Min)
                .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左竖进度条：始终显示当前真实进度，读完后退回开头也会缩回
            val fraction = a.progress
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant)
            ) {
                if (fraction > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(fraction)
                            .align(Alignment.BottomCenter)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                // 两行：文章标题通常比词组长得多，一行几乎必然截断
                Text(
                    a.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Serif,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append(formatWords(a.wordCount))
                        when {
                            a.isFinished || a.progressPercent >= 100 -> append(" · 已读完")
                            a.progressPercent > 0 -> append(" · 已读 ${a.progressPercent}%")
                            else -> append(" · 未读")
                        }
                        a.lastReadAt?.let { append(" · ${formatRelative(it)}") }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!selecting) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (a.isFavorite) Icons.Filled.Star else Icons.Outlined.Star,
                        if (a.isFavorite) "取消收藏" else "收藏",
                        tint = if (a.isFavorite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            } else {
                // 复用右侧收藏按钮的位置，标题和左侧进度条的宽度都不变
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Checkbox(checked = checked, onCheckedChange = { onClick() })
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 27.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArticleActionSheet(
    article: Article,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onSelect: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
            Text(
                article.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
            )
            HorizontalDivider(Modifier.padding(bottom = 8.dp))
            val normal = MaterialTheme.colorScheme.onSurface
            MenuRow("打开", Icons.Outlined.MenuBook, normal, onOpen)
            MenuRow(
                if (article.isFavorite) "取消收藏" else "收藏",
                if (article.isFavorite) Icons.Filled.Star else Icons.Outlined.Star,
                normal,
                onToggleFavorite
            )
            MenuRow("重命名", Icons.Outlined.Edit, normal, onRename)
            MenuRow("多选", Icons.Outlined.Checklist, normal, onSelect)
            MenuRow("删除", Icons.Outlined.Delete, MaterialTheme.colorScheme.error, onDelete)
        }
    }
}

@Composable
private fun MenuRow(
    text: String,
    icon: ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun RenameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重命名") },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                singleLine = true, label = { Text("标题") }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim().ifBlank { initial }) },
                enabled = text.isNotBlank()
            ) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun EmptyShelf(onImport: () -> Unit, onPaste: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Outlined.MenuBook, contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
        Spacer(Modifier.height(24.dp))
        Text("书架是空的", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "导入一篇英文文章，点击任意单词查看释义",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        FilledTonalButton(
            onClick = onImport,
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)
        ) { Text("选择 TXT 文件") }
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onPaste) { Text("粘贴文本") }
    }
}

/**
 * 书架多选时的底部操作条。替换掉 dock，而不是压在它上面
 *
 * 由外层渲染，底栏该显示 dock 还是这个条，只有外层知道
 */
@Composable
fun ShelfSelectionBar(
    selectedCount: Int,
    onFavoriteBatch: (Set<Long>, Boolean) -> Unit,
    onDeleteBatch: () -> Unit,
    selectedIds: List<Long>
) {
    var confirmDelete by remember { mutableStateOf(false) }

    // 选中项被清空时收起确认框，避免对空集合弹删除确认
    LaunchedEffect(selectedCount) {
        if (selectedCount == 0) confirmDelete = false
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这 $selectedCount 篇文章？") },
            text = { Text("删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteBatch()
                    confirmDelete = false
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } }
        )
    }

    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val enabled = selectedCount > 0
            // 删除单独一行占满宽度，和其它两个拉开，不容易误触
            OutlinedButton(
                onClick = { confirmDelete = true },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 10.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) { Text("删除 $selectedCount 篇文章", maxLines = 1, softWrap = false,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val cp = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                FilledTonalButton(
                    onClick = { onFavoriteBatch(selectedIds.toSet(), true) },
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    contentPadding = cp
                ) { Text("收藏", maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.labelLarge) }
                FilledTonalButton(
                    onClick = { onFavoriteBatch(selectedIds.toSet(), false) },
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    contentPadding = cp
                ) { Text("取消收藏", maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}
