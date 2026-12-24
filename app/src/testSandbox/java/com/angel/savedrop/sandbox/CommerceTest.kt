package com.angel.savedrop.sandbox

import org.junit.Assert.*
import org.junit.Test

class CommerceTest {
    @Test fun freeAlwaysHasZeroIllustrativePrice() {BillingCycle.entries.forEach{assertEquals(0,PriceCatalog.total(Plan.FREE,it))}}
    @Test fun annualBillsTenMonthsAndSavesTwo() {Plan.entries.forEach{assertEquals(PriceCatalog.monthly(it)*10,PriceCatalog.total(it,BillingCycle.ANNUAL))}}
    @Test fun annualDurationIsOneYear() {assertEquals(365L*24*60*60*1000,PriceCatalog.period(BillingCycle.ANNUAL))}
    @Test fun knownTestCardIsAccepted() {assertNull(PriceCatalog.cardError("4242 4242 4242 4242","Alex","12/30","123","México","01000"))}
    @Test fun nonTestCardsAreNeverAccepted() {assertNotNull(PriceCatalog.cardError("5555555555554444","Alex","12/30","123","México","01000"))}
    @Test fun invalidDetailsAreRejected() {
        assertNotNull(PriceCatalog.cardError("4242424242424242","","12/30","123","México","01000"))
        assertNotNull(PriceCatalog.cardError("4242424242424242","Alex","10/22","123","México","01000"))
        assertNotNull(PriceCatalog.cardError("4242424242424242","Alex","12/30","999","México","01000"))
        assertNotNull(PriceCatalog.cardError("4242424242424242","Alex","12/30","123","","01000"))
    }
}
