package com.angel.savedrop.sandbox

enum class Plan { FREE, BASIC, PREMIUM, PRO }
enum class SubscriptionStatus { ACTIVE, TRIAL, CANCELLED, EXPIRED }
enum class Feature { AUDIO, ADVANCED_TOOLS, PRIORITY_FEATURES }

data class Subscription(
    val plan: Plan = Plan.FREE,
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val started: Long = 0,
    val expires: Long = 0,
    val renew: Boolean = false,
) {
    fun effectivePlan(now: Long): Plan = if (plan == Plan.FREE || status == SubscriptionStatus.EXPIRED || expires <= now) Plan.FREE else plan
}

data class Entitlements(
    val adsEnabled: Boolean,
    val dailyLimit: Int,
    val features: Set<Feature>,
    val unlimitedUsage: Boolean = false,
) {
    fun permits(feature: Feature) = feature in features
}

object FeaturePolicy {
    fun forPlan(plan: Plan): Entitlements = when (plan) {
        Plan.FREE -> Entitlements(true, 3, emptySet())
        Plan.BASIC -> Entitlements(false, 15, setOf(Feature.AUDIO))
        Plan.PREMIUM -> Entitlements(false, 100, setOf(Feature.AUDIO, Feature.ADVANCED_TOOLS))
        Plan.PRO -> Entitlements(false, Int.MAX_VALUE, Feature.entries.toSet(), true)
    }
    fun resolve(subscription: Subscription, now: Long, ads: Boolean? = null, limit: Int? = null): Entitlements {
        val base = forPlan(subscription.effectivePlan(now))
        return base.copy(adsEnabled = ads ?: base.adsEnabled, dailyLimit = limit ?: base.dailyLimit,
            unlimitedUsage = limit == null && base.unlimitedUsage)
    }
    fun denial(access: Entitlements, used: Int, bonus: Int, audio: Boolean): String? = when {
        audio && !access.permits(Feature.AUDIO) -> "El audio requiere Basic o superior. Cambia de plan en TEST · Cuenta. No se realizan cobros."
        !access.unlimitedUsage && used.toLong() >= access.dailyLimit.toLong() + bonus -> "Límite diario de pruebas alcanzado. Cambia de plan o mira un anuncio simulado en TEST · Cuenta."
        else -> null
    }
}

object SandboxConfig {
    const val demoPassword = "SaveDrop123!"
    const val periodMillis = 30L * 24 * 60 * 60 * 1000
    const val trialMillis = 7L * 24 * 60 * 60 * 1000
}

/** Provider seams. No production authentication, ad or billing SDK is linked here. */
interface AuthRepository {
    suspend fun login(email: String, password: String)
    suspend fun register(name: String, email: String, password: String)
    fun logout()
    suspend fun resetPassword(email: String, code: String, password: String)
}
interface SubscriptionRepository {
    fun purchase(plan: Plan, reject: Boolean, cycle: BillingCycle = BillingCycle.MONTHLY, method: String = "Prueba local"): Boolean
    fun restore()
    fun cancel()
    fun expire()
    fun renew()
}

enum class AdKind { BANNER, INTERSTITIAL, REWARDED }
interface AdSimulator {
    fun startReward(): String
    fun completeReward(token: String): Boolean
}
