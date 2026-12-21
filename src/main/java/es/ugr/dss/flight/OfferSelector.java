package es.ugr.dss.flight;

import java.math.BigDecimal;

/**
 * Regla de selección de oferta, separada del delegado para poder probarla
 * sin arrancar el motor de procesos.
 */
final class OfferSelector {

    record Offer(String airline, boolean available, BigDecimal price, boolean failed) {
        boolean valid() {
            return !failed && available && price != null;
        }

        String describe() {
            if (failed) {
                return airline + ": query failed";
            }
            if (!available || price == null) {
                return airline + ": no availability";
            }
            return airline + ": " + price.toPlainString() + " EUR";
        }
    }

    record Selection(String status, String airline, BigDecimal price, String detail) {
    }

    private OfferSelector() {
    }

    /** Elige la oferta válida más barata; si empatan gana Iberia. */
    static Selection choose(Offer iberia, Offer vueling) {
        String summary = "[" + iberia.describe() + "; " + vueling.describe() + "]";

        Offer winner;
        String reason;
        if (iberia.valid() && vueling.valid()) {
            int cmp = vueling.price().compareTo(iberia.price());
            winner = cmp < 0 ? vueling : iberia;
            reason = cmp == 0 ? "Tie, IBERIA preferred" : "Cheapest offer";
        } else if (iberia.valid()) {
            winner = iberia;
            reason = "Only valid offer";
        } else if (vueling.valid()) {
            winner = vueling;
            reason = "Only valid offer";
        } else {
            return new Selection("NO_OFFER", null, null, "No valid offer " + summary);
        }
        return new Selection("QUOTED", winner.airline(), winner.price(),
                reason + ": " + winner.airline() + " " + winner.price().toPlainString() + " EUR " + summary);
    }
}
