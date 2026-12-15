package com.monolabs.speedlimiter

internal data class RewardAdTierProgress(
    val label: String,
    val completed: Int,
    val required: Int,
    val bonusUnlocked: Boolean,
)

internal const val PERMANENT_PRO_REWARD_COUNT = 30

internal fun rewardAccessIsUnlimited(totalCompleted: Int): Boolean =
    totalCompleted >= PERMANENT_PRO_REWARD_COUNT

/** 5 ads unlock bonus targets, 10 additional unlock VIP, and 15 additional unlock PRO. */
internal fun rewardAdTierProgress(totalCompleted: Int): RewardAdTierProgress {
    val count = totalCompleted.coerceAtLeast(0)
    return when {
        count < 5 -> RewardAdTierProgress("BONUS", count, 5, false)
        count < 15 -> RewardAdTierProgress("VIP SERVER", count - 5, 10, true)
        count < 30 -> RewardAdTierProgress("PRO SERVER", count - 15, 15, true)
        else -> RewardAdTierProgress("PRO SERVER", 15, 15, true)
    }
}

internal fun formatRewardAccessTime(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val days = safe / 86_400L
    val hours = (safe % 86_400L) / 3_600L
    val minutes = (safe % 3_600L) / 60L
    val remainder = safe % 60L
    return if (days > 0L) {
        String.format(java.util.Locale.US, "%dd %02d:%02d:%02d", days, hours, minutes, remainder)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, remainder)
    }
}
