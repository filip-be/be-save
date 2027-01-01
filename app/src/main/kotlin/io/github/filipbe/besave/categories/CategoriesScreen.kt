package io.github.filipbe.besave.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.ledger.Ledger
import java.time.Instant

/** What the User is adding or editing. */
private sealed interface Editing {
    data object NewGroup : Editing
    data class Group(val group: CategoryGroup) : Editing
    data class NewCategory(val group: CategoryGroup) : Editing
    data class OfCategory(val category: Category) : Editing
}

@Composable
fun CategoriesScreen(ledger: Ledger, onSave: (Ledger.(user: String, now: Instant) -> Ledger) -> Unit) {
    var editing by remember { mutableStateOf<Editing?>(null) }

    LazyColumn(Modifier.fillMaxSize()) {
        items(ledger.sortedGroups(), key = { it.id }) { group ->
            Column {
                Text(
                    group.name,
                    modifier = Modifier.clickable { editing = Editing.Group(group) }.padding(16.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                ledger.categoriesIn(group).forEach { category ->
                    ListItem(Modifier.clickable { editing = Editing.OfCategory(category) }) {
                        Text(if (category.retired) stringResource(R.string.retired_category, category.name) else category.name)
                    }
                }
                TextButton({ editing = Editing.NewCategory(group) }) {
                    Text(stringResource(R.string.add_category_to, group.name))
                }
            }
        }
        item {
            TextButton({ editing = Editing.NewGroup }) { Text(stringResource(R.string.add_group)) }
        }
    }

    fun close() {
        editing = null
    }
    fun save(change: Ledger.(user: String, now: Instant) -> Ledger) {
        if (editing == null) return // A second fast tap.
        close()
        onSave(change)
    }
    when (val current = editing) {
        null -> {}

        Editing.NewGroup -> GroupDialog(
            title = stringResource(R.string.add_group),
            ledger = ledger,
            group = null,
            onSave = { name -> save { user, now -> addGroup(name, user, now) } },
            onCancel = ::close,
        )

        is Editing.Group -> GroupDialog(
            title = stringResource(R.string.edit_group, current.group.name),
            ledger = ledger,
            group = current.group,
            onSave = { name -> save { user, now -> renameGroup(current.group, name, user, now) } },
            onCancel = ::close,
        )

        is Editing.NewCategory -> CategoryDialog(
            title = stringResource(R.string.add_category),
            ledger = ledger,
            category = null,
            initialGroup = current.group,
            onSave = { draft -> save { user, now -> addCategory(draft, user, now) } },
            onCancel = ::close,
        )

        is Editing.OfCategory -> CategoryDialog(
            title = stringResource(R.string.edit_category, current.category.name),
            ledger = ledger,
            category = current.category,
            initialGroup = ledger.groups.getValue(current.category.groupId),
            onSave = { draft -> save { user, now -> editCategory(current.category, draft, user, now) } },
            onCancel = ::close,
        ) {
            if (current.category.retired) {
                TextButton({ save { user, now -> bringBackCategory(current.category, user, now) } }) {
                    Text(stringResource(R.string.bring_back))
                }
            } else {
                TextButton({ save { user, now -> retireCategory(current.category, user, now) } }) {
                    Text(stringResource(R.string.retire))
                }
            }
        }
    }
}

@Composable
private fun GroupDialog(
    title: String,
    ledger: Ledger,
    group: CategoryGroup?,
    onSave: (name: String) -> Unit,
    onCancel: () -> Unit,
) {
    val name = rememberTextFieldState(group?.name.orEmpty())
    var problem by remember { mutableStateOf<NameProblem?>(null) }

    EditDialog(title, onCancel, onSave = {
        problem = ledger.groupNameProblem(name.text.toString(), group)
        if (problem == null) onSave(name.text.toString())
    }) {
        NameField(name, problem, missing = R.string.name_missing_group)
    }
}

/** [actions] are extra buttons below the fields. */
@Composable
fun CategoryDialog(
    title: String,
    ledger: Ledger,
    category: Category?,
    initialGroup: CategoryGroup,
    onSave: (CategoryDraft) -> Unit,
    onCancel: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val name = rememberTextFieldState(category?.name.orEmpty())
    val whatBelongs = rememberTextFieldState(category?.description.orEmpty())
    var group by remember { mutableStateOf(initialGroup) }
    var problem by remember { mutableStateOf<NameProblem?>(null) }

    EditDialog(title, onCancel, onSave = {
        problem = ledger.categoryNameProblem(name.text.toString(), group, category)
        if (problem == null) onSave(CategoryDraft(name.text.toString(), group, whatBelongs.text.toString()))
    }) {
        NameField(name, problem, missing = R.string.name_missing_category)
        WhatBelongsField(whatBelongs)
        if (!initialGroup.isForIncome) DraftButton(name.text.toString(), whatBelongs)
        if (category == null && !initialGroup.isForIncome) KindsOfShopsFor(name.text.toString(), whatBelongs)
        Text(stringResource(R.string.category_group), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ledger.groupsOnTheSideOf(initialGroup).forEach {
                FilterChip(selected = it.id == group.id, onClick = { group = it }, label = { Text(it.name) })
            }
        }
        actions()
    }
}

@Composable
private fun EditDialog(title: String, onCancel: () -> Unit, onSave: () -> Unit, fields: @Composable () -> Unit) =
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { fields() }
        },
        confirmButton = { TextButton(onSave) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
    )

@Composable
private fun NameField(name: TextFieldState, problem: NameProblem?, missing: Int) = OutlinedTextField(
    state = name,
    label = { Text(stringResource(R.string.name)) },
    isError = problem != null,
    supportingText = problem?.let {
        {
            Text(
                when (it) {
                    NameProblem.Missing -> stringResource(missing)
                    is NameProblem.Taken ->
                        if (it.group == null) {
                            stringResource(R.string.name_taken_group, it.name)
                        } else {
                            stringResource(R.string.name_taken_in_group, it.group.name, it.name)
                        }
                }
            )
        }
    },
    lineLimits = TextFieldLineLimits.SingleLine,
)
