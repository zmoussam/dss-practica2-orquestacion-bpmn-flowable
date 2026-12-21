package es.ugr.dss.flight.negotiation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas de las reglas de negocio, sin arrancar Spring ni Flowable. */
class NegotiationPolicyTest {

    private final BuyerPolicy buyer = new BuyerPolicy();
    private final SellerPolicy seller = new SellerPolicy();
    private final ProductCatalog catalog = new ProductCatalog();

    @Test
    void buyerAcceptsWhenPriceFitsBudgetAndThreshold() {
        assertTrue(buyer.accepts(7000, 10000, 7000));
    }

    @Test
    void buyerRejectsWhenBudgetIsOneCentShort() {
        assertFalse(buyer.accepts(7000, 10000, 6999));
    }

    @Test
    void buyerRejectsAboveSeventyPercentEvenWithBigBudget() {
        assertFalse(buyer.accepts(7001, 10000, 50000));
        assertTrue(buyer.accepts(7000, 10000, 50000));
    }

    @Test
    void sellerLowersTenPercentWithIntegerDivision() {
        assertEquals(9000, seller.nextOffer(10000, 6000));
        assertEquals(6000, seller.nextOffer(6561, 6000));
        assertEquals(6561, seller.nextOffer(7290, 6000));
    }

    @Test
    void sellerNeverGoesBelowMinimum() {
        assertEquals(6000, seller.nextOffer(6000, 6000));
        assertEquals(16000, seller.nextOffer(16000, 16000));
    }

    @Test
    void catalogKnowsTheThreeProducts() {
        assertEquals(10000, catalog.find("CAMISA").orElseThrow().initialPrice());
        assertEquals(16000, catalog.find("TRAJE").orElseThrow().minimumPrice());
        assertEquals(0, catalog.find("ZAPATOS").orElseThrow().stock());
        assertTrue(catalog.find("LIBRO").isEmpty());
    }
}
