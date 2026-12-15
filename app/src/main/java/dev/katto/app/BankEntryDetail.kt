package dev.katto.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@Composable
fun BankEntryDetail(entry: Entry, snapshot: Snapshot, manual: Snapshot, usedManualIds: Set<String>, onClose: () -> Unit,
    onSave: (String,Boolean,String?) -> Unit) {
    var category by remember(entry.id) { mutableStateOf(entry.category) }
    var similar by remember(entry.id) { mutableStateOf(false) }
    var linking by remember(entry.id) { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val rules = remember(manual.recurring) { manual.recurring.associateBy(Recurring::id) }
    val candidates = manual.entries.filter { BankLedgerIntegration.canLink(entry,it,rules) && it.id !in usedManualIds }
    AlertDialog(onDismissRequest=onClose,title={KattoDialogMotionOwner();Text(if(linking) "Vincular registro manual" else "Categoria do movimento")},text={
        Column(verticalArrangement=Arrangement.spacedBy(Space.md)) {
            Text("${entry.title}\n${bankMoney(entry.amount,entry.bankCurrency)} · ${entry.date}")
            Text("Open Finance · ${if(entry.paid) "Confirmado pelo banco" else "Pendente no banco"}",style=MaterialTheme.typography.bodySmall)
            entry.recurringTag?.let { Text(it.label,style=MaterialTheme.typography.labelLarge) }
            entry.bankInstallment?.let { installment ->
                Text(installment.summary(entry.date),style=MaterialTheme.typography.bodyMedium.withTabularDigits())
                installment.purchaseDate?.let { Text("Compra em ${java.time.LocalDate.parse(it).displayDate()}") }
            }
            if(entry.bankManualEntryId.isNotEmpty()) {
                Text("O Extrato exibe uma única linha para este movimento. O registro manual e a categoria continuam no histórico.")
                TextButton(onClick={onSave(entry.category,false,null)}, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Manter separados") }
            } else if(linking) {
                Text("Escolha o registro que já representa esta movimentação. O Extrato passa a mostrar uma única linha.")
                LazyColumn(Modifier.heightIn(max=Space.huge+Space.huge+Space.huge+Space.huge)) {
                    items(candidates,key={it.id}) { candidate -> TextButton(onClick={onSave(candidate.category,false,candidate.id)}, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("${candidate.title} · ${candidate.date} · ${money(candidate.amount)}") } }
                }
            } else {
                if(entry.bankNeedsReview) Text("A categoria precisa de revisão. Escolha a classificação correta abaixo.")
                OutlinedTextField(query,{query=it},label={Text("Buscar categoria")},singleLine=true,modifier=Modifier.fillMaxWidth(),
                    colors = kattoOutlinedFieldColors())
                LazyColumn(Modifier.heightIn(max=Space.huge+Space.huge+Space.huge+Space.huge)) {
                    items(BankLedger.categoryChoices(entry,snapshot.categories).filter { it.name.contains(query,true) },key={it.id}) { choice ->
                        Row(Modifier.fillMaxWidth().kattoFocusRing().clickable { category=choice.id }.padding(vertical=Space.xs)) {
                            RadioButton(selected=category==choice.id,onClick={category=choice.id}, modifier = Modifier.kattoFocusRing(CircleShape))
                            Text(choice.name,modifier=Modifier.padding(top=Space.md))
                        }
                    }
                }
                Column(verticalArrangement=Arrangement.spacedBy(Space.xs)) {
                    Row(Modifier.fillMaxWidth().kattoFocusRing().clickable { similar = false }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        RadioButton(selected = !similar, onClick = { similar = false }, modifier = Modifier.kattoFocusRing(CircleShape))
                        Text(stringResource(R.string.bank_category_scope_single), modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth().kattoFocusRing().clickable { similar = true }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        RadioButton(selected = similar, onClick = { similar = true }, modifier = Modifier.kattoFocusRing(CircleShape))
                        Text(stringResource(R.string.bank_category_scope_similar), modifier = Modifier.weight(1f))
                    }
                    Text(
                        stringResource(R.string.bank_category_scope_help),
                        modifier = Modifier.padding(start = Space.xl),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if(candidates.isNotEmpty()) TextButton(onClick={linking=true}, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Já registrei este movimento manualmente") }
                Text("O valor e a data são fornecidos pelo banco. Alterar a categoria não modifica sua conta bancária.",style=MaterialTheme.typography.bodySmall)
            }
        }
    },confirmButton={if(!linking && entry.bankManualEntryId.isEmpty())TextButton(onClick={onSave(category,similar,null)}, modifier = Modifier.kattoFocusRing(CircleShape)){Text("Salvar categoria")}},dismissButton={TextButton(onClick={if(linking)linking=false else onClose()}, modifier = Modifier.kattoFocusRing(CircleShape)){Text(if(linking)"Voltar" else "Cancelar")}})
}
