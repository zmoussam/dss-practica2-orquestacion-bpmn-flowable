package es.ugr.dss.flight;

import org.flowable.engine.delegate.DelegateExecution;
import org.flowable.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;

@Component("checkEmployee")
class CheckEmployee implements JavaDelegate {
    private final HttpPartners partners;

    CheckEmployee(HttpPartners partners) {
        this.partners = partners;
    }

    @Override
    public void execute(DelegateExecution e) {
        try {
            var info = partners.employee((String) e.getVariable("employeeId"));
            e.setVariable("authorized", info.authorized());
            e.setVariable("travelClass", info.travelClass());
        } catch (Exception ex) {
            e.setVariable("authorized", false);
            e.setVariable("travelClass", "NONE");
        }
    }
}

@Component("rejectEmployee")
class RejectEmployee implements JavaDelegate {
    @Override
    public void execute(DelegateExecution e) {
        e.setVariable("status", "REJECTED");
        e.setVariable("detail", "Employee not authorized or unknown");
    }
}

/**
 * Consulta una aerolínea y guarda su respuesta en variables propias
 * (prefijo + Available, Price y Failed). No toca el resultado final:
 * de eso se encarga chooseOffer cuando las dos ramas han terminado.
 */
abstract class AirlineQuote implements JavaDelegate {
    private final HttpPartners partners;
    private final String airline;
    private final String prefix;

    AirlineQuote(HttpPartners partners, String airline, String prefix) {
        this.partners = partners;
        this.airline = airline;
        this.prefix = prefix;
    }

    @Override
    public void execute(DelegateExecution e) {
        var request = new TravelRequest(
                (String) e.getVariable("employeeId"),
                (String) e.getVariable("destination"),
                (String) e.getVariable("departureDate"),
                (String) e.getVariable("returnDate"));
        try {
            Quote q = partners.quote(airline, request, (String) e.getVariable("travelClass"));
            e.setVariable(prefix + "Available", q.available());
            e.setVariable(prefix + "Price", q.price());
            e.setVariable(prefix + "Failed", false);
        } catch (RestClientException ex) {
            // Fallo HTTP esperado (por ejemplo el 503 simulado): se anota y el proceso sigue.
            e.setVariable(prefix + "Available", false);
            e.setVariable(prefix + "Price", null);
            e.setVariable(prefix + "Failed", true);
        }
    }
}

@Component("quoteIberia")
class QuoteIberia extends AirlineQuote {
    QuoteIberia(HttpPartners partners) {
        super(partners, "IBERIA", "iberia");
    }
}

@Component("quoteVueling")
class QuoteVueling extends AirlineQuote {
    QuoteVueling(HttpPartners partners) {
        super(partners, "VUELING", "vueling");
    }
}

@Component("chooseOffer")
class ChooseOffer implements JavaDelegate {
    @Override
    public void execute(DelegateExecution e) {
        var iberia = read(e, "IBERIA", "iberia");
        var vueling = read(e, "VUELING", "vueling");
        var result = OfferSelector.choose(iberia, vueling);
        e.setVariable("status", result.status());
        e.setVariable("selectedAirline", result.airline());
        e.setVariable("totalPrice", result.price());
        e.setVariable("detail", result.detail());
    }

    private static OfferSelector.Offer read(DelegateExecution e, String airline, String prefix) {
        boolean available = Boolean.TRUE.equals(e.getVariable(prefix + "Available"));
        boolean failed = Boolean.TRUE.equals(e.getVariable(prefix + "Failed"));
        BigDecimal price = (BigDecimal) e.getVariable(prefix + "Price");
        return new OfferSelector.Offer(airline, available, price, failed);
    }
}
