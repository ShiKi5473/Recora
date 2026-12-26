package tw.com.recora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tw.com.recora.data.gps.GpsPoint
import tw.com.recora.ui.player.resolveMomentRecordedAt
import java.time.Instant
import java.time.LocalDateTime

class TrafficReportTest {

    private fun gpsPoint(utc: Instant?) = GpsPoint(
        utc = utc,
        fix = true,
        latitude = 24.1618,
        longitude = 120.6468,
        speedKmh = 40f,
        trackDeg = 90f
    )

    @Test
    fun prefersStartedAtPlusPositionOverGpsUtc() {
        val started = LocalDateTime.of(2026, 12, 24, 8, 30, 0)
        val gps = gpsPoint(Instant.parse("2026-12-24T01:00:00Z"))
        assertEquals(
            LocalDateTime.of(2026, 12, 24, 8, 30, 5, 500_000_000),
            resolveMomentRecordedAt(started, 5_500L, gps)
        )
    }

    @Test
    fun fallsBackToGpsUtcInTaipeiTimeWhenStartedAtIsMissing() {
        val gps = gpsPoint(Instant.parse("2026-12-24T00:30:05Z"))
        assertEquals(
            LocalDateTime.of(2026, 12, 24, 8, 30, 5),
            resolveMomentRecordedAt(null, 5_000L, gps)
        )
    }

    @Test
    fun returnsNullWhenNeitherStartedAtNorGpsUtcIsAvailable() {
        assertNull(resolveMomentRecordedAt(null, 5_000L, null))
        assertNull(resolveMomentRecordedAt(null, 5_000L, gpsPoint(null)))
    }
}
