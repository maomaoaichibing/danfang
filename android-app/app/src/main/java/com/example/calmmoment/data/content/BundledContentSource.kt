package com.example.calmmoment.data.content

import android.content.res.AssetManager
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentPack

class BundledContentSource(
    private val bytesProvider: () -> ByteArray,
) {
    fun load(): ContentPack = ContentDecoder.decodePack(bytesProvider())

    companion object {
        fun fromAssets(
            assets: AssetManager,
            fileName: String = "initial-pack.v3.json",
        ): BundledContentSource = BundledContentSource {
            assets.open(fileName).use { it.readBytes() }
        }
    }
}
