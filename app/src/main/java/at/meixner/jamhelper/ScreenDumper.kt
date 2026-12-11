package at.meixner.jamhelper

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** Turns the on-screen element tree into readable text, so labels can be updated after a Spotify update. */
object ScreenDumper {
    private const val MAX_LINES = 3000

    fun dump(roots: List<AccessibilityNodeInfo>): String {
        val sb = StringBuilder()
        var lines = 0
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (lines >= MAX_LINES) return
            val r = Rect().also { node.getBoundsInScreen(it) }
            sb.append("  ".repeat(depth))
                .append(node.className?.toString()?.substringAfterLast('.') ?: "?")
            node.text?.let { sb.append(" text=\"").append(it).append('"') }
            node.contentDescription?.let { sb.append(" desc=\"").append(it).append('"') }
            node.viewIdResourceName?.let { sb.append(" id=").append(it) }
            if (node.isClickable) sb.append(" [clickable]")
            if (!node.isVisibleToUser) sb.append(" [hidden]")
            sb.append(' ').append(r.toShortString()).append('\n')
            lines++
            for (i in 0 until node.childCount) node.getChild(i)?.let { walk(it, depth + 1) }
        }
        roots.forEachIndexed { i, root ->
            sb.append("=== window ").append(i).append(" (").append(root.packageName).append(") ===\n")
            walk(root, 0)
        }
        if (lines >= MAX_LINES) sb.append("… truncated\n")
        return sb.toString()
    }
}
