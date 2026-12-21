package es.ugr.dss.flight;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OfferSelectorTest {

    private static OfferSelector.Offer offer(String airline, String price) {
        return new OfferSelector.Offer(airline, true, new BigDecimal(price), false);
    }

    private static OfferSelector.Offer noAvailability(String airline) {
        return new OfferSelector.Offer(airline, false, null, false);
    }

    private static OfferSelector.Offer failed(String airline) {
        return new OfferSelector.Offer(airline, false, null, true);
    }

    @Test
    void cheapestOfferWins() {
        var s = OfferSelector.choose(offer("IBERIA", "300"), offer("VUELING", "275"));
        assertEquals("QUOTED", s.status());
        assertEquals("VUELING", s.airline());
        assertEquals(0, new BigDecimal("275").compareTo(s.price()));
    }

    @Test
    void tieGoesToIberia() {
        var s = OfferSelector.choose(offer("IBERIA", "200"), offer("VUELING", "200.00"));
        assertEquals("QUOTED", s.status());
        assertEquals("IBERIA", s.airline());
        assertTrue(s.detail().contains("Tie"));
    }

    @Test
    void onlyValidOfferIsReturned() {
        var s = OfferSelector.choose(offer("IBERIA", "170"), failed("VUELING"));
        assertEquals("QUOTED", s.status());
        assertEquals("IBERIA", s.airline());
        assertTrue(s.detail().contains("query failed"));

        var t = OfferSelector.choose(noAvailability("IBERIA"), offer("VUELING", "275"));
        assertEquals("VUELING", t.airline());
    }

    @Test
    void noOfferLeavesAirlineAndPriceEmpty() {
        var s = OfferSelector.choose(noAvailability("IBERIA"), noAvailability("VUELING"));
        assertEquals("NO_OFFER", s.status());
        assertNull(s.airline());
        assertNull(s.price());
        assertTrue(s.detail().contains("no availability"));
    }

    @Test
    void detailDistinguishesFailureFromMissingAvailability() {
        var failure = OfferSelector.choose(failed("IBERIA"), failed("VUELING"));
        assertEquals("NO_OFFER", failure.status());
        assertTrue(failure.detail().contains("query failed"));
        assertTrue(!failure.detail().contains("no availability"));
    }
}
