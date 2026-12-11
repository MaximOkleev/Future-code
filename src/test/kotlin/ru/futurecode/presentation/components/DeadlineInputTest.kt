package ru.futurecode.presentation.components

import java.time.Instant
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class DeadlineInputTest {
    private val moscow = ZoneId.of("Europe/Moscow")

    @Test
    fun `impossible dates and times report errors in their own fields`() {
        val result = DeadlineInput("29.02.2026", "24:00").resolve(moscow) as DeadlineResolution.Invalid

        assertNotNull(result.dateError)
        assertNotNull(result.timeError)
    }

    @Test
    fun `editing a title keeps the original deadline including stored seconds`() {
        val original = Instant.parse("2026-12-05T15:40:53.125Z")
        val input = DeadlineInput.from(original, moscow)

        assertEquals("05.12.2026 18:40:53.125", formatDeadline(original, moscow))
        assertEquals(DeadlineResolution.Valid(original), input.resolve(moscow))
        assertEquals(
            DeadlineResolution.Valid(Instant.parse("2026-12-05T16:30:00Z")),
            input.copy(time = "19:30").resolve(moscow),
        )
    }

    @Test
    fun `ambiguous and skipped local times report an error while existing timestamps stay valid`() {
        val berlin = ZoneId.of("Europe/Berlin")
        val skipped = DeadlineInput("29.03.2026", "02:30").resolve(berlin) as DeadlineResolution.Invalid
        val ambiguous = DeadlineInput("25.10.2026", "02:30").resolve(berlin) as DeadlineResolution.Invalid
        val original = Instant.parse("2026-10-25T01:30:00Z")

        assertNotNull(skipped.timeError)
        assertNotNull(ambiguous.timeError)
        assertEquals(DeadlineResolution.Valid(original), DeadlineInput.from(original, berlin).resolve(berlin))
        assertEquals("25.10.2026 02:30 +01:00", formatDeadline(original, berlin))
        assertEquals("25.10.2026 02:30 +02:00", formatDeadline(original.minusSeconds(3600), berlin))
    }
}
