package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class MemoryCategory(val label: String) {
    LANGUAGE("Language"),
    STYLE("Response Style"),
    APPS("Frequent Apps"),
    ROUTINES("Routines"),
    DEVICE("Device Prefs"),
    PROJECTS("Ongoing Projects"),
    EDITING("CapCut Editing"),
    GENERAL("General")
}

enum class ExecutionStatus {
    SUCCESS,
    PARTIAL,
    AWAITING_CONFIRMATION,
    GUIDANCE_ONLY,
    BLOCKED,
    FAILED
}

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "command_logs")
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userUtterance: String,
    val jarvisReply: String,
    val stepsSummary: String,
    val status: String,
    val timestamp: Long = System.currentTimeMillis()
)
