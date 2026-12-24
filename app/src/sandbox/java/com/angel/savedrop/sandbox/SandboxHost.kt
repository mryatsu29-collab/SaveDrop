package com.angel.savedrop.sandbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.ui.motion.MotionAnimatedContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun date(value: Long) = if (value == 0L) "—" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(value))
private fun planName(plan: Plan) = when (plan) { Plan.FREE -> "Free"; Plan.BASIC -> "Basic"; Plan.PREMIUM -> "Premium"; Plan.PRO -> "Pro" }
private fun statusName(status: SubscriptionStatus) = when (status) {
    SubscriptionStatus.ACTIVE -> "Activa"; SubscriptionStatus.TRIAL -> "Período de prueba"
    SubscriptionStatus.CANCELLED -> "Cancelada · acceso hasta vencimiento"; SubscriptionStatus.EXPIRED -> "Vencida"
}

@Composable fun DeveloperPanel(onExit: () -> Unit) {
    val context = LocalContext.current
    val store = remember { SandboxStore.get(context) }
    val state by store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var route by rememberSaveable { mutableStateOf("developer") }
    var message by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var target by rememberSaveable { mutableStateOf(Plan.BASIC.name) }
    var reject by rememberSaveable { mutableStateOf(false) }
    var ad by remember { mutableStateOf<AdKind?>(null) }
    var rewardToken by remember { mutableStateOf("") }
    var reset by remember { mutableStateOf(false) }
    val account = state.account
    LaunchedEffect(store) { store.initialize() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, store) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) store.refresh() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(account?.email, account?.subscription?.expires) {
        val expires = account?.subscription?.expires ?: 0L
        if (expires > System.currentTimeMillis()) { delay(expires - System.currentTimeMillis() + 1); store.refresh() }
    }
    fun action(block: () -> Unit) {
        try { block(); message = "Estado de prueba actualizado." } catch (e: Exception) { message = e.message ?: "No se pudo completar la acción." }
    }
    BackHandler(account != null && route != "home" && !busy) { route = if (route == "checkout" || route == "confirmed") "plans" else "home"; message = "" }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (!state.ready) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
                Text("SaveDrop Test", style = MaterialTheme.typography.headlineMedium)
                Text(state.error ?: "Preparando cuentas demo locales…")
                if (state.error == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
                else Button(onClick = { scope.launch { store.initialize() } }) { Text("Reintentar") }
            }
        } else if (account == null) {
            AuthScreen(store)
        } else {
            Column(Modifier.fillMaxSize()) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("TEST · ${planName(account.subscription.effectivePlan(System.currentTimeMillis()))}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        TextButton(enabled = !busy, onClick = onExit) { Text("Volver a la app") }
                    }
                }
                if (route == "home") {
                    if (account.access.adsEnabled) {
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("ANUNCIO SIMULADO · Sin rastreo", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                TextButton(onClick = { ad = AdKind.INTERSTITIAL }) { Text("Ver demo") }
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) { TextButton(onClick = onExit) { Text("Volver a la app") } }
                } else {
                    MotionAnimatedContent(targetState = route, modifier = Modifier.weight(1f)) { page ->
                        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(when (page) { "plans" -> "Planes y suscripciones"; "checkout" -> "Suscripción simulada"; "confirmed" -> "Compra confirmada"; "developer" -> "Developer / Testing"; else -> "Tu cuenta de pruebas" }, style = MaterialTheme.typography.headlineMedium)
                            Text("SANDBOX · No hay cobros, tarjetas ni cuentas de producción.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary)
                            when (page) {
                                "account" -> {
                                    TestCard("Perfil") {
                                        var name by remember(account.email) { mutableStateOf(account.name) }
                                        Text(account.email)
                                        OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                        TextButton(onClick = { action { store.rename(name) } }) { Text("Guardar perfil") }
                                        Text("Datos locales y aislados. No uses tu contraseña real.", style = MaterialTheme.typography.bodySmall)
                                    }
                                    TestCard("Plan actual · ${planName(account.subscription.plan)}") {
                                        Text(statusName(account.subscription.status))
                                        Text("Acceso efectivo: ${planName(account.subscription.effectivePlan(System.currentTimeMillis()))}")
                                        Text("Inicio: ${date(account.subscription.started)}\nVencimiento: ${date(account.subscription.expires)}\nRenovación: ${if (account.subscription.renew) "activada (simulada manualmente)" else "desactivada"}")
                                        Text("Solicitudes hoy: ${account.used} / ${if (account.access.unlimitedUsage) "sin límite" else "${account.access.dailyLimit} (+${account.bonus})"}")
                                        if (account.paymentError) Text("Último pago simulado rechazado.", color = MaterialTheme.colorScheme.error)
                                        Button(onClick = { route = "plans"; message = "" }) { Text("Comparar y cambiar plan") }
                                        OutlinedButton(onClick = { action { store.cancel() } }) { Text("Cancelar renovación") }
                                        OutlinedButton(onClick = { action { store.restore() } }) { Text("Restaurar compra local") }
                                    }
                                    TestCard("Funciones y límites") {
                                        Text("Video: todos los planes · Audio: Basic+\nInforme de uso: Premium+ · Escenario por lotes: Pro")
                                        OutlinedButton(onClick = {
                                            val denied = store.admit(false, java.util.UUID.randomUUID().toString())
                                            message = denied ?: "Solicitud de video de prueba aceptada. No se descargó ningún archivo."
                                        }) { Text("Probar cuota sin conexión") }
                                        OutlinedButton(onClick = {
                                            val denied = store.admit(true, java.util.UUID.randomUUID().toString())
                                            message = denied ?: "Solicitud de audio de prueba aceptada."
                                        }) { Text("Probar acceso a audio") }
                                        OutlinedButton(onClick = {
                                            message = if (account.access.permits(Feature.ADVANCED_TOOLS)) "Informe local: ${account.used} solicitudes hoy · ${account.bonus} créditos · ${account.events.size} eventos recientes." else "Informe de uso bloqueado. Requiere Premium o Pro."
                                        }) { Text("Informe de uso · Premium") }
                                        OutlinedButton(onClick = {
                                            message = if (!account.access.permits(Feature.PRIORITY_FEATURES)) "Escenario por lotes bloqueado. Requiere Pro."
                                            else { var accepted = 0; repeat(5) { if (store.admit(false, java.util.UUID.randomUUID().toString()) == null) accepted++ }; "Lote simulado: $accepted de 5 solicitudes aceptadas. Sin red ni archivos." }
                                        }) { Text("Escenario por lotes · Pro") }
                                    }
                                    if (account.access.adsEnabled) TestCard("Publicidad simulada") {
                                        Text("No hay red publicitaria ni identificadores de seguimiento.")
                                        OutlinedButton(onClick = { ad = AdKind.INTERSTITIAL }) { Text("Abrir intersticial") }
                                        Button(onClick = { action { rewardToken = store.startReward(); ad = AdKind.REWARDED } }) { Text("Ver anuncio · +1 solicitud hoy") }
                                    }
                                    TestCard("Configuración y actividad") {
                                        Text("Los ajustes de idioma, apariencia y reproducción siguen disponibles en la pestaña Configuración de la app.")
                                        OutlinedButton(onClick = { route = "developer"; message = "" }) { Text("Developer / Testing") }
                                        TextButton(onClick = { store.logout(); route = "home"; message = "" }) { Text("Cerrar sesión") }
                                        account.events.take(6).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    }
                                }
                                "plans" -> {
                                    Text("Todos los planes se prueban gratis. Los cambios son inmediatos y duran 30 días simulados. No se solicita información de pago.")
                                    Plan.entries.forEach { plan ->
                                        val access = FeaturePolicy.forPlan(plan)
                                        TestCard(planName(plan)) {
                                            Text(when (plan) {
                                                Plan.FREE -> "3 solicitudes al día · anuncios mock · video"
                                                Plan.BASIC -> "15 solicitudes al día · sin anuncios · video y audio"
                                                Plan.PREMIUM -> "100 solicitudes al día · sin anuncios · audio e informe de uso"
                                                Plan.PRO -> "Sin límite diario · sin anuncios · todas las funciones y escenario por lotes"
                                            })
                                            Text("${if (access.adsEnabled) "Con" else "Sin"} publicidad simulada · 0 cobros", style = MaterialTheme.typography.bodySmall)
                                            Button(onClick = { target = plan.name; reject = false; route = "checkout"; message = "" }) { Text(if (plan == Plan.FREE) "Volver a Free" else "Seleccionar ${planName(plan)}") }
                                        }
                                    }
                                }
                                "checkout" -> {
                                    TestCard("${planName(account.subscription.plan)} → ${planName(Plan.valueOf(target))}") {
                                        Text("Operación local de prueba. Importe real: 0. No se contactará con ninguna tienda ni pasarela de pago.")
                                        if (Plan.valueOf(target) != Plan.FREE) Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("Simular pago rechazado", Modifier.weight(1f)); Switch(reject, { reject = it }, enabled = !busy)
                                        }
                                        if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Procesando transacción simulada…") }
                                        Button(enabled = !busy, onClick = {
                                            busy = true
                                            val buyer = account.email
                                            scope.launch {
                                                try {
                                                    delay(650)
                                                    if (store.state.value.account?.email == buyer) {
                                                        val ok = store.purchase(Plan.valueOf(target), reject)
                                                        if (ok) { route = "confirmed"; message = "" }
                                                        else message = "Pago rechazado (simulado). No se ha cambiado tu plan. Puedes reintentar."
                                                    }
                                                } catch (e: CancellationException) { throw e }
                                                catch (e: Exception) { message = e.message ?: "No se pudo simular la compra." }
                                                finally { busy = false }
                                            }
                                        }) { Text(if (target == Plan.FREE.name) "Confirmar cambio a Free" else "Suscribirse · compra simulada") }
                                    }
                                }
                                "confirmed" -> TestCard("Listo. Tu plan se ha actualizado.") {
                                    Text("${planName(account.subscription.plan)} ya está disponible en esta cuenta local. No se realizó ningún cobro.")
                                    Text("Vencimiento: ${date(account.subscription.expires)}")
                                    Button(onClick = { route = "account" }) { Text("Gestionar suscripción") }
                                    TextButton(onClick = { route = "home" }) { Text("Continuar a SaveDrop Test") }
                                }
                                "developer" -> {
                                    Text("Los overrides son persistentes y solo afectan a ${account.email}. Las renovaciones nunca ejecutan pagos ni tareas automáticas.")
                                    TestCard("Estado de suscripción") {
                                        Plan.entries.forEach { plan -> OutlinedButton(onClick = { action { store.setPlan(plan) } }, modifier = Modifier.fillMaxWidth()) { Text("Activar ${planName(plan)}") } }
                                        Button(onClick = { action { store.setPlan(Plan.PREMIUM, trial = true) } }) { Text("Prueba Premium · 7 días") }
                                        OutlinedButton(onClick = { action { store.expire() } }) { Text("Simular vencimiento") }
                                        OutlinedButton(onClick = { action { store.cancel() } }) { Text("Simular cancelación") }
                                        OutlinedButton(onClick = { action { store.renew() } }) { Text("Simular renovación") }
                                        OutlinedButton(onClick = { action { store.purchase(Plan.PREMIUM, true) } }) { Text("Simular error de pago") }
                                        OutlinedButton(onClick = { action { store.restore() } }) { Text("Restaurar último recibo válido") }
                                    }
                                    TestCard("Permisos y publicidad") {
                                        Row(verticalAlignment = Alignment.CenterVertically) { Text("Anuncios visibles", Modifier.weight(1f)); Switch(account.access.adsEnabled, { action { store.overrideAds(it) } }) }
                                        Text("Origen: ${if (account.adsOverride == null) "plan" else "override manual"}")
                                        TextButton(onClick = { action { store.overrideAds(null) } }) { Text("Usar publicidad del plan") }
                                        var limit by remember(account.limitOverride) { mutableStateOf(account.limitOverride?.toString().orEmpty()) }
                                        OutlinedTextField(limit, { limit = it.take(5) }, label = { Text("Cuota diaria 0–10000; vacío = plan") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                                        Button(onClick = { action { store.overrideLimit(if (limit.isBlank()) null else limit.toIntOrNull() ?: error("Introduce un número válido.")) } }) { Text("Aplicar cuota") }
                                        Text("Permisos activos: ${account.access.features.joinToString().ifBlank { "video básico" }}")
                                        Text("Uso: ${account.used} · créditos: ${account.bonus}")
                                        TextButton(onClick = { action { store.resetUsage() } }) { Text("Reiniciar consumo diario") }
                                    }
                                    TestCard("Restablecer cuenta") {
                                        Text("Borra plan, recibo, actividad, cuotas y overrides. Conserva el acceso local y no borra archivos descargados ni datos de la app oficial.")
                                        OutlinedButton(onClick = { reset = true }) { Text("Restablecer cuenta de pruebas") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text("¿Restablecer esta cuenta?") }, text = { Text("Volverá a Free y perderá sus transacciones simuladas y overrides. No afecta a la app oficial.") }, confirmButton = { TextButton(onClick = { action { store.resetAccount() }; reset = false }) { Text("Restablecer") } }, dismissButton = { TextButton(onClick = { reset = false }) { Text("Cancelar") } })
    if (ad != null && account?.access?.adsEnabled == true) MockAd(ad!!, onClose = { ad = null }, onReward = {
        message = if (store.completeReward(rewardToken)) "Recompensa obtenida: +1 solicitud hoy." else "No se concedió la recompensa."
        ad = null
    })
    LaunchedEffect(account?.access?.adsEnabled) { if (account?.access?.adsEnabled != true) ad = null }
}

@Composable private fun TestCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable internal fun AuthScreen(store: SandboxStore) {
    var mode by rememberSaveable { mutableStateOf("login") }
    var email by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var issued by remember { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var demosExpanded by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BackHandler(mode != "login" && !busy) { mode = "login"; message = "" }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("SaveDrop Test", style = MaterialTheme.typography.headlineLarge)
        Text("SANDBOX · Cuentas locales · Sin cobros reales", color = MaterialTheme.colorScheme.primary)
        Text(when (mode) { "register" -> "Crear cuenta de pruebas"; "recovery" -> "Recuperar contraseña"; else -> "Iniciar sesión" }, style = MaterialTheme.typography.titleLarge)
        Text("No uses credenciales reales. Estos datos solo se guardan en esta instalación.")
        if (mode == "register") OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(email, { email = it }, label = { Text("Correo de prueba") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
        if (mode == "recovery") {
            TextButton(enabled = !busy, onClick = { try { issued = store.requestRecovery(email); message = "Código de testing: $issued · válido 5 minutos. No se envía ningún correo." } catch (e: Exception) { message = e.message.orEmpty() } }) { Text("Generar código local") }
            OutlinedTextField(code, { code = it }, label = { Text("Código de recuperación") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        OutlinedTextField(password, { password = it }, label = { Text(if (mode == "recovery") "Nueva contraseña" else "Contraseña") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            busy = true; message = ""
            scope.launch {
                try {
                    when (mode) { "register" -> store.register(name, email, password); "recovery" -> { store.resetPassword(email, code, password); mode = "login"; message = "Contraseña actualizada. Ya puedes iniciar sesión." }; else -> store.login(email, password) }
                    password = ""
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { message = e.message ?: "No se pudo completar la operación." }
                finally { busy = false }
            }
        }) { Text(when (mode) { "register" -> "Registrarme"; "recovery" -> "Actualizar contraseña"; else -> "Entrar" }) }
        Row {
            TextButton(enabled = !busy, onClick = { mode = if (mode == "register") "login" else "register"; message = "" }) { Text(if (mode == "register") "Iniciar sesión" else "Crear cuenta") }
            TextButton(enabled = !busy, onClick = { mode = if (mode == "recovery") "login" else "recovery"; message = "" }) { Text(if (mode == "recovery") "Volver" else "Recuperar") }
        }
        if (mode == "login") TextButton(onClick = { demosExpanded = !demosExpanded }) { Text(if (demosExpanded) "Ocultar cuentas de prueba" else "Acceder con una cuenta de prueba") }
        if (mode == "login" && demosExpanded) TestCard("Cuentas demo") {
            Text("Contraseña: ${SandboxConfig.demoPassword}")
            Text("Elige una para completar el formulario; luego pulsa Entrar.", style = MaterialTheme.typography.bodySmall)
            listOf("free", "basic", "premium", "pro", "trial", "expired", "cancelled", "payment").forEach { demo ->
                TextButton(enabled = !busy, onClick = { email = "$demo@savedrop.test"; password = SandboxConfig.demoPassword }) { Text("$demo@savedrop.test") }
            }
        }
    }
}

@Composable private fun MockAd(kind: AdKind, onClose: () -> Unit, onReward: () -> Unit) {
    var remaining by remember(kind) { mutableIntStateOf(3) }
    LaunchedEffect(kind) { while (remaining > 0) { delay(1000); remaining-- } }
    AlertDialog(onDismissRequest = onClose, title = { Text(if (kind == AdKind.REWARDED) "Anuncio recompensado · TEST" else "Intersticial · TEST") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Este espacio simula publicidad. No carga anuncios reales, no rastrea al usuario y no genera ingresos.")
            if (remaining > 0) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Demo: $remaining s") }
            else Text(if (kind == AdKind.REWARDED) "Demo completada. Ya puedes obtener tu crédito." else "Demo completada.")
        }
    }, confirmButton = { TextButton(enabled = remaining == 0, onClick = if (kind == AdKind.REWARDED) onReward else onClose) { Text(if (kind == AdKind.REWARDED) "Obtener recompensa" else "Cerrar") } }, dismissButton = { TextButton(onClick = onClose) { Text(if (kind == AdKind.REWARDED) "Salir sin recompensa" else "Omitir") } })
}
