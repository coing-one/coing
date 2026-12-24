package one.coing.app.data.provider

import one.coing.app.data.model.Model
import one.coing.app.data.model.ModelReasoningCapabilities
import one.coing.app.data.model.ProviderSourceTypes
import one.coing.app.data.model.ReasoningEffort

internal object ReasoningCapabilityResolver {
    private val lowToMax = listOf(
        ReasoningEffort.LOW,
        ReasoningEffort.MEDIUM,
        ReasoningEffort.HIGH,
        ReasoningEffort.XHIGH,
        ReasoningEffort.MAX,
    )
    private val lowToXHigh = listOf(
        ReasoningEffort.LOW,
        ReasoningEffort.MEDIUM,
        ReasoningEffort.HIGH,
        ReasoningEffort.XHIGH,
    )
    private val allEffortTiers = listOf(
        ReasoningEffort.MINIMAL,
        ReasoningEffort.LOW,
        ReasoningEffort.MEDIUM,
        ReasoningEffort.HIGH,
        ReasoningEffort.XHIGH,
        ReasoningEffort.MAX,
    )

    fun resolve(
        sourceType: String,
        model: Model,
        inferExactCatalogModel: Boolean = false,
    ): ModelReasoningCapabilities? {
        if (model.effectiveReasoning == false) return null
        if (model.reasoningOverride == true) {
            val override = model.reasoningCapabilitiesOverride
            if (override != null && (hasUsableEffortTiers(override) || isToggleOnly(override))) {
                // 用户/供应商声明的 supportedEfforts 必须保留：不能把档位表替换成全部档位，
                // 否则「声明只支持 medium/high」的模型也能选到极高，被服务商拒绝后反复重连。
                return override.copy(
                    canDisable = override.canDisable || !override.mandatory,
                    defaultEnabled = true,
                    defaultEffort = override.defaultEffort ?: ReasoningEffort.MEDIUM,
                )
            }
            // 「手动打开支持推理」不等于「丢掉模型声明的档位表」：没有手写覆盖表时，
            // 先用模型/供应商声明（再按 provider 规则收紧），然后才是官方目录与全档位。
            val declaredFallback = model.reasoningCapabilities
            if (declaredFallback != null &&
                (hasUsableEffortTiers(declaredFallback) || isToggleOnly(declaredFallback) || declaredFallback.mandatory)
            ) {
                return restrictByProvider(
                    declaredFallback.copy(
                        canDisable = declaredFallback.canDisable || !declaredFallback.mandatory,
                        defaultEnabled = true,
                        defaultEffort = declaredFallback.defaultEffort ?: ReasoningEffort.MEDIUM,
                    ),
                    sourceType, model.modelId,
                )
            }
            return restrictByProvider(
                catalogCapabilities(sourceType, model.modelId)
                    ?: familyCapabilities(sourceType, model.modelId)
                    ?: allReasoningCapabilities(),
                sourceType, model.modelId,
            )
        }

        val declared = model.reasoningCapabilities
        if (declared != null &&
            (hasUsableEffortTiers(declared) || isToggleOnly(declared) || declared.mandatory)
        ) {
            // 以声明为准：声明里没有的档位不应出现在可选列表里。
            return restrictByProvider(
                declared.copy(
                    canDisable = declared.canDisable || !declared.mandatory,
                    defaultEnabled = true,
                    defaultEffort = declared.defaultEffort ?: ReasoningEffort.MEDIUM,
                ),
                sourceType, model.modelId,
            )
        }
        val catalog = catalogCapabilities(sourceType, model.modelId)
        if (catalog != null) return restrictByProvider(catalog, sourceType, model.modelId)
        val family = familyCapabilities(sourceType, model.modelId)
        if (family != null) return restrictByProvider(family, sourceType, model.modelId)
        if (model.effectiveReasoning == true) {
            // 未验证模型（无声明、未命中官方目录与 provider 族）降级到安全默认：
            // 只保留「自动（不指定档位）」，不凭空提供未验证的档位表。
            return mandatoryDefault()
        }
        return if (inferExactCatalogModel) catalogCapabilities(sourceType, model.modelId) else null
    }

