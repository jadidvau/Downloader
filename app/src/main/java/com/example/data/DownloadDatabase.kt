package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.util.Locale

enum class DownloadStatus {
    QUEUED,
    PROBING,
    DOWNLOADING,
    MERGING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean
        get() = this == QUEUED || this == PROBING || this == DOWNLOADING || this == MERGING

    val isResumable: Boolean
        get() = this == PAUSED || this == FAILED || this == CANCELLED
}

enum class NetworkSource {
    WIFI,
    MOBILE,
    DEFAULT
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val finalUrl: String = url,
    val fileName: String,
    val mimeType: String = "application/octet-stream",
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val wifiBytes: Long = 0L,
    val mobileBytes: Long = 0L,
    val status: String = DownloadStatus.QUEUED.name,
    val supportsRanges: Boolean = false,
    val threadCount: Int = 1,
    val activeThreads: Int = 0,
    val speedBytesPerSec: Long = 0L,
    val wifiSpeedBytesPerSec: Long = 0L,
    val mobileSpeedBytesPerSec: Long = 0L,
    val savedPath: String? = null,
    val contentUri: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
) {
    val downloadStatus: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED)

    val progressFraction: Float
        get() = when {
            downloadStatus == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val etaSeconds: Long?
        get() = if (totalBytes > 0L && speedBytesPerSec > 0L && downloadedBytes < totalBytes) {
            (totalBytes - downloadedBytes) / speedBytesPerSec
        } else {
            null
        }
}

