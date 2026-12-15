package dev.katto.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun CategoryRulesScreen(
    rules: List<OpenFinanceStore.CategoryRuleSummary>,
    categories: List<Category>,
    onUpdate: (ruleId: String, categoryId: String, onResult: (String?) -> Unit) -> Unit,
    onDelete: (ruleId: String) -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
) {
    var editingRule by rememberSaveable { mutableStateOf<String?>(null) }
    var draftCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var deletingRule by remember { mutableStateOf<OpenFinanceStore.CategoryRuleSummary?>(null) }
    val options = remember(categories) { (categories + BankLedger.categories).distinctBy(Category::id) }
    val categoryNames = remember(options) { options.associate { it.id to it.name } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = ScreenHorizontalPadding,
            end = ScreenHorizontalPadding,
            top = Space.md,
            bottom = Space.huge + Space.xl + Space.sm,
        ),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(
                    stringResource(R.string.category_rules_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (rules.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.category_rules_empty),
                    modifier = Modifier.padding(vertical = Space.lg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(rules, key = OpenFinanceStore.CategoryRuleSummary::id) { rule ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ShapeTokens.surface,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.padding(Space.md),
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    val title = rule.examples.firstOrNull()?.transaction?.description
                    Text(
                        title ?: stringResource(R.string.category_rule_unknown),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        pluralStringResource(R.plurals.category_rule_matches, rule.matchCount, rule.matchCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val selectedCategory = categoryNames[rule.categoryId]
                        ?: stringResource(R.string.category_rule_missing_category)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.category_rule_current_category, selectedCategory),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(
                            enabled = !busy && rule.direction != null,
                            onClick = {
                                saveError = null
                                if (editingRule == rule.id) {
                                    editingRule = null
                                    draftCategoryId = null
                                } else {
                                    editingRule = rule.id
                                    draftCategoryId = rule.categoryId
                                }
                            },
                            modifier = Modifier.kattoFocusRing(CircleShape),
                        ) {
                            Text(stringResource(R.string.category_rule_change_category))
                        }
                        IconButton(enabled = !busy, onClick = { deletingRule = rule }, modifier = Modifier.kattoFocusRing(CircleShape)) {
                            Icon(kattoIconVector("delete"), contentDescription = stringResource(R.string.category_rule_delete))
                        }
                    }
                    if (rule.direction == null) {
                        Text(
                            stringResource(R.string.category_rule_edit_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (editingRule == rule.id && rule.direction != null) {
                        val allowed = options.filter { BankLedger.isAllowed(it, requireNotNull(rule.direction)) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = Space.huge + Space.huge + Space.huge + Space.xl)
                                .verticalScroll(rememberScrollState())
                                .selectableGroup(),
                            verticalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            allowed.forEach { category ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = Space.xxl)
                                        .kattoFocusRing().selectable(selected = draftCategoryId == category.id, enabled = !busy, role = Role.RadioButton) {
                                            draftCategoryId = category.id
                                            saveError = null
                                        }
                                        .padding(vertical = Space.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(
                                        selected = draftCategoryId == category.id,
                                        enabled = !busy,
                                        onClick = null,
                                    )
                                    Spacer(Modifier.size(Space.sm))
                                    Icon(categoryIcon(category.icon), contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.size(Space.sm))
                                    Text(category.name, modifier = Modifier.weight(1f))
                                    if (rule.categoryId == category.id) {
                                        Spacer(Modifier.size(Space.sm))
                                        Text(stringResource(R.string.category_rule_selected))
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            TextButton(
                                enabled = !busy && draftCategoryId != rule.categoryId,
                                onClick = {
                                    saveError = null
                                    draftCategoryId?.let { draft ->
                                        onUpdate(rule.id, draft) { error ->
                                            if (error == null) {
                                                editingRule = null
                                                draftCategoryId = null
                                            } else {
                                                saveError = error
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.kattoFocusRing(CircleShape),
                            ) { Text(stringResource(R.string.category_rule_save)) }
                            TextButton(
                                enabled = !busy,
                                onClick = { editingRule = null; draftCategoryId = null },
                                modifier = Modifier.kattoFocusRing(CircleShape),
                            ) { Text(stringResource(R.string.category_rule_cancel)) }
                        }
                        saveError?.let { error ->
                            Text(error,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    if (rule.examples.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            rule.examples.forEach { example ->
                                val transaction = example.transaction
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Text(
                                        stringResource(
                                            R.string.category_rule_example,
                                            example.accountName,
                                            java.time.LocalDate.parse(transaction.occurredOn).displayDate(),
                                        ),
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        bankMoney(
                                            if (transaction.direction == "DEBIT") -transaction.amountMinor else transaction.amountMinor,
                                            transaction.currency,
                                        ),
                                        style = MaterialTheme.typography.bodySmall.withTabularDigits(),
                                    )
                                }
                                if (example.explicitCategoryId != null) {
                                    val overrideName = categoryNames[example.explicitCategoryId]
                                        ?: stringResource(R.string.category_rule_missing_category)
                                    Text(
                                        stringResource(R.string.category_rule_manual_override, overrideName) +
                                            if (example.manualEntryLinked) stringResource(R.string.category_rule_manual_linked) else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else if (rule.matchCount == 0) {
                        Text(
                            stringResource(R.string.category_rule_no_recent_matches),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    deletingRule?.let { rule ->
        AlertDialog(
            onDismissRequest = { deletingRule = null },
            title = { KattoDialogMotionOwner(); Text(stringResource(R.string.category_rule_delete_title)) },
            text = { Text(stringResource(R.string.category_rule_delete_message)) },
            confirmButton = {
                KattoPrimaryButton(onClick = {
                    onDelete(rule.id)
                    if (editingRule == rule.id) { editingRule = null; draftCategoryId = null }
                    deletingRule = null
                }, enabled = !busy) { Text(stringResource(R.string.category_rule_delete_confirm)) }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { deletingRule = null }, modifier = Modifier.kattoFocusRing(CircleShape)) { Text(stringResource(R.string.category_rule_cancel)) }
            },
        )
    }
}
