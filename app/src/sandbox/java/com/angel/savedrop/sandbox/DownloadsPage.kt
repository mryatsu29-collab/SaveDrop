package com.angel.savedrop.sandbox

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.angel.savedrop.data.DownloadWorkContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private fun bytes(value: Long) = when { value < 0 -> "—"; value >= 1_048_576 -> String.format(Locale.getDefault(),"%.1f MB",value/1048576.0); else -> "${value/1024} KB" }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun DownloadsPage(ads: Boolean, onAd: () -> Unit, onRetry: (String) -> Unit, notify: (String) -> Unit) {
    val context=LocalContext.current
    val manager=remember {WorkManager.getInstance(context)}
    val infos by remember(manager){manager.getWorkInfosByTagFlow(DownloadWorkContract.TAG)}.collectAsStateWithLifecycle(initialValue=emptyList())
    val live by TransferCenter.samples.collectAsStateWithLifecycle()
    val journal by produceState<List<TransferEntry>>(emptyList(), infos.map {it.id}) {value=withContext(Dispatchers.IO){TransferCenter.entries(context)}}
    var query by remember {mutableStateOf("")}; var filter by remember {mutableStateOf("Todas")}
    var newest by remember {mutableStateOf(true)};var sortMenu by remember {mutableStateOf(false)}
    var cancel by remember {mutableStateOf<TransferEntry?>(null)}
    val states=remember(infos){infos.associateBy {it.id.toString()}}
    val visible=remember(journal,states,query,filter,newest){journal.filter {entry ->
        val state=states[entry.id]?.state
        entry.title.contains(query,true) && when(filter){"Activas" -> state?.isFinished == false;"Completadas" -> state==WorkInfo.State.SUCCEEDED;"Problemas" -> state==WorkInfo.State.FAILED || state==WorkInfo.State.CANCELLED;else ->true}
    }.let{if(newest)it else it.reversed()}}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item {PageHeading("Biblioteca / transferencias","Descargas","Progreso real, archivos y acciones en un solo lugar.")}
        item {OutlinedTextField(query,{query=it},singleLine=true,label={Text("Buscar por título")},leadingIcon={Icon(Icons.Rounded.Search,null)},modifier=Modifier.fillMaxWidth())}
        item {FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("Todas","Activas","Completadas","Problemas").forEach {item -> FilterChip(filter==item,{filter=item},label={Text(item)})}
            Box {TextButton(onClick={sortMenu=true}){Text(if(newest)"Más recientes" else "Más antiguas")};DropdownMenu(sortMenu,{sortMenu=false}){DropdownMenuItem(text={Text("Más recientes")},onClick={newest=true;sortMenu=false});DropdownMenuItem(text={Text("Más antiguas")},onClick={newest=false;sortMenu=false})}}
        }}
        if(visible.isEmpty()) item {Panel {Icon(Icons.Rounded.Download,null,tint=MaterialTheme.colorScheme.primary);Text(if(query.isNotBlank())"No hay coincidencias" else "Todo listo para tu próxima descarga",style=MaterialTheme.typography.titleMedium);Text(if(query.isNotBlank())"Prueba otro título o cambia el filtro." else "Analiza un enlace desde Inicio. Aquí verás el progreso y las transferencias de esta instalación.")}}
        items(visible,key={it.id}) {entry ->
            val info=states[entry.id];val sample=live[entry.base];val active=info?.state==WorkInfo.State.RUNNING
            Panel {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Icon(if(info?.state==WorkInfo.State.SUCCEEDED)Icons.Rounded.CheckCircle else Icons.Rounded.InsertDriveFile,null,tint=MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {Text(entry.title.ifBlank{"Archivo multimedia"},maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall);Text(friendlyDate(entry.created),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                }
                val stateText=when(info?.state){WorkInfo.State.RUNNING -> if(sample?.paused==true)"En pausa" else "Descargando";WorkInfo.State.SUCCEEDED ->"Completada";WorkInfo.State.FAILED ->"No se pudo completar";WorkInfo.State.CANCELLED ->"Cancelada";WorkInfo.State.ENQUEUED ->"En cola · esperando conexión o turno";WorkInfo.State.BLOCKED ->"Esperando";null ->"Registro histórico"}
                StatusPill(stateText,info?.state!=WorkInfo.State.FAILED)
                if(active) {
                    val percentage=info!!.progress.getInt(DownloadWorkContract.KEY_PROGRESS,-1)
                    if(percentage>=0) LinearProgressIndicator(progress={percentage/100f},modifier=Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("${if(percentage<0)"Tamaño por confirmar" else "$percentage%"} · ${bytes(sample?.bytes ?: -1)} / ${bytes(sample?.total ?: -1)}",style=MaterialTheme.typography.bodySmall)
                    val remaining=if(sample?.total!=null && sample.speed>0) ((sample.total-sample.bytes)/sample.speed).coerceAtLeast(0) else null
                    Text("${if(sample?.paused==true)"En pausa" else "${bytes(sample?.speed ?: 0)}/s"} · ${remaining?.let{"${it/60} min ${it%60} s restantes"} ?: "Calculando tiempo restante"}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Row {
                        TextButton(enabled=sample!=null,onClick={TransferCenter.toggle(entry.base)}) {Icon(if(sample?.paused==true)Icons.Rounded.PlayArrow else Icons.Rounded.Pause,null);Text(if(sample?.paused==true)"Continuar" else "Pausar")}
                        TextButton(onClick={cancel=entry}){Text("Cancelar")}
                    }
                } else if(info?.state?.isFinished==false) TextButton(onClick={cancel=entry}){Text("Cancelar solicitud")}
                if(info?.state==WorkInfo.State.SUCCEEDED) {
                    Row {
                        TextButton(onClick={runCatching {
                            val uri=Uri.parse(info.outputData.getString(DownloadWorkContract.KEY_URI) ?: error("El archivo ya no está disponible."))
                            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,info.outputData.getString(DownloadWorkContract.KEY_MIME_TYPE) ?: "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        }.onFailure{notify("No se pudo abrir el archivo. Comprueba su disponibilidad en Historial.")}}){Text("Abrir archivo")}
                        TextButton(onClick={runCatching{context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload%2FSandbox%20SaveDrop"),"vnd.android.document/directory"))}.onFailure{notify("Ubicación: Descargas / Sandbox SaveDrop. El dispositivo no permite abrir directamente esta carpeta.")}}){Text("Ubicación")}
                    }
                }
                if(info?.state==WorkInfo.State.FAILED || info?.state==WorkInfo.State.CANCELLED) {
                    Text(info.outputData.getString(DownloadWorkContract.KEY_ERROR) ?: "La transferencia fue cancelada. Puedes analizar el enlace otra vez.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                    TextButton(enabled=entry.source.isNotBlank(),onClick={onRetry(entry.source)}){Text("Volver a analizar y reintentar")}
                }
            }
        }
        if(ads) item {CampaignBanner(index=1,native=true,onClick=onAd)}
        item {Text("La pausa mantiene la transferencia actual. Si el servidor cierra la conexión o Android reinicia el proceso, puede ser necesario descargar de nuevo; no se simula una reanudación por bytes.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
    cancel?.let {entry -> AlertDialog(onDismissRequest={cancel=null},title={Text("¿Cancelar esta descarga?")},text={Text("Se descartará el archivo parcial. Puedes iniciar otra solicitud más tarde.")},confirmButton={TextButton(onClick={TransferCenter.resume(entry.base);manager.cancelWorkById(UUID.fromString(entry.id));cancel=null;notify("Cancelación solicitada.")}){Text("Cancelar descarga")}},dismissButton={TextButton(onClick={cancel=null}){Text("Seguir descargando")}})}
}
