package com.salik.agent.data.local.db

import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Private on-device Personal Long-Term Memory repository backed by Room `memory_facts`.
 * Supports full CRUD plus relevance-ranked retrieval so only relevant approved facts are
 * injected into model prompts.
 */
class MemoryRepository(
    private val dao: WorkspaceDao
) {
    fun observeAll(): Flow<List<MemoryFactEntity>> = dao.observeAllMemories()

    suspend fun getAllOnce(): List<MemoryFactEntity> = dao.getAllMemoriesOnce()

    suspend fun getApprovedOnce(): List<MemoryFactEntity> = dao.getApprovedMemoriesOnce()

    suspend fun saveMemory(
        content: String,
        category: String = "personal",
        approved: Boolean = true,
        source: String = "owner",
        id: String? = null
    ): MemoryFactEntity {
        val now = System.currentTimeMillis()
        val existing = id?.let { dao.getMemoryById(it) }
        val entity = MemoryFactEntity(
            id = existing?.id ?: id ?: UUID.randomUUID().toString(),
            content = content.trim(),
            category = category.trim().ifEmpty { "personal" },
            approved = approved,
            source = existing?.source ?: source,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now
        )
        dao.upsertMemory(entity)
        return entity
    }

    suspend fun updateMemory(
        id: String,
        content: String,
        category: String,
        approved: Boolean
    ): MemoryFactEntity? {
        val existing = dao.getMemoryById(id) ?: return null
        val updated = existing.copy(
            content = content.trim(),
            category = category.trim().ifEmpty { existing.category },
            approved = approved,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertMemory(updated)
        return updated
    }

    suspend fun setApproved(id: String, approved: Boolean) {
        dao.setMemoryApproved(id, approved, System.currentTimeMillis())
    }

    suspend fun deleteMemory(id: String) {
        dao.deleteMemory(id)
    }

    suspend fun searchRelevantMemories(query: String, limit: Int = 6): List<MemoryFactEntity> {
        val approved = dao.getApprovedMemoriesOnce()
        return rankRelevantMemories(approved, query, limit)
    }

    suspend fun buildPromptContext(query: String, limit: Int = 5): String {
        val relevant = searchRelevantMemories(query, limit)
        if (relevant.isEmpty()) return ""
        return buildString {
            appendLine("[Personal Memory (100% private on-device — use only if relevant)]")
            relevant.forEach { fact ->
                appendLine("- (${fact.category}) ${fact.content}")
            }
        }.trim()
    }

    companion object {
        private val WORD_SPLIT = Regex("""[^\p{L}\p{N}]+""")
        private val STOP_WORDS = setOf(
            "the", "and", "for", "with", "that", "this", "from", "have", "what", "when",
            "where", "your", "about", "into", "please", "tell", "show", "give", "make",
            "my", "me", "to", "of", "in", "on", "is", "it", "a", "an"
        )

        fun rankRelevantMemories(
            facts: List<MemoryFactEntity>,
            query: String,
            limit: Int = 6
        ): List<MemoryFactEntity> {
            val approvedFacts = facts.filter { it.approved && it.content.isNotBlank() }
            if (approvedFacts.isEmpty() || limit <= 0) return emptyList()

            val tokens = query.lowercase()
                .split(WORD_SPLIT)
                .filter { it.length >= 2 && it !in STOP_WORDS }
                .toSet()

            if (tokens.isEmpty()) {
                return approvedFacts.sortedByDescending { it.updatedAtMs }.take(limit)
            }

            return approvedFacts
                .map { fact ->
                    val haystack = "${fact.category} ${fact.content}".lowercase()
                    val exactHits = tokens.count { haystack.contains(it) }
                    fact to exactHits
                }
                .filter { (_, hits) -> hits > 0 }
                .sortedWith(
                    compareByDescending<Pair<MemoryFactEntity, Int>> { it.second }
                        .thenByDescending { it.first.updatedAtMs }
                )
                .map { it.first }
                .take(limit)
        }
    }
}
