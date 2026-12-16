package com.oracole.readit.ui.component

// 翻译和生成共用思考层级选择器，设置页复用同一款展开菜单。
// 预设和预算来自 Thinking，控件只负责显示与回传真实值。
// 设置变动时丢弃已删除的档位，避免重试时发出界面里没有的值。
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oracole.readit.data.ai.Thinking

@Composable
fun rememberEffort(thinking: Thinking, initial: String?) = remember(thinking) {
    mutableStateOf(thinking.selection(initial))
}

@Composable
fun EffortPicker(thinking: Thinking, value: String?, enabled: Boolean, onSelect: (String?) -> Unit) {
    val disabled = thinking.protocol == Thinking.NONE
    val hint = when {
        disabled -> "当前协议不应用思考参数"
        thinking.protocol == Thinking.DEEPSEEK -> "服务默认：关闭思考"
        else -> "服务默认：不应用 reasoning_effort，由模型决定是否思考"
    }
    ChoiceDropdown(
        label = "思考层级",
        value = value,
        options = listOf(null) + thinking.presets,
        display = { it ?: "服务默认" },
        enabled = enabled && !disabled && thinking.presets.isNotEmpty(),
        onSelect = onSelect
    )
    Text(hint, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> ChoiceDropdown(
    label: String,
    value: T,
    options: List<T>,
    display: (T) -> String,
    enabled: Boolean = true,
    onSelect: (T) -> Unit
) {
    var expanded by remember(enabled) { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = display(value), onValueChange = {}, readOnly = true, singleLine = true,
            enabled = enabled, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(display(option)) }, onClick = {
                    expanded = false
                    onSelect(option)
                })
            }
        }
    }
}
