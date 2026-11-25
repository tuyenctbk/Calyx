package com.example.data.remote

/**
 * Playbook model-agnostic execution tiers:
 * - STANDARD: Tier 1 Primary Reasoning model (< 80% quota, Eco Lite off, or BYOK).
 * - ECO_LITE: Tier 2 High-Efficiency Lite model (Eco Lite on, >= 80% quota, or HTTP 429 cascade).
 * - LOCAL_FALLBACK: Tier 3 Zero-Cost Local Deterministic Engine (quota == 0, offline, or no key).
 */
enum class AiTier {
    STANDARD,
    ECO_LITE,
    LOCAL_FALLBACK
}

/**
 * Centralized, model-agnostic AI capability tier configuration.
 * Update model IDs in this single file (or via Remote Config) without touching UI or ViewModels.
 */
object AiModelConfig {
    // Tier 1: Primary Standard Reasoning (used when BYOK is set or quota < 80% and Eco Mode is off)
    const val PRIMARY_REASONING_MODEL = "gemini-2.5-flash"

    // Tier 2: High-Efficiency Economy Lite (auto-cascade on HTTP 429, >= 80% quota, or Eco Lite Mode)
    const val ECONOMY_LITE_MODEL = "gemini-2.5-flash-lite"

    // Free-tier daily allowance when using an app-bundled key (BYOK users bypass this cap)
    const val FREE_DAILY_ALLOWANCE = 10
    const val DAILY_GRACE_CREDITS = 3
    const val SOFT_NUDGE_THRESHOLD_PERCENT = 80
    const val DEDUP_CACHE_TTL_MS = 45_000L
    const val MAX_SLIDING_WINDOW_TURNS = 6

    fun modelForTier(tier: AiTier): String? = when (tier) {
        AiTier.STANDARD -> PRIMARY_REASONING_MODEL
        AiTier.ECO_LITE -> ECONOMY_LITE_MODEL
        AiTier.LOCAL_FALLBACK -> null
    }
}

enum class AiExecutionTier(val badgeLabel: String) {
    BYOK_PRIMARY("BYOK • Flash"),
    BYOK_ECO_LITE("BYOK • Eco Lite"),
    TIER_1_PRIMARY("Cloud • Flash"),
    TIER_2_ECO_LITE("Cloud • Eco Lite"),
    TIER_3_LOCAL_REFLEX("Local • 0 Tokens"),
    CACHED_ZERO_TOKEN("Cached • 0 Tokens")
}

data class AiCallResult<T>(
    val data: T,
    val tier: AiExecutionTier,
    val quotaExhausted: Boolean = false,
    val rateLimited: Boolean = false,
    val statusNote: String? = null
)
