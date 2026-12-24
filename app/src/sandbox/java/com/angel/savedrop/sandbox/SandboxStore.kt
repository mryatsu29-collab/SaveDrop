package com.angel.savedrop.sandbox

import android.content.Context
import android.content.SharedPreferences
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

interface SandboxPersistence {
    fun load(): String?
    fun save(value: String)
}
private class LocalPersistence(context: Context) : SandboxPersistence {
    private val preferences: SharedPreferences = context.getSharedPreferences("sandbox_accounts_v1", Context.MODE_PRIVATE)
    override fun load() = preferences.getString("data", null)
    override fun save(value: String) { preferences.edit().putString("data", value).apply() }
}

data class TestAccount(
    val email: String,
    val name: String,
    val subscription: Subscription,
    val access: Entitlements,
    val used: Int,
    val bonus: Int,
    val adsOverride: Boolean?,
    val limitOverride: Int?,
    val paymentError: Boolean,
    val events: List<String>,
    val cycle: BillingCycle = BillingCycle.MONTHLY,
    val invoices: List<Invoice> = emptyList(),
    val monthlyUsed: Int = 0,
    val fiscalName: String = "",
    val fiscalAddress: String = "",
    val reports: List<String> = emptyList(),
)
data class SandboxState(val ready: Boolean = false, val account: TestAccount? = null, val error: String? = null)

