package at.meixner.jamhelper

/** Minimal view of an on-screen element, so the flow logic can be unit-tested without Android. */
interface UiNode {
    val text: CharSequence?
    val description: CharSequence?
    val isVisible: Boolean
    val children: List<UiNode>
}

object NodeFinder {
    /**
     * Searches the roots in order (the active window comes first), breadth-first within each,
     * for the first visible node whose text or content description matches.
     */
    fun find(roots: List<UiNode>, matcher: LabelMatcher): UiNode? {
        for (root in roots) {
            val queue = ArrayDeque<UiNode>()
            queue.addLast(root)
            var visited = 0
            while (queue.isNotEmpty() && visited < 5000) {
                val node = queue.removeFirst()
                visited++
                if (node.isVisible && (matcher.matches(node.text) || matcher.matches(node.description))) {
                    return node
                }
                node.children.forEach { queue.addLast(it) }
            }
        }
        return null
    }
}
