package com.dharti360.api.call;

import com.dharti360.api.call.service.CallAgentService;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CallDatesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    @Test
    void dayAndMonthTypedTogether() {
        assertEquals(Optional.of(LocalDate.of(2026, 12, 25)), CallAgentService.dayMonth("2512", TODAY));
        assertEquals(Optional.of(LocalDate.of(2027, 1, 5)), CallAgentService.dayMonth("0501", TODAY));
        assertEquals(Optional.of(TODAY), CallAgentService.dayMonth("1912", TODAY));
    }

    @Test
    void pastDatesRollToNextYear() {
        assertEquals(Optional.of(LocalDate.of(2027, 12, 10)), CallAgentService.dayMonth("1012", TODAY));
    }

    @Test
    void nonsenseIsRejected() {
        assertEquals(Optional.empty(), CallAgentService.dayMonth("3102", TODAY));
        assertEquals(Optional.empty(), CallAgentService.dayMonth("2513", TODAY));
        assertEquals(Optional.empty(), CallAgentService.dayMonth("25", TODAY));
        assertEquals(Optional.empty(), CallAgentService.dayMonth("0012", TODAY));
    }
}