/** Local-only, per-package store. Every mutation is serialized, including quota reservations. */
class SandboxStore private constructor(
    private val persistence: SandboxPersistence,
    private val now: () -> Long = System::currentTimeMillis,
    private val elapsed: () -> Long = { System.nanoTime() / 1_000_000 },
) : AuthRepository, SubscriptionRepository, AdSimulator {
    private var root = JSONObject()
    private val initMutex = Mutex()
    private val mutable = MutableStateFlow(SandboxState())
    val state = mutable.asStateFlow()
    private val random = SecureRandom()
    private var recovery: Triple<String, String, Long>? = null
    private var reward: Triple<String, String, Long>? = null

    suspend fun initialize() = initMutex.withLock {
        if (state.value.ready) return@withLock
        withContext(Dispatchers.IO) {
            try {
                val saved = persistence.load()
                val data = if (saved == null) JSONObject().put("accounts", JSONObject()) else JSONObject(saved)
                require(data.has("accounts")) { "Datos de prueba incompletos" }
                if (saved == null) {
                    for (plan in Plan.entries) {
                        val email = "${plan.name.lowercase()}@savedrop.test"
                        val account = newAccount(plan.name.lowercase().replaceFirstChar { it.uppercase() }, email, SandboxConfig.demoPassword)
                        account.put("subscription", encode(Subscription(plan, started = now(),
                            expires = now() + SandboxConfig.periodMillis, renew = plan != Plan.FREE)))
                        data.getJSONObject("accounts").put(email, account)
                    }
                    // Additional demo accounts exercise lifecycle states immediately.
                    for ((name, status) in listOf("trial" to SubscriptionStatus.TRIAL, "expired" to SubscriptionStatus.EXPIRED, "cancelled" to SubscriptionStatus.CANCELLED, "payment" to SubscriptionStatus.ACTIVE)) {
                        val email = "$name@savedrop.test"
                        val account = newAccount(name, email, SandboxConfig.demoPassword)
                        account.put("subscription", encode(Subscription(Plan.PREMIUM, status, now(),
                            now() + SandboxConfig.trialMillis, status == SubscriptionStatus.ACTIVE)))
                        account.put("paymentError", name == "payment")
                        data.getJSONObject("accounts").put(email, account)
                    }
                }
                synchronized(this@SandboxStore) { root = data; publish() }
            } catch (e: Exception) {
                mutable.value = SandboxState(error = "No se pudieron leer los datos de prueba. No se han borrado. ${e.message}")
            }
        }
    }

    private fun normalized(email: String) = email.trim().lowercase(java.util.Locale.ROOT)
    private fun validate(email: String, password: String) {
        require(email.length <= 254 && EMAIL.matches(email)) { "Introduce un correo válido." }
        require(password.length in 8..128) { "La contraseña debe tener entre 8 y 128 caracteres." }
    }
    private fun hash(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }
    private fun credential(password: String): JSONObject {
        val salt = ByteArray(16).also(random::nextBytes)
        return JSONObject().put("salt", Base64.getEncoder().encodeToString(salt))
            .put("hash", Base64.getEncoder().encodeToString(hash(password, salt)))
    }
    private fun newAccount(name: String, email: String, password: String) = JSONObject()
        .put("name", name).put("email", email).put("credential", credential(password)).put("subscription", encode(Subscription()))
    override suspend fun register(name: String, email: String, password: String) = withContext(Dispatchers.Default) {
        val key = normalized(email); validate(key, password)
        require(name.trim().length in 1..60) { "El nombre debe tener entre 1 y 60 caracteres." }
        val account = newAccount(name.trim(), key, password)
        synchronized(this@SandboxStore) {
            require(!accounts().has(key)) { "Ya existe una cuenta con ese correo en este dispositivo." }
            accounts().put(key, account); root.put("session", key); publish()
        }
    }
    override suspend fun login(email: String, password: String) = withContext(Dispatchers.Default) {
        val key = normalized(email)
        require(password.length <= 128) { "Credenciales incorrectas." }
        val account = synchronized(this@SandboxStore) { accounts().optJSONObject(key)?.toString() }
        require(account != null) { "Credenciales incorrectas." }
        val cred = JSONObject(account).getJSONObject("credential")
        val actual = hash(password, Base64.getDecoder().decode(cred.getString("salt")))
        require(MessageDigest.isEqual(actual, Base64.getDecoder().decode(cred.getString("hash")))) { "Credenciales incorrectas." }
        synchronized(this@SandboxStore) { root.put("session", key); publish() }
    }
    @Synchronized override fun logout() { root.remove("session"); reward = null; recovery = null; publish() }
    @Synchronized fun requestRecovery(email: String): String {
        val key = normalized(email)
        require(accounts().has(key)) { "No existe esa cuenta local." }
        val code = (100000 + random.nextInt(900000)).toString()
        recovery = Triple(key, code, now() + 5 * 60_000)
        return code // Intentionally displayed in TEST, never sent to a real email service.
    }
    override suspend fun resetPassword(email: String, code: String, password: String) = withContext(Dispatchers.Default) {
        val key = normalized(email); validate(key, password)
        val cred = credential(password)
        synchronized(this@SandboxStore) {
            val reset = recovery
            require(reset != null && reset.first == key && reset.second == code.trim() && reset.third > now()) { "Código incorrecto o vencido. Solicita otro." }
            accounts().getJSONObject(key).put("credential", cred); recovery = null; publish()
        }
    }
    private fun accounts() = root.getJSONObject("accounts")
    private fun current() = accounts().optJSONObject(root.optString("session")) ?: error("Inicia sesión en SaveDrop Test.")
    private fun decode(o: JSONObject?): Subscription = if (o == null) Subscription() else Subscription(
        Plan.valueOf(o.getString("plan")), SubscriptionStatus.valueOf(o.getString("status")), o.optLong("started"), o.optLong("expires"), o.optBoolean("renew"))
    private fun encode(s: Subscription) = JSONObject().put("plan", s.plan.name).put("status", s.status.name)
        .put("started", s.started).put("expires", s.expires).put("renew", s.renew)
    private fun event(a: JSONObject, message: String) {
        val events = a.optJSONArray("events") ?: JSONArray()
        val next = JSONArray().put("${Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault()).toLocalDateTime().withNano(0)} · $message")
        for (i in 0 until minOf(events.length(), 29)) next.put(events.getString(i))
        a.put("events", next)
    }
    @Synchronized fun refresh() { if (state.value.ready) publish() }
    private fun publish() {
        val a = accounts().optJSONObject(root.optString("session"))
        val view = a?.let {
            val today = Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault()).toLocalDate().toString()
            if (it.optString("month") != today.take(7)) { it.put("month", today.take(7)); it.put("monthlyUsed", 0) }
            if (it.optString("day") != today) {
                it.put("day", today).put("used", 0).put("bonus", 0).put("reservations", JSONObject())
            }
            var s = decode(it.optJSONObject("subscription"))
            if (s.plan != Plan.FREE && s.status != SubscriptionStatus.EXPIRED && s.expires <= now()) {
                s = s.copy(status = SubscriptionStatus.EXPIRED, renew = false)
                it.put("subscription", encode(s)); event(it, "Suscripción vencida; acceso Free.")
            }
            val ads = if (it.has("ads")) it.getBoolean("ads") else null
            val limit = if (it.has("limit")) it.getInt("limit") else null
            TestAccount(it.getString("email"), it.getString("name"), s,
                FeaturePolicy.resolve(s, now(), ads, limit), it.optInt("used"), it.optInt("bonus"), ads, limit,
                it.optBoolean("paymentError"), it.optJSONArray("events")?.let { e -> List(e.length()) { n -> e.getString(n) } } ?: emptyList(),
                BillingCycle.valueOf(it.optString("cycle", "MONTHLY")),
                it.optJSONArray("invoices")?.let { list -> List(list.length()) { index -> list.getJSONObject(index).let { inv -> Invoice(inv.getString("id"), inv.getLong("at"), Plan.valueOf(inv.getString("plan")), BillingCycle.valueOf(inv.getString("cycle")), inv.getInt("amount"), inv.getString("method"), inv.getBoolean("approved")) } } } ?: emptyList(),
                it.optInt("monthlyUsed"), it.optString("fiscalName"), it.optString("fiscalAddress"),
                it.optJSONArray("reports")?.let { drafts -> List(drafts.length()) { index -> drafts.getJSONObject(index).getString("body") } } ?: emptyList())
        }
        persistence.save(root.toString())
        if (view?.access?.adsEnabled != true) reward = null
        mutable.value = SandboxState(true, view)
    }
    @Synchronized override fun purchase(plan: Plan, reject: Boolean, cycle: BillingCycle, method: String): Boolean {
        val a = current()
        val invoices = JSONArray()
        invoices.put(JSONObject().put("id", "TEST-${UUID.randomUUID().toString().take(8)}").put("at", now()).put("plan", plan.name).put("cycle", cycle.name).put("amount", PriceCatalog.total(plan, cycle)).put("method", method.take(40)).put("approved", !reject || plan == Plan.FREE))
        a.optJSONArray("invoices")?.let { old -> for (i in 0 until minOf(old.length(), 99)) invoices.put(old.getJSONObject(i)) }
        a.put("invoices", invoices)
        if (reject && plan != Plan.FREE) { a.put("paymentError", true); event(a, "Pago simulado rechazado. Se conserva el acceso anterior."); publish(); return false }
        val now = now()
        val s = Subscription(plan, started = now, expires = if (plan == Plan.FREE) 0 else now + PriceCatalog.period(cycle), renew = plan != Plan.FREE)
        a.put("cycle", cycle.name).put("receiptCycle", cycle.name)
        a.put("subscription", encode(s)).put("paymentError", false)
        // Going Free revokes the locally restorable receipt as well.
        a.put("receipt", encode(s)); event(a, "Transacción simulada ${UUID.randomUUID().toString().take(8)} · ${plan.name} · 0 cobros")
        publish(); return true
    }
    @Synchronized override fun cancel() {
        val a = current(); val s = decode(a.optJSONObject("subscription"))
        require(s.effectivePlan(now()) != Plan.FREE) { "No hay una suscripción activa que cancelar." }
        val cancelled = s.copy(status = SubscriptionStatus.CANCELLED, renew = false)
        a.put("subscription", encode(cancelled)).put("receipt", encode(cancelled)); event(a, "Renovación cancelada; acceso hasta el vencimiento."); publish()
    }
    @Synchronized override fun expire() {
        val a = current(); val s = decode(a.optJSONObject("subscription")).copy(status = SubscriptionStatus.EXPIRED, expires = now() - 1, renew = false)
        a.put("subscription", encode(s)).put("receipt", encode(s)); event(a, "Vencimiento simulado."); publish()
    }
    @Synchronized override fun renew() {
        val a = current(); val previous = decode(a.optJSONObject("subscription"))
        require(previous.plan != Plan.FREE) { "Selecciona primero un plan de pago simulado." }
        val now = now()
        val cycle = BillingCycle.valueOf(a.optString("cycle", "MONTHLY"))
        val s = previous.copy(status = SubscriptionStatus.ACTIVE, expires = maxOf(now, previous.expires) + PriceCatalog.period(cycle), renew = true)
        a.put("subscription", encode(s)).put("receipt", encode(s)).put("paymentError", false); event(a, "Renovación simulada por 30 días."); publish()
    }
    @Synchronized override fun restore() {
        val a = current(); val receipt = a.optJSONObject("receipt") ?: error("No hay compras simuladas guardadas para esta cuenta.")
        val s = decode(receipt)
        require(s.effectivePlan(now()) != Plan.FREE) { "La compra local está vencida o fue revocada." }
        a.put("subscription", encode(s)).put("cycle", a.optString("receiptCycle", "MONTHLY")); event(a, "Compra local restaurada."); publish()
    }
    @Synchronized fun setPlan(plan: Plan, trial: Boolean = false) {
        val a = current(); val now = now()
        a.put("cycle", BillingCycle.MONTHLY.name)
        a.put("subscription", encode(Subscription(plan, if (trial) SubscriptionStatus.TRIAL else SubscriptionStatus.ACTIVE, now,
            now + if (trial) SandboxConfig.trialMillis else SandboxConfig.periodMillis, !trial && plan != Plan.FREE)))
        a.put("paymentError", false); event(a, "Override de testing: $plan${if (trial) " · prueba de 7 días" else ""}"); publish()
    }
    @Synchronized fun overrideAds(value: Boolean?) { if (value == null) current().remove("ads") else current().put("ads", value); publish() }
    @Synchronized fun overrideLimit(value: Int?) { require(value == null || value in 0..10000); if (value == null) current().remove("limit") else current().put("limit", value); publish() }
    @Synchronized fun resetUsage() { current().put("used", 0).put("bonus", 0).put("reservations", JSONObject()); publish() }
    @Synchronized fun rename(name: String) { require(name.trim().length in 1..60); current().put("name", name.trim()); publish() }
    @Synchronized fun fiscal(name: String, address: String) { require(name.length <= 100 && address.length <= 250); current().put("fiscalName", name).put("fiscalAddress", address); event(current(), "Datos de facturación de prueba actualizados."); publish() }
    @Synchronized fun report(text: String) { require(text.trim().length in 10..2000) { "Escribe entre 10 y 2000 caracteres." }; val a = current(); val drafts = a.optJSONArray("reports") ?: JSONArray(); require(drafts.length() < 20) { "Ya hay 20 borradores locales. Exporta los existentes antes de añadir más." }; drafts.put(JSONObject().put("at", now()).put("body", text)); a.put("reports", drafts); event(a, "Reporte guardado localmente; no enviado a soporte."); publish() }
    @Synchronized fun resetAccount() {
        val a = current(); val clean = JSONObject().put("name", a.getString("name")).put("email", a.getString("email"))
            .put("credential", a.getJSONObject("credential")).put("subscription", encode(Subscription()))
        accounts().put(a.getString("email"), clean); reward = null; recovery = null; publish()
    }
    @Synchronized fun admit(audio: Boolean, request: String): String? {
        if (!state.value.ready || state.value.account == null) return "Inicia sesión desde TEST · Cuenta antes de descargar."
        publish()
        val account = state.value.account!!
        val a = current(); val reservations = a.optJSONObject("reservations") ?: JSONObject()
        if (reservations.has(request)) return null
        FeaturePolicy.denial(account.access, account.used, account.bonus, audio)?.let { return it }
        if (!reservations.has(request)) { a.put("used", account.used + 1).put("monthlyUsed", account.monthlyUsed + 1); reservations.put(request, true); a.put("reservations", reservations) }
        publish(); return null
    }
    @Synchronized fun refund(request: String) {
        if (!state.value.ready) return
        accounts().keys().forEach { key ->
            val a = accounts().getJSONObject(key); val r = a.optJSONObject("reservations")
            if (r?.has(request) == true) { r.remove(request); a.put("used", (a.optInt("used") - 1).coerceAtLeast(0)); a.put("monthlyUsed", (a.optInt("monthlyUsed") - 1).coerceAtLeast(0)) }
        }
        publish()
    }
    @Synchronized override fun startReward(): String {
        require(state.value.account?.access?.adsEnabled == true) { "Los anuncios están desactivados para esta cuenta." }
        val token = UUID.randomUUID().toString()
        reward = Triple(current().getString("email"), token, elapsed())
        return token
    }
    @Synchronized override fun completeReward(token: String): Boolean {
        val pending = reward ?: return false
        if (pending.first != root.optString("session") || pending.second != token || elapsed() - pending.third < 3000 || state.value.account?.access?.adsEnabled != true) return false
        reward = null; val a = current(); a.put("bonus", a.optInt("bonus") + 1); event(a, "Anuncio simulado completado: +1 solicitud hoy."); publish(); return true
    }
    companion object {
        private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        @Volatile private var instance: SandboxStore? = null
        fun get(context: Context): SandboxStore = instance ?: synchronized(this) { instance ?: SandboxStore(LocalPersistence(context.applicationContext)).also { instance = it } }
        internal fun forTesting(persistence: SandboxPersistence, now: () -> Long, elapsed: () -> Long) = SandboxStore(persistence, now, elapsed)
    }
}
