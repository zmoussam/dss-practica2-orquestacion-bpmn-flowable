package es.ugr.dss.flight.negotiation;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/** Producto del catálogo local. Todos los importes van en céntimos enteros. */
record CatalogItem(String name, int stock, long initialPrice, long minimumPrice) {
}

/** Catálogo en memoria: es la fuente de existencias, precio inicial y mínimo comercial. */
@Component
class ProductCatalog {
    private final Map<String, CatalogItem> items = Map.of(
            "CAMISA", new CatalogItem("CAMISA", 10, 10_000, 6_000),
            "TRAJE", new CatalogItem("TRAJE", 3, 20_000, 16_000),
            "ZAPATOS", new CatalogItem("ZAPATOS", 0, 8_000, 5_000));

    Optional<CatalogItem> find(String name) {
        return Optional.ofNullable(items.get(name));
    }
}

/** Política del comprador: acepta si cabe en su presupuesto y no supera el 70 % del precio inicial. */
@Component
class BuyerPolicy {
    boolean accepts(long price, long initialPrice, long budget) {
        long threshold = (70 * initialPrice) / 100;
        return price <= budget && price <= threshold;
    }
}

/** Política del vendedor: baja un 10 % por ronda sin bajar nunca del mínimo. */
@Component
class SellerPolicy {
    long nextOffer(long currentPrice, long minimumPrice) {
        return Math.max(minimumPrice, (90L * currentPrice) / 100);
    }
}
