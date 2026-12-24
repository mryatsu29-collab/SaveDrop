package com.angel.savedrop.sandbox

import org.junit.Assert.*
import org.junit.Test

class FeaturePolicyTest {
    private val now = 100_000L
    private fun subscription(plan: Plan = Plan.PREMIUM, status: SubscriptionStatus = SubscriptionStatus.ACTIVE, expires: Long = now + 1000) = Subscription(plan, status, now - 1000, expires, true)

    @Test fun freeHasAdsAndThreeRequests() {
        val policy = FeaturePolicy.forPlan(Plan.FREE)
        assertTrue(policy.adsEnabled); assertEquals(3, policy.dailyLimit); assertFalse(policy.permits(Feature.AUDIO))
    }
    @Test fun basicUnlocksAudioWithoutAds() {
        val policy = FeaturePolicy.forPlan(Plan.BASIC)
        assertFalse(policy.adsEnabled); assertEquals(15, policy.dailyLimit); assertTrue(policy.permits(Feature.AUDIO))
        assertFalse(policy.permits(Feature.ADVANCED_TOOLS))
    }
    @Test fun premiumUnlocksReportButNotBatch() {
        val policy = FeaturePolicy.forPlan(Plan.PREMIUM)
        assertTrue(policy.permits(Feature.ADVANCED_TOOLS)); assertFalse(policy.permits(Feature.PRIORITY_FEATURES)); assertEquals(100, policy.dailyLimit)
    }
    @Test fun proUnlocksAllAndUnlimited() {
        val policy = FeaturePolicy.forPlan(Plan.PRO)
        assertTrue(policy.unlimitedUsage); assertTrue(Feature.entries.all(policy::permits)); assertFalse(policy.adsEnabled)
    }
    @Test fun cancelledRetainsAccessUntilExpiry() { assertEquals(Plan.PREMIUM, subscription(status = SubscriptionStatus.CANCELLED).effectivePlan(now)) }
    @Test fun expiredCancelledFallsBackToFree() { assertEquals(Plan.FREE, subscription(status = SubscriptionStatus.CANCELLED, expires = now).effectivePlan(now)) }
    @Test fun expiredStatusCannotGrantAccessWithFutureDate() { assertEquals(Plan.FREE, subscription(status = SubscriptionStatus.EXPIRED).effectivePlan(now)) }
    @Test fun trialUsesPlanFeatures() { assertTrue(FeaturePolicy.resolve(subscription(status = SubscriptionStatus.TRIAL), now).permits(Feature.ADVANCED_TOOLS)) }
    @Test fun expiredSubscriptionRestoresAds() { assertTrue(FeaturePolicy.resolve(subscription(expires = now), now).adsEnabled) }
    @Test fun adsOverrideIsIndependentOfPlan() { assertTrue(FeaturePolicy.resolve(subscription(Plan.PRO), now, ads = true).adsEnabled) }
    @Test fun removingAdsDoesNotUnlockPremium() {
        val policy = FeaturePolicy.resolve(subscription(Plan.FREE), now, ads = false)
        assertFalse(policy.adsEnabled); assertFalse(policy.permits(Feature.AUDIO))
    }
    @Test fun quotaOverrideAlsoRestrictsPro() {
        val policy = FeaturePolicy.resolve(subscription(Plan.PRO), now, limit = 2)
        assertFalse(policy.unlimitedUsage); assertNotNull(FeaturePolicy.denial(policy, 2, 0, false))
    }
    @Test fun exactQuotaBoundaryBlocksNextRequest() {
        val policy = FeaturePolicy.forPlan(Plan.FREE)
        assertNull(FeaturePolicy.denial(policy, 2, 0, false)); assertNotNull(FeaturePolicy.denial(policy, 3, 0, false))
    }
    @Test fun rewardGrantsOneExtraRequestNotAudio() {
        val policy = FeaturePolicy.forPlan(Plan.FREE)
        assertNull(FeaturePolicy.denial(policy, 3, 1, false)); assertNotNull(FeaturePolicy.denial(policy, 4, 1, false))
        assertNotNull(FeaturePolicy.denial(policy, 0, 1, true))
    }
    @Test fun proQuotaHasNoIntegerOverflow() { assertNull(FeaturePolicy.denial(FeaturePolicy.forPlan(Plan.PRO), Int.MAX_VALUE, 20, false)) }
    @Test fun zeroLimitBlocksAllRequests() { assertNotNull(FeaturePolicy.denial(FeaturePolicy.resolve(subscription(), now, limit = 0), 0, 0, false)) }
}
