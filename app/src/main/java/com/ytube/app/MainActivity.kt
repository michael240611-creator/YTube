package com.ytube.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.StreamInfo
import okhttp3.OkHttpClient
import okhttp3.Request as OkRequest
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0F0F0F)) {
                    YTubeScreen()
                }
            }
        }
    }
}

@Composable
fun YTubeScreen() {
    var url by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "YTube",
            color = Color(0xFFC29B00),
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Смотри YouTube без рекламы",
            color = Color(0xFF9E9E9E),
            fontSize = 16.sp,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Вставь ссылку на видео", color = Color(0xFF9E9E9E)) },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color(0xFFF5F5F5),
                unfocusedTextColor = Color(0xFFF5F5F5),
                focusedBorderColor = Color(0xFFC29B00),
                unfocusedBorderColor = Color(0xFF3A3A3A)
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (url.isNotBlank()) {
                    isLoading = true
                    error = ""
                    scope.launch {
                        try {
                            val streamInfo = extractVideo(url.trim())
                            withContext(Dispatchers.Main) {
                                title = streamInfo.first
                                videoUrl = streamInfo.second
                                isLoading = false
                            }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) {
                                error = "Не удалось загрузить: ${e.message}"
                                isLoading = false
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC29B00)),
            shape = RoundedCornerShape(12.dp),
            enabled = !isLoading
        ) {
            Text(
                if (isLoading) "Загрузка..." else "Смотреть",
                color = Color.Black,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }

        if (error.isNotEmpty()) {
            Text(error, color = Color(0xFFEF4444), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }

        if (isLoading) {
            CircularProgressIndicator(color = Color(0xFFC29B00), modifier = Modifier.padding(top = 16.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        videoUrl?.let { link ->
            if (title.isNotEmpty()) {
                Text(title, color = Color(0xFFF5F5F5), fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            }
            AndroidView(
                factory = { context ->
                    PlayerView(context).apply {
                        player = ExoPlayer.Builder(context).build().also { it ->
                            it.setMediaItem(MediaItem.fromUri(link))
                            it.prepare()
                            it.playWhenReady = true
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(220.dp)
            )
        }
    }
}

suspend fun extractVideo(url: String): Pair<String, String> {
    return withContext(Dispatchers.IO) {
        NewPipe.init(OkHttpDownloader())
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val title = info.name
        val streamUrl = info.videoStreams.first().content
        Pair(title, streamUrl)
    }
}

class OkHttpDownloader : Downloader() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    override fun execute(request: Request): Response {
        val headersBuilder = okhttp3.Headers.Builder()
        request.headers().forEach { (key, value) ->
            headersBuilder.add(key, value)
        }

        val okRequestBuilder = OkRequest.Builder()
            .url(request.url())
            .headers(headersBuilder.build())

        val method = request.httpMethod()
        val body = request.dataToSend()
        when {
            method == "GET" -> okRequestBuilder.get()
            method == "POST" -> okRequestBuilder.post((body ?: "").toRequestBody())
            else -> okRequestBuilder.method(method, body?.toRequestBody())
        }

        val okRequest = okRequestBuilder.build()
        val okResponse = client.newCall(okRequest).execute()
        val responseBody = okResponse.body?.string() ?: ""

        return Response(
            okResponse.code,
            okResponse.message,
            okResponse.headers.toMultimap(),
            responseBody,
            request.url()
        )
    }
}
