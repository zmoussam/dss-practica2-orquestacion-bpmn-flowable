package es.ugr.dss.flight;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
class FlightIntegrationTest {

    @Autowired
    TestRestTemplate http;

    private ResponseEntity<TravelResult> book(String emp, String dest, String start, String end) {
        return http.postForEntity("http://localhost:8080/api/bookings",
                new TravelRequest(emp, dest, start, end), TravelResult.class);
    }

    @Test
    void authorizedGetsCheapestQuoteFromVueling() {
        var r = book("EMP001", "AMS", "2026-11-10", "2026-11-14");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody().status()).isEqualTo("QUOTED");
        assertThat(r.getBody().selectedAirline()).isEqualTo("VUELING");
        assertThat(r.getBody().totalPrice()).isEqualByComparingTo(new BigDecimal("275"));
        assertThat(r.getBody().currency()).isEqualTo("EUR");
    }

    @Test
    void businessEmployeePaysDoubleFare() {
        var r = book("EMP002", "AMS", "2026-11-10", "2026-11-14");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody().status()).isEqualTo("QUOTED");
        assertThat(r.getBody().selectedAirline()).isEqualTo("VUELING");
        assertThat(r.getBody().totalPrice()).isEqualByComparingTo(new BigDecimal("550"));
    }

    @Test
    void unauthorizedIsRejectedWithoutQuotes() {
        var r = book("EMP999", "AMS", "2026-11-10", "2026-11-14");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody().status()).isEqualTo("REJECTED");
        assertThat(r.getBody().selectedAirline()).isNull();
        assertThat(r.getBody().totalPrice()).isNull();
    }

    @Test
    void unknownEmployeeIsRejected() {
        var r = book("EMP404", "AMS", "2026-11-10", "2026-11-14");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody().status()).isEqualTo("REJECTED");
    }

    @Test
    void noOffers() {
        var r = book("EMP001", "NONE", "2026-11-10", "2026-11-14");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody().status()).isEqualTo("NO_OFFER");
        assertThat(r.getBody().selectedAirline()).isNull();
        assertThat(r.getBody().totalPrice()).isNull();
        assertThat(r.getBody().detail()).contains("no availability");
    }

    @Test
    void vuelingOutageKeepsIberiaOffer() {
        var r = book("EMP001", "FAIL", "2026-11-10", "2026-11-14");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody().status()).isEqualTo("QUOTED");
        assertThat(r.getBody().selectedAirline()).isEqualTo("IBERIA");
        assertThat(r.getBody().totalPrice()).isEqualByComparingTo(new BigDecimal("170"));
        assertThat(r.getBody().detail()).contains("query failed");
    }

    @Test
    void returnBeforeDepartureIsBadRequest() {
        var r = book("EMP001", "AMS", "2026-11-14", "2026-11-10");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void consecutiveRequestsDoNotShareQuotes() {
        var first = book("EMP002", "AMS", "2026-11-10", "2026-11-14");
        var second = book("EMP001", "FAIL", "2026-11-10", "2026-11-14");
        assertThat(first.getBody().totalPrice()).isEqualByComparingTo(new BigDecimal("550"));
        assertThat(second.getBody().selectedAirline()).isEqualTo("IBERIA");
        assertThat(second.getBody().totalPrice()).isEqualByComparingTo(new BigDecimal("170"));
    }
}
