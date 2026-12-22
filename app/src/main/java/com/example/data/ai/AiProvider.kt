package com.example.data.ai

data class ProviderModelOption(
    val id: String,
    val label: String,
    val noteBn: String,
)

enum class AiProvider(
    val id: String,
    val labelBn: String,
    val shortLabel: String,
    val keyHint: String,
    val consoleUrl: String,
    val isFreeTier: Boolean,
    val badgeBn: String,
    val models: List<ProviderModelOption>,
) {
    GEMINI(
        id = "gemini",
        labelBn = "Google AI Studio (Gemini)",
        shortLabel = "Gemini",
        keyHint = "AIza...",
        consoleUrl = "aistudio.google.com/apikey",
        isFreeTier = true,
        badgeBn = "ফ্রি",
        models = listOf(
            ProviderModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "দ্রুত, ফ্রি ও বাংলা SRT/চ্যাটের জন্য সেরা"),
            ProviderModelOption("gemini-3.5-flash", "Gemini 3.5 Flash", "আরও শক্তিশালী অডিও ও বাংলা ট্রান্সক্রিপশন"),
        ),
    ),
    GROQ(
        id = "groq",
        labelBn = "GroqCloud (দ্রুত ও ফ্রি)",
        shortLabel = "Groq",
        keyHint = "gsk_...",
        consoleUrl = "console.groq.com/keys",
        isFreeTier = true,
        badgeBn = "ফ্রি",
        models = listOf(
            ProviderModelOption("openai/gpt-oss-120b", "GPT-OSS 120B", "উচ্চমানের বাংলা গল্প ও স্ক্রিপ্ট"),
            ProviderModelOption("openai/gpt-oss-20b", "GPT-OSS 20B", "অত্যন্ত দ্রুত ও হালকা (বেশি ফ্রি লিমিট)"),
            ProviderModelOption("qwen/qwen3.8-27b", "Qwen 3.8 27B", "মাল্টিমোডাল ও রিজনিং-এর জন্য সেরা"),
        ),
    ),
    OPENROUTER(
        id = "openrouter",
        labelBn = "OpenRouter (:free মডেল)",
        shortLabel = "OpenRouter",
        keyHint = "sk-or-...",
        consoleUrl = "openrouter.ai/keys",
        isFreeTier = true,
        badgeBn = "ফ্রি",
        models = listOf(
            ProviderModelOption("openrouter/free", "OpenRouter Auto Free", "যে ফ্রি মডেল সচল আছে অটো চালাবে (সেরা)"),
            ProviderModelOption("nvidia/nemotron-3-ultra-550b-a55b:free", "Nemotron 3 Ultra (Free)", "বড় ও শক্তিশালী ফ্রি মডেল"),
            ProviderModelOption("google/gemma-4-31b-it:free", "Gemma 4 31B (Free)", "বাংলা লেখা ও সংলাপে ভালো"),
        ),
    ),
    CLAUDE(
        id = "claude",
        labelBn = "Claude (Anthropic)",
        shortLabel = "Claude",
        keyHint = "sk-ant-...",
        consoleUrl = "console.anthropic.com",
        isFreeTier = false,
        badgeBn = "পেইড API",
        models = listOf(
            ProviderModelOption("claude-sonnet-4-20250514", "Claude Sonnet 4", "উচ্চমানের লেখা ও স্ক্রিপ্ট বিশ্লেষণ"),
            ProviderModelOption("claude-3-5-haiku-20241022", "Claude 3.5 Haiku", "দ্রুত ও তুলনামূলক কম খরচ"),
        ),
    );

    val defaultModelId: String get() = models.first().id

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GEMINI

        fun defaultFailoverOrder(primary: AiProvider): List<AiProvider> {
            val freeOrder = listOf(GEMINI, GROQ, OPENROUTER)
            return buildList {
                add(primary)
                freeOrder.forEach { if (it != primary) add(it) }
                if (CLAUDE !in this) add(CLAUDE)
            }
        }

        /**
         * Automatically migrates retired/deprecated model IDs saved in older app versions
         * to active production equivalents so users never hit NOT_FOUND errors.
         */
        fun migrateLegacyModelId(provider: AiProvider, rawModelId: String?): String {
            val cleaned = rawModelId?.trim().orEmpty()
            if (cleaned.isEmpty()) return provider.defaultModelId
            return when (provider) {
                GEMINI -> when {
                    cleaned.startsWith("gemini-2.5", ignoreCase = true) ||
                        cleaned.startsWith("gemini-2.0", ignoreCase = true) ||
                        cleaned.startsWith("gemini-1.5", ignoreCase = true) -> "gemini-3.5-flash-lite"
                    else -> cleaned
                }
                GROQ -> when {
                    cleaned.contains("llama-3.3-70b", ignoreCase = true) ||
                        cleaned.contains("llama-3.1-8b", ignoreCase = true) ||
                        cleaned.equals("qwen/qwen3-32b", ignoreCase = true) -> "openai/gpt-oss-120b"
                    else -> cleaned
                }
                OPENROUTER -> when {
                    cleaned.contains("qwen3-coder:free", ignoreCase = true) ||
                        cleaned.contains("llama-3.3-70b-instruct:free", ignoreCase = true) -> "openrouter/free"
                    else -> cleaned
                }
                CLAUDE -> cleaned
            }
        }
    }
}
