package com.happypuppy.taximeter.data.rates

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Abstraction over the bundled rates JSON asset so unit tests can supply synthetic datasets. */
interface BundledRatesSource {
    fun loadDataset(): BundledRatesDataset
}

@Singleton
class AssetBundledRatesSource @Inject constructor(
    @param:ApplicationContext private val context: Context
) : BundledRatesSource {

    @Volatile
    private var cached: BundledRatesDataset? = null

    override fun loadDataset(): BundledRatesDataset {
        cached?.let { return it }
        val json = context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
        return BundledRatesParser.parse(json).also { cached = it }
    }

    companion object {
        const val ASSET_PATH = "rates/cities.json"
    }
}
