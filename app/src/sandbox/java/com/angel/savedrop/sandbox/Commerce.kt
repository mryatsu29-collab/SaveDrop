package com.angel.savedrop.sandbox

enum class BillingCycle { MONTHLY, ANNUAL }
data class Invoice(val id: String, val at: Long, val plan: Plan, val cycle: BillingCycle, val amount: Int, val method: String, val approved: Boolean)
object PriceCatalog {
    fun monthly(plan: Plan) = when(plan) { Plan.FREE -> 0; Plan.BASIC -> 39; Plan.PREMIUM -> 79; Plan.PRO -> 149 }
    fun total(plan: Plan, cycle: BillingCycle) = monthly(plan) * if(cycle == BillingCycle.ANNUAL) 10 else 1
    fun period(cycle: BillingCycle) = if(cycle == BillingCycle.ANNUAL) 365L * 24 * 60 * 60 * 1000 else SandboxConfig.periodMillis
    fun cardError(number: String, name: String, expiry: String, cvv: String, country: String, postal: String): String? = when {
        number.filter(Char::isDigit) != "4242424242424242" -> "Usa únicamente la tarjeta de prueba 4242 4242 4242 4242. No introduzcas tarjetas reales."
        name.trim().length < 2 -> "Indica un titular ficticio."
        expiry != "12/30" -> "La fecha de la tarjeta de prueba es 12/30."
        cvv != "123" -> "El código de prueba es 123."
        country.isBlank() || postal.length < 4 -> "Completa país y código postal ficticios."
        else -> null
    }
}
