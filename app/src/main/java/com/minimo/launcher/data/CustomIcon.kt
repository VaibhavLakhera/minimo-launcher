package com.minimo.launcher.data

private const val PACK_PREFIX = "pack:"
private const val IMAGE_PREFIX = "image:"

/**
 * An icon the user chose for an [IconTarget]. [value] is what AppInfoEntity.customIcon,
 * FolderEntity.customIcon and Prefs.folderIcon store, so its format must not change without a
 * migration. An empty stored value means no custom icon.
 */
sealed interface CustomIcon {
    val value: String

    /** Only names the icon, so it stays sharp at any size and follows updates of the pack. */
    data class FromPack(val packageName: String, val drawable: String) : CustomIcon {
        override val value get() = "$PACK_PREFIX$packageName/$drawable"
    }

    /** The user's own image, copied to a file of [CustomIconRepository]. */
    data class Image(val fileName: String) : CustomIcon {
        override val value get() = "$IMAGE_PREFIX$fileName"
    }

    companion object {
        /** Returns null for no custom icon, and for a value this version cannot read. */
        fun parse(value: String): CustomIcon? = when {
            value.startsWith(PACK_PREFIX) -> {
                val packageName = value.removePrefix(PACK_PREFIX).substringBefore('/')
                val drawable = value.substringAfter('/', missingDelimiterValue = "")
                if (packageName.isEmpty() || drawable.isEmpty()) null
                else FromPack(packageName, drawable)
            }

            value.startsWith(IMAGE_PREFIX) -> Image(value.removePrefix(IMAGE_PREFIX))
            else -> null
        }
    }
}
