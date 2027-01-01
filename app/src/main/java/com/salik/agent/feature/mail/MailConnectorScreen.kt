package com.salik.agent.feature.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.feature.plugins.FcMailAccount
import com.salik.agent.feature.plugins.FcMailItem
import com.salik.agent.ui.shell.BottomTab
import com.salik.agent.ui.shell.FoneClawShell
import com.salik.agent.ui.theme.FcColors

@Composable
fun MailConnectorScreen(
    accounts: List<FcMailAccount>,
    mailItems: List<FcMailItem>,
    selectedMail: FcMailItem?,
    aiAnswer: String?,
    aiLoading: Boolean,
    pendingApprovalCount: Int = 0,
    onBack: () -> Unit,
    onAddMailbox: (email: String, provider: String) -> Unit,
    onSelectMail: (FcMailItem?) -> Unit,
    onAskAboutMail: (String) -> Unit,
    onApproveDraftSend: (FcMailItem, String) -> Unit,
    onOpenApprovals: () -> Unit = {},
    onMascotClick: () -> Unit = {}
) {
    var activeTab by remember { mutableStateOf("summary") }
    var showSidebar by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }
    var draftReply by remember(selectedMail?.id) {
        mutableStateOf(selectedMail?.let { "Reply to: ${it.subject}" }.orEmpty())
    }
    var folderFilter by remember { mutableStateOf("inbox") }

    val unreadItems = remember(mailItems) { mailItems.filter { !it.isRead } }
    val flaggedItems = remember(mailItems) { mailItems.filter { it.isFlagged } }
    val visibleItems = remember(mailItems, folderFilter) {
        when (folderFilter) {
            "unread" -> unreadItems
            "flagged" -> flaggedItems
            else -> mailItems
        }
    }

    FoneClawShell(
        title = "Mail connector",
        onBack = onBack,
        topActions = {
            IconButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.size(48.dp).testTag("mail_add_top_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add mailbox", tint = FcColors.TextPrimary)
            }
            IconButton(
                onClick = onOpenApprovals,
                modifier = Modifier.size(48.dp).testTag("mail_approvals_button")
            ) {
                Icon(Icons.Outlined.Notifications, contentDescription = "Approvals", tint = FcColors.TextPrimary)
            }
        },
        bottomLeftTab = BottomTab("Mail summary", "summary", Icons.Outlined.Summarize),
        bottomRightTab = BottomTab("Message details", "details", Icons.Outlined.Email),
        activeBottomRoute = activeTab,
        onBottomTabClick = { activeTab = it },
        onMascotClick = onMascotClick
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (showSidebar && accounts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .fillMaxHeight()
                        .background(FcColors.Surface)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Mailboxes",
                        color = FcColors.Accent,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    accounts.forEach { acc ->
                        Text(
                            text = acc.email,
                            color = FcColors.TextPrimary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    SidebarItem("Inbox (${mailItems.size})", folderFilter == "inbox") { folderFilter = "inbox" }
                    SidebarItem("Unread (${unreadItems.size})", folderFilter == "unread") { folderFilter = "unread" }
                    SidebarItem("Flagged (${flaggedItems.size})", folderFilter == "flagged") { folderFilter = "flagged" }
                    SidebarItem("Approvals ($pendingApprovalCount)", false) { onOpenApprovals() }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { showSidebar = false },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Hide", color = FcColors.Accent)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(14.dp)
                    .testTag("mail_connector_screen"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (accounts.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = FcColors.SurfaceVariant,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.MarkEmailUnread,
                                    contentDescription = null,
                                    tint = FcColors.Accent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Add your first mailbox",
                            color = FcColors.TextPrimary,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FcColors.Accent,
                                contentColor = FcColors.OnAccent
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mail_add_mailbox_button")
                        ) {
                            Text("Add mailbox", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showSidebar = !showSidebar },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Menu, contentDescription = "Toggle sidebar", tint = FcColors.Accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (showSidebar) "Hide folders" else "Folders (${unreadItems.size})",
                                color = FcColors.Accent
                            )
                        }
                        Text(
                            text = "${accounts.size} connected",
                            color = FcColors.TextSecondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    if (activeTab == "details" && selectedMail != null) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = FcColors.Surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(selectedMail.subject, color = FcColors.TextPrimary, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                Text("From: ${selectedMail.from}", color = FcColors.Accent, style = MaterialTheme.typography.labelMedium)
                                Text(selectedMail.body, color = FcColors.TextPrimary, modifier = Modifier.weight(1f))
                                OutlinedTextField(
                                    value = draftReply,
                                    onValueChange = { draftReply = it },
                                    label = { Text("Draft reply") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (draftReply.isNotBlank()) {
                                            onApproveDraftSend(selectedMail, draftReply)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = FcColors.Accent,
                                        contentColor = FcColors.OnAccent
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("mail_reply_approval_button")
                                ) {
                                    Text("Request Send Approval", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else if (visibleItems.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Mailbox connected. Ask FoneClaw or sync messages when ready.",
                                color = FcColors.TextSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(visibleItems, key = { it.id }) { mail ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = FcColors.Surface),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectMail(mail)
                                            activeTab = "details"
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (!mail.isRead) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 6.dp)
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(FcColors.Accent)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(mail.from, color = FcColors.Accent, style = MaterialTheme.typography.labelLarge)
                                            Text(mail.subject, color = FcColors.TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(mail.summary, color = FcColors.TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = question,
                            onValueChange = { question = it },
                            placeholder = { Text("Ask about mail...", color = FcColors.TextSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f).testTag("mail_ask_input")
                        )
                        Button(
                            onClick = {
                                if (question.isNotBlank()) {
                                    onAskAboutMail(question)
                                }
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FcColors.Accent,
                                contentColor = FcColors.OnAccent
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("mail_ask_button")
                        ) {
                            Text("Ask")
                        }
                    }
                    if (aiLoading) {
                        Text("Thinking...", color = FcColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    aiAnswer?.let { answer ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = FcColors.SurfaceVariant),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(answer, color = FcColors.TextPrimary, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var email by remember { mutableStateOf("") }
        var provider by remember { mutableStateOf("IMAP") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = FcColors.Surface,
            title = { Text("Add mailbox", color = FcColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mail_email_input")
                    )
                    OutlinedTextField(
                        value = provider,
                        onValueChange = { provider = it },
                        label = { Text("Provider (IMAP / Gmail)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (email.contains("@") && email.contains(".")) {
                            onAddMailbox(email, provider)
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FcColors.Accent,
                        contentColor = FcColors.OnAccent
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("mail_save_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = FcColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SidebarItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) FcColors.SurfaceVariant else FcColors.Surface,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = label,
                color = if (selected) FcColors.Accent else FcColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1
            )
        }
    }
}
