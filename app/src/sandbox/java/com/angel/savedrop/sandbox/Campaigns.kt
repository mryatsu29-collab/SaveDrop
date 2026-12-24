package com.angel.savedrop.sandbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.angel.savedrop.R
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

data class Campaign(val brand: String, val title: String, val copy: String, val image: Int, val offer: String)
internal val campaigns = listOf(
    Campaign("Auralis", "Tu mundo, en otra frecuencia.", "Auriculares Studio One. Diseño ligero y un momento solo para ti.", R.drawable.campaign_auralis, "Descubre Studio One"),
    Campaign("Noma Field", "Sal. Respira. Sigue.", "Una botella diseñada para acompañarte en tus pequeñas escapadas.", R.drawable.campaign_noma, "Explora la colección"),
)

@Composable internal fun CampaignBanner(index: Int = 0, native: Boolean = false, onClick: () -> Unit) {
    val campaign = campaigns[Math.floorMod(index, campaigns.size)]
    Surface(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(campaign.image), campaign.brand, Modifier.size(if (native) 88.dp else 56.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("PUBLICIDAD FICTICIA · ${campaign.brand}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(campaign.title, style = MaterialTheme.typography.titleSmall)
                if (native) Text(campaign.copy, style = MaterialTheme.typography.bodySmall)
                Text(campaign.offer + " →", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable internal fun CampaignInterstitial(index: Int, rewarded: Boolean = false, onCancel: () -> Unit, onComplete: () -> Unit) {
    val campaign = campaigns[Math.floorMod(index, campaigns.size)]
    var remaining by remember { mutableIntStateOf(5) }
    var details by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while(remaining > 0) { delay(1000); remaining-- } } }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("PUBLICIDAD · CAMPAÑA FICTICIA", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    if (remaining > 0) Text("Cerrar en ${remaining}s", style = MaterialTheme.typography.labelMedium)
                    else IconButton(onClick = if (rewarded) onCancel else onComplete) { Icon(Icons.Rounded.Close, "Cerrar anuncio y continuar") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Image(painterResource(campaign.image), "Campaña ficticia de ${campaign.brand}", Modifier.fillMaxWidth().aspectRatio(1.15f).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Crop)
                    PageHeading(campaign.brand, campaign.title, campaign.copy)
                    Button(onClick = { details = !details }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(campaign.offer) }
                    if(details) Panel("${campaign.brand} · campaña de demostración") { Text("Marca y producto ficticios creados para esta instalación. Este anuncio no abre una tienda, no rastrea y no realiza compras.") }
                    if (rewarded) Button(enabled = remaining == 0, onClick = onComplete, modifier = Modifier.fillMaxWidth()) { Text(if(remaining > 0) "Recompensa disponible en ${remaining}s" else "Obtener 1 descarga adicional") }
                }
                TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(if(rewarded) "Salir sin recompensa" else "Cancelar preparación de descarga") }
            }
        }
    }
}
