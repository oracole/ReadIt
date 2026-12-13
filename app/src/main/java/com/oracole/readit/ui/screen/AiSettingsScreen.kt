package com.oracole.readit.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.oracole.readit.data.Settings
import com.oracole.readit.data.ai.AiResult
import com.oracole.readit.data.ai.DeepSeekClient
import com.oracole.readit.data.ai.ErrorKind
import com.oracole.readit.data.ai.Thinking
import com.oracole.readit.ui.component.ChoiceDropdown
import kotlinx.coroutines.launch

private val protocols = mapOf(
    Thinking.DEEPSEEK to "DeepSeek",
    Thinking.GENERIC to "通用（reasoning_effort）",
    Thinking.NONE to "不应用思考参数"
)

// API 接口配置
// 默认连 DeepSeek，只填密钥就能用
// 只支持 OpenAI 兼容接口，思考参数传法由用户指定，与显示名称无关
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(
    settings: Settings,
    onBack: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<AiResult?>(null) }
    var elapsed by remember { mutableStateOf(0L) }
    var savedHint by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    var nameInput by remember { mutableStateOf(settings.serviceName) }
    var keyInput by remember { mutableStateOf(settings.apiKey) }
    var baseInput by remember { mutableStateOf(settings.baseUrl) }
    var protocol by remember { mutableStateOf(settings.thinkingProtocol) }
    var presets by remember { mutableStateOf(settings.effortPresets) }
    var modelInput by remember { mutableStateOf(settings.model) }

    // 有改动才让保存按钮亮起来，免得用户以为点了没反应
    val dirty = nameInput != settings.serviceName || keyInput != settings.apiKey ||
        baseInput != settings.baseUrl || protocol != settings.thinkingProtocol ||
        presets != settings.effortPresets ||
        modelInput != settings.model

    fun loadService() {
        nameInput = settings.serviceName
        baseInput = settings.baseUrl
        modelInput = settings.model
        protocol = settings.thinkingProtocol
        presets = settings.effortPresets
        result = null
    }

    fun save() {
        settings.updateServiceName(nameInput)
        settings.updateApiKey(keyInput)
        settings.updateBaseUrl(baseInput)
        settings.updateThinking(protocol, presets)
        settings.updateModel(modelInput)
        // 读回来，把规范化之后的值回填到输入框
        loadService()
        keyInput = settings.apiKey
        savedHint = "已保存"
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        contentWindowInsets = WindowInsets.statusBars.only(WindowInsetsSides.Top),
        topBar = {
            TopAppBar(
                title = { Text("API 接口配置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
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
                .padding(20.dp)
        ) {
            SectionLabel("名称")
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(12.dp))

            // 三行说明，第一行讲默认怎么用，后两行讲换服务要改什么
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "默认使用 DeepSeek，仅需填写 API Key",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "其他服务需提供 OpenAI 兼容接口",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "请按服务商文档填写地址、模型和思考参数",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionLabel("API Key")
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it; result = null },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("sk-…") },
                singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None
                else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            if (visible) "隐藏" else "显示"
                        )
                    }
                },
                supportingText = { Text("密钥保存在本机，请求时发送给下方配置的服务") }
            )

            Spacer(Modifier.height(8.dp))
            SectionLabel("Base URL")
            OutlinedTextField(
                value = baseInput,
                onValueChange = { baseInput = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                supportingText = { Text("API路径自动补全为 /chat/completions") }
            )

            Spacer(Modifier.height(16.dp))
            SectionLabel("模型")
            OutlinedTextField(
                value = modelInput,
                onValueChange = { modelInput = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(Modifier.height(16.dp))
            ChoiceDropdown(
                label = "思考参数应用方法", value = protocol,
                options = protocols.keys.toList(), display = { protocols.getValue(it) }
            ) { protocol = it }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = presets, onValueChange = { presets = it },
                modifier = Modifier.fillMaxWidth(),
                enabled = protocol != Thinking.NONE,
                label = { Text("思考层级预设") },
                placeholder = { Text("例如 minimal,low,medium,high") },
                supportingText = {
                    Text(when (protocol) {
                        Thinking.NONE -> "保留预设，翻译和生成均不应用思考参数"
                        Thinking.GENERIC -> "用逗号分隔，服务默认不传值\n如需明确关闭，可添加 none 并在使用时选择\n层级是否生效取决于服务商和模型"
                        else -> "用逗号分隔，在部分页面可选\n层级是否生效取决于服务商和模型"
                    })
                }
            )

            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        save()
                        scope.launch { com.oracole.readit.util.Notify.show("已保存") }
                    },
                    enabled = dirty && !testing,
                    modifier = Modifier.weight(1f)
                ) { Text("保存") }
                FilledTonalButton(
                    onClick = {
                        // 测试前先存下来，否则测的是输入框的值、实际用的是旧配置
                        save()
                        testing = true
                        val api = settings.chatApi
                        val key = settings.apiKey
                        val t0 = System.currentTimeMillis()
                        scope.launch {
                            val r = DeepSeekClient.testKey(key, api)
                            elapsed = System.currentTimeMillis() - t0
                            result = r
                            testing = false
                        }
                    },
                    enabled = keyInput.isNotBlank() && !testing,
                    modifier = Modifier.weight(1f)
                ) {
                    if (testing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("测试中")
                    } else Text("测试连接")
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    settings.resetToDefaults()
                    loadService()
                    savedHint = "已恢复默认"
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !testing && !settings.isDefault
            ) { Text("重置为预设") }

            Spacer(Modifier.height(6.dp))
            Text(
                "恢复原有 DeepSeek 的地址、模型和思考配置，保留 API Key",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!dirty) savedHint?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (!dirty) result?.let { r ->
                Spacer(Modifier.height(20.dp))
                ResultCard(r, elapsed)
            }

            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun ResultCard(r: AiResult, elapsed: Long) {
    val (title, detail, isError) = when (r) {
        is AiResult.Ok -> Triple(
            "连接正常",
            "延迟 ${elapsed} 毫秒 · 输入 ${r.usage.promptTokens} / 输出 ${r.usage.completionTokens} tokens",
            false
        )
        is AiResult.Fail -> when (r.kind) {
            ErrorKind.NO_KEY -> Triple("还没有填写密钥", "粘贴控制台生成的密钥", true)
            ErrorKind.INVALID_KEY -> Triple("密钥无效", "请检查是否复制完整", true)
            ErrorKind.INSUFFICIENT_BALANCE -> Triple("密钥有效，但账户余额不足", "去控制台充值", true)
            ErrorKind.RATE_LIMIT -> Triple("请求太频繁", "等几秒再试", true)
            ErrorKind.NETWORK -> Triple("网络没连上", "检查网络后重试", true)
            ErrorKind.TIMEOUT -> Triple("服务器没响应", "稍后重试", true)
            ErrorKind.EMPTY_CONTENT -> Triple("返回内容为空", "再试一次", true)
            ErrorKind.TRUNCATED -> Triple("返回被截断", "稍后重试", true)
            ErrorKind.PARSE_ERROR -> Triple("返回格式异常", "稍后重试", true)
            ErrorKind.UNKNOWN -> Triple("连接失败", "", true)
        }
    }
    Surface(
        color = if (isError) MaterialTheme.colorScheme.errorContainer
        else MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSecondaryContainer
            )
            val message = if (r is AiResult.Fail) r.withDetail(detail).trim() else detail
            if (message.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}
