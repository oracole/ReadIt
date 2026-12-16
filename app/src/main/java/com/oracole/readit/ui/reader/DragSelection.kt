package com.oracole.readit.ui.reader

/**
 * 拖选纯逻辑：扫过区间对按下瞬间的选区底做异或。
 * 调用方：ReaderScreen 的 onDragSelectAt；单元测试：DragSelectionTest。
 * 语义：划过去加上，同一趟划回来去掉，抬手后第二趟再划已选的词即取消。
 * 底在长按时快照（含刚长按的词），拖结束清空。
 */
internal fun toggleSpan(
    baseline: List<Triple<Int, Int, String>>,
    span: List<Triple<Int, Int, String>>
): List<Triple<Int, Int, String>> {
    val spanKeys = span.map { it.first to it.second }.toSet()
    val baseKeys = baseline.map { it.first to it.second }.toSet()
    val kept = baseline.filterNot { (it.first to it.second) in spanKeys }
    val added = span.filterNot { (it.first to it.second) in baseKeys }
    return (kept + added).sortedBy { it.first }
}
