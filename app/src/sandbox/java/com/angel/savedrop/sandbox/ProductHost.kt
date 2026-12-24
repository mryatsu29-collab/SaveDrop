package com.angel.savedrop.sandbox

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.ui.*
import com.angel.savedrop.ui.motion.MotionAnimatedContent
import com.angel.savedrop.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class Destination(val key:String,val title:String,val icon:ImageVector)
private val destinations=listOf(Destination("home","Inicio",Icons.Rounded.Home),Destination("downloads","Descargas",Icons.Rounded.Download),Destination("library","Historial",Icons.Rounded.History),Destination("activity","Actividad",Icons.Rounded.NotificationsNone),Destination("account","Mi cuenta",Icons.Rounded.PersonOutline),Destination("plans","Planes",Icons.Rounded.AutoAwesome),Destination("settings","Preferencias",Icons.Rounded.Settings),Destination("help","Ayuda y soporte",Icons.Rounded.HelpOutline))

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ProductHost(viewModel: SaveDropViewModel) {
    val context=LocalContext.current;val store=remember{SandboxStore.get(context)}
    val state by store.state.collectAsStateWithLifecycle();val app by viewModel.uiState.collectAsStateWithLifecycle()
    val scope=rememberCoroutineScope();val snacks=remember{SnackbarHostState()};val drawer=rememberDrawerState(DrawerValue.Closed)
    var route by rememberSaveable{mutableStateOf("home")};var selectedPlan by rememberSaveable{mutableStateOf(Plan.PREMIUM)};var cycle by rememberSaveable{mutableStateOf(BillingCycle.ANNUAL)}
    var userMenu by remember{mutableStateOf(false)};var upgrade by remember{mutableStateOf<String?>(null)}
    var prepare by remember{mutableStateOf<MediaType?>(null)};var preparedId by remember{mutableStateOf<String?>(null)}
    var adVisible by remember{mutableStateOf(false)};var adIndex by rememberSaveable{mutableIntStateOf(0)};var rewardToken by remember{mutableStateOf<String?>(null)}
    var pendingPermission by remember{mutableStateOf<MediaType?>(null)}
    val account=state.account
    fun notify(text:String){scope.launch{snacks.showSnackbar(text)}}
    fun go(next:String){route=next;userMenu=false;scope.launch{drawer.close()}}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        pendingPermission?.let{type -> if(viewModel.download(type))go("downloads")};pendingPermission=null
    }
    fun startTransfer(type:MediaType){
        if(app.video?.id != preparedId){notify("El contenido cambió. Vuelve a preparar la descarga.");return}
        if(Build.VERSION.SDK_INT>=33 && ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){pendingPermission=type;permission.launch(Manifest.permission.POST_NOTIFICATIONS)}
        else if(viewModel.download(type))go("downloads")
    }
    fun requestTransfer(type:MediaType){
        store.refresh();val current=store.state.value.account?:return
        val denied=FeaturePolicy.denial(current.access,current.used,current.bonus,type==MediaType.AUDIO)
        if(denied!=null){upgrade=denied;return}
        preparedId=app.video?.id;prepare=type
    }
    LaunchedEffect(store){store.initialize()}
    val owner=LocalLifecycleOwner.current
    DisposableEffect(owner,store){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME)store.refresh()};owner.lifecycle.addObserver(observer);onDispose{owner.lifecycle.removeObserver(observer)}}
    LaunchedEffect(account?.subscription?.expires){val end=account?.subscription?.expires?:0;if(end>System.currentTimeMillis()){delay(end-System.currentTimeMillis()+1);store.refresh()}}
    LaunchedEffect(account?.email){if(account==null){adVisible=false;prepare=null;route="home"}}
    LaunchedEffect(app.video?.id){if(app.video!=null)route="home"}
    LaunchedEffect(app.lastDownloadedFile?.uri) {
        app.lastDownloadedFile?.let { notify("Descarga completada: ${it.fileName}") }
    }
    val online=rememberOnline()
    if (!state.ready) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
                PageHeading("SaveDrop Test", "Tu contenido, a tu manera.", state.error ?: "Preparando tu espacio local…")
                Spacer(Modifier.height(24.dp))
                if (state.error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else TextButton(onClick = { scope.launch { store.initialize() } }) { Text("Reintentar") }
            }
        }
        return
    }
    if(account==null){Surface(Modifier.fillMaxSize()){Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){Box(Modifier.widthIn(max=520.dp)){AuthScreen(store)}}};return}
    if(route=="developer"){DeveloperPanel{go("account")};return}
    BackHandler(route!="home"){go(if(route=="checkout")"plans" else "home")}
    val backdrop=rememberAppBackdropBlurState()
    val historyBackdrop = rememberAppBackdropBlurState()
    val navGlassPreview = remember { mutableStateOf<VisualSettings?>(null) }
    val title=if(route=="library" || route=="settings") "SaveDrop" else destinations.firstOrNull{it.key==route}?.title?:when(route){"checkout"->"Confirmar plan";"billing"->"Facturación";"confirmed"->"Suscripción activada";else->"SaveDrop"}
    OnboardingHost(bypass=app.isLoading || app.video!=null){
        CompositionLocalProvider(LocalBackdropBlurState provides backdrop){
            BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)){
                val wide=maxWidth>=760.dp
                val showNavigation = !wide && route in listOf("home", "library", "settings")
                val menuContent:@Composable ColumnScope.()->Unit={
                    Text("SaveDrop",Modifier.padding(20.dp),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                    Text("ESPACIO PERSONAL",Modifier.padding(horizontal=20.dp,vertical=8.dp),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    destinations.forEach{item->NavigationDrawerItem(label={Text(item.title)},selected=route==item.key,onClick={go(item.key)},icon={Icon(item.icon,null)},modifier=Modifier.padding(horizontal=12.dp))}
                    HorizontalDivider(Modifier.padding(20.dp));Text("Test · datos locales\nPagos y publicidad ficticios",Modifier.padding(horizontal=20.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ModalNavigationDrawer(drawerState=drawer,gesturesEnabled=!wide,drawerContent={ModalDrawerSheet{menuContent()}}){
                    Row(Modifier.fillMaxSize()){
                        if(wide) Column(Modifier.width(238.dp).fillMaxHeight().statusBarsPadding().verticalScroll(rememberScrollState())){menuContent()}
                        Box(Modifier.weight(1f).fillMaxHeight().onPreviewKeyEvent{event->
                            if(event.type==KeyEventType.KeyDown && event.isCtrlPressed){when(event.key){Key.One->{go("home");true};Key.Two->{go("downloads");true};Key.Comma->{go("settings");true};else->false}}else false
                        }){
                            Box(Modifier.fillMaxSize().padding(top=72.dp,bottom=if(showNavigation)82.dp else 0.dp).statusBarsPadding().backdropBlurSource(backdrop,enabled=true)){
                                // Content must never sample the same layer in which it is recorded.
                                CompositionLocalProvider(LocalBackdropBlurState provides null){
                                    MotionAnimatedContent(route){page->
                                        when(page){
                                            "downloads"->DownloadsPage(account.access.adsEnabled,{adIndex++;adVisible=true},{source->viewModel.updateUrl(source);viewModel.analyzeVideo();go("home")},::notify)
                                            "library" -> CompositionLocalProvider(LocalChromeBackdrop provides historyBackdrop) {
                                                HistoryScreen(viewModel, isSaveDropDarkTheme(app.themeMode), viewModel::cycleTheme)
                                            }
                                            "settings" -> SettingsScreen(
                                                app.themeMode,
                                                viewModel::setThemeMode,
                                                onGlassPreview = { navGlassPreview.value = it },
                                            )
                                            else->Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=18.dp).navigationBarsPadding(),verticalArrangement=Arrangement.spacedBy(18.dp)){
                                                if(!online)StatusPill("Sin conexión · tus datos locales siguen disponibles",false)
                                                when(page){
                                                    "home"->{
                                                        PageHeading("Tu biblioteca personal","Guarda lo que importa.","Pega un enlace de TikTok, X o YouTube. Analiza, elige el formato y llévalo contigo.")
                                                        Panel{
                                                            Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Rounded.Link,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(10.dp));Text("Nuevo enlace",style=MaterialTheme.typography.titleMedium)}
                                                            OutlinedTextField(app.url,viewModel::updateUrl,label={Text("Enlace del contenido")},singleLine=true,modifier=Modifier.fillMaxWidth(),trailingIcon={if(app.url.isNotBlank())IconButton(onClick=viewModel::clearUrl){Icon(Icons.Rounded.Close,"Limpiar enlace")}})
                                                            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                                                Button(enabled=app.url.isNotBlank()&&!app.isLoading&&online,onClick=viewModel::analyzeVideo,modifier=Modifier.weight(1f)){Icon(Icons.Rounded.Search,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(if(app.isLoading)"Analizando…" else "Analizar enlace")}
                                                                OutlinedButton(enabled=!app.isLoading,onClick={readClipboard(context)?.let(viewModel::pasteUrl)?:notify("El portapapeles no contiene un enlace.")}){Text("Pegar")}
                                                            }
                                                            if(app.isLoading){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Buscando información y formatos disponibles…",style=MaterialTheme.typography.bodySmall);Surface(color=MaterialTheme.colorScheme.onSurface.copy(alpha=.05f),shape=RoundedCornerShape(10.dp),modifier=Modifier.fillMaxWidth().height(42.dp)){} }
                                                        }
                                                        if(app.error.isNotBlank())Panel{Text(app.error,color=MaterialTheme.colorScheme.error);TextButton(enabled=!app.isLoading&&online,onClick=viewModel::analyzeVideo){Text("Reintentar análisis")}}
                                                        if(app.notice.isNotBlank())Text(app.notice,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                                                        if(account.access.adsEnabled)CampaignBanner(adIndex,onClick={adIndex++;adVisible=true})
                                                        app.video?.let{video->ResultSectionHost(video,{requestTransfer(MediaType.VIDEO)},{requestTransfer(MediaType.AUDIO)},app.lastDownloadedFile,viewModel)}
                                                        Panel("Tu espacio"){
                                                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Plan ${label(account.subscription.effectivePlan(System.currentTimeMillis()))}",style=MaterialTheme.typography.titleSmall);StatusPill(if(account.access.unlimitedUsage)"Sin límite" else "${(account.access.dailyLimit+account.bonus-account.used).coerceAtLeast(0)} restantes hoy")}
                                                            ActionRow(Icons.Rounded.Download,"Descargas","Progreso, pausa y archivos",onClick={go("downloads")})
                                                            HorizontalDivider();ActionRow(Icons.Rounded.History,"Historial","Busca y reproduce lo que ya guardaste",onClick={go("library")})
                                                        }
                                                    }
                                                    "account"->AccountPage(store,account,::go,::notify)
                                                    "plans"->PlansPage(account,{plan,cadence->selectedPlan=plan;cycle=cadence;go("checkout")},{go("billing")},{runCatching{store.restore()}.onSuccess{notify("Compra restaurada.")}.onFailure{notify(it.message.orEmpty())}})
                                                    "checkout"->CheckoutPage(store,account,selectedPlan,cycle,{go("confirmed")},::notify)
                                                    "billing"->BillingPage(store,account,::notify){go("plans")}
                                                    "confirmed"->{
                                                        Icon(Icons.Rounded.CheckCircle,null,Modifier.size(48.dp),tint=MaterialTheme.colorScheme.primary)
                                                        PageHeading("Operación completada","Ya tienes ${label(account.subscription.plan)}.","Tu acceso se ha actualizado en este dispositivo. No se realizó ningún cobro.")
                                                        Panel{Text("Vigencia: ${friendlyDate(account.subscription.expires)}");Text("Recibo: ${account.invoices.firstOrNull()?.id ?: "Local"}");Button(onClick={go("home")},modifier=Modifier.fillMaxWidth()){Text("Empezar a usar mi plan")};TextButton(onClick={go("billing")}){Text("Ver recibo y gestionar suscripción")}}
                                                    }
                                                    "activity"->{
                                                        PageHeading("Centro de actividad","Todo al día.","Movimientos de tu cuenta y uso de esta instalación.")
                                                        Panel{Text("${account.monthlyUsed} solicitudes este mes",style=MaterialTheme.typography.titleLarge);Text("${account.used} hoy · ${account.bonus} créditos adicionales")}
                                                        if(account.events.isEmpty())Panel{Icon(Icons.Rounded.NotificationsNone,null);Text("Aún no hay movimientos",style=MaterialTheme.typography.titleMedium);Text("Los cambios de plan, pagos y recompensas aparecerán aquí.")}
                                                        account.events.forEach{event->Panel{Text(event,style=MaterialTheme.typography.bodyMedium)}}
                                                    }
                                                    "help"->HelpPage(store,account,::notify)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Surface(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=12.dp,vertical=8.dp).backdropBlur(RoundedCornerShape(18.dp),liveContent=true,glassEnabled=true),color=Color.Transparent){
                                Row(Modifier.heightIn(min=56.dp).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
                                    if(!wide)ToolButton(Icons.Rounded.Menu,"Abrir navegación"){scope.launch{drawer.open()}}
                                    Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold);Text("SAVEDROP · TEST",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                                    ToolButton(Icons.Rounded.NotificationsNone,"Actividad y notificaciones"){go("activity")}
                                    Box{IconButton(onClick={userMenu=true}){Surface(shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer){Text(account.name.take(1).uppercase(),Modifier.padding(10.dp),color=MaterialTheme.colorScheme.onPrimaryContainer)}}
                                        DropdownMenu(
                                            expanded = userMenu,
                                            onDismissRequest = { userMenu = false },
                                            shape = RoundedCornerShape(24.dp),
                                            containerColor = Color.Transparent,
                                            shadowElevation = 0.dp,
                                            modifier = Modifier.padding(12.dp).chromeGlass(RoundedCornerShape(24.dp), tintAlpha = 0.55f),
                                        ) {
                                            Text(account.email,Modifier.padding(16.dp),style=MaterialTheme.typography.labelMedium)
                                            DropdownMenuItem(text={Text("Mi perfil")},leadingIcon={Icon(Icons.Rounded.PersonOutline,null)},onClick={go("account")})
                                            DropdownMenuItem(text={Text("Plan ${label(account.subscription.plan)}")},leadingIcon={Icon(Icons.Rounded.AutoAwesome,null)},onClick={go("billing")})
                                            HorizontalDivider()
                                            DropdownMenuItem(text={Text("Preferencias")},leadingIcon={Icon(Icons.Rounded.Settings,null)},onClick={go("settings")})
                                            DropdownMenuItem(text={Text("Cerrar sesión")},leadingIcon={Icon(Icons.Rounded.Logout,null)},onClick={store.logout();userMenu=false})
                                        }
                                    }
                                }
                            }
                            if (showNavigation) {
                                val settings = LocalVisualSettings.current
                                CompositionLocalProvider(
                                    LocalVisualSettings provides (
                                        if (route == "settings") navGlassPreview.value ?: settings else settings
                                    ),
                                ) {
                                    ProductBottomNavigation(
                                        selected = listOf("home", "library", "settings").indexOf(route),
                                        onSelected = { go(listOf("home", "library", "settings")[it]) },
                                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                    )
                                }
                            }
                            SnackbarHost(snacks,Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom=82.dp))
                        }
                    }
                }
            }
        }
    }
    prepare?.let{type->if(!adVisible)AlertDialog(onDismissRequest={prepare=null},icon={Icon(Icons.Rounded.Download,null)},title={Text("Preparar descarga")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){Text(app.video?.title.orEmpty(),style=MaterialTheme.typography.titleSmall);Text(if(type==MediaType.AUDIO)"Formato: audio" else "Formato: video");Text(if(account.access.adsEnabled)"Verás una campaña ficticia de 5 segundos antes de iniciar la descarga. Puedes cancelar sin consumir cuota." else "Sin anuncios. La descarga continuará en segundo plano.");Text("Destino: Descargas / Sandbox SaveDrop",style=MaterialTheme.typography.bodySmall)}},confirmButton={Button(onClick={if(account.access.adsEnabled){adIndex++;adVisible=true}else{prepare=null;startTransfer(type)}}){Text(if(account.access.adsEnabled)"Ver anuncio y descargar" else "Iniciar descarga")}},dismissButton={TextButton(onClick={prepare=null}){Text("Cancelar")}})}
    if(adVisible)CampaignInterstitial(adIndex,rewardToken!=null,onCancel={adVisible=false;prepare=null;rewardToken=null},onComplete={
        adVisible=false
        rewardToken?.let{notify(if(store.completeReward(it))"Recibiste una descarga adicional para hoy." else "La recompensa ya no está disponible.")};rewardToken=null
        prepare?.let{type->prepare=null;startTransfer(type)}
    })
    upgrade?.let{reason->AlertDialog(onDismissRequest={upgrade=null},icon={Icon(Icons.Rounded.AutoAwesome,null)},title={Text("Haz más con SaveDrop")},text={Text(reason)},confirmButton={Button(onClick={upgrade=null;go("plans")}){Text("Ver planes y límites")}},dismissButton={TextButton(onClick={upgrade=null;if(account.access.adsEnabled){runCatching{rewardToken=store.startReward();adVisible=true}.onFailure{notify(it.message.orEmpty())}}}){Text(if(account.access.adsEnabled)"Obtener un crédito viendo publicidad" else "Ahora no")}})}
}

@Composable private fun AccountPage(store:SandboxStore,account:TestAccount,go:(String)->Unit,notify:(String)->Unit){
    var name by remember(account.email){mutableStateOf(account.name)}
    PageHeading("Cuenta personal",account.name,"Tu perfil, preferencias y acceso, siempre a mano.")
    Panel(glass=true){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){Surface(shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer){Text(account.name.take(1).uppercase(),Modifier.padding(20.dp),style=MaterialTheme.typography.titleLarge)};Column{Text(account.email,style=MaterialTheme.typography.bodyMedium);Spacer(Modifier.height(6.dp));StatusPill("SaveDrop ${label(account.subscription.effectivePlan(System.currentTimeMillis()))}")}}
        OutlinedTextField(name,{name=it.take(60)},label={Text("Nombre visible")},singleLine=true,modifier=Modifier.fillMaxWidth())
        TextButton(onClick={runCatching{store.rename(name)}.onSuccess{notify("Perfil actualizado.")}.onFailure{notify("Introduce un nombre válido.")}}){Text("Guardar cambios")}
    }
    Panel("Tu uso"){
        Text("${account.monthlyUsed} solicitudes este mes",style=MaterialTheme.typography.titleLarge)
        Text(if(account.access.unlimitedUsage)"Sin límite diario" else "${account.used} de ${account.access.dailyLimit+account.bonus} solicitudes hoy")
        if(!account.access.unlimitedUsage)LinearProgressIndicator(progress={(account.used.toFloat()/(account.access.dailyLimit+account.bonus).coerceAtLeast(1)).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
        Text("Renovación / vencimiento: ${friendlyDate(account.subscription.expires)}",style=MaterialTheme.typography.bodySmall)
        if(account.paymentError)StatusPill("Último pago rechazado",false)
    }
    Panel{
        ActionRow(Icons.Rounded.AutoAwesome,"Plan y beneficios","Compara los niveles de acceso",label(account.subscription.plan)){go("plans")};HorizontalDivider()
        ActionRow(Icons.Rounded.ReceiptLong,"Facturación","Recibos y gestión de renovación"){go("billing")};HorizontalDivider()
        ActionRow(Icons.Rounded.Settings,"Preferencias","Idioma, apariencia y reproducción"){go("settings")};HorizontalDivider()
        ActionRow(Icons.Rounded.HelpOutline,"Ayuda y soporte","Preguntas, privacidad y reportes"){go("help")}
    }
    Panel("Herramientas de la cuenta"){
        ActionRow(Icons.Rounded.Analytics,"Informe de uso",if(account.access.permits(Feature.ADVANCED_TOOLS))"Incluido en tu plan" else "Disponible con Premium"){if(account.access.permits(Feature.ADVANCED_TOOLS))go("activity")else go("plans")}
        ActionRow(Icons.Rounded.Code,"Developer / Testing","Escenarios, overrides y cuentas demo"){go("developer")}
        TextButton(onClick={store.logout()}){Text("Cerrar sesión")}
    }
}

@Composable private fun HelpPage(store:SandboxStore,account:TestAccount,notify:(String)->Unit){
    val context=LocalContext.current;var report by remember{mutableStateOf("")};var section by remember{mutableStateOf("")}
    PageHeading("Ayuda y soporte","Estamos aquí para ayudarte.","Información clara sobre esta instalación y cómo utilizarla.")
    Panel{
        listOf("Primeros pasos","Privacidad","Términos de uso","Licencias","Actualizaciones").forEach{item->ActionRow(Icons.Rounded.Info,item){section=if(section==item)"" else item}}
        if(section.isNotBlank())Text(when(section){"Primeros pasos"->"Pega un enlace compatible desde Inicio o compártelo desde otra aplicación. Analiza el contenido, selecciona video o audio y consulta la transferencia en Descargas. El historial conserva tus archivos locales.";"Privacidad"->"Las cuentas, recibos y preferencias se guardan en esta instalación. No hay pagos ni publicidad de terceros. El análisis y la descarga sí contactan con proveedores públicos de contenido y envían el enlace solicitado. No uses contraseñas ni datos financieros reales.";"Términos de uso"->"Compilación interna de evaluación, no una oferta comercial. Los precios y campañas son ficticios y los recibos no tienen validez fiscal. Descarga únicamente contenido que tengas derecho a guardar; respeta las condiciones del proveedor.";"Licencias"->"SaveDrop utiliza AndroidX / Compose / Media3 / WorkManager (Apache 2.0), Kotlin y coroutines (Apache 2.0) y Liquid. Las atribuciones y licencias de terceros deben revisarse antes de una publicación comercial. Las campañas incluidas fueron generadas para este entorno ficticio.";else->"Versión instalada: ${context.packageManager.getPackageInfo(context.packageName,0).versionName}. No hay servidor de actualizaciones configurado. Para actualizar, instala un APK de SaveDrop Test firmado con la misma clave; no necesitas reemplazar la app oficial."},style=MaterialTheme.typography.bodyMedium)
    }
    Panel("Feedback y reportes"){
        Text("Describe lo ocurrido. Puedes guardar un borrador local o compartirlo por una aplicación que elijas. No se enviará automáticamente.",style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(report,{report=it.take(2000)},label={Text("Tu mensaje")},minLines=3,modifier=Modifier.fillMaxWidth())
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Button(enabled=report.trim().length>=10,onClick={runCatching{store.report(report)}.onSuccess{notify("Borrador guardado localmente; no enviado.")}.onFailure{notify(it.message.orEmpty())}}){Text("Guardar")}
            OutlinedButton(enabled=report.trim().length>=10,onClick={runCatching{shareText(context,"SaveDrop Test · reporte",report)}.onFailure{notify("No hay una aplicación disponible para compartir.")}}){Text("Compartir")}
        }
    }
    if(account.reports.isNotEmpty())Panel("Borradores guardados · no enviados") {
        account.reports.asReversed().forEach { draft ->
            Text(draft,style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={report=draft}){Text("Abrir borrador")}
            HorizontalDivider()
        }
    }
    Text("SaveDrop Test · 4.4.1-sandbox.2\nDatos locales · Sin sincronización en la nube\nTeclado: Ctrl+1 Inicio · Ctrl+2 Descargas · Ctrl+, Preferencias",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable private fun rememberOnline():Boolean{
    val context=LocalContext.current
    val manager=remember{context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager}
    var online by remember{mutableStateOf(manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true)}
    DisposableEffect(manager){
        val callback=object:ConnectivityManager.NetworkCallback(){
            override fun onCapabilitiesChanged(network:Network,capabilities:NetworkCapabilities){online=capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)}
            override fun onLost(network:Network){online=manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true}
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose{manager.unregisterNetworkCallback(callback)}
    }
    return online
}
