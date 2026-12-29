package com.tomipeter.proofmark

import android.Manifest
import android.os.Handler
import android.os.Looper
import java.util.Properties
import javax.activation.DataHandler
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.util.ByteArrayDataSource
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ProofMarkScreen()
                }
            }
        }
    }
}

data class Operator(
    val name: String,
    val colorHint: String,
    val email: String?,
    val phone: String?,
    val reportUrl: String?
)

// 신고 채널은 2026-12-29 확인 기준. 이메일이 없는 운영사는 전화/앱 신고만 제공한다.
private val OPERATORS = listOf(
    // 빔과 뉴론은 2025년 합병해 같은 회사다. 브랜드는 따로 유지되므로
    // 신고 메일은 빔 한국팀과 뉴론 본사에 함께 보낸다.
    Operator("빔·뉴론", "보라색", "support-kr@ridebeam.com,support@ridebeam.com,info@neuron.sg", "1877-5025",
        "https://beammobility.zendesk.com/hc/ko-kr/requests/new"),
    Operator("지쿠", "민트·연두색", "help@gbike.io", "1833-5748",
        "https://link.gbike.io/reportparking"),
    Operator("카카오T 바이크", "노란색", "help.service@kakaomobility.com", "1599-9400",
        "https://pf.kakao.com/_VGxikj"),
    Operator("스윙", "흰색", "hello@theswing.co.kr", "1688-4356",
        "https://callcloud.kr/GSYYp"),
    Operator("디어", "노란색", "hello@theswing.co.kr,cs@deering.co", "1577-2956",
        "https://callcloud.kr/ux8rU"),
    Operator("씽씽", "노란색", "help@xingxingmobility.com", "1670-3737",
        "https://pf.kakao.com/_BJpYj"),
    Operator("킥고잉", "로고 확인", "help@xingxingmobility.com", "1800-7492",
        "https://pf.kakao.com/_xgHyWC"),
    Operator("일레클", "파란색", "contact@nine2one.io", "1800-1192",
        "https://elecle.typeform.com/to/zTEgWPAT"),
    Operator("기타", "직접 확인", null, null, null)
)

// 김포시 공유킥보드·공유자전거 방치 신고 오픈채팅방 (시와 운영업체가 함께 들어와 있음)
private const val GIMPO_REPORT_ROOM_URL = "https://open.kakao.com/o/gKiEfeyg"

