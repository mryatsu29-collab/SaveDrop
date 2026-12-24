package com.angel.savedrop.sandbox

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test

class SandboxStoreTest {
    private class Memory(var value: String? = null) : SandboxPersistence {
        override fun load() = value
        override fun save(value: String) { this.value = value }
    }
    private var time = 1_790_726_400_000L
    private var elapsed = 1000L
    private lateinit var disk: Memory
    private lateinit var store: SandboxStore
    private val account get() = store.state.value.account!!
    @Before fun setup() = runBlocking {
        disk = Memory(seed)
        store = SandboxStore.forTesting(disk, { time }, { elapsed })
        store.initialize()
        check(store.state.value.ready) { store.state.value.error.orEmpty() }
        store.login("free@savedrop.test", SandboxConfig.demoPassword)
    }
    @Test fun demoAccountsCoverAllStates() = runBlocking {
        for (plan in Plan.entries) {
            store.login("${plan.name.lowercase()}@savedrop.test", SandboxConfig.demoPassword)
            assertEquals(plan, account.subscription.plan)
        }
        for ((name, status) in listOf("trial" to SubscriptionStatus.TRIAL, "expired" to SubscriptionStatus.EXPIRED, "cancelled" to SubscriptionStatus.CANCELLED)) {
            store.login("$name@savedrop.test", SandboxConfig.demoPassword); assertEquals(status, account.subscription.status)
        }
        store.login("payment@savedrop.test", SandboxConfig.demoPassword); assertTrue(account.paymentError)
    }
    @Test fun registerNormalizeAndPersistSession() = runBlocking {
        store.register(" Tester ", " NEW@Example.test ", "test-password")
        val reopened = SandboxStore.forTesting(disk, { time }, { elapsed }); reopened.initialize()
        assertEquals("new@example.test", reopened.state.value.account?.email)
        assertEquals("Tester", reopened.state.value.account?.name)
        assertFalse(disk.value!!.contains("test-password"))
    }
    @Test fun duplicateRegistrationDoesNotReplacePassword() = runBlocking {
        assertTrue(runCatching { store.register("Overwrite", "free@savedrop.test", "other-password") }.isFailure)
        store.logout(); store.login("free@savedrop.test", SandboxConfig.demoPassword)
        assertEquals("Free", account.name)
    }
    @Test fun invalidRegistrationIsRejected() = runBlocking {
        assertTrue(runCatching { store.register("", "invalid", "short") }.isFailure)
        assertTrue(runCatching { store.register("Tester", "a@b.test", "short") }.isFailure)
    }
    @Test fun wrongPasswordDoesNotCreateSession() = runBlocking {
        store.logout()
        assertTrue(runCatching { store.login("free@savedrop.test", "wrong-password") }.isFailure)
        assertNull(store.state.value.account)
    }
    @Test fun logoutPersistsAndBlocksDownloads() = runBlocking {
        store.logout()
        val reopened = SandboxStore.forTesting(disk, { time }, { elapsed }); reopened.initialize()
        assertNull(reopened.state.value.account); assertNotNull(reopened.admit(false, "test"))
    }
    @Test fun passwordRecoveryIsSingleUse() = runBlocking {
        val code = store.requestRecovery("free@savedrop.test")
        store.resetPassword("free@savedrop.test", code, "new-password")
        assertTrue(runCatching { store.resetPassword("free@savedrop.test", code, "newer-password") }.isFailure)
        store.logout(); store.login("free@savedrop.test", "new-password")
        assertEquals("free@savedrop.test", account.email)
    }
    @Test fun recoveryRejectsWrongCodeAndExpiry() = runBlocking {
        val code = store.requestRecovery("free@savedrop.test")
        assertTrue(runCatching { store.resetPassword("free@savedrop.test", "bad", "new-password") }.isFailure)
        time += 301_000
        assertTrue(runCatching { store.resetPassword("free@savedrop.test", code, "new-password") }.isFailure)
    }
    @Test fun purchasePersistsAllSubscriptionFields() = runBlocking {
        assertTrue(store.purchase(Plan.PREMIUM, false))
        val reopened = SandboxStore.forTesting(disk, { time }, { elapsed }); reopened.initialize()
        val subscription = reopened.state.value.account!!.subscription
        assertEquals(Plan.PREMIUM, subscription.plan); assertEquals(time, subscription.started)
        assertEquals(time + SandboxConfig.periodMillis, subscription.expires); assertTrue(subscription.renew)
    }
    @Test fun rejectedPaymentPreservesExistingSubscriptionAndReceipt() {
        store.purchase(Plan.BASIC, false); val before = account.subscription
        assertFalse(store.purchase(Plan.PRO, true)); assertEquals(before, account.subscription); assertTrue(account.paymentError)
        store.setPlan(Plan.FREE); store.restore(); assertEquals(Plan.BASIC, account.subscription.plan)
    }
    @Test fun upgradeAndDowngradeAreImmediate() {
        store.purchase(Plan.PRO, false); assertTrue(account.access.unlimitedUsage)
        store.purchase(Plan.BASIC, false); assertEquals(15, account.access.dailyLimit); assertFalse(account.access.unlimitedUsage)
    }
    @Test fun cancelRetainsAccessButDisablesRenewal() {
        store.purchase(Plan.PREMIUM, false); store.cancel()
        assertEquals(SubscriptionStatus.CANCELLED, account.subscription.status)
        assertFalse(account.subscription.renew); assertTrue(account.access.permits(Feature.ADVANCED_TOOLS))
    }
    @Test fun naturalExpiryReturnsToFreeAndCannotRestore() {
        store.purchase(Plan.PREMIUM, false); time += SandboxConfig.periodMillis; store.refresh()
        assertEquals(SubscriptionStatus.EXPIRED, account.subscription.status); assertTrue(account.access.adsEnabled)
        assertTrue(runCatching { store.restore() }.isFailure)
    }
    @Test fun forcedExpiryRevokesReceipt() {
        store.purchase(Plan.PREMIUM, false); store.expire(); assertTrue(account.access.adsEnabled)
        assertTrue(runCatching { store.restore() }.isFailure)
    }
    @Test fun renewExtendsActivePeriodAndRevivesExpired() {
        store.purchase(Plan.BASIC, false); val expires = account.subscription.expires
        store.renew(); assertEquals(expires + SandboxConfig.periodMillis, account.subscription.expires)
        store.expire(); store.renew(); assertEquals(time + SandboxConfig.periodMillis, account.subscription.expires)
        assertEquals(SubscriptionStatus.ACTIVE, account.subscription.status)
    }
    @Test fun manualOverrideDoesNotForgeReceipt() {
        store.setPlan(Plan.PRO); assertTrue(runCatching { store.restore() }.isFailure)
    }
    @Test fun freeRevokesPreviouslyPurchasedPlan() {
        store.purchase(Plan.PRO, false); store.purchase(Plan.FREE, false)
        assertTrue(account.access.adsEnabled); assertTrue(runCatching { store.restore() }.isFailure)
    }
    @Test fun trialLastsSevenDays() {
        store.setPlan(Plan.PREMIUM, true); assertEquals(time + SandboxConfig.trialMillis, account.subscription.expires)
        assertEquals(SubscriptionStatus.TRIAL, account.subscription.status); assertFalse(account.subscription.renew)
    }
    @Test fun overridesPersistAndCanBeCleared() = runBlocking {
        store.overrideAds(false); store.overrideLimit(6)
        val reopened = SandboxStore.forTesting(disk, { time }, { elapsed }); reopened.initialize()
        assertFalse(reopened.state.value.account!!.access.adsEnabled); assertEquals(6, reopened.state.value.account!!.access.dailyLimit)
        reopened.overrideAds(null); reopened.overrideLimit(null)
        assertTrue(reopened.state.value.account!!.access.adsEnabled); assertEquals(3, reopened.state.value.account!!.access.dailyLimit)
    }
    @Test fun quotaIsAtomicUnderConcurrentRequests() = runBlocking {
        val results = (1..20).map { id -> async(Dispatchers.Default) { store.admit(false, "$id") } }.awaitAll()
        assertEquals(3, results.count { it == null }); assertEquals(3, account.used)
    }
    @Test fun retryOfSameReservationDoesNotDoubleCountOrFailAtQuota() {
        repeat(3) { assertNull(store.admit(false, "$it")) }
        assertNull(store.admit(false, "2")); assertEquals(3, account.used)
    }
    @Test fun refundReturnsQuotaOnce() {
        store.admit(false, "test"); store.refund("test"); store.refund("test"); assertEquals(0, account.used)
    }
    @Test fun audioDenialDoesNotConsumeQuota() {
        assertNotNull(store.admit(true, "test")); assertEquals(0, account.used)
    }
    @Test fun dailyUsageAndRewardsReset() {
        store.admit(false, "test"); val token = store.startReward(); elapsed += 3000; store.completeReward(token)
        time += 24 * 60 * 60 * 1000; store.refresh(); assertEquals(0, account.used); assertEquals(0, account.bonus)
    }
    @Test fun rewardedAdRequiresTimeAndOnlyGrantsOnce() {
        val token = store.startReward(); assertFalse(store.completeReward(token)); elapsed += 3000
        assertFalse(store.completeReward("wrong")); assertTrue(store.completeReward(token)); assertFalse(store.completeReward(token))
        assertEquals(1, account.bonus)
    }
    @Test fun upgradeCancelsAdAndCannotAwardOldTokenAfterDowngrade() {
        val token = store.startReward(); elapsed += 3000; store.purchase(Plan.PRO, false)
        assertTrue(runCatching { store.startReward() }.isFailure)
        store.purchase(Plan.FREE, false); assertFalse(store.completeReward(token))
    }
    @Test fun stateAndRewardsDoNotLeakBetweenAccounts() = runBlocking {
        store.admit(false, "test"); val token = store.startReward(); elapsed += 3000; store.logout()
        store.login("basic@savedrop.test", SandboxConfig.demoPassword)
        assertEquals(0, account.used); assertFalse(store.completeReward(token)); assertEquals(Plan.BASIC, account.subscription.plan)
    }
    @Test fun resetClearsStateWithoutDeletingCredentials() = runBlocking {
        store.purchase(Plan.PRO, false); store.overrideAds(true); store.overrideLimit(9); store.admit(false, "test")
        store.resetAccount()
        assertEquals(Plan.FREE, account.subscription.plan); assertEquals(0, account.used); assertNull(account.adsOverride); assertNull(account.limitOverride)
        assertTrue(account.events.isEmpty()); assertTrue(runCatching { store.restore() }.isFailure)
        store.logout(); store.login("free@savedrop.test", SandboxConfig.demoPassword)
        assertEquals("free@savedrop.test", account.email)
    }
    @Test fun corruptedDataIsReportedNotOverwritten() = runBlocking {
        val broken = Memory("not-json")
        val reopened = SandboxStore.forTesting(broken, { time }, { elapsed }); reopened.initialize()
        assertFalse(reopened.state.value.ready); assertNotNull(reopened.state.value.error); assertEquals("not-json", broken.value)
    }
    @Test fun eventHistoryIsBounded() {
        repeat(35) { store.purchase(Plan.BASIC, false) }; assertEquals(30, account.events.size)
    }
    @Test fun annualInvoicePersistsWithoutCardDetails() = runBlocking {
        store.purchase(Plan.PREMIUM,false,BillingCycle.ANNUAL,"Tarjeta de prueba")
        val reopened=SandboxStore.forTesting(disk,{time},{elapsed});reopened.initialize()
        val result=reopened.state.value.account!!
        assertEquals(BillingCycle.ANNUAL,result.cycle);assertEquals(790,result.invoices.single().amount)
        assertEquals(time+PriceCatalog.period(BillingCycle.ANNUAL),result.subscription.expires)
        assertFalse(disk.value!!.contains("4242"));assertTrue(result.invoices.single().approved)
    }
    @Test fun rejectedInvoiceDoesNotChangeBillingCycle() {
        store.purchase(Plan.BASIC,false,BillingCycle.MONTHLY,"Google Pay")
        store.purchase(Plan.PRO,true,BillingCycle.ANNUAL,"PayPal")
        assertEquals(BillingCycle.MONTHLY,account.cycle);assertFalse(account.invoices.first().approved)
        assertEquals(Plan.BASIC,account.subscription.plan)
    }
    @Test fun restoreAlsoRestoresPurchasedCadence() {
        store.purchase(Plan.PREMIUM,false,BillingCycle.ANNUAL,"Prueba")
        store.setPlan(Plan.FREE);store.restore();assertEquals(BillingCycle.ANNUAL,account.cycle)
    }
    @Test fun annualRenewalExtendsOneYear() {
        store.purchase(Plan.BASIC,false,BillingCycle.ANNUAL,"Prueba");val expiry=account.subscription.expires
        store.renew();assertEquals(expiry+PriceCatalog.period(BillingCycle.ANNUAL),account.subscription.expires)
    }
    @Test fun monthlyUsageSurvivesDayRollover() {
        time=java.time.Instant.parse("2026-09-15T12:00:00Z").toEpochMilli();store.refresh()
        store.admit(false,"monthly-test");time+=24*60*60*1000;store.refresh()
        assertEquals(0,account.used);assertEquals(1,account.monthlyUsed)
    }
    @Test fun reportAndFiscalProfileSurviveReopening() = runBlocking {
        store.report("Reporte ficticio de ejemplo.");store.fiscal("Empresa de ejemplo","Dirección ficticia")
        val reopened=SandboxStore.forTesting(disk,{time},{elapsed});reopened.initialize()
        assertEquals("Empresa de ejemplo",reopened.state.value.account!!.fiscalName)
        assertEquals("Reporte ficticio de ejemplo.",reopened.state.value.account!!.reports.single())
    }
    companion object {
        private lateinit var seed: String
        @JvmStatic @BeforeClass fun seedAccounts() = runBlocking {
            val disk = Memory()
            val store = SandboxStore.forTesting(disk, { 1_790_726_400_000L }, { 1000L })
            store.initialize(); check(store.state.value.ready) { store.state.value.error.orEmpty() }
            seed = disk.value!!
        }
    }
}
