package ru.mirea.cyberclub.android.util;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class BookingTextTest {
    @Test public void normalizesTagsWithoutDuplicates() {
        assertEquals(List.of("vip","турнир"),BookingText.tags("VIP, , турнир, vip"));
    }

    @Test public void formatsTimeForTheBookingCard() {
        assertEquals("08.12.2026 19:30",BookingText.time("2026-12-08T19:30:00"));
    }

    @Test public void translatesKnownBookingStatuses() {
        assertEquals("Подтверждено",BookingText.status("CONFIRMED"));
        assertEquals("UNKNOWN",BookingText.status("UNKNOWN"));
    }
}
