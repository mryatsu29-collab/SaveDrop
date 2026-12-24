package com.angel.savedrop.sandbox

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun PlansPage(account: TestAccount, onCheckout: (Plan, BillingCycle) -> Unit, onBilling: () -> Unit, onRestore: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf(Plan.PREMIUM) }
    var cycle by rememberSaveable { mutableStateOf(BillingCycle.ANNUAL) }
    PageHeading("SaveDrop / planes", "Más espacio para lo que te gusta.", "Elige tu ritmo. Todos los importes son ilustrativos en MXN y los pagos están desactivados.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(cycle == BillingCycle.MONTHLY, { cycle = BillingCycle.MONTHLY }, label = { Text("Mensual") })
        FilterChip(cycle == BillingCycle.ANNUAL, { cycle = BillingCycle.ANNUAL }, label = { Text("Anual · ahorra 17%") })
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Plan.entries.forEach { plan -> FilterChip(selected == plan, { selected = plan }, label = { Text(label(plan)) }) } }
    Panel(glass = true) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("SaveDrop ${label(selected)}", style = MaterialTheme.typography.titleLarge); if(selected == account.subscription.effectivePlan(System.currentTimeMillis())) StatusPill("Tu plan") }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$${PriceCatalog.total(selected, cycle)}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(if(selected == Plan.FREE) "para siempre" else if(cycle == BillingCycle.ANNUAL) "MXN / año" else "MXN / mes", Modifier.padding(bottom=6.dp), style = MaterialTheme.typography.labelMedium)
        }
        if(cycle == BillingCycle.ANNUAL && selected != Plan.FREE) Text("Ahorras $${PriceCatalog.monthly(selected) * 2} al año frente al plan mensual. Precio simulado.", style = MaterialTheme.typography.bodySmall)
        Text(when(selected) { Plan.FREE -> "Para guardar tus primeros favoritos."; Plan.BASIC -> "Lo esencial, sin interrupciones publicitarias."; Plan.PREMIUM -> "Más descargas y visibilidad de tu actividad."; Plan.PRO -> "Todo el acceso y herramientas de prueba avanzadas." })
        val features = FeaturePolicy.forPlan(selected)
        listOf(if(features.unlimitedUsage) "Solicitudes sin límite diario" else "${features.dailyLimit} solicitudes de descarga al día", if(features.adsEnabled) "Publicidad antes de descargar" else "Sin publicidad; descarga sin espera publicitaria", if(features.permits(Feature.AUDIO)) "Video y audio" else "Descargas de video", if(features.permits(Feature.ADVANCED_TOOLS)) "Informe de uso incluido" else "Historial y reproductor incluidos").forEach { text ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier=Modifier.size(18.dp)); Text(text, style=MaterialTheme.typography.bodyMedium) }
        }
        Button(onClick = { onCheckout(selected, cycle) }, modifier = Modifier.fillMaxWidth().heightIn(min=50.dp)) { Text(if(selected == Plan.FREE) "Cambiar a Free" else "Continuar con ${label(selected)}") }
        Text("Entorno de pruebas · Cobro real: $0 · Cancela cuando quieras", style=MaterialTheme.typography.labelSmall)
    }
    Panel("Compara lo que incluye cada plan") {
        Row { Text("", Modifier.weight(1.2f)); Plan.entries.forEach { Text(label(it), Modifier.weight(1f), style=MaterialTheme.typography.labelSmall) } }
        listOf("Límite diario" to listOf("3","15","100","∞"), "Sin anuncios" to listOf("—","Sí","Sí","Sí"), "Audio" to listOf("—","Sí","Sí","Sí"), "Informe de uso" to listOf("—","—","Sí","Sí"), "Lotes de prueba" to listOf("—","—","—","Sí")).forEach { (name, values) ->
            HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) { Text(name, Modifier.weight(1.2f), style=MaterialTheme.typography.labelSmall); values.forEach { Text(it, Modifier.weight(1f), style=MaterialTheme.typography.bodySmall) } }
        }
        Text("La velocidad depende de la conexión y del proveedor. Ningún plan promete ni simula una velocidad de red superior.", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Panel("Compras y facturación") {
        ActionRow(Icons.Rounded.Restore, "Restaurar compras", "Recupera un recibo local válido", onClick=onRestore)
        HorizontalDivider()
        ActionRow(Icons.Rounded.ReceiptLong, "Gestionar suscripción", "Recibos, renovación y datos fiscales de prueba", onClick=onBilling)
    }
    Panel("Preguntas frecuentes") {
        listOf("¿Me van a cobrar?" to "No. Los precios, métodos y recibos son ficticios. No hay pasarelas ni tiendas conectadas.", "¿Qué pasa si cancelo?" to "Mantienes el acceso hasta el vencimiento. Puedes volver a Free inmediatamente desde la selección de planes.", "¿Cómo se cuentan los límites?" to "Se cuentan solicitudes aceptadas, no archivos completados. Una transferencia fallida después de entrar en cola consume cuota. Los límites diarios se reinician según la fecha local.").forEach { (q,a) ->
            var expanded by remember { mutableStateOf(false) }
            ActionRow(Icons.Rounded.HelpOutline, q, onClick={ expanded = !expanded })
            if(expanded) Text(a, style=MaterialTheme.typography.bodyMedium, color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable internal fun CheckoutPage(store: SandboxStore, account: TestAccount, plan: Plan, cycle: BillingCycle, onSuccess: () -> Unit, notify: (String) -> Unit) {
    var method by rememberSaveable { mutableStateOf("Tarjeta de prueba") }
    var number by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }; var cvv by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("México") }; var postal by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }; var processing by remember { mutableStateOf(false) }
    var reject by rememberSaveable { mutableStateOf(false) }; var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    PageHeading("Planes / confirmar", "Tu siguiente paso", "Pago simulado. Usa exclusivamente los datos de ejemplo. Nunca introduzcas información financiera real.")
    Panel(glass=true) {
        Text("SaveDrop ${label(plan)}", style=MaterialTheme.typography.titleLarge)
        Text("${if(cycle == BillingCycle.ANNUAL) "Suscripción anual" else "Suscripción mensual"} · $${PriceCatalog.total(plan, cycle)} MXN ilustrativos")
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) { Text("Cobro real hoy"); Text("$0.00", fontWeight=FontWeight.Bold, color=MaterialTheme.colorScheme.primary) }
    }
    if(plan != Plan.FREE) Panel("Método de pago") {
        listOf("Tarjeta de prueba", "Google Pay", "PayPal").forEach { option ->
            Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(method == option, { method=option }, enabled=!processing); Text(option, Modifier.weight(1f)); Text("Simulado", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(false, null, enabled=false); Text("Apple Pay · solo en iOS", color=MaterialTheme.colorScheme.onSurfaceVariant) }
        if(method == "Tarjeta de prueba") {
            TextButton(enabled=!processing, onClick={ number="4242 4242 4242 4242"; name="Alex Ejemplo"; expiry="12/30"; cvv="123"; postal="01000"; address="Calle Ejemplo 123" }) { Text("Completar datos ficticios seguros") }
            OutlinedTextField(number, { number=it.take(19) }, label={Text("Número de tarjeta de prueba")}, singleLine=true, enabled=!processing, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number), modifier=Modifier.fillMaxWidth())
            OutlinedTextField(name, {name=it.take(60)}, label={Text("Titular ficticio")}, singleLine=true, enabled=!processing, modifier=Modifier.fillMaxWidth())
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(expiry, {expiry=it.take(5)}, label={Text("MM/AA")}, singleLine=true, enabled=!processing, modifier=Modifier.weight(1f))
                OutlinedTextField(cvv, {cvv=it.take(3)}, label={Text("CVV")}, singleLine=true, enabled=!processing, visualTransformation=PasswordVisualTransformation(), modifier=Modifier.weight(1f))
            }
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(country, {country=it.take(40)}, label={Text("País / región")}, singleLine=true, enabled=!processing, modifier=Modifier.weight(1f))
                OutlinedTextField(postal, {postal=it.take(10)}, label={Text("Código postal")}, singleLine=true, enabled=!processing, modifier=Modifier.weight(1f))
            }
            OutlinedTextField(address, {address=it.take(200)}, label={Text("Dirección ficticia · opcional")}, enabled=!processing, modifier=Modifier.fillMaxWidth())
        } else Text("Se simulará la aprobación de $method dentro de SaveDrop Test. No se abrirá una cartera real ni se iniciará sesión en ese servicio.")
    }
    if(plan != Plan.FREE) Row(verticalAlignment=Alignment.CenterVertically) { Text("Probar pago rechazado", Modifier.weight(1f), style=MaterialTheme.typography.bodyMedium); Switch(reject, {reject=it}, enabled=!processing) }
    if(error.isNotBlank()) Text(error, color=MaterialTheme.colorScheme.error)
    if(processing) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Validando método y procesando la operación simulada…", style=MaterialTheme.typography.bodySmall) }
    Button(enabled=!processing, modifier=Modifier.fillMaxWidth().heightIn(min=52.dp), onClick={
        val invalid = if(plan != Plan.FREE && method == "Tarjeta de prueba") PriceCatalog.cardError(number,name,expiry,cvv,country,postal) else null
        if(invalid != null) error=invalid else {
            processing=true; error=""
            scope.launch {
                try { delay(850); if(store.state.value.account?.email != account.email) return@launch
                    if(store.purchase(plan,reject,cycle,method)) { number=""; cvv=""; onSuccess() }
                    else error="Pago rechazado. Conservas tu plan anterior. Cambia el resultado de prueba y vuelve a intentarlo."
                } catch(e:CancellationException) { throw e } catch(e:Exception) { notify(e.message ?: "No se pudo completar la operación.") } finally {processing=false}
            }
        }
    }) { Text(if(plan == Plan.FREE) "Confirmar cambio a Free" else "Confirmar suscripción · $0 reales") }
    Text("Los datos de tarjeta no se guardan. Los recibos se almacenan únicamente en este dispositivo y no tienen validez fiscal.", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable internal fun BillingPage(store: SandboxStore, account: TestAccount, notify: (String) -> Unit, onPlans: () -> Unit) {
    var cancel by remember {mutableStateOf(false)}
    var name by remember(account.email) {mutableStateOf(account.fiscalName)}
    var address by remember(account.email) {mutableStateOf(account.fiscalAddress)}
    PageHeading("Cuenta / facturación", "Todo bajo control", "Administra tu acceso y consulta las operaciones locales de prueba.")
    Panel("Suscripción actual", glass=true) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {Text(label(account.subscription.plan),style=MaterialTheme.typography.titleLarge);StatusPill(if(account.subscription.renew)"Renovación activa" else "Sin renovación")}
        Text("${if(account.cycle == BillingCycle.ANNUAL)"Anual" else "Mensual"} · ${account.subscription.status.name}")
        Text("Próxima fecha: ${friendlyDate(account.subscription.expires)}")
        Button(onClick=onPlans) {Text("Cambiar de plan")}
        TextButton(enabled=account.subscription.effectivePlan(System.currentTimeMillis()) != Plan.FREE && account.subscription.renew,onClick={cancel=true}) {Text("Cancelar renovación")}
        TextButton(onClick={runCatching{store.restore()}.onSuccess{notify("Compra local restaurada.")}.onFailure{notify(it.message.orEmpty())}}) {Text("Restaurar compras")}
    }
    Panel("Datos de facturación de prueba") {
        Text("No se emiten facturas fiscales. Usa información ficticia.", style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(name,{name=it.take(100)},label={Text("Nombre / razón social ficticia")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(address,{address=it.take(250)},label={Text("Dirección / región ficticia")},modifier=Modifier.fillMaxWidth())
        TextButton(onClick={store.fiscal(name,address);notify("Datos de prueba guardados.")}){Text("Guardar datos")}
    }
    Panel("Historial de pagos") {
        if(account.invoices.isEmpty()) Text("Todavía no hay operaciones. Tu primera compra simulada aparecerá aquí con su estado y recibo.")
        account.invoices.take(30).forEach {invoice ->
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {Text(label(invoice.plan),fontWeight=FontWeight.SemiBold);StatusPill(if(invoice.approved)"Aprobado" else "Rechazado",invoice.approved)}
                Text("${friendlyDate(invoice.at)} · ${invoice.id}",style=MaterialTheme.typography.bodySmall)
                Text("$${invoice.amount} MXN ilustrativos · ${invoice.method}\nCobrado: $0 · Sin validez fiscal",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        }
    }
    if(cancel) AlertDialog(onDismissRequest={cancel=false},title={Text("¿Cancelar la renovación?")},text={Text("Conservarás el acceso hasta ${friendlyDate(account.subscription.expires)}. No se realizarán renovaciones reales ni cobros.")},confirmButton={TextButton(onClick={runCatching{store.cancel()}.onSuccess{notify("Renovación cancelada.")}.onFailure{notify(it.message.orEmpty())};cancel=false}){Text("Cancelar renovación")}},dismissButton={TextButton(onClick={cancel=false}){Text("Mantener plan")}})
}
