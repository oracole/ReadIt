package com.oracole.readit.data.ai

// 设置页保存协议和预设，翻译、生成两页共用这份选项。
// 任务保存真实值，null 表示本协议默认；不按显示顺序推算档位。
// 预算只用于预留输出空间，不改变发给服务商的值。调整预留量看 Budget。
data class Thinking(val protocol: String, val presets: List<String>) {
    fun selection(value: String?): String? = value?.takeIf { protocol != NONE && it in presets }

    enum class Budget(val translate: Int, val generate: Int) {
        OFF(0, 0), LOW(3000, 1200), MEDIUM(6000, 2000), HIGH(12000, 3000), MAX(24000, 6000),
        CUSTOM(MEDIUM.translate, MEDIUM.generate)
    }

    companion object {
        const val DEEPSEEK = "deepseek"
        const val GENERIC = "generic"
        const val NONE = "none"
        const val DEFAULT_PRESETS = "low,high,max"

        fun parse(raw: String): List<String> = raw.split(',', '，')
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        fun budget(protocol: String, value: String?): Budget = when {
            protocol == NONE || value == null -> Budget.OFF
            protocol == GENERIC && value == "none" -> Budget.OFF
            value == "minimal" || value == "low" -> Budget.LOW
            value == "medium" -> if (protocol == DEEPSEEK) Budget.HIGH else Budget.MEDIUM
            value == "high" || value == "xhigh" -> Budget.HIGH
            value == "max" || value == "ultra" -> Budget.MAX
            else -> Budget.CUSTOM
        }
    }
}
