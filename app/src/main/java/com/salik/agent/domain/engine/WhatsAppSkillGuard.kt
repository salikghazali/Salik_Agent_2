package com.salik.agent.domain.engine

data class WhatsAppNode(
    val fieldType: String,
    val text: String,
    val packageName: String
)

object WhatsAppSkillGuard {
    private const val WHATSAPP_PKG = "com.whatsapp"

    fun findSearchField(nodes: List<WhatsAppNode>): WhatsAppNode? =
        nodes.firstOrNull {
            it.packageName == WHATSAPP_PKG &&
                it.fieldType == "EDIT_TEXT" &&
                (it.text.contains("Search", ignoreCase = true) || it.text.contains("تلاش", ignoreCase = true))
        }

    fun canAutoSelectContact(contactNode: WhatsAppNode, userConfirmedContact: Boolean): Boolean =
        userConfirmedContact && contactNode.packageName == WHATSAPP_PKG
}
