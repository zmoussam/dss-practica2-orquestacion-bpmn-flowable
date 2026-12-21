package es.ugr.dss.flight.negotiation;

import org.flowable.engine.delegate.BpmnError;
import org.flowable.engine.delegate.DelegateExecution;
import org.flowable.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

/**
 * Delegados del proceso priceNegotiation. Ninguno guarda estado en campos:
 * todo lo que cambia entre rondas vive en las variables del proceso.
 */
final class NegotiationVars {
    private NegotiationVars() {
    }

    static long asLong(DelegateExecution e, String name) {
        return ((Number) e.getVariable(name)).longValue();
    }

    static int asInt(DelegateExecution e, String name) {
        return ((Number) e.getVariable(name)).intValue();
    }
}

@Component("validateNegotiation")
class ValidateNegotiation implements JavaDelegate {
    @Override
    public void execute(DelegateExecution e) {
        // Se inicializa antes de cualquier tarea que pueda fallar.
        e.setVariable("rondasEvaluadas", 0);

        Object product = e.getVariable("producto");
        Object budget = e.getVariable("presupuestoCentimos");
        Object maxRounds = e.getVariable("maxRondas");

        boolean valid = product instanceof String name && !name.isBlank()
                && budget instanceof Number b && b.longValue() > 0
                && maxRounds instanceof Number m && m.intValue() >= 1 && m.intValue() <= 10;
        if (!valid) {
            throw new BpmnError("ENTRADA_INVALIDA");
        }
    }
}

@Component("checkStock")
class CheckStock implements JavaDelegate {
    private final ProductCatalog catalog;

    CheckStock(ProductCatalog catalog) {
        this.catalog = catalog;
    }

    @Override
    public void execute(DelegateExecution e) {
        var item = catalog.find((String) e.getVariable("producto"))
                .orElseThrow(() -> new BpmnError("PRODUCTO_DESCONOCIDO"));
        if (item.stock() <= 0) {
            throw new BpmnError("SIN_EXISTENCIAS");
        }
        e.setVariable("precioInicial", item.initialPrice());
        e.setVariable("precioMinimo", item.minimumPrice());
    }
}

@Component("initNegotiation")
class InitNegotiation implements JavaDelegate {
    @Override
    public void execute(DelegateExecution e) {
        e.setVariable("precioActual", NegotiationVars.asLong(e, "precioInicial"));
        e.setVariable("ronda", 1);
    }
}

@Component("evaluateBuyer")
class EvaluateBuyer implements JavaDelegate {
    private final BuyerPolicy buyer;

    EvaluateBuyer(BuyerPolicy buyer) {
        this.buyer = buyer;
    }

    @Override
    public void execute(DelegateExecution e) {
        boolean accepted = buyer.accepts(
                NegotiationVars.asLong(e, "precioActual"),
                NegotiationVars.asLong(e, "precioInicial"),
                NegotiationVars.asLong(e, "presupuestoCentimos"));
        e.setVariable("aceptable", accepted);
    }
}

@Component("nextOffer")
class NextOffer implements JavaDelegate {
    private final SellerPolicy seller;

    NextOffer(SellerPolicy seller) {
        this.seller = seller;
    }

    @Override
    public void execute(DelegateExecution e) {
        e.setVariable("precioNuevo", seller.nextOffer(
                NegotiationVars.asLong(e, "precioActual"),
                NegotiationVars.asLong(e, "precioMinimo")));
    }
}

@Component("applyOffer")
class ApplyOffer implements JavaDelegate {
    @Override
    public void execute(DelegateExecution e) {
        e.setVariable("precioActual", NegotiationVars.asLong(e, "precioNuevo"));
        e.setVariable("ronda", NegotiationVars.asInt(e, "ronda") + 1);
    }
}

@Component("buildAgreement")
class BuildAgreement implements JavaDelegate {
    @Override
    public void execute(DelegateExecution e) {
        e.setVariable("estado", "ACUERDO");
        e.setVariable("ultimoPrecioCentimos", NegotiationVars.asLong(e, "precioActual"));
        e.setVariable("rondasEvaluadas", NegotiationVars.asInt(e, "ronda"));
    }
}

@Component("buildMaxRounds")
class BuildMaxRounds implements JavaDelegate {
    @Override
    public void execute(DelegateExecution e) {
        e.setVariable("estado", "SIN_ACUERDO");
        e.setVariable("motivo", "MAX_RONDAS");
        e.setVariable("ultimoPrecioCentimos", NegotiationVars.asLong(e, "precioActual"));
        e.setVariable("rondasEvaluadas", NegotiationVars.asInt(e, "ronda"));
    }
}

@Component("buildStagnated")
class BuildStagnated implements JavaDelegate {
    @Override
    public void execute(DelegateExecution e) {
        e.setVariable("estado", "SIN_ACUERDO");
        e.setVariable("motivo", "PRECIO_ESTANCADO");
        e.setVariable("ultimoPrecioCentimos", NegotiationVars.asLong(e, "precioActual"));
        e.setVariable("rondasEvaluadas", NegotiationVars.asInt(e, "ronda"));
    }
}

/** Salida de los errores de negocio: el evento de borde deja el código en codigoError. */
@Component("buildError")
class BuildError implements JavaDelegate {
    @Override
    public void execute(DelegateExecution e) {
        Object code = e.getVariable("codigoError");
        e.setVariable("estado", "ERROR");
        e.setVariable("motivo", code != null ? code.toString() : "ERROR_DESCONOCIDO");
    }
}
