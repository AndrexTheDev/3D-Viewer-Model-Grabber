package com.threed.app.data

/** Pure rule for replacing a model's single thumbnail path. */
internal object ThumbnailPathRule {

    /**
     * Returns the previous path only when it is distinct from the newly
     * committed path. A null/blank/equal path must never be deleted.
     */
    fun previousToDelete(previousPath: String?, committedPath: String): String? =
        previousPath?.takeIf { it.isNotBlank() && it != committedPath }
}
