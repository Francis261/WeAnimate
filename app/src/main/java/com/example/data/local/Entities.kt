package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val fps: Int,
    val frameCount: Int,
    val aspectRatio: Float,
    val backgroundColorArgb: Long,
    val dataFilePath: String,
    val thumbnailPath: String?,
    val updatedAt: Long,
    val createdAt: Long,
)

@Entity(tableName = "exported_movies")
data class ExportedMovieEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val format: String,
    val filePath: String,
    val thumbnailPath: String?,
    val width: Int,
    val height: Int,
    val fps: Int,
    val frameCount: Int,
    val fileSizeBytes: Long,
    val createdAt: Long,
)
