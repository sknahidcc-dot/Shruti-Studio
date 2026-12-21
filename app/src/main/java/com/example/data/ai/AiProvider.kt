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
            ProviderModelOption("gemini-2.5-flash", "Gemini 2.5 Flash", "দ্রুত, ফ্রি ও বাংলা SRT/2D SVG-তে সেরা"),
            ProviderModelOption("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite", "সবচেয়ে হালকা ও বেশি ফ্রি কোটা"),
            ProviderModelOption("gemini-2.5-pro", "Gemini 2.5 Pro", "জটিল গল্প ও গভীর HTML/SVG অ্যানিমেশন"),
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
            ProviderModelOption("llama-3.3-70b-versatile", "Llama 3.3 70B", "দ্রুত ও শক্তিশালী গল্প/কোড জেনারেশন"),
            ProviderModelOption("qwen/qwen3-32b", "Qwen 3 32B", "HTML/CSS/SVG কোডিং-এ দারুণ"),
            ProviderModelOption("openai/gpt-oss-120b", "GPT-OSS 120B", "বড় ও নিখুঁত 2D সিন কোড"),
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
            ProviderModelOption("qwen/qwen3-coder:free", "Qwen 3 Coder (Free)", "SVG ও 2D অ্যানিমেশন কোডিং-এ বিশেষজ্ঞ"),
            ProviderModelOption("meta-llama/llama-3.3-70b-instruct:free", "Llama 3.3 70B (Free)", "বাংলা গল্প ও স্ক্রিপ্টে দারুণ"),
            ProviderModelOption("openrouter/free", "OpenRouter Auto Free", "যে ফ্রি মডেল খালি আছে অটো চালাবে"),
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
            ProviderModelOption("claude-sonnet-4-20250514", "Claude Sonnet 4", "সেরা মানের HTML/CSS/SVG অ্যানিমেশন"),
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
    }
}
