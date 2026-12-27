package com.example.data

import android.os.Environment
import java.util.Locale

enum class DownloadCategory(val label: String, val folderName: String) {
    ALL("All", ""),
    VIDEOS("Videos", "Videos"),
    AUDIO("Audio", "Audio"),
    APKS("APKs", "APKs"),
    DOCUMENTS("Documents", "Documents"),
    ARCHIVES("Archives", "Archives"),
    OTHER("Other", "Other");

    companion object {
        val filterChips: List<DownloadCategory> = listOf(
            ALL, VIDEOS, AUDIO, APKS, DOCUMENTS, ARCHIVES
        )

        private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov", "avi", "flv", "wmv", "m4v", "3gp", "ts")
        private val AUDIO_EXTS = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac", "wma")
        private val APK_EXTS = setOf("apk", "xapk", "apks", "aab")
        private val DOC_EXTS = setOf("pdf", "doc", "docx", "txt", "ppt", "pptx", "xls", "xlsx", "csv", "epub", "rtf", "md")
        private val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso", "img")

        fun classifyFile(fileName: String, mimeType: String? = null): DownloadCategory {
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
            val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()

            return when {
                ext in VIDEO_EXTS || mime.startsWith("video/") -> VIDEOS
                ext in AUDIO_EXTS || mime.startsWith("audio/") -> AUDIO
                ext in APK_EXTS || mime == "application/vnd.android.package-archive" -> APKS
                ext in DOC_EXTS ||
                    mime == "application/pdf" ||
                    mime.startsWith("text/") ||
                    mime.contains("document") ||
                    mime.contains("presentation") ||
                    mime.contains("spreadsheet") -> DOCUMENTS
                ext in ARCHIVE_EXTS ||
                    mime == "application/zip" ||
                    mime == "application/x-rar-compressed" ||
                    mime == "application/x-7z-compressed" ||
                    mime == "application/x-tar" ||
                    mime == "application/gzip" -> ARCHIVES
                else -> OTHER
            }
        }

        fun relativeDownloadsFolder(fileName: String, mimeType: String? = null): String {
            val category = classifyFile(fileName, mimeType)
            return if (category == OTHER || category == ALL) {
                "${Environment.DIRECTORY_DOWNLOADS}/Quantum"
            } else {
                "${Environment.DIRECTORY_DOWNLOADS}/Quantum/${category.folderName}"
            }
        }

        fun displaySubfolder(fileName: String, mimeType: String? = null): String {
            val category = classifyFile(fileName, mimeType)
            return if (category == OTHER || category == ALL) {
                "Downloads/Quantum/"
            } else {
                "Downloads/Quantum/${category.folderName}/"
            }
        }

        fun isPlayableMedia(fileName: String, mimeType: String? = null): Boolean {
            val category = classifyFile(fileName, mimeType)
            return category == VIDEOS || category == AUDIO
        }

        fun isAudioFile(fileName: String, mimeType: String? = null): Boolean {
            return classifyFile(fileName, mimeType) == AUDIO
        }

        private val HTTP_URL_REGEX = Regex("https?://[^\\s\"'<>]+", RegexOption.IGNORE_CASE)

        fun extractHttpUrls(rawText: String): List<String> {
            if (rawText.isBlank()) return emptyList()
            return HTTP_URL_REGEX.findAll(rawText)
                .map { it.value.trimEnd('.', ',', ')', ';', ']') }
                .filter { it.length > 10 }
                .distinct()
                .toList()
        }
    }
}
