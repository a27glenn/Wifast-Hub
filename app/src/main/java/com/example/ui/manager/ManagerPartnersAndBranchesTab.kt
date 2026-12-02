package com.example.ui.manager

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastEmerald
import com.example.util.CurrencyFormatter

@Composable
fun ManagerPartnersAndBranchesTab(
    branches: List<Branch>,
    partners: List<PisoWifiPartner>,
    isBusy: Boolean,
    onSaveBranch: (
        existingId: String,
        name: String,
        cityArea: String,
        coverageAreas: List<String>,
        address: String,
        phone: String,
        active: Boolean
    ) -> Unit,
    onDeleteBranch: (Branch) -> Unit,
    onUpdatePartnerStatus: (partnerId: String, newStatus: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var branchName by remember { mutableStateOf("") }
    var branchCity by remember { mutableStateOf("") }
    var branchCoverage by remember { mutableStateOf("") }
    var branchAddress by remember { mutableStateOf("") }
    var branchPhone by remember { mutableStateOf("") }
    var branchActive by remember { mutableStateOf(true) }
    var editingBranchId by remember { mutableStateOf("") }
    var branchFormError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("manager_partners_branches_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (editingBranchId.isBlank()) "Create Service Branch" else "Edit Service Branch",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (!branchFormError.isNullOrBlank()) {
                        ErrorRetryCard(message = branchFormError ?: "")
                    }
                    OutlinedTextField(
                        value = branchName,
                        onValueChange = { branchName = it; branchFormError = null },
                        label = { Text("Branch Name *") },
                        placeholder = { Text("e.g., Quezon City North Hub") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("branch_name_input")
                    )
                    OutlinedTextField(
                        value = branchCity,
                        onValueChange = { branchCity = it; branchFormError = null },
                        label = { Text("Primary City / Area *") },
                        placeholder = { Text("e.g., Quezon City") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("branch_city_input")
                    )
                    OutlinedTextField(
                        value = branchCoverage,
                        onValueChange = { branchCoverage = it },
                        label = { Text("Coverage Areas (comma-separated)") },
                        placeholder = { Text("e.g., Novaliches, Fairview, Commonwealth") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("branch_coverage_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = branchAddress,
                            onValueChange = { branchAddress = it },
                            label = { Text("Address") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = branchPhone,
                            onValueChange = { branchPhone = it },
                            label = { Text("Phone") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Branch Active", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = branchActive, onCheckedChange = { branchActive = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (editingBranchId.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    editingBranchId = ""
                                    branchName = ""
                                    branchCity = ""
                                    branchCoverage = ""
                                    branchAddress = ""
                                    branchPhone = ""
                                    branchActive = true
                                    branchFormError = null
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Cancel Edit")
                            }
                        }
                        Button(
                            onClick = {
                                if (branchName.trim().length < 2 || branchCity.trim().length < 2) {
                                    branchFormError = "Please enter at least a 2-character Branch Name and Primary City/Area."
                                } else {
                                    val areas = branchCoverage.split(",")
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() }
                                    onSaveBranch(
                                        editingBranchId,
                                        branchName,
                                        branchCity,
                                        areas,
                                        branchAddress,
                                        branchPhone,
                                        branchActive
                                    )
                                    editingBranchId = ""
                                    branchName = ""
                                    branchCity = ""
                                    branchCoverage = ""
                                    branchAddress = ""
                                    branchPhone = ""
                                    branchActive = true
                                    branchFormError = null
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("save_branch_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (editingBranchId.isBlank()) "Save Branch" else "Update Branch")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Active Branches (${branches.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        if (branches.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No branches configured yet",
                    subtitle = "Create a branch above to map technician dispatch coverage areas."
                )
            }
        } else {
            items(branches, key = { it.id }) { branch ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.testTag("branch_card_${branch.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(branch.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = branch.cityArea,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            GenericStatusBadge(
                                label = if (branch.active) "ACTIVE" else "INACTIVE",
                                tone = if (branch.active) BadgeTone.SUCCESS else BadgeTone.WARNING
                            )
                        }
                        val pills = (listOf(branch.cityArea) + branch.coverageAreas)
                            .filter { it.isNotBlank() }
                            .distinctBy { it.lowercase() }
                        if (pills.isNotEmpty()) {
                            Text(
                                text = "Coverage: ${pills.joinToString(" • ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            TextButton(
                                onClick = {
                                    editingBranchId = branch.id
                                    branchName = branch.name
                                    branchCity = branch.cityArea
                                    branchCoverage = branch.coverageAreas.joinToString(", ")
                                    branchAddress = branch.address
                                    branchPhone = branch.phone
                                    branchActive = branch.active
                                }
                            ) {
                                Text("Edit")
                            }
                            TextButton(
                                onClick = { onDeleteBranch(branch) },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}
