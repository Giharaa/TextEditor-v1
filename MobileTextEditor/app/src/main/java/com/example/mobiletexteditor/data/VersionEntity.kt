package com.example.mobiletexteditor.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * A single version in the delta-based version control system.
 *
 * versionNumber == 0  -> [content] holds the FULL base text (the only full copy stored).
 * versionNumber  > 0  -> [content] holds a UNIFIED DIFF PATCH (from java-diff-utils)
 *                        describing how to get from versionNumber-1 to versionNumber.
 *
 * This keeps storage proportional to the size of each edit rather than duplicating
 * the whole file on every save.
 */
@Entity(
    tableName = "versions",
    foreignKeys = [
        ForeignKey(
            entity = FileEntity::class,
            parentColumns = ["fileId"],
            childColumns = ["fileId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class VersionEntity(
    @PrimaryKey(autoGenerate = true)
    val versionId: Long = 0,
    val fileId: Long,
    val versionNumber: Int,
    val content: String,      // full text (v0) or unified diff patch (v>0)
    val label: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
