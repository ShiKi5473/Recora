package tw.com.recora.ui.player

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import tw.com.recora.data.gps.GpsPoint
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 「臺中交通檢舉小幫手」：正式版與 debug 版（也列在 AndroidManifest 的 queries）。 */
private val PACKAGES = listOf("tw.taichung.trafficreport", "tw.taichung.trafficreport.debug")

/** 還沒安裝時去這裡下載。 */
private val DOWNLOAD_PAGE = Uri.parse("https://github.com/ShiKi5473/TrafficReport/releases/latest")

private const val EXTRA = "tw.taichung.trafficreport.extra."
private val TAIPEI_ZONE: ZoneId = ZoneId.of("Asia/Taipei")

enum class TrafficReportLaunchResult {
    OPENED,
    OPENED_SINGLE_FALLBACK,
    NOT_INSTALLED,
    VIDEO_UNAVAILABLE
}

/** 計算要傳給檢舉 App 的錄影時刻：優先用開始時間加播放位置，看不出時改用 GPS UTC 時間（轉臺北時區）。 */
internal fun resolveMomentRecordedAt(startedAt: LocalDateTime?, positionMs: Long, gps: GpsPoint?): LocalDateTime? =
    startedAt?.plusNanos(positionMs.coerceAtLeast(0L) * 1_000_000L)
        ?: gps?.utc?.atZone(TAIPEI_ZONE)?.toLocalDateTime()

/**
 * 把手機上的影片交給檢舉 App 建立案件，並帶上目前畫面的位置、錄影時間與座標（有定位時）。
 * 附加欄位的名稱與格式要跟檢舉 App 的 `VideoMoment` 一致。
 */
fun openTrafficReport(
    context: Context,
    video: Uri,
    positionMs: Long,
    recordedAt: LocalDateTime?,
    gps: GpsPoint?
): TrafficReportLaunchResult = openTrafficReport(context, listOf(video), positionMs, recordedAt, gps)

/**
 * 交給檢舉 App 一或多支影片（例如前鏡頭＋後鏡頭）。
 * 多支影片優先送 `ACTION_SEND_MULTIPLE`（搭配 ClipData 逐一授予讀取權限）；
 * 若檢舉 App 版本較舊尚未支援多支影片，退回只帶第 1 支並回傳 [TrafficReportLaunchResult.OPENED_SINGLE_FALLBACK]。
 */
fun openTrafficReport(
    context: Context,
    videos: List<Uri>,
    positionMs: Long,
    recordedAt: LocalDateTime?,
    gps: GpsPoint?
): TrafficReportLaunchResult {
    if (videos.isEmpty()) return TrafficReportLaunchResult.VIDEO_UNAVAILABLE
    if (videos.size == 1) {
        val intent = buildReportIntent(Intent.ACTION_SEND, videos, positionMs, recordedAt, gps)
        return tryLaunch(context, intent, TrafficReportLaunchResult.OPENED)
    }

    val multiIntent = buildReportIntent(Intent.ACTION_SEND_MULTIPLE, videos, positionMs, recordedAt, gps)
    val multiResult = tryLaunch(context, multiIntent, TrafficReportLaunchResult.OPENED)
    if (multiResult != TrafficReportLaunchResult.NOT_INSTALLED) return multiResult

    val singleIntent = buildReportIntent(Intent.ACTION_SEND, listOf(videos.first()), positionMs, recordedAt, gps)
    return tryLaunch(context, singleIntent, TrafficReportLaunchResult.OPENED_SINGLE_FALLBACK)
}

private fun buildReportIntent(
    action: String,
    videos: List<Uri>,
    positionMs: Long,
    recordedAt: LocalDateTime?,
    gps: GpsPoint?
): Intent {
    val intent = Intent(action).setType("video/*")
        .putExtra(EXTRA + "POSITION_MS", positionMs)
        // NEW_TASK：開在檢舉 App 自己的工作裡，不疊在 Recora 上面
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    if (action == Intent.ACTION_SEND_MULTIPLE) {
        intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(videos))
        // ClipData 確保 Android 對清單裡每一支 URI 都授予讀取權限
        val clip = ClipData.newRawUri(null, videos.first())
        videos.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        intent.clipData = clip
    } else {
        intent.putExtra(Intent.EXTRA_STREAM, videos.first())
    }

    recordedAt?.let { intent.putExtra(EXTRA + "RECORDED_AT", it.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)) }
    gps?.takeIf { it.fix }?.let {
        intent.putExtra(EXTRA + "LATITUDE", it.latitude).putExtra(EXTRA + "LONGITUDE", it.longitude)
    }
    return intent
}

private fun tryLaunch(
    context: Context,
    intent: Intent,
    successResult: TrafficReportLaunchResult
): TrafficReportLaunchResult {
    for (name in PACKAGES) {
        try {
            context.startActivity(intent.setPackage(name))
            return successResult
        } catch (e: ActivityNotFoundException) {
            continue
        } catch (e: SecurityException) {
            return TrafficReportLaunchResult.VIDEO_UNAVAILABLE
        }
    }
    return TrafficReportLaunchResult.NOT_INSTALLED
}

/** 開啟檢舉 App 的下載頁；沒有瀏覽器時回 false。 */
fun openTrafficReportDownload(context: Context): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, DOWNLOAD_PAGE))
    true
} catch (e: ActivityNotFoundException) {
    false
}