private fun hasPermission(context: android.content.Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun ProofMarkScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.CAMERA))
    }
    var hasLocationPermission by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION))
    }
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashOn by remember { mutableStateOf(false) }
    var gridOn by remember { mutableStateOf(false) }
    var selectedMode by remember { mutableStateOf("촬영") }
    var showMailSettings by remember { mutableStateOf(false) }
    var selectedOperator by remember { mutableStateOf(OPERATORS.first()) }
    var deviceNumber by remember { mutableStateOf("") }
    // 장소명은 기기에만 저장된다. 공개 저장소 코드에는 넣지 않는다.
    val prefs = remember { context.getSharedPreferences("proofmark", Context.MODE_PRIVATE) }
    var placeName by remember { mutableStateOf(prefs.getString("placeName", "") ?: "") }
    // 발송용 Gmail과 앱 비밀번호는 기기에만 저장된다.
    var senderEmail by remember { mutableStateOf(prefs.getString("senderEmail", "") ?: "") }
    var senderAppPassword by remember { mutableStateOf(prefs.getString("senderAppPassword", "") ?: "") }
    var history by remember {
        mutableStateOf(
            (prefs.getString("history", "") ?: "").lines().filter { it.isNotBlank() }
        )
    }
    var capturedPhotos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    // 업체별 기기 코드. 섞여 있으면 카톡은 빔1대, 지쿠1대처럼 나누고 메일은 따로 보낸다.
    var groupCodes by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    // QR을 찍기 힘들 때 업체 칩을 탭해 대수를 직접 센다.
    var manualCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var stampScale by remember { mutableStateOf(1f) }
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var location by remember { mutableStateOf<Location?>(null) }
    var address by remember { mutableStateOf("위치 확인 중") }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    var pendingCallPhone by remember { mutableStateOf<String?>(null) }
    val callPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val phone = pendingCallPhone
        pendingCallPhone = null
        if (phone != null) {
            val action = if (granted) Intent.ACTION_CALL else Intent.ACTION_DIAL
            runCatching {
                context.startActivity(Intent(action, Uri.parse("tel:$phone")))
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasCameraPermission = hasPermission(context, Manifest.permission.CAMERA)
        hasLocationPermission =
            hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
                hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission || !hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000)
        }
    }

    LaunchedEffect(flashOn) {
        imageCapture.flashMode =
            if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }

    // 위치: GPS/네트워크 중 먼저 오는 값을 쓰고, 주소 변환 실패 시 좌표를 표시한다.
    DisposableEffect(hasLocationPermission) {
        if (!hasLocationPermission) return@DisposableEffect onDispose { }
        val manager = context.getSystemService(LocationManager::class.java)
        val listener = LocationListener { loc -> location = loc }
        @SuppressLint("MissingPermission")
        fun start() {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter { manager.isProviderEnabled(it) }
                .forEach { provider ->
                    manager.getLastKnownLocation(provider)?.let { location = it }
                    manager.requestLocationUpdates(provider, 5_000L, 5f, listener)
                }
        }
        start()
        onDispose { manager.removeUpdates(listener) }
    }

    LaunchedEffect(location) {
        val loc = location ?: return@LaunchedEffect
        address = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale.KOREAN)
                    .getFromLocation(loc.latitude, loc.longitude, 1)
                    ?.firstOrNull()
                    ?.getAddressLine(0)
            }.getOrNull() ?: "%.5f, %.5f".format(loc.latitude, loc.longitude)
        }
    }

    // 카메라 바인딩: 렌즈 전환 시 다시 묶는다.
    LaunchedEffect(previewView, lensFacing, hasCameraPermission) {
        val view = previewView ?: return@LaunchedEffect
        if (!hasCameraPermission) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = view.surfaceProvider
            }
            val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(
                    lifecycleOwner, selector, preview, imageCapture
                )
            }.onFailure {
                Toast.makeText(context, "카메라를 열 수 없습니다", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun setZoom(ratio: Float) {
        val cam = camera ?: return
        val state = cam.cameraInfo.zoomState.value ?: return
        cam.cameraControl.setZoomRatio(
            ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        )
    }

    fun deviceCount(): Int =
        deviceNumber.split(",", " ", "/").map { it.trim() }.count { it.isNotEmpty() }
            .coerceAtLeast(1)

    // 촬영 원본 위에 시간·날짜·주소를 합성한 신고용 사본을 Pictures/ProofMark에 저장한다.
    fun createStampedCopy(source: Uri): Uri? {
        return runCatching {
            val rawBitmap = context.contentResolver.openInputStream(source)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return null
            val rotation = runCatching {
                context.contentResolver.openInputStream(source)?.use { input ->
                    when (android.media.ExifInterface(input).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL
                    )) {
                        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            }.getOrDefault(0f)
            val bitmap = if (rotation != 0f) {
                val matrix = android.graphics.Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
            } else rawBitmap
            val mutable = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = AndroidCanvas(mutable)
            val w = mutable.width.toFloat()
            val h = mutable.height.toFloat()
            val barHeight = h * 0.14f
            val bg = Paint().apply { color = AndroidColor.argb(165, 0, 0, 0) }
            canvas.drawRect(RectF(0f, h - barHeight, w, h), bg)
            val accent = Paint().apply { color = AndroidColor.rgb(245, 166, 35) }
            canvas.drawRect(RectF(0f, h - barHeight, w * 0.012f, h), accent)
            val now = Date()
            val timePaint = Paint().apply {
                color = AndroidColor.WHITE
                typeface = Typeface.DEFAULT_BOLD
                textSize = barHeight * 0.34f
                isAntiAlias = true
            }
            val smallPaint = Paint().apply {
                color = AndroidColor.WHITE
                textSize = barHeight * 0.24f
                isAntiAlias = true
            }
            val pad = w * 0.04f
            val timeText = SimpleDateFormat("HH:mm", Locale.KOREAN).format(now)
            canvas.drawText(timeText, pad, h - barHeight * 0.42f, timePaint)
            val dateText = SimpleDateFormat("dd/MM/yyyy EEEE", Locale.KOREAN).format(now)
            canvas.drawText(dateText, pad, h - barHeight * 0.16f, smallPaint)
            val addrPaint = Paint(smallPaint).apply {
                textSize = barHeight * 0.26f
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(address, pad, h - barHeight * 0.82f, addrPaint)
            val name = "ProofMark_stamp_" +
                SimpleDateFormat("yyyyMMdd_HHmmss", Locale.KOREAN).format(now) + ".jpg"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/ProofMark")
            }
            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
            ) ?: return null
            context.contentResolver.openOutputStream(uri)?.use { out ->
                mutable.compress(Bitmap.CompressFormat.JPEG, 92, out)
            } ?: return null
            uri
        }.getOrNull()
    }

    fun detectOperatorByColor(uri: Uri): String? {
        return runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            val bitmap = BitmapFactory.decodeStream(input) ?: return null
            val small = Bitmap.createScaledBitmap(bitmap, 120, 120, true)
            var purple = 0; var mint = 0; var yellow = 0; var blue = 0; var total = 0
            val hsv = FloatArray(3)
            for (x in 0 until 120 step 2) {
                for (y in 0 until 100 step 2) {
                    AndroidColor.colorToHSV(small.getPixel(x, y), hsv)
                    total++
                    if (hsv[1] < 0.35f || hsv[2] < 0.15f) continue
                    when {
                        hsv[0] in 250f..320f -> purple++
                        hsv[0] in 90f..175f -> mint++
                        hsv[0] in 35f..70f -> yellow++
                        hsv[0] in 190f..250f -> blue++
                    }
                }
            }
            val best = listOf(
                "빔·뉴론" to purple, "지쿠" to mint,
                "카카오T 바이크" to yellow, "일레클" to blue
            ).maxByOrNull { it.second }
            if (best != null && best.second > total * 0.03) best.first else null
        }.getOrNull()
    }

    // 사진에서 업체 색상 덩어리를 세어 대수를 기본값으로 채운다.
    // 같은 색 덩어리가 떨어져 있으면 각각 한 대로 센다.
    fun countOperatorsInPhoto(uri: Uri): Map<String, Int> {
        return runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return emptyMap()
            val original = BitmapFactory.decodeStream(input)
            input.close()
            if (original == null) return emptyMap()
            val w = 160
            val h = 160
            val bmp = Bitmap.createScaledBitmap(original, w, h, true)
            val scanH = 130
            val masks = mapOf(
                "빔·뉴론" to BooleanArray(w * scanH),
                "지쿠" to BooleanArray(w * scanH),
                "카카오T 바이크" to BooleanArray(w * scanH),
                "일레클" to BooleanArray(w * scanH)
            )
            val hsv = FloatArray(3)
            for (y in 0 until scanH) {
                for (x in 0 until w) {
                    android.graphics.Color.colorToHSV(bmp.getPixel(x, y), hsv)
                    if (hsv[1] < 0.35f || hsv[2] < 0.15f) continue
                    val name = when {
                        hsv[0] in 250f..320f -> "빔·뉴론"
                        hsv[0] in 90f..175f -> "지쿠"
                        hsv[0] in 35f..70f -> "카카오T 바이크"
                        hsv[0] in 190f..250f -> "일레클"
                        else -> null
                    }
                    if (name != null) masks[name]!![y * w + x] = true
                }
            }
            val result = mutableMapOf<String, Int>()
            masks.forEach { (name, mask) ->
                val seen = BooleanArray(w * scanH)
                var blobs = 0
                for (i in mask.indices) {
                    if (!mask[i] || seen[i]) continue
                    var size = 0
                    val stack = ArrayDeque<Int>()
                    stack.addLast(i)
                    seen[i] = true
                    while (stack.isNotEmpty()) {
                        val cur = stack.removeLast()
                        size++
                        val cx = cur % w
                        val cy = cur / w
                        val neighbors = listOf(
                            if (cx > 0) cur - 1 else -1,
                            if (cx < w - 1) cur + 1 else -1,
                            if (cy > 0) cur - w else -1,
                            if (cy < scanH - 1) cur + w else -1
                        )
                        neighbors.forEach { n ->
                            if (n >= 0 && mask[n] && !seen[n]) {
                                seen[n] = true
                                stack.addLast(n)
                            }
                        }
                    }
                    if (size >= 40) blobs++
                }
                if (blobs > 0) result[name] = blobs
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun capture() {
        val name = "ProofMark_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.KOREAN).format(Date()) + ".jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/ProofMark")
        }
        val options = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()
        imageCapture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val saved = output.savedUri
                    if (saved == null) {
                        Toast.makeText(context, "저장 위치를 확인하지 못했습니다", Toast.LENGTH_SHORT).show()
                        return
                    }
                    // 스탬프본만 남긴다. 원본은 합성 후 지운다.
                    Thread {
                        val stamped = createStampedCopy(saved)
                        val colorOperator = detectOperatorByColor(stamped ?: saved)
                        val photoCounts = countOperatorsInPhoto(stamped ?: saved)
                        if (stamped != null) {
                            runCatching { context.contentResolver.delete(saved, null, null) }
                        }
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            capturedPhotos = capturedPhotos + (stamped ?: saved)
                            if (colorOperator != null) {
                                OPERATORS.firstOrNull { it.name == colorOperator }
                                    ?.let { selectedOperator = it }
                            }
                            if (photoCounts.isNotEmpty()) {
                                // 사진에서 센 대수를 기본값으로 채운다. 틀리면 버튼으로 고친다.
                                manualCounts = manualCounts.toMutableMap().apply {
                                    photoCounts.forEach { (name, count) ->
                                        this[name] = maxOf(this[name] ?: 0, count)
                                    }
                                }
                                val summary = photoCounts.entries.joinToString(", ") {
                                    "${it.key.substringBefore("·")} ${it.value}대"
                                }
                                Toast.makeText(
                                    context,
                                    "사진에서 센 대수: $summary",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            // 사진 속 기기 코드(QR·바코드)를 읽어 기기번호와 대수를 채운다.
                            // 한 대 이상이면 코드가 여러 개 찍히므로 코드 개수 = 대수.
                            runCatching {
                                val image = InputImage.fromFilePath(context, stamped ?: saved)
                                BarcodeScanning.getClient().process(image)
                                    .addOnSuccessListener { barcodes ->
                                        val codes = barcodes
                                            .mapNotNull { it.rawValue }
                                            .map { it.trim() }
                                            .filter { it.isNotEmpty() }
                                            .distinct()
                                        if (codes.isNotEmpty()) {
                                            // 코드 내용(운영사 링크 등)으로 업체를 구분한다.
                                            val joined = codes.joinToString(" ").lowercase()
                                            val detected = when {
                                                "beam" in joined || "neuron" in joined -> "빔·뉴론"
                                                "gbike" in joined || "gcoo" in joined -> "지쿠"
                                                "kakao" in joined -> "카카오T 바이크"
                                                "swing" in joined -> "스윙"
                                                "deer" in joined -> "디어"
                                                "kickgoing" in joined -> "킥고잉"
                                                "xingxing" in joined -> "씽씽"
                                                "elecle" in joined || "nine2one" in joined -> "일레클"
                                                else -> null
                                            }
                                            if (detected != null) {
                                                OPERATORS.firstOrNull { it.name == detected }
                                                    ?.let { selectedOperator = it }
                                            }
                                            val existing = deviceNumber
                                                .split(",", " ", "/")
                                                .map { it.trim() }
                                                .filter { it.isNotEmpty() }
                                            deviceNumber =
                                                (existing + codes).distinct()
                                                    .joinToString(", ")
                                            val groupOperator = detected ?: colorOperator
                                                ?: selectedOperator.name
                                            groupCodes = groupCodes.toMutableMap().apply {
                                                this[groupOperator] =
                                                    ((this[groupOperator] ?: emptyList()) + codes)
                                                        .distinct()
                                            }
                                            Toast.makeText(
                                                context,
                                                "기기 코드 ${codes.size}개 인식 · 총 ${deviceCount()}대",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                            }
                            // QR로 구분이 안 될 때를 대비해 사진 속 로고 글자로도 업체를 찾는다.
                            runCatching {
                                val image = InputImage.fromFilePath(context, stamped ?: saved)
                                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                                    .process(image)
                                    .addOnSuccessListener { result ->
                                        val text = result.text.uppercase()
                                        val detected = when {
                                            "BEAM" in text || "NEURON" in text -> "빔·뉴론"
                                            "GCOO" in text || "GBIKE" in text -> "지쿠"
                                            "KAKAO" in text -> "카카오T 바이크"
                                            "SWING" in text -> "스윙"
                                            "DEER" in text -> "디어"
                                            "KICKGOING" in text -> "킥고잉"
                                            "XINGXING" in text -> "씽씽"
                                            "ELECL" in text -> "일레클"
                                            else -> null
                                        }
                                        if (detected != null) {
                                            OPERATORS.firstOrNull { it.name == detected }
                                                ?.let { selectedOperator = it }
                                        }
                                    }
                            }
                            Toast.makeText(
                                context,
                                "저장 완료 · 신고 사진 ${capturedPhotos.size}장",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }.start()
                }

                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(
                        context, "촬영 실패: ${exception.message}", Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    fun repeatCount(): Int = history.count {
        val parts = it.split("|")
        parts.size >= 3 && parts[1] == address && parts[2] == selectedOperator.name
    }

    fun recordHistory(channel: String) {
        val whenText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREAN).format(Date())
        val coords = location?.let { "${it.latitude},${it.longitude}" } ?: ""
        val entry = "$whenText|$address|${selectedOperator.name}|${deviceNumber.ifBlank { "미확인" }}|$channel|$coords"
        history = (listOf(entry) + history).take(200)
        prefs.edit().putString("history", history.joinToString("\n")).apply()
    }

    fun reportSubject(): String {
        val device = deviceNumber.ifBlank { "기기번호 미확인" }
        return "[불법주차 신고] $address ${selectedOperator.name} $device 무단 방치"
    }

    fun reportBody(): String {
        val device = deviceNumber.ifBlank { "미확인" }
        val whenText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREAN).format(Date())
        return """
            안녕하세요.

            아래 위치 보행로에 ${selectedOperator.name} 기기가 무단 방치되어 있어 신고합니다.
            ${if (repeatCount() > 0) "이 장소는 이전에도 ${repeatCount()}회 신고한 반복 발생 지점입니다. 이번이 ${repeatCount() + 1}번째 신고입니다." else ""}

            - 위치: $address
            - 기기번호: $device
            - 촬영 시각: $whenText
            - 첨부: 시간·위치가 표시된 현장 사진 ${capturedPhotos.size}장

            다음 조치를 요청합니다.
            1. 해당 기기의 즉시 수거와 수거 완료 시각 회신
            2. 해당 보행로 일대 반납 금지 구역(지오펜싱) 설정 등 재발 방지 대책
            3. 형식적인 자동 회신이 아닌, 실제 처리 결과와 방지 계획 회신

            감사합니다.
        """.trimIndent()
    }

    fun copyReportText() {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(
            ClipData.newPlainText("ProofMark 신고 문구", reportSubject() + "\n\n" + reportBody())
        )
        Toast.makeText(context, "신고 문구를 복사했습니다. 붙여넣기 하세요", Toast.LENGTH_SHORT).show()
    }

    fun sendReportEmail() {
        val email = selectedOperator.email
        if (email == null) {
            Toast.makeText(
                context, "${selectedOperator.name}은(는) 이메일 신고 채널이 없습니다. 전화/웹 신고를 이용해 주세요",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (capturedPhotos.isEmpty()) {
            Toast.makeText(context, "먼저 사진을 촬영해 주세요", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_EMAIL, email.split(",").map { it.trim() }.toTypedArray())
            putExtra(Intent.EXTRA_SUBJECT, reportSubject())
            putExtra(Intent.EXTRA_TEXT, reportBody())
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(capturedPhotos))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "신고 이메일 보내기"))
        }.onFailure {
            Toast.makeText(context, "이메일 앱을 열 수 없습니다", Toast.LENGTH_SHORT).show()
        }
    }


    // 김포시 신고방 형식: 사진 첨부 + "주소 업체명(대수)" 예) ○○동 ○○아파트, 빔2
    // 대수는 입력한 기기번호 개수와 같다. 하나면 1대, 두 개면 2대.
    fun effectiveGroups(): Map<String, Int> {
        val manual = manualCounts.filterValues { it > 0 }
        if (manual.isNotEmpty()) return manual
        return groupCodes.mapValues { it.value.size }
    }

    fun gimpoReportText(): String {
        // 장소는 입력이 아니라 현재 위치(GPS 주소)에서 자동으로 가져온다.
        val place = address
            .removePrefix("대한민국 ")
            .removePrefix("경기도 ")
            .ifBlank { placeName }
        val groups = effectiveGroups()
        if (groups.size > 1) {
            val parts = groups.entries.joinToString(", ") { (name, count) ->
                val short = name.substringBefore("·").replace("카카오T 바이크", "카카오")
                "$short${count}대"
            }
            return "위치 : $place\n업체 : $parts"
        }
        if (groups.size == 1) {
            val (name, count) = groups.entries.first()
            val short = name.substringBefore("·").replace("카카오T 바이크", "카카오")
            return "위치 : $place\n업체 : $short${count}대"
        }
        val shortName = selectedOperator.name.substringBefore("·")
            .replace("카카오T 바이크", "카카오")
        return "위치 : $place\n업체 : $shortName${deviceCount()}대"
    }

    fun openGimpoReportRoom(record: Boolean = true) {
        if (record) recordHistory("김포시 신고방")
        // 오픈채팅방이라 공유로는 못 보낸다. 문구를 복사하고 방을 바로 연다.
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(
            ClipData.newPlainText("김포시 신고방 문구", gimpoReportText())
        )
        Toast.makeText(
            context,
            "문구 복사됨 · 방에서 사진 첨부 후 붙여넣어 주세요: ${gimpoReportText()}",
            Toast.LENGTH_LONG
        ).show()
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GIMPO_REPORT_ROOM_URL)))
        }.onFailure {
            Toast.makeText(context, "김포시 신고방을 열 수 없습니다", Toast.LENGTH_SHORT).show()
        }
    }

    fun sendReportEmailDirect(record: Boolean = true) {
        if (effectiveGroups().size > 1) {
            val original = selectedOperator
            effectiveGroups().keys.forEach { name ->
                OPERATORS.firstOrNull { it.name == name }?.let { op ->
                    selectedOperator = op
                    sendReportEmailDirect(record = false)
                }
            }
            selectedOperator = original
            if (record) recordHistory("이메일 업체별")
            return
        }
        val email = selectedOperator.email
        if (email == null) {
            Toast.makeText(context, "${selectedOperator.name}은(는) 이메일 신고 채널이 없습니다", Toast.LENGTH_LONG).show()
            return
        }
        if (capturedPhotos.isEmpty()) {
            Toast.makeText(context, "먼저 사진을 촬영해 주세요", Toast.LENGTH_SHORT).show()
            return
        }
        if (senderEmail.isBlank() || senderAppPassword.isBlank()) {
            Toast.makeText(context, "아래에 발송용 Gmail과 앱 비밀번호를 한 번 입력해 주세요", Toast.LENGTH_LONG).show()
            return
        }
        val subject = reportSubject()
        val body = reportBody()
        val photos = capturedPhotos
        val from = senderEmail.trim()
        val password = senderAppPassword.replace(" ", "")
        if (record) recordHistory("이메일")
        Toast.makeText(context, "신고 메일 발송 중...", Toast.LENGTH_SHORT).show()
        Thread {
            val result = runCatching {
                val props = Properties().apply {
                    put("mail.smtp.auth", "true")
                    put("mail.smtp.starttls.enable", "true")
                    put("mail.smtp.host", "smtp.gmail.com")
                    put("mail.smtp.port", "587")
                }
                val session = Session.getInstance(props, object : Authenticator() {
                    override fun getPasswordAuthentication() =
                        PasswordAuthentication(from, password)
                })
                val message = MimeMessage(session).apply {
                    setFrom(InternetAddress(from))
                    email.split(",").map { it.trim() }.forEach {
                        addRecipient(Message.RecipientType.TO, InternetAddress(it))
                    }
                    setSubject(subject, "UTF-8")
                    val multipart: Multipart = MimeMultipart()
                    multipart.addBodyPart(MimeBodyPart().apply {
                        setText(body, "UTF-8")
                    })
                    photos.forEachIndexed { index, uri ->
                        val bytes = context.contentResolver.openInputStream(uri)?.readBytes()
                        if (bytes != null) {
                            multipart.addBodyPart(MimeBodyPart().apply {
                                dataHandler = DataHandler(
                                    ByteArrayDataSource(bytes, "image/jpeg")
                                )
                                fileName = "proofmark_${index + 1}.jpg"
                            })
                        }
                    }
                    setContent(multipart)
                }
                Transport.send(message)
            }
            Handler(Looper.getMainLooper()).post {
                if (result.isSuccess) {
                    Toast.makeText(context, "신고 메일 발송 완료", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(
                        context,
                        "발송 실패: ${result.exceptionOrNull()?.message ?: "확인 필요"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    // 같은 동네에서 반복되면 민원(안전신문고)으로 올린다.
    fun nearbyRepeatCount(): Int {
        val prefix = address.split(" ").take(3).joinToString(" ")
        if (prefix.isBlank()) return 0
        return history.count {
            val parts = it.split("|")
            parts.size >= 2 && parts[1].startsWith(prefix)
        }
    }

    fun openCivilComplaint() {
        val count = nearbyRepeatCount()
        val groups = effectiveGroups()
        val groupText = if (groups.isNotEmpty()) {
            groups.entries.joinToString(", ") { (name, n) ->
                "${name.substringBefore("·")}${n}대"
            }
        } else {
            "${selectedOperator.name} ${deviceCount()}대"
        }
        val text = """
            [반복 불법주차 민원]
            위치: $address
            업체·대수: $groupText
            기기번호: ${deviceNumber.ifBlank { "미확인" }}
            이 일대는 이전에도 ${count}회 신고한 반복 발생 지점입니다. 이번이 ${count + 1}번째입니다.
            보행로 무단 방치가 반복되고 있어 즉시 수거, 반납 금지 구역(지오펜싱) 지정,
            업체 지도·감독과 재발 방지 대책 마련을 요청합니다.
            형식적 답변이 아닌 실제 처리 결과와 방지 계획을 회신해 주세요.
        """.trimIndent()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("반복신고 민원", text))
        recordHistory("민원 안전신문고")
        Toast.makeText(
            context,
            "민원 문구 복사됨 · 안전신문고에서 사진 첨부 후 붙여넣어 주세요",
            Toast.LENGTH_LONG
        ).show()
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.safetyreport.go.kr"))
            )
        }
    }

    fun exportHistory() {
        if (history.isEmpty()) {
            Toast.makeText(context, "내보낼 이력이 없습니다", Toast.LENGTH_SHORT).show()
            return
        }
        val text = history.joinToString("\n")
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("ProofMark 이력 백업", text))
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "ProofMark 신고 이력 백업")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "이력 백업 보내기"))
        }
        Toast.makeText(context, "이력 ${history.size}건 복사·공유 준비됨", Toast.LENGTH_LONG).show()
    }

    fun importHistory() {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        val entries = text.lines().map { it.trim() }.filter { it.split("|").size >= 5 }
        if (entries.isEmpty()) {
            Toast.makeText(
                context,
                "복사한 이력이 없습니다. 백업 문구를 먼저 복사해 주세요",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        history = (entries + history).distinct().take(200)
        prefs.edit().putString("history", history.joinToString("\n")).apply()
        Toast.makeText(context, "이력 ${entries.size}건 가져왔습니다", Toast.LENGTH_LONG).show()
    }

    fun openHistoryMap(entry: String? = null) {
        val target = if (entry != null) {
            val parts = entry.split("|")
            val coords = parts.getOrNull(5).orEmpty()
            if (coords.isNotBlank()) coords else parts.getOrNull(1).orEmpty()
        } else {
            location?.let { "${it.latitude},${it.longitude}" } ?: address
        }
        if (target.isBlank()) return
        val url = "https://www.google.com/maps/search/?api=1&query=" +
            java.net.URLEncoder.encode(target, "UTF-8")
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "지도를 열 수 없습니다", Toast.LENGTH_SHORT).show()
        }
    }

    fun oneTouchReport() {
        if (capturedPhotos.isEmpty()) {
            Toast.makeText(context, "먼저 사진을 촬영해 주세요", Toast.LENGTH_SHORT).show()
            return
        }
        sendReportEmailDirect(record = false)
        recordHistory("원터치")
        openGimpoReportRoom(record = false)
    }

    fun callOperator() {
        val phone = selectedOperator.phone
        if (phone == null) {
            Toast.makeText(
                context, "${selectedOperator.name}은(는) 전화 신고 번호가 없습니다",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (hasPermission(context, Manifest.permission.CALL_PHONE)) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone")))
            }.onFailure {
                Toast.makeText(context, "전화를 걸 수 없습니다", Toast.LENGTH_SHORT).show()
            }
        } else {
            pendingCallPhone = phone
            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
        }
    }

    fun openReportPage() {
        val url = selectedOperator.reportUrl
        if (url == null) {
            Toast.makeText(
                context, "${selectedOperator.name}은(는) 웹 신고 페이지가 없습니다",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        copyReportText()
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "신고 페이지를 열 수 없습니다", Toast.LENGTH_SHORT).show()
        }
    }

    // 피클 앱에 전화 신고를 맡긴다. 요청 문구를 복사하고 피클 앱을 연다.
    fun openPickleCall() {
        recordHistory("피클 전화")
        val phone = selectedOperator.phone
        if (phone == null) {
            Toast.makeText(
                context, "${selectedOperator.name}은(는) 전화 신고 번호가 없습니다",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val request = "${selectedOperator.name} 고객센터 $phone 로 전화해서 신고해줘. " +
            "위치는 $address, 기기번호는 ${deviceNumber.ifBlank { "미확인" }}, " +
            "${deviceCount()}대가 보행로에 무단 방치돼 있어. " +
            "즉시 수거와 수거 완료 시각 회신, 반납 금지 구역(지오펜싱) 등 재발 방지 대책을 요구해줘."
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("피클 전화 신고 요청", request))
        // 공유 인텐트로 요청 문구를 피클에 바로 넘긴다. 붙여넣기가 필요 없다.
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, request)
            setPackage("com.pickle.client")
        }
        val shared = runCatching { context.startActivity(share) }.isSuccess
        if (!shared) {
            val launch = context.packageManager.getLaunchIntentForPackage("com.pickle.client")
            if (launch != null) {
                Toast.makeText(
                    context, "요청 문구 복사됨 · 피클에 붙여넣어 주세요", Toast.LENGTH_LONG
                ).show()
                runCatching { context.startActivity(launch) }
            } else {
                Toast.makeText(
                    context, "피클 앱이 없습니다 · 요청 문구는 복사됐습니다", Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val now = Date(nowMillis)
    val timeText = SimpleDateFormat("HH:mm", Locale.KOREAN).format(now)
    val dateText = SimpleDateFormat("dd/MM/yyyy", Locale.KOREAN).format(now)
    val weekdayText = SimpleDateFormat("EEEE", Locale.KOREAN).format(now)

    Column(modifier = Modifier.fillMaxSize().background(Color.White)) {
        // 상단 바
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("메뉴", fontSize = 15.sp)
            TextButton(onClick = { flashOn = !flashOn }) {
                Text(if (flashOn) "플래시 켬" else "플래시 끔")
            }
            Box(
                modifier = Modifier
                    .border(1.dp, Color.DarkGray, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text("사진 검증", fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = {
                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                    CameraSelector.LENS_FACING_FRONT
                } else {
                    CameraSelector.LENS_FACING_BACK
                }
            }) {
                Text("전환")
            }
        }

        // 카메라 프리뷰 + 스탬프 (촬영 화면에서만)
        if (selectedMode == "촬영") Box(
            modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black)
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).also { previewView = it }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("카메라 권한이 필요합니다", color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.CAMERA,
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }) {
                        Text("권한 허용")
                    }
                }
            }

            if (gridOn) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val thirdX = size.width / 3f
                    val thirdY = size.height / 3f
                    listOf(thirdX, thirdX * 2).forEach { x ->
                        drawLine(Color.White.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, size.height))
                    }
                    listOf(thirdY, thirdY * 2).forEach { y ->
                        drawLine(Color.White.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y))
                    }
                }
            }

            // 줌 단계
            Column(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                listOf(2f to "2", 1f to "1.0x", 0.6f to ".6").forEach { (ratio, label) ->
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                            .clickable { setZoom(ratio) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = Color.White, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            TextButton(
                onClick = { gridOn = !gridOn },
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
            ) {
                Text(if (gridOn) "격자 끔" else "격자", color = Color.White)
            }

            // 시간·주소 스탬프
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        timeText,
                        color = Color.White,
                        fontSize = (44 * stampScale).sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(12.dp))
                    Box(
                        Modifier.width(3.dp).height((44 * stampScale).dp)
                            .background(Color(0xFFF5A623))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(dateText, color = Color.White, fontSize = (16 * stampScale).sp)
                        Text(weekdayText, color = Color.White, fontSize = (16 * stampScale).sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(address, color = Color.White, fontSize = (16 * stampScale).sp)
            }
        }

        if (selectedMode == "지도") {
            // 앱 안 지도: 신고 이력 좌표를 점으로 표시한다. 네이버 지도로는 가지 않는다.
            val points = history.mapNotNull { entry ->
                val parts = entry.split("|")
                val coords = parts.getOrNull(5).orEmpty().split(",")
                if (coords.size == 2) {
                    val lat = coords[0].toDoubleOrNull()
                    val lng = coords[1].toDoubleOrNull()
                    if (lat != null && lng != null) {
                        Triple(lat, lng, "${parts.getOrNull(2).orEmpty()} ${parts.getOrNull(0).orEmpty()}")
                    } else null
                } else null
            }
            val centerLat = points.firstOrNull()?.first ?: location?.latitude ?: 37.615
            val centerLng = points.firstOrNull()?.second ?: location?.longitude ?: 126.715
            val markersJs = points.joinToString("\n") { (lat, lng, label) ->
                "L.marker([$lat,$lng]).addTo(map).bindPopup('${label.replace("'", "")}');"
            }
            val mapHtml = """
                <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
                <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
                <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
                <style>html,body,#map{height:100%;margin:0}</style></head>
                <body><div id="map"></div><script>
                var map=L.map('map').setView([$centerLat,$centerLng],15);
                L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{attribution:'© OpenStreetMap'}).addTo(map);
                $markersJs
                </script></body></html>
            """.trimIndent()
            AndroidView(
                factory = { ctx ->
                    android.webkit.WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        loadDataWithBaseURL("https://unpkg.com", mapHtml, "text/html", "UTF-8", null)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(420.dp).padding(12.dp)
            )
            Text(
                "신고 장소 ${points.size}곳 표시 중 · 점을 누르면 업체와 날짜가 보입니다",
                modifier = Modifier.padding(horizontal = 16.dp),
                fontSize = 13.sp,
                color = Color.Gray
            )
        }

        if (selectedMode == "신고" || selectedMode == "이력") Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
        ) {
        if (selectedMode == "신고") {
            if (capturedPhotos.isNotEmpty()) {
                val thumbBitmap = remember(capturedPhotos.last()) {
                    runCatching {
                        context.contentResolver.openInputStream(capturedPhotos.last())?.use {
                            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                            BitmapFactory.decodeStream(it, null, opts)
                        }
                    }.getOrNull()
                }
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap.asImageBitmap(),
                        contentDescription = "신고 사진",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(140.dp).padding(horizontal = 16.dp)
                    )
                }
                Text(
                    "신고 사진 ${capturedPhotos.size}장",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    "촬영한 사진이 없습니다. 촬영 탭에서 먼저 찍어 주세요.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = Color.Gray
                )
            }
        // 운영사 파악: 색상 힌트로 고르고, 자동 인식(로고/OCR)은 2차에서 붙인다.
        Row(
            modifier = Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OPERATORS.forEach { operator ->
                val selected = operator == selectedOperator
                Box(
                    modifier = Modifier
                        .background(
                            if (selected) Color.Black else Color(0xFFEEEEEE),
                            RoundedCornerShape(50)
                        )
                        .clickable { selectedOperator = operator }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        "${operator.name} · ${operator.colorHint}",
                        color = if (selected) Color.White else Color.Black,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        Text(
            "업체별 대수 (사진 자동 · 버튼으로 수정)",
            modifier = Modifier.padding(horizontal = 16.dp),
            fontSize = 12.sp,
            color = Color.Gray
        )
        Row(
            modifier = Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OPERATORS.filter { it.name != "기타" }.forEach { operator ->
                val count = manualCounts[operator.name] ?: 0
                Box(
                    modifier = Modifier
                        .background(
                            if (count > 0) Color(0xFFFF6B00) else Color(0xFFEEEEEE),
                            RoundedCornerShape(50)
                        )
                        .clickable {
                            manualCounts = manualCounts.toMutableMap().apply {
                                this[operator.name] = count + 1
                            }
                            selectedOperator = operator
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        "${operator.name.substringBefore("·")} ${count}대 +",
                        color = if (count > 0) Color.White else Color.Black,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (manualCounts.values.any { it > 0 }) {
                TextButton(onClick = { manualCounts = emptyMap() }) { Text("대수 초기화") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = deviceNumber,
                onValueChange = { deviceNumber = it.uppercase() },
                label = { Text("기기번호 (쉼표로 여러 대)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = placeName,
                onValueChange = {
                    placeName = it
                    prefs.edit().putString("placeName", it).apply()
                },
                label = { Text("장소명 (비우면 GPS 자동)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Text("기기 ${deviceCount()}대", fontWeight = FontWeight.Bold)
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { sendReportEmailDirect() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE), contentColor = Color.Black)) {
                Text("이메일 바로 보내기")
            }
            Button(onClick = { callOperator() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE), contentColor = Color.Black)) {
                Text("전화 신고")
            }
            Button(onClick = { openReportPage() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE), contentColor = Color.Black)) {
                Text("웹·카톡 신고")
            }
        }
        TextButton(
            onClick = { showMailSettings = !showMailSettings },
            modifier = Modifier.padding(horizontal = 16.dp)
        ) { Text(if (showMailSettings) "메일 설정 닫기" else "메일 설정 (처음 한 번)") }
        if (showMailSettings) Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = senderEmail,
                onValueChange = {
                    senderEmail = it
                    prefs.edit().putString("senderEmail", it).apply()
                },
                label = { Text("발송용 Gmail (기기에만 저장)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = senderAppPassword,
                onValueChange = {
                    senderAppPassword = it
                    prefs.edit().putString("senderAppPassword", it).apply()
                },
                label = { Text("Gmail 앱 비밀번호") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Button(
            onClick = { oneTouchReport() },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF6B00))
        ) {
            Text("원터치 전체 신고")
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { openGimpoReportRoom() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE), contentColor = Color.Black)
            ) { Text("김포시 신고방") }
            Button(
                onClick = { openCivilComplaint() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE), contentColor = Color.Black)
            ) { Text("반복신고 민원") }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { openPickleCall() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE), contentColor = Color.Black)
            ) { Text("피클 전화 맡기기") }
            Button(
                onClick = { copyReportText() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE), contentColor = Color.Black)
            ) { Text("문구 복사") }
        }
        }
        if (selectedMode == "이력") {
            Text(
                "신고 이력 ${history.size}건",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            if (history.isEmpty()) {
                Text(
                    "아직 신고 이력이 없습니다. 신고 버튼을 누르면 여기에 기록됩니다.",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = Color.Gray
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { exportHistory() },
                    enabled = history.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE), contentColor = Color.Black)
                ) { Text("이력 백업 내보내기") }
                Button(
                    onClick = { importHistory() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE), contentColor = Color.Black)
                ) { Text("복사한 이력 가져오기") }
            }
        if (history.isNotEmpty()) {
            Text(
                "신고 이력 ${history.size}건 · 이 장소 ${selectedOperator.name} ${repeatCount()}회",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = { openHistoryMap() }) { Text("신고 장소 지도") }
            }
            history.take(20).forEach { entry ->
                val parts = entry.split("|")
                if (parts.size >= 5) {
                    Text(
                        "${parts[0]} · ${parts[2]} ${parts[3]} · ${parts[4]} · 지도",
                        modifier = Modifier.padding(horizontal = 16.dp)
                            .clickable { openHistoryMap(entry) },
                        color = Color(0xFF2563EB)
                    )
                }
            }
        }
        }
        }
        if (selectedMode == "촬영" || selectedMode == "신고") Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                if (capturedPhotos.isEmpty()) {
                    "촬영하면 스탬프본이 신고 사진으로 쌓입니다"
                } else {
                    "신고 사진 ${capturedPhotos.size}장 준비됨"
                },
                color = Color.Gray,
                fontSize = 12.sp
            )
            Row {
                TextButton(onClick = { copyReportText() }) { Text("문구 복사") }
                if (capturedPhotos.isNotEmpty()) {
                    TextButton(onClick = { capturedPhotos = emptyList(); groupCodes = emptyMap(); manualCounts = emptyMap(); deviceNumber = "" }) { Text("사진 비우기") }
                }
            }
        }

        // 셔터 영역
        if (selectedMode == "촬영") Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = {
                val intent = android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                ).setType("image/*")
                runCatching { context.startActivity(intent) }
                    .onFailure {
                        Toast.makeText(context, "갤러리 앱을 열 수 없습니다", Toast.LENGTH_SHORT).show()
                    }
            }) {
                Text("사진")
            }
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .border(5.dp, Color.Black, CircleShape)
                    .clickable(enabled = hasCameraPermission) { capture() }
            )
            TextButton(onClick = {
                stampScale = when (stampScale) {
                    1f -> 1.2f
                    1.2f -> 0.85f
                    else -> 1f
                }
            }) {
                Text("템플릿")
            }
        }

        // 모드 탭
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf("촬영", "신고", "지도", "이력").forEach { mode ->
                Text(
                    mode,
                    modifier = Modifier.clickable { selectedMode = mode }.padding(8.dp),
                    fontWeight = if (mode == selectedMode) FontWeight.Bold else FontWeight.Normal,
                    color = if (mode == selectedMode) Color.Black else Color.Gray
                )
            }
        }
    }
}
