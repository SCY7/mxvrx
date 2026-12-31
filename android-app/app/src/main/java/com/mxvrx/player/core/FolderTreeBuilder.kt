package com.mxvrx.player.core

/**
 * Pure Kotlin helper for MX-Player-style hierarchical nested folder browsing.
 * Given a flat list of folders (each with its absolute `path` and `videos`), computes
 * the immediate child subfolders, direct videos, and breadcrumb trail for any directory path.
 */
data class NestedFolderNode(
    val path: String,
    val name: String,
    val directVideoCount: Int,
    val totalVideoCount: Int,
    val totalSizeBytes: Long,
    val latestModifiedEpochSec: Long,
    val subFolderCount: Int,
    val isPinned: Boolean = false
)

data class BreadcrumbCrumb(
    val label: String,
    val path: String
)

data class FolderTreeLevel(
    val currentPath: String,
    val breadcrumbs: List<BreadcrumbCrumb>,
    val subFolders: List<NestedFolderNode>,
    val directVideoFolderPaths: Set<String>
)

object FolderTreeBuilder {

    const val ROOT_SENTINEL = "__MXG_TREE_ROOT__"

    private fun normalize(path: String): String = path.trimEnd('/').ifBlank { "/" }

    fun findCommonRoot(folderPaths: Collection<String>): String {
        val cleaned = folderPaths.map(::normalize).filter { it != "/" && it.isNotBlank() }
        if (cleaned.isEmpty()) return "/"
        val splitLists = cleaned.map { it.split('/').filter(String::isNotEmpty) }
        val minLen = splitLists.minOf { it.size }
        val prefix = mutableListOf<String>()
        for (i in 0 until minLen) {
            val part = splitLists[0][i]
            if (splitLists.all { it[i] == part }) {
                prefix.add(part)
            } else {
                break
            }
        }
        return if (prefix.isEmpty()) "/" else "/" + prefix.joinToString("/")
    }

    fun parentOf(currentPath: String, rootPath: String): String? {
        val cur = normalize(currentPath)
        val root = normalize(rootPath)
        if (cur == root || cur == ROOT_SENTINEL) return null
        val parent = cur.substringBeforeLast('/', "")
        if (parent.isBlank() || parent.length < root.length) return root
        return parent
    }

    fun buildLevel(
        items: List<Triple<String, Int, Pair<Long, Long>>>, // (folderPath, videoCount, (sizeBytes, latestModSec))
        requestedPath: String,
        pinnedFolders: Set<String> = emptySet(),
        rootLabel: String = "Storage"
    ): FolderTreeLevel {
        if (items.isEmpty()) {
            return FolderTreeLevel(
                currentPath = "/",
                breadcrumbs = listOf(BreadcrumbCrumb(rootLabel, "/")),
                subFolders = emptyList(),
                directVideoFolderPaths = emptySet()
            )
        }
        val commonRoot = findCommonRoot(items.map { it.first })
        val effectivePath = if (requestedPath.isBlank() || requestedPath == ROOT_SENTINEL || !normalize(requestedPath).startsWith(commonRoot)) {
            commonRoot
        } else {
            normalize(requestedPath)
        }

        // Group immediate children relative to effectivePath
        val childMap = linkedMapOf<String, MutableList<Triple<String, Int, Pair<Long, Long>>>>()
        val directPaths = mutableSetOf<String>()

        for (entry in items) {
            val fPath = normalize(entry.first)
            if (fPath == effectivePath) {
                directPaths.add(entry.first)
                continue
            }
            if (!fPath.startsWith(if (effectivePath == "/") "/" else "$effectivePath/")) continue
            val remainder = if (effectivePath == "/") fPath.removePrefix("/") else fPath.removePrefix("$effectivePath/")
            val nextSeg = remainder.substringBefore('/')
            if (nextSeg.isBlank()) continue
            val childPath = if (effectivePath == "/") "/$nextSeg" else "$effectivePath/$nextSeg"
            childMap.getOrPut(childPath) { mutableListOf() }.add(entry)
        }

        val subFolders = childMap.entries.map { (childPath, descendants) ->
            val directCount = descendants.filter { normalize(it.first) == childPath }.sumOf { it.second }
            val totalCount = descendants.sumOf { it.second }
            val totalSize = descendants.sumOf { it.third.first }
            val latestMod = descendants.maxOfOrNull { it.third.second } ?: 0L
            val nestedCount = descendants.count { normalize(it.first) != childPath }
            NestedFolderNode(
                path = childPath,
                name = childPath.substringAfterLast('/').ifBlank { childPath },
                directVideoCount = directCount,
                totalVideoCount = totalCount,
                totalSizeBytes = totalSize,
                latestModifiedEpochSec = latestMod,
                subFolderCount = nestedCount,
                isPinned = childPath in pinnedFolders || descendants.any { it.first in pinnedFolders }
            )
        }

        // Build breadcrumb trail from commonRoot down to effectivePath
        val crumbs = mutableListOf(BreadcrumbCrumb(rootLabel, commonRoot))
        if (effectivePath != commonRoot) {
            val rel = effectivePath.removePrefix(if (commonRoot == "/") "/" else "$commonRoot/")
            var acc = commonRoot
            for (seg in rel.split('/').filter(String::isNotEmpty)) {
                acc = if (acc == "/") "/$seg" else "$acc/$seg"
                crumbs.add(BreadcrumbCrumb(seg, acc))
            }
        }

        return FolderTreeLevel(
            currentPath = effectivePath,
            breadcrumbs = crumbs,
            subFolders = subFolders,
            directVideoFolderPaths = directPaths
        )
    }
}
