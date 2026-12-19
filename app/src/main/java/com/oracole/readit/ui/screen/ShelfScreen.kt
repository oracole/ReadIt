package com.oracole.readit.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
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
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.oracole.readit.ui.theme.Motion
import com.oracole.readit.data.Article
import com.oracole.readit.util.formatRelative
import com.oracole.readit.util.formatWords
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
    val favorited = articles.filter { it.isFavorite }
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openedIndex by rememberSaveable { mutableIntStateOf(-1) }

    fun openArticle(article: Article) {
        val rows = if (onlyFavorite) favorited else articles
        openedIndex = if (sortMode == 0) rows.indexOfFirst { it.id == article.id } else -1
        openedId = article.id.takeIf { openedIndex > 0 }
        onOpen(article)
    }

    fun exitSelect() { onSelectingChange(false); selected.clear() }


    androidx.activity.compose.BackHandler(enabled = selecting) { exitSelect() }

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
                        val promoted = list.first().takeIf {
                            sortMode == 0 && favOnly == onlyFavorite && !selecting &&
                                it.id == openedId && openedIndex in 1..list.lastIndex
                        }
                        ShelfArticleList(list, promoted, openedIndex, {
                            if (openedId == promoted?.id) openedId = null
                        }) { a ->
                            ArticleCard(
                                a = a,
                                selecting = selecting,
                                checked = a.id in selected,
                                onClick = {
                                    if (selecting) {
                                        if (a.id in selected) selected.remove(a.id)
                                        else selected.add(a.id)
                                    } else openArticle(a)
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

    menuTarget?.let { target ->
        ArticleActionSheet(
            article = target,
            onDismiss = { menuTarget = null },
            onOpen = { menuTarget = null; openArticle(target) },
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

/** 与词汇页标熟、卡片让位所用 animateItem() 默认位移一致的弹簧参数。 */
private fun itemMoveSpring() = spring<IntOffset>(
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = IntOffset.VisibilityThreshold
)

/** 动画开始前把首位文章临时放回离开时的行号，只用于展示旧顺序。 */
private fun restoreOldOrder(list: List<Article>, oldIndex: Int): List<Article> =
    list.toMutableList().apply { add(oldIndex, removeAt(0)) }

/** 上移卡片离开屏幕的终点：首行可见落回原偏移，首行在屏外则整行滑出上沿。 */
private fun promotionEndY(landingVisible: Boolean, firstVisibleScrollOffset: Int, sourceSize: Int): Int =
    if (landingVisible) -firstVisibleScrollOffset else -sourceSize

/**
 * 被点项移走后，新顺序里它下方卡片实际被视觉上推的起始距离。
 * 列表能继续滚动时是整项高度；接近或到达底部时会被贴底 clamp，只取剩余滚动量。
 */
private fun belowShiftDistance(info: LazyListLayoutInfo, sourceSize: Int): Int {
    val last = info.visibleItemsInfo.lastOrNull()
    if (last == null || last.index != info.totalItemsCount - 1) return sourceSize
    val remaining = info.viewportEndOffset - info.afterContentPadding - (last.offset + last.size)
    return remaining.coerceIn(0, sourceSize)
}

/** 跟踪上移动画期间列表内容相对启动时的滚动位移，用同一可见项各帧的布局偏移求差。 */
private class ShelfScrollTracker {
    private val anchors = HashMap<Any, Int>()
    private var started = false
    var delta = 0
        private set

    fun reset() {
        anchors.clear()
        started = false
        delta = 0
    }

    fun update(info: LazyListLayoutInfo): Int {
        if (!started) {
            started = true
            delta = 0
            for (item in info.visibleItemsInfo) anchors[item.key] = item.offset
            return 0
        }
        val match = info.visibleItemsInfo.firstNotNullOfOrNull { item ->
            anchors[item.key]?.let { item.offset - it }
        }
        if (match != null) delta = match
        // 新进入视野的项也记作锚点，旧锚点滚出后仍能连续计算。
        for (item in info.visibleItemsInfo) {
            if (item.key !in anchors) anchors[item.key] = item.offset - delta
        }
        return delta
    }
}

/** 启动动画所需的源行位置和锚定方式。 */
private data class PromotionSource(
    val offset: Int,
    val size: Int,
    val firstVisibleIndex: Int,
    val firstVisibleScrollOffset: Int,
    val needsAnchor: Boolean
)

/** 等返回转场后的布局稳定。源行不可见返回 null；需重定位首项且列表在滚动时等滑动停下再取。 */
private suspend fun awaitPromotionSource(state: LazyListState, promotedId: Long): PromotionSource? {
    while (true) {
        val source = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == promotedId } ?: return null
        val index = state.firstVisibleItemIndex
        val scrollOffset = state.firstVisibleItemScrollOffset
        // 只有需要重定位首项时 requestScrollToItem 才会打断滚动。
        val needsAnchor = index == 0 || source.index == index
        if (state.isScrollInProgress && needsAnchor) {
            snapshotFlow { state.isScrollInProgress }.first { !it }
            continue
        }
        return PromotionSource(source.offset, source.size, index, scrollOffset, needsAnchor)
    }
}

/**
 * 书架列表。从阅读页返回时先按旧顺序排回被点文章，再播放上移动画：
 * - 飞行卡片复制到列表之后绘制并裁剪在文章区，因此能盖住其他卡片、滑进顶部控制区下方；
 * - 手指滑动时叠加 [ShelfScrollTracker] 算出的滚动位移，卡片跟着列表走；
 * - 飞出屏幕途中若用户上滑把第 0 位（被点项的新位置）滑进视野，改把终点落到该位置并跟随之后的滚动；
 * - 被点项不是首个可见项时，新顺序中位于它下方的卡片用 listShift 统一上移，屏幕外新进入的也跟随。
 */
@Composable
private fun ShelfArticleList(
    list: List<Article>,
    promoted: Article?,
    oldIndex: Int,
    onConsumed: () -> Unit,
    card: @Composable (Article) -> Unit
) {
    val state = rememberLazyListState()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val position = remember { Animatable(IntOffset.Zero, IntOffset.VectorConverter) }
    val listShift = remember { Animatable(IntOffset.Zero, IntOffset.VectorConverter) }
    val tracker = remember { ShelfScrollTracker() }
    var movingHeight by remember { mutableIntStateOf(0) }
    var followFullScroll by remember { mutableStateOf(false) }
    var shiftBelow by remember { mutableStateOf(false) }
    // 飞出屏幕途中改为落位到第 0 位时置 true，并记录当时的滚动位移作为跟随基准。
    var landed by remember { mutableStateOf(false) }
    var landDelta by remember { mutableIntStateOf(0) }
    val moving = promoted != null && movingHeight > 0
    val rows = remember(list, promoted, oldIndex, moving) {
        if (promoted != null && !moving) restoreOldOrder(list, oldIndex) else list
    }

    LaunchedEffect(promoted?.id, lifecycle) {
        if (promoted == null || lifecycle != Lifecycle.State.RESUMED) return@LaunchedEffect
        // 等返回转场和旧顺序的布局完成。offset 可为负数，size 包括完整卡片和间距。
        withFrameNanos { }
        val start = awaitPromotionSource(state, promoted.id)
        if (start == null) {
            onConsumed()
            return@LaunchedEffect
        }
        val landingVisible = start.firstVisibleIndex == 0
        val end = promotionEndY(landingVisible, start.firstVisibleScrollOffset, start.size)
        val belowShift = if (start.needsAnchor) 0 else belowShiftDistance(state.layoutInfo, start.size)
        val shiftItems = belowShift > 0
        position.snapTo(IntOffset(0, start.offset))
        listShift.snapTo(IntOffset(0, belowShift))
        tracker.reset()
        followFullScroll = landingVisible
        shiftBelow = shiftItems
        landed = false
        landDelta = 0
        try {
            movingHeight = start.size
            // 中途浏览时保持原首项的位置。只有首项自己飞走或需要露出新第一行时按行号定位。
            if (start.needsAnchor) {
                state.requestScrollToItem(start.firstVisibleIndex, start.firstVisibleScrollOffset)
            }
            coroutineScope {
                // 与词汇页标熟和其他卡片让位时的 animateItem() 默认位移动画一致。
                val fly = launch {
                    position.animateTo(IntOffset(0, end), itemMoveSpring())
                }
                if (!landingVisible) {
                    // 原终点是“飞出当前屏幕”。用户上滑会把屏幕上方的新位置（第 0 位）带进视野，
                    // 这时把终点改为该位置并按当前弹簧速度接上；之后卡片跟随相对此刻的滚动。
                    val watch = launch {
                        val slotOffset = snapshotFlow {
                            state.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == promoted.id && it.index == 0 }?.offset
                        }.filterNotNull().first()
                        landed = true
                        landDelta = tracker.delta
                        position.animateTo(IntOffset(0, slotOffset), itemMoveSpring())
                    }
                    fly.join()
                    if (!landed) watch.cancel()
                }
                if (shiftItems) {
                    // 被点项从原槽位移走，下方卡片整行上移；屏幕外新进入的项也读取这条位移。
                    launch {
                        listShift.animateTo(IntOffset.Zero, itemMoveSpring())
                    }
                }
            }
        } finally {
            landed = false
            shiftBelow = false
            movingHeight = 0
            onConsumed()
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            itemsIndexed(rows, key = { _, a -> a.id }) { index, a ->
                if (moving && a.id == promoted?.id) {
                    Spacer(Modifier.height(with(LocalDensity.current) { movingHeight.toDp() }))
                } else {
                    val itemModifier = if (moving && shiftBelow && index > oldIndex) {
                        Modifier.offset { IntOffset(0, listShift.value.y) }
                    } else {
                        Modifier.animateItem()
                    }
                    Column(itemModifier) {
                        card(a)
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
        if (moving) {
            Box(Modifier.matchParentSize().clipToBounds()) {
                Box(
                    Modifier.offset {
                        val scrollDelta = tracker.update(state.layoutInfo)
                        val dy = when {
                            followFullScroll -> scrollDelta
                            landed -> scrollDelta - landDelta
                            else -> minOf(scrollDelta, 0)
                        }
                        IntOffset(0, position.value.y + dy)
                    }
                ) { card(promoted) }
            }
        }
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
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val cardShape = MaterialTheme.shapes.medium
    Card(
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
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
