package com.oracole.readit.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oracole.readit.ui.theme.Motion
import com.oracole.readit.R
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
    onFavoriteBatch: (Set<Long>, Boolean) -> Unit,
    onDeleteBatch: (Set<Long>) -> Unit,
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

    fun exitSelect() { onSelectingChange(false); selected.clear() }


    androidx.activity.compose.BackHandler(enabled = selecting) { exitSelect() }

    val favorited = articles.filter { it.isFavorite }
    val finishedCount = articles.count { it.isFinished || it.progressPercent >= 95 }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.statusBars.only(WindowInsetsSides.Top),
        topBar = {
            if (selecting) {
                TopAppBar(
                    title = {
                        Text(if (selected.isEmpty()) "选择文章" else "已选 ${selected.size} 篇")
                    },
                    navigationIcon = {
                        IconButton(onClick = { exitSelect() }) {
                            Icon(Icons.Filled.Close, "退出多选")
                        }
                    }
                )
            } else {
                MediumTopAppBar(title = { Text("书架") }, scrollBehavior = scrollBehavior)
            }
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
                    ShelfFilterChip(!onlyFavorite, "全部") { onlyFavorite = false }
                    ShelfFilterChip(onlyFavorite, "收藏") { onlyFavorite = true }
                    Box(Modifier.weight(1f))
                    Box {
                        TextButton(onClick = { sortMenu = true }) {
                            Text(
                                when (sortMode) { 1 -> "导入时间"; 2 -> "标题"; else -> "最近阅读" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(Icons.Filled.ArrowDropDown, null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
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
                        // 懒加载：只组合可见卡片，文章数增长不再拖慢切换
                        // 底部留白给 FAB，末卡不被压
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 96.dp)
                        ) {
                            items(list, key = { it.id }) { a ->
                                ArticleCard(
                                    a = a,
                                    selecting = selecting,
                                    checked = a.id in selected,
                                    onClick = {
                                        if (selecting) {
                                            if (a.id in selected) selected.remove(a.id)
                                            else selected.add(a.id)
                                        } else onOpen(a)
                                    },
                                    onLongClick = { if (!selecting) menuTarget = a },
                                    onToggleFavorite = { onToggleFavorite(a) }
                                )
                                Spacer(Modifier.height(10.dp))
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
 * 书架筛选chip：全圆pill、无描边、显式涟漪。
 * material3 1.3 没有新涟漪API（material3-ripple 构件 1.4 才拆分出来），
 * 旧 rememberRipple 为 ERROR 级废弃但运行可用：显式压制，赛后升 material3>=1.4 换 ripple()。
 */
@Suppress("DEPRECATION_ERROR")
@Composable
private fun ShelfFilterChip(selected: Boolean, label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val container = if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.surfaceVariant
    val labelColor = if (selected) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.onSurfaceVariant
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

/**
 * 统计条：三格数字（文章/已读完/收藏）+ 生词胶囊。
 * 数字只在这一处出现，chip 和列表不再重复报数。
 */
@Composable
private fun StatsBar(
    articleCount: Int,
    finishedCount: Int,
    favoriteCount: Int,
    learningCount: Int
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCell(articleCount, "文章", Modifier.weight(1f))
            StatDiv()
            StatCell(finishedCount, "已读完", Modifier.weight(1f))
            StatDiv()
            StatCell(favoriteCount, "收藏", Modifier.weight(1f))
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_dictionary), null,
                    Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    "$learningCount",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "生词",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatCell(value: Int, label: String, modifier: Modifier = Modifier) {
    // weight 均分：窄屏(360dp)也不溢出，三格节奏一致
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            "$value",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StatDiv() {
    Box(
        Modifier
            .width(1.dp)
            .height(32.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArticleCard(
    a: Article,
    selecting: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            Modifier
                .height(IntrinsicSize.Min)
                .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左竖进度条：未读空槽、在读按比例从底填充、读完满槽
            val fraction = if (a.isFinished || a.progressPercent >= 95) 1f else a.progress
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
            if (selecting) {
                Checkbox(checked = checked, onCheckedChange = { onClick() })
                Spacer(Modifier.width(2.dp))
            }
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
                            a.isFinished || a.progressPercent >= 95 -> append(" · 已读完")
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
            }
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
            ) { Text("删除", maxLines = 1, softWrap = false,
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
