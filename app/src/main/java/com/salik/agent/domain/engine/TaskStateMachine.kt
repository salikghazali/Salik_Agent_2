package com.salik.agent.domain.engine

enum class TaskStatus {
    QUEUED,
    RUNNING,
    WAITING_APPROVAL,
    PAUSED,
    CANCELLED,
    COMPLETED,
    FAILED
}

data class TaskProgress(
    val taskId: String,
    val status: TaskStatus,
    val completedSteps: Int,
    val totalSteps: Int
) {
    /**
     * Real progress calculated strictly from verified completed steps (no synthetic percentage).
     */
    val percent: Int
        get() = if (totalSteps <= 0) 0 else ((completedSteps * 100) / totalSteps).coerceIn(0, 100)
}

class TaskStateMachine {
    fun canTransition(from: TaskStatus, to: TaskStatus): Boolean = when (from) {
        TaskStatus.QUEUED -> to in listOf(TaskStatus.RUNNING, TaskStatus.CANCELLED)
        TaskStatus.RUNNING -> to in listOf(
            TaskStatus.WAITING_APPROVAL,
            TaskStatus.PAUSED,
            TaskStatus.COMPLETED,
            TaskStatus.FAILED,
            TaskStatus.CANCELLED
        )
        TaskStatus.WAITING_APPROVAL -> to in listOf(
            TaskStatus.RUNNING,
            TaskStatus.CANCELLED,
            TaskStatus.FAILED
        )
        TaskStatus.PAUSED -> to in listOf(TaskStatus.RUNNING, TaskStatus.CANCELLED)
        TaskStatus.CANCELLED, TaskStatus.COMPLETED, TaskStatus.FAILED -> false
    }
}