@Entity(
    tableName = "download_segments",
    foreignKeys = [
        ForeignKey(
            entity = DownloadEntity::class,
            parentColumns = ["id"],
            childColumns = ["downloadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("downloadId")]
)
data class SegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val downloadId: Long,
    val segmentIndex: Int,
    val startByte: Long,
    val endByte: Long, // -1 for unknown-length single stream
    val downloadedBytes: Long = 0L,
    val assignedNetwork: String = NetworkSource.DEFAULT.name,
    val isComplete: Boolean = false,
    val tempFilePath: String,
    val speedBytesPerSec: Long = 0L
) {
    val totalLength: Long
        get() = if (endByte >= startByte) (endByte - startByte + 1L) else -1L

    val progressFraction: Float
        get() = when {
            isComplete -> 1f
            totalLength > 0L -> (downloadedBytes.toFloat() / totalLength.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val networkSource: NetworkSource
        get() = runCatching { NetworkSource.valueOf(assignedNetwork) }.getOrDefault(NetworkSource.DEFAULT)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'PROBING', 'DOWNLOADING', 'MERGING')")
    suspend fun getActiveDownloads(): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadEntity): Long

    @Update
    suspend fun update(entity: DownloadEntity)

    @Query(
        """
        UPDATE downloads
        SET status = :status,
            errorMessage = :errorMessage,
            speedBytesPerSec = 0,
            wifiSpeedBytesPerSec = 0,
            mobileSpeedBytesPerSec = 0,
            activeThreads = 0,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateStatus(
        id: Long,
        status: String,
        errorMessage: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE downloads
        SET downloadedBytes = :downloadedBytes,
            wifiBytes = :wifiBytes,
            mobileBytes = :mobileBytes,
            speedBytesPerSec = :speedBps,
            wifiSpeedBytesPerSec = :wifiSpeedBps,
            mobileSpeedBytesPerSec = :mobileSpeedBps,
            activeThreads = :activeThreads,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: Long,
        downloadedBytes: Long,
        wifiBytes: Long,
        mobileBytes: Long,
        speedBps: Long,
        wifiSpeedBps: Long,
        mobileSpeedBps: Long,
        activeThreads: Int,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE downloads
        SET status = 'COMPLETED',
            downloadedBytes = :totalBytes,
            totalBytes = :totalBytes,
            savedPath = :savedPath,
            contentUri = :contentUri,
            speedBytesPerSec = 0,
            wifiSpeedBytesPerSec = 0,
            mobileSpeedBytesPerSec = 0,
            activeThreads = 0,
            errorMessage = NULL,
            completedAt = :completedAt,
            updatedAt = :completedAt
        WHERE id = :id
        """
    )
    suspend fun markCompleted(
        id: Long,
        totalBytes: Long,
        savedPath: String?,
        contentUri: String?,
        completedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads WHERE status = 'COMPLETED'")
    suspend fun clearCompleted()
}

@Dao
interface SegmentDao {
    @Query("SELECT * FROM download_segments WHERE downloadId = :downloadId ORDER BY segmentIndex ASC")
    fun observeByDownloadId(downloadId: Long): Flow<List<SegmentEntity>>

    @Query("SELECT * FROM download_segments ORDER BY downloadId ASC, segmentIndex ASC")
    fun observeAll(): Flow<List<SegmentEntity>>

    @Query("SELECT * FROM download_segments WHERE downloadId = :downloadId ORDER BY segmentIndex ASC")
    suspend fun getByDownloadId(downloadId: Long): List<SegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(segments: List<SegmentEntity>)

    @Query(
        """
        UPDATE download_segments
        SET downloadedBytes = :downloadedBytes,
            assignedNetwork = :assignedNetwork,
            isComplete = :isComplete,
            speedBytesPerSec = :speedBytesPerSec
        WHERE downloadId = :downloadId AND segmentIndex = :segmentIndex
        """
    )
    suspend fun updateSegmentProgress(
        downloadId: Long,
        segmentIndex: Int,
        downloadedBytes: Long,
        assignedNetwork: String,
        isComplete: Boolean,
        speedBytesPerSec: Long
    )

    @Query("DELETE FROM download_segments WHERE downloadId = :downloadId")
    suspend fun deleteByDownloadId(downloadId: Long)
}

@Database(
    entities = [DownloadEntity::class, SegmentEntity::class],
    version = 1,
    exportSchema = false
)
abstract class DownloadDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun segmentDao(): SegmentDao

    companion object {
        @Volatile
        private var INSTANCE: DownloadDatabase? = null

        fun getInstance(context: Context): DownloadDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DownloadDatabase::class.java,
                    "quantum_downloads.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class DownloadRepository(
    private val downloadDao: DownloadDao,
    private val segmentDao: SegmentDao
) {
    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()
    val allSegments: Flow<List<SegmentEntity>> = segmentDao.observeAll()

    fun observeDownload(id: Long): Flow<DownloadEntity?> = downloadDao.observeById(id)
    fun observeSegments(downloadId: Long): Flow<List<SegmentEntity>> =
        segmentDao.observeByDownloadId(downloadId)

    suspend fun getDownload(id: Long): DownloadEntity? = downloadDao.getById(id)
    suspend fun getActiveDownloads(): List<DownloadEntity> = downloadDao.getActiveDownloads()
    suspend fun getSegments(downloadId: Long): List<SegmentEntity> =
        segmentDao.getByDownloadId(downloadId)

    suspend fun insertDownload(entity: DownloadEntity): Long = downloadDao.insert(entity)
    suspend fun updateDownload(entity: DownloadEntity) = downloadDao.update(entity)

    suspend fun updateStatus(id: Long, status: DownloadStatus, errorMessage: String? = null) {
        downloadDao.updateStatus(id, status.name, errorMessage)
    }

    suspend fun updateProgress(
        id: Long,
        downloadedBytes: Long,
        wifiBytes: Long,
        mobileBytes: Long,
        speedBps: Long,
        wifiSpeedBps: Long,
        mobileSpeedBps: Long,
        activeThreads: Int
    ) {
        downloadDao.updateProgress(
            id = id,
            downloadedBytes = downloadedBytes,
            wifiBytes = wifiBytes,
            mobileBytes = mobileBytes,
            speedBps = speedBps,
            wifiSpeedBps = wifiSpeedBps,
            mobileSpeedBps = mobileSpeedBps,
            activeThreads = activeThreads
        )
    }

    suspend fun markCompleted(
        id: Long,
        totalBytes: Long,
        savedPath: String?,
        contentUri: String?
    ) {
        downloadDao.markCompleted(id, totalBytes, savedPath, contentUri)
    }

    suspend fun saveSegments(downloadId: Long, segments: List<SegmentEntity>) {
        segmentDao.deleteByDownloadId(downloadId)
        segmentDao.insertAll(segments)
    }

    suspend fun updateSegmentProgress(
        downloadId: Long,
        segmentIndex: Int,
        downloadedBytes: Long,
        network: NetworkSource,
        isComplete: Boolean,
        speedBps: Long
    ) {
        segmentDao.updateSegmentProgress(
            downloadId = downloadId,
            segmentIndex = segmentIndex,
            downloadedBytes = downloadedBytes,
            assignedNetwork = network.name,
            isComplete = isComplete,
            speedBytesPerSec = speedBps
        )
    }

    suspend fun deleteDownload(id: Long) = downloadDao.deleteById(id)
    suspend fun clearCompleted() = downloadDao.clearCompleted()
}

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "Unknown"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatSpeedMBps(bytesPerSec: Long): String {
        val mbps = bytesPerSec.coerceAtLeast(0L) / (1024.0 * 1024.0)
        return when {
            mbps >= 100.0 -> String.format(Locale.US, "%.1f", mbps)
            mbps >= 10.0 -> String.format(Locale.US, "%.1f", mbps)
            else -> String.format(Locale.US, "%.2f", mbps)
        }
    }

    fun formatSpeedLabel(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0.00 MB/s"
        return if (bytesPerSec >= 1024L * 1024L) {
            "${formatSpeedMBps(bytesPerSec)} MB/s"
        } else {
            String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
        }
    }

    fun formatEta(seconds: Long?): String {
        if (seconds == null || seconds < 0L) return "--"
        if (seconds < 60L) return "${seconds}s"
        val minutes = seconds / 60L
        val remSec = seconds % 60L
        if (minutes < 60L) return "${minutes}m ${remSec}s"
        val hours = minutes / 60L
        val remMin = minutes % 60L
        return "${hours}h ${remMin}m"
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .substringBefore('?')
            .substringBefore('#')
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .trim('.')
        return cleaned.ifBlank { "quantum_download_${System.currentTimeMillis()}" }.take(120)
    }
}
