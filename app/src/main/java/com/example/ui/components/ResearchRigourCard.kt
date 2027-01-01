package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ClaimEvidenceEntry
import com.example.data.ClaimVerificationStatus
import com.example.data.DoiVerificationResult
import com.example.data.IiifManifestSummary
import com.example.data.OaiPmhRecord
import com.example.data.PrimarySourceHit
import com.example.data.SourceProvenanceCard
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.EmeraldVerified

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResearchRigourCard(
    isBusy: Boolean,
    primaryHits: List<PrimarySourceHit>,
    iiifSummary: IiifManifestSummary?,
    oaiRecords: List<OaiPmhRecord>,
    lastDoiResult: DoiVerificationResult?,
    provenanceCards: List<SourceProvenanceCard>,
    claims: List<ClaimEvidenceEntry>,
    statusMessage: String?,
    onSearchPrimaryArchives: (String) -> Unit,
    onInspectIiif: (String) -> Unit,
    onQueryOaiPmh: (String) -> Unit,
    onVerifyDoi: (String) -> Unit,
    onSavePrimaryHitAsCard: (PrimarySourceHit) -> Unit,
    onSaveDoiAsCard: (DoiVerificationResult) -> Unit,
    onDeleteCard: (String) -> Unit,
    onAddClaim: (claim: String, sourceRef: String, location: String) -> Unit,
    onCycleClaimStatus: (ClaimEvidenceEntry) -> Unit,
    onDeleteClaim: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    var expanded by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) } // 0=Archivos, 1=DOI, 2=Dublin Core, 3=Afirmación↔Fuente

    var archiveQuery by remember { mutableStateOf("") }
    var protoUrl by remember { mutableStateOf("") }
    var doiInput by remember { mutableStateOf("") }
    var claimInput by remember { mutableStateOf("") }
    var claimSource by remember { mutableStateOf("") }
    var claimLocation by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, AntiqueGold.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("research_rigour_card"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Archive,
                        contentDescription = null,
                        tint = AntiqueGold,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "Rigor Documental & Archivos Primarios",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AntiqueGold,
                        )
                        Text(
                            text = "${provenanceCards.size} fichas Dublin Core · ${claims.size} vínculos Afirmación↔Fuente",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("toggle_research_rigour_button"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Contraer Rigor Documental" else "Expandir Rigor Documental",
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Archivos", "DOI / Cita", "Dublin Core (${provenanceCards.size})", "Afirmación↔Fuente (${claims.size})")
                            .forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = tab == idx,
                                    onClick = { tab = idx },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("rigour_tab_$idx"),
                                )
                            }
                    }

                    when (tab) {
                        0 -> {
                            Text(
                                text = "Consulta gratuita sin clave en Internet Archive, Library of Congress, OpenAIRE y Google Books.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = archiveQuery,
                                    onValueChange = { archiveQuery = it },
                                    placeholder = { Text("Ej: John Wycliffe, Azusa Street…") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("primary_archive_query_input"),
                                )
                                Button(
                                    onClick = { onSearchPrimaryArchives(archiveQuery) },
                                    enabled = !isBusy && archiveQuery.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("primary_archive_search_button"),
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Outlined.Search, contentDescription = "Buscar en archivos primarios", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            primaryHits.take(10).forEach { hit ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = hit.title,
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${hit.source.labelEs} · ${hit.year.ifBlank { "s.f." }} · ${hit.accessTagEs}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (hit.fullTextAvailable) EmeraldVerified else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = { onSavePrimaryHitAsCard(hit) }) {
                                            Icon(Icons.Outlined.Add, contentDescription = "Guardar ficha Dublin Core", tint = AntiqueGold)
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = protoUrl,
                                onValueChange = { protoUrl = it },
                                label = { Text("URL HTTPS de manifiesto IIIF o endpoint OAI-PMH") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onInspectIiif(protoUrl) },
                                    enabled = !isBusy && protoUrl.startsWith("https://"),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) { Text("Leer IIIF") }
                                OutlinedButton(
                                    onClick = { onQueryOaiPmh(protoUrl) },
                                    enabled = !isBusy && protoUrl.startsWith("https://"),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) { Text("Leer OAI-PMH") }
                            }

                            iiifSummary?.let { m ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("${m.label} (${m.apiVersion})", style = MaterialTheme.typography.labelMedium, color = EmeraldVerified)
                                        Text("Folios/Canvases: ${m.canvasCount} · Derechos: ${m.rights.ifBlank { "Por verificar" }}", style = MaterialTheme.typography.bodySmall)
                                        if (m.sampleCanvasLabels.isNotEmpty()) {
                                            Text("Muestra: ${m.sampleCanvasLabels.joinToString(", ")}", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }

                            if (oaiRecords.isNotEmpty()) {
                                oaiRecords.take(5).forEach { r ->
                                    Text(
                                        text = "• [OAI-PMH] ${r.title} (${r.creator.ifBlank { "s.a." }}, ${r.date.ifBlank { "s.f." }})",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }

                        1 -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = doiInput,
                                    onValueChange = { doiInput = it },
                                    placeholder = { Text("Ej: 10.1038/nature12373") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("doi_verify_input"),
                                )
                                Button(
                                    onClick = { onVerifyDoi(doiInput) },
                                    enabled = !isBusy && doiInput.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("doi_verify_button"),
                                ) {
                                    Icon(Icons.Outlined.FactCheck, contentDescription = "Verificar DOI", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Verificar")
                                }
                            }
                            lastDoiResult?.let { res ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(0.75.dp, if (res.discrepancies.isEmpty()) EmeraldVerified.copy(alpha = 0.6f) else AntiqueGold),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(res.statusLabelEs, style = MaterialTheme.typography.labelMedium, color = EmeraldVerified)
                                        Text(res.title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text("${res.authors} · ${res.year} · ${res.container}", style = MaterialTheme.typography.labelSmall)
                                        if (res.discrepancies.isNotEmpty()) {
                                            Text("Diferencias: ${res.discrepancies.joinToString(" ")}", style = MaterialTheme.typography.labelSmall, color = AntiqueGold)
                                        }
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(onClick = { onSaveDoiAsCard(res) }, shape = RoundedCornerShape(10.dp)) {
                                                Text("Guardar ficha")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(res.toBibTex()))
                                                    onNotify("BibTeX copiado")
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                            ) {
                                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("BibTeX")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(res.toRis()))
                                                    onNotify("RIS copiado")
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                            ) { Text("RIS") }
                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(res.toCslJson()))
                                                    onNotify("CSL JSON copiado")
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                            ) { Text("CSL JSON") }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            if (provenanceCards.isEmpty()) {
                                Text(
                                    text = "Aún no hay fichas Dublin Core. Guarda resultados desde Archivos Primarios, DOI o Zotero.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                provenanceCards.take(10).forEach { card ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(card.title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), maxLines = 2)
                                                Text(
                                                    "${card.sourceTier.labelEs} · ${card.publisherOrInstitution} · ${if (card.fullTextAvailable) "Texto/vista" else "Solo metadato"} · ${card.rights}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = { onDeleteCard(card.id) }) {
                                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar ficha")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        3 -> {
                            OutlinedTextField(
                                value = claimInput,
                                onValueChange = { claimInput = it },
                                label = { Text("Afirmación concreta") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = claimSource,
                                    onValueChange = { claimSource = it },
                                    label = { Text("Fuente / DOI") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = claimLocation,
                                    onValueChange = { claimLocation = it },
                                    label = { Text("Pág./Folio") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(0.6f),
                                )
                            }
                            Button(
                                onClick = {
                                    onAddClaim(claimInput, claimSource, claimLocation)
                                    claimInput = ""
                                    claimSource = ""
                                    claimLocation = ""
                                },
                                enabled = claimInput.isNotBlank() && claimSource.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_claim_evidence_button"),
                            ) {
                                Text("Registrar vínculo Afirmación ↔ Fuente")
                            }
                            claims.take(10).forEach { entry ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(entry.claim, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                                            Text(
                                                "Fuente: ${entry.sourceRef}${if (entry.location.isNotBlank()) " (${entry.location})" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            FilterChip(
                                                selected = entry.status == ClaimVerificationStatus.VERIFIED,
                                                onClick = { onCycleClaimStatus(entry) },
                                                label = { Text("Estado: ${entry.status.labelEs}") },
                                            )
                                        }
                                        IconButton(onClick = { onDeleteClaim(entry.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar vínculo")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