    /**
     * 自动模式下的「provider 规则」收紧：没有声明、也没命中官方目录时，
     * 按 ProviderReasoning 里实际会拒绝/夹取档位的规则给出可选档位。
     * 返回 null 表示不限制。
     */
    internal fun providerSupportedEfforts(
        sourceType: String,
        modelId: String,
    ): List<ReasoningEffort>? {
        val id = normalizedId(modelId)
        if (id.isEmpty()) return null
        val toggleOnly = sourceType == ProviderSourceTypes.MINIMAX ||
            hasPrefix(id, "kimi-k2-5") || hasPrefix(id, "kimi-k2-6") ||
            hasPrefix(id, "kimi-k2-7-code") ||
            containsToken(id, "minimax")
        if (toggleOnly) return emptyList()
        if (sourceType == ProviderSourceTypes.STEPFUN || containsToken(id, "stepfun")) {
            return listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH)
        }
        if (sourceType == ProviderSourceTypes.MIMO || hasPrefix(id, "mimo")) {
            return listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH)
        }
        val tiers = allEffortTiers.toMutableList()
        if (sourceType == ProviderSourceTypes.ANTHROPIC || containsToken(id, "claude")) {
            tiers.remove(ReasoningEffort.MINIMAL)
        }
        if (sourceType == ProviderSourceTypes.DEEPSEEK || containsToken(id, "deepseek")) {
            tiers.remove(ReasoningEffort.MINIMAL)
        }
        if (hasPrefix(id, "qwen3-7")) {
            tiers.remove(ReasoningEffort.MINIMAL)
        }
        return tiers
    }

    private fun restrictByProvider(
        capabilities: ModelReasoningCapabilities,
        sourceType: String,
        modelId: String,
    ): ModelReasoningCapabilities {
        val allowed = providerSupportedEfforts(sourceType, modelId) ?: return capabilities
        val current = capabilities.supportedEfforts.filter { it != ReasoningEffort.OFF && it != ReasoningEffort.DEFAULT }
        val filtered = if (allowed.isEmpty()) {
            emptyList()
        } else {
            // 显式声明/目录给出的档位与 provider 规则取交集，但不因交集为空就抹掉全部。
            current.filter { it in allowed }.ifEmpty { current }
        }
        if (filtered == current) return capabilities
        val default = capabilities.defaultEffort?.takeIf { it in filtered } ?: filtered.firstOrNull()
        return capabilities.copy(supportedEfforts = filtered, defaultEffort = default)
    }

    private fun allReasoningCapabilities(
        canDisable: Boolean = true,
        mandatory: Boolean = false,
        supportsBudget: Boolean = false,
        maxBudgetTokens: Int? = null,
        defaultEffort: ReasoningEffort? = ReasoningEffort.MEDIUM,
    ) = ModelReasoningCapabilities(
        supportedEfforts = allEffortTiers,
        defaultEffort = defaultEffort,
        defaultEnabled = true,
        mandatory = mandatory,
        canDisable = canDisable,
        supportsBudget = supportsBudget,
        maxBudgetTokens = maxBudgetTokens,
    )

    private fun hasUsableEffortTiers(capabilities: ModelReasoningCapabilities): Boolean =
        capabilities.supportedEfforts.any {
            it != ReasoningEffort.OFF && it != ReasoningEffort.DEFAULT
        } || capabilities.supportsBudget

    private fun isToggleOnly(capabilities: ModelReasoningCapabilities?): Boolean =
        capabilities != null &&
            !capabilities.mandatory &&
            capabilities.canDisable &&
            capabilities.supportedEfforts.isEmpty() &&
            !capabilities.supportsBudget

    private fun normalizedId(modelId: String): String =
        modelId.trim().lowercase()
            .substringAfterLast('/')
            .replace('.', '-')
            .trim()

    private fun hasPrefix(normalizedId: String, prefix: String): Boolean {
        val needle = prefix.lowercase().replace('.', '-')
        return normalizedId.startsWith(needle)
    }

    private fun containsToken(normalizedId: String, token: String): Boolean {
        val needle = token.lowercase().replace('.', '-')
        return normalizedId.contains(needle)
    }

    fun catalogCapabilities(
        sourceType: String,
        modelId: String,
    ): ModelReasoningCapabilities? {
        val model = modelId.trim().lowercase()
        return when (sourceType) {
            ProviderSourceTypes.OPENAI -> when {
                model == "gpt-6-astra" -> capabilities(lowToMax, mandatory = true)
                model == "gpt-6.1-sol" -> capabilities(
                    lowToMax, mandatory = true, defaultEffort = ReasoningEffort.MEDIUM,
                )
                model == "gpt-6-sol" || model == "gpt-6-luna" -> capabilities(
                    lowToMax,
                    canDisable = true,
                    defaultEffort = ReasoningEffort.MEDIUM,
                )
                model == "gpt-5.6" || model in setOf(
                    "gpt-5.6-sol", "gpt-5.6-terra", "gpt-5.6-luna",
                ) -> capabilities(
                    lowToMax,
                    canDisable = true,
                    defaultEffort = ReasoningEffort.MEDIUM,
                )
                model == "gpt-5.5" ->
                    capabilities(
                        lowToXHigh,
                        canDisable = true,
                        defaultEffort = ReasoningEffort.MEDIUM,
                    )
                else -> null
            }

            ProviderSourceTypes.GEMINI -> GeminiModelCapabilities.reasoningCapabilities(model)

            ProviderSourceTypes.ANTHROPIC -> when (model) {
                "claude-fable-5", "claude-fable-5-1" ->
                    capabilities(
                        lowToMax,
                        mandatory = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                "claude-opus-5-5" ->
                    capabilities(
                        lowToMax,
                        mandatory = true,
                        defaultEffort = ReasoningEffort.MEDIUM,
                    )
                "claude-opus-4-8", "claude-sonnet-5" ->
                    capabilities(
                        lowToMax,
                        canDisable = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                else -> null
            }

            ProviderSourceTypes.BAILIAN -> when {
                model.startsWith("qwen3.8-") -> capabilities(
                    supported = listOf(
                        ReasoningEffort.LOW,
                        ReasoningEffort.MEDIUM,
                        ReasoningEffort.XHIGH,
                    ),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.XHIGH,
                )
                model.startsWith("qwen3.7-") -> capabilities(
                    supported = lowToMax,
                    canDisable = true,
                    supportsBudget = true,
                    maxBudgetTokens = 262_144,
                    defaultEffort = ReasoningEffort.MAX,
                )
                model == "deepseek-v4.1-flash" -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                model == "kimi-k3" -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.MAX,
                )
                model.startsWith("kimi-k2.7-code") -> mandatoryDefault()
                model.startsWith("kimi-k2.6") -> capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.VOLCENGINE -> when {
                model.startsWith("doubao-seed-") -> capabilities(
                    supported = listOf(
                        ReasoningEffort.MINIMAL,
                        ReasoningEffort.LOW,
                        ReasoningEffort.MEDIUM,
                        ReasoningEffort.HIGH,
                    ),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                else -> null
            }

            ProviderSourceTypes.ZHIPU -> when {
                model == "glm-5.4" -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                model.startsWith("glm-5.2") || model.startsWith("glm-5.3") -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                model.startsWith("glm-5") ||
                    model.startsWith("glm-4.7") ||
                    model.startsWith("glm-4.6") ||
                    model.startsWith("glm-4.5") -> capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.HUNYUAN -> when {
                model == "hy4" || model.startsWith("hy4-") -> capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.DEEPSEEK -> when {
                model == "deepseek-flash" ->
                    capabilities(
                        listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                        canDisable = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                model.startsWith("deepseek-v4-flash") ->
                    capabilities(
                        listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                        canDisable = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                model.startsWith("deepseek-v4-pro") ->
                    capabilities(
                        listOf(ReasoningEffort.HIGH, ReasoningEffort.MAX),
                        canDisable = true,
                        defaultEffort = ReasoningEffort.HIGH,
                    )
                else -> null
            }

            ProviderSourceTypes.MOONSHOT -> when {
                model.startsWith("kimi-k3") -> capabilities(
                    supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.MAX,
                )
                model.startsWith("kimi-k2.7-code") -> mandatoryDefault()
                model.startsWith("kimi-k2.6") || model.startsWith("kimi-k2.5") ->
                    capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.MIMO -> when {
                model.startsWith("mimo-v2.5") || model.startsWith("mimo-v2.6") ->
                    capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.MINIMAX -> mandatoryDefault()
            ProviderSourceTypes.STEPFUN -> when {
                model == "step-5-preview" || model == "step-3.7-flash" -> capabilities(
                    listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.MEDIUM,
                )
                model.startsWith("step-3.5-flash-2603") -> capabilities(
                    listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
                    mandatory = true,
                )
                else -> mandatoryDefault()
            }

            else -> null
        }
    }

    private fun familyCapabilities(
        sourceType: String,
        modelId: String,
    ): ModelReasoningCapabilities? {
        val model = modelId.trim().lowercase()
        return when (sourceType) {
            ProviderSourceTypes.BAILIAN -> when {
                model.startsWith("qwen3.7-") -> catalogCapabilities(sourceType, model)
                model.startsWith("qwen3.8-") -> catalogCapabilities(sourceType, model)
                model == "deepseek-v4.1-flash" -> catalogCapabilities(sourceType, model)
                model == "kimi-k3" -> catalogCapabilities(sourceType, model)
                "deepseek" in model -> capabilities(
                    listOf(ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    canDisable = true,
                    defaultEffort = ReasoningEffort.HIGH,
                )
                model.startsWith("kimi-k3") -> capabilities(
                    listOf(ReasoningEffort.MAX),
                    mandatory = true,
                    defaultEffort = ReasoningEffort.MAX,
                )
                model.startsWith("kimi-k2.7-code") -> mandatoryDefault()
                model.startsWith("kimi-k2.6") -> capabilities(emptyList(), canDisable = true)
                else -> null
            }

            ProviderSourceTypes.DEEPSEEK,
            ProviderSourceTypes.MOONSHOT,
            ProviderSourceTypes.MIMO,
            ProviderSourceTypes.MINIMAX,
            ProviderSourceTypes.STEPFUN -> catalogCapabilities(sourceType, model)

            else -> null
        }
    }

    private fun mandatoryDefault() = ModelReasoningCapabilities(
        defaultEnabled = true,
        mandatory = true,
    )

    private fun capabilities(
        supported: List<ReasoningEffort>,
        canDisable: Boolean = false,
        mandatory: Boolean = false,
        supportsBudget: Boolean = false,
        maxBudgetTokens: Int? = null,
        defaultEffort: ReasoningEffort? = null,
    ) = ModelReasoningCapabilities(
        supportedEfforts = supported,
        defaultEffort = defaultEffort,
        defaultEnabled = true,
        mandatory = mandatory,
        canDisable = canDisable,
        supportsBudget = supportsBudget,
        maxBudgetTokens = maxBudgetTokens,
    )
}
