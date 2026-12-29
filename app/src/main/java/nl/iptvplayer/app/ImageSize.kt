package nl.iptvplayer.app

import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.size.Dimension

/**
 * Fetches TMDB images in the size they are shown at. A large or original image the provider links to costs data,
 * memory and decoding time while scrolling, so it is fetched smaller; a small one (episode stills are often 300 px)
 * looks blurred on a 1080p TV, so it is fetched larger. TMDB serves every image in all these widths.
 */
object ImageSize {
    /** Widths TMDB serves for every image; the smallest one at least as wide as the card is used. */
    private val WIDTHS = intArrayOf(185, 342, 500, 780, 1280)
    private val TMDB = Regex("""^(https?://image\.tmdb\.org/t/p/)([^/]+)(/.+)$""")
    private val SIZE_WIDTH = Regex("""^w(\d+)""")

    /** The URL of the same TMDB image at least [px] wide (at most 1280), or null to keep [url] as it is. */
    fun tmdbForWidth(url: String, px: Int): String? {
        if (px <= 0) return null
        val match = TMDB.matchEntire(url) ?: return null
        val (prefix, size, path) = match.destructured
        val wanted = WIDTHS.firstOrNull { it >= px } ?: WIDTHS.last()
        val current = if (size == "original") Int.MAX_VALUE else SIZE_WIDTH.find(size)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        if (wanted == current) return null
        // Wider than 1280 px is only worth it when the provider already gave the original.
        if (current == Int.MAX_VALUE && px > WIDTHS.last()) return null
        return "${prefix}w$wanted$path"
    }
}

/** Coil interceptor that applies [ImageSize.tmdbForWidth] using the size the image is drawn at. */
class TmdbSizeInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = chain.request.data as? String ?: return chain.proceed(chain.request)
        val width = (chain.size.width as? Dimension.Pixels)?.px ?: return chain.proceed(chain.request)
        val smaller = ImageSize.tmdbForWidth(url, width) ?: return chain.proceed(chain.request)
        return chain.proceed(chain.request.newBuilder().data(smaller).build())
    }
}
