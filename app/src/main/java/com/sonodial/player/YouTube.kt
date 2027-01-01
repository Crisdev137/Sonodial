package com.sonodial.player

import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** YouTube Music through NewPipeExtractor, like the web version of the app did. */
object YouTube {
    const val SCHEME = "ytm"
    const val BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    private val ID = Regex("(?:v=|youtu\\.be/|/shorts/)([A-Za-z0-9_-]{11})")
    private val CLIENT = Regex("[?&]c=([A-Za-z_]+)")
    private val streams = ConcurrentHashMap<String, Pair<Long, String>>()
    private val ready by lazy { NewPipe.init(Web) }

    private fun best(l: List<Image>?) = l.orEmpty().maxByOrNull { maxOf(it.width, it.height) }?.url.orEmpty()

    suspend fun search(query: String): List<Station> = runInterruptible(Dispatchers.IO) {
        ready
        try {
            val yt = ServiceList.YouTube
            SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(query, listOf("music_songs"), "")).relatedItems.filterIsInstance<StreamInfoItem>().mapNotNull { s ->
                val id = ID.find(s.url)?.groupValues?.get(1) ?: return@mapNotNull null
                Station(
                    Station.YOUTUBE + id, s.name, s.uploaderName.orEmpty().removeSuffix(" - Topic").ifEmpty { "YouTube Music" }, "$SCHEME://$id", best(s.thumbnails),
                    seconds = s.duration.coerceAtLeast(0).toInt()
                )
            }.distinctBy { it.id }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e)
        }
    }

    /** The address of the sound, asked right before playing because it only lasts a few hours. */
    fun stream(id: String): String {
        streams[id]?.let { (at, url) -> if (System.currentTimeMillis() - at < 3_600_000) return url }
        ready
        val url = try {
            val audio = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$id").audioStreams
            audio.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }.maxByOrNull { it.averageBitrate }?.content
        } catch (e: Exception) {
            android.util.Log.w("Sonodial", "youtube", e)
            throw IOException(e)
        } ?: throw IOException("No stream")
        streams[id] = System.currentTimeMillis() to url
        return url
    }

    /** Each address only answers to the kind of app it was made for. */
    fun agent(url: String): String {
        val c = CLIENT.find(url)?.groupValues?.get(1)?.uppercase().orEmpty()
        return when {
            c.startsWith("ANDROID") -> "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"
            c.startsWith("IOS") -> "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            else -> BROWSER
        }
    }

    private object Web : Downloader() {
        override fun execute(request: Request): Response {
            val c = Net.open(request.url())
            try {
                c.connectTimeout = 15_000
                c.readTimeout = 20_000
                c.requestMethod = request.httpMethod()
                c.setRequestProperty("User-Agent", BROWSER)
                for ((k, values) in request.headers()) values.forEachIndexed { i, v -> if (i == 0) c.setRequestProperty(k, v) else c.addRequestProperty(k, v) }
                // Android unpacks gzip by itself, but only when the app does not ask for it.
                c.requestProperties.keys.find { it.equals("Accept-Encoding", true) }?.let { c.setRequestProperty(it, "identity") }
                request.dataToSend()?.let { d ->
                    c.doOutput = true
                    c.outputStream.use { it.write(d) }
                }
                val code = c.responseCode
                if (code == 429) throw ReCaptchaException("reCaptcha Challenge requested", request.url())
                val body = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                return Response(code, c.responseMessage, c.headerFields.filterKeys { it != null }, body, c.url.toString())
            } finally {
                c.disconnect()
            }
        }
    }
}
