package seed;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RateResolverTest {

    private static final BigDecimal SIXTY = new BigDecimal("60");
    private static final BigDecimal SEVENTY = new BigDecimal("70");
    private static final BigDecimal EIGHTY = new BigDecimal("80");
    private static final String KOJO = "Kojo Mensah";
    private static final String MANAGER = "Centre manager";

    // Listed out of date order on purpose: the resolver must sort them.
    private final RateResolver resolver = new RateResolver(List.of(
            new RateChange(KOJO, SEVENTY, EIGHTY, LocalDate.of(2025, 3, 1), MANAGER),
            new RateChange(KOJO, SIXTY, SEVENTY, LocalDate.of(2025, 2, 15), MANAGER)));

    @Test
    void usesTheCurrentRateForAStudentWhoseRateNeverChanged() {
        assertEquals(SIXTY, resolver.rateFor("Esi Quaye", LocalDate.of(2025, 2, 10), SIXTY));
    }

    @Test
    void usesTheOldRateBeforeTheFirstChange() {
        assertEquals(SIXTY, resolver.rateFor(KOJO, LocalDate.of(2025, 2, 10), EIGHTY));
    }

    @Test
    void appliesAChangeFromItsEffectiveDate() {
        assertEquals(SEVENTY, resolver.rateFor(KOJO, LocalDate.of(2025, 2, 15), EIGHTY));
    }

    @Test
    void keepsTheFirstChangeUntilTheSecondTakesEffect() {
        assertEquals(SEVENTY, resolver.rateFor(KOJO, LocalDate.of(2025, 2, 28), EIGHTY));
    }

    @Test
    void appliesTheLatestChangeInForce() {
        assertEquals(EIGHTY, resolver.rateFor(KOJO, LocalDate.of(2025, 3, 20), EIGHTY));
    }
}