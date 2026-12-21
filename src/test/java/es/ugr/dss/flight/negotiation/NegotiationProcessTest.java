package es.ugr.dss.flight.negotiation;

import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de integración del proceso priceNegotiation. Cada ejecución deja una
 * línea en evidencias/regateo.txt con la entrada, lo esperado, lo obtenido y
 * el processInstanceId.
 */
@SpringBootTest
class NegotiationProcessTest {

    private static final Path EVIDENCE = Path.of("evidencias", "regateo.txt");

    @Autowired
    RuntimeService runtime;
    @Autowired
    HistoryService history;

    @BeforeAll
    static void resetEvidence() throws IOException {
        Files.createDirectories(EVIDENCE.getParent());
        Files.writeString(EVIDENCE,
                "entrada | esperado | obtenido | processInstanceId | actividades\n",
                StandardCharsets.UTF_8);
    }

    private record Run(String processInstanceId, Map<String, Object> vars, List<String> activities) {
    }

    private Run execute(String product, long budget, int maxRounds) {
        var input = new HashMap<String, Object>();
        input.put("producto", product);
        input.put("presupuestoCentimos", budget);
        input.put("maxRondas", maxRounds);

        var instance = runtime.startProcessInstanceByKey("priceNegotiation", input);
        String id = instance.getId();

        // El resultado se lee del historial: la instancia ya ha terminado.
        var vars = new HashMap<String, Object>();
        history.createHistoricVariableInstanceQuery().processInstanceId(id).list()
                .forEach(v -> vars.put(v.getVariableName(), v.getValue()));
        // Trazas: solo tareas, compuertas y eventos de inicio/fin. Se omiten los flujos y los
        // eventos de borde para que se lea el camino recorrido. Varias actividades empiezan en el
        // mismo milisegundo, así que se desempata por id: el generador de ids de Flowable crece con
        // el tiempo y deja las actividades en el orden en que se ejecutaron.
        var activities = history.createHistoricActivityInstanceQuery()
                .processInstanceId(id)
                .list().stream()
                .filter(a -> !"sequenceFlow".equals(a.getActivityType())
                        && !"boundaryEvent".equals(a.getActivityType()))
                .sorted((x, y) -> {
                    int c = x.getStartTime().compareTo(y.getStartTime());
                    return c != 0 ? c : x.getId().compareTo(y.getId());
                })
                .map(a -> a.getActivityId()).collect(Collectors.toList());

        assertNotNull(history.createHistoricProcessInstanceQuery()
                .processInstanceId(id).finished().singleResult(), "la negociación debe terminar");
        return new Run(id, vars, activities);
    }

    private void check(String product, long budget, int rounds,
                       String state, Long price, int evaluated, String reason) {
        Run run = execute(product, budget, rounds);
        var v = run.vars();

        String actual = "estado=" + v.get("estado") + ", ultimoPrecio=" + v.get("ultimoPrecioCentimos")
                + ", rondas=" + v.get("rondasEvaluadas") + ", motivo=" + v.get("motivo");
        String expected = "estado=" + state + ", ultimoPrecio=" + price
                + ", rondas=" + evaluated + ", motivo=" + reason;
        saveEvidence(product + "/" + budget + "/" + rounds, expected, actual, run);

        assertEquals(state, v.get("estado"));
        assertEquals(evaluated, ((Number) v.get("rondasEvaluadas")).intValue());
        if (price == null) {
            assertNull(v.get("ultimoPrecioCentimos"));
        } else {
            assertEquals(price.longValue(), ((Number) v.get("ultimoPrecioCentimos")).longValue());
        }
        assertEquals(reason, v.get("motivo"));

        // El bucle lo recorre Flowable: una evaluación del comprador por ronda evaluada.
        long buyerRuns = run.activities().stream().filter("buyer"::equals).count();
        assertEquals(evaluated, buyerRuns);
    }

    private void saveEvidence(String input, String expected, String actual, Run run) {
        String line = input + " | " + expected + " | " + actual + " | "
                + run.processInstanceId() + " | " + String.join(">", run.activities()) + "\n";
        try {
            Files.writeString(EVIDENCE, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        System.out.print("[evidencia] " + line);
    }

    @Test
    void shirtExamples() {
        check("CAMISA", 10000, 6, "ACUERDO", 6561L, 5, null);
        check("CAMISA", 7000, 6, "ACUERDO", 6561L, 5, null);
        check("CAMISA", 7000, 4, "SIN_ACUERDO", 7290L, 4, "MAX_RONDAS");
        check("CAMISA", 7000, 1, "SIN_ACUERDO", 10000L, 1, "MAX_RONDAS");
        check("CAMISA", 6000, 10, "ACUERDO", 6000L, 6, null);
        check("CAMISA", 5900, 10, "SIN_ACUERDO", 6000L, 6, "PRECIO_ESTANCADO");
    }

    @Test
    void suitStagnatesAtTheSellerMinimum() {
        check("TRAJE", 20000, 10, "SIN_ACUERDO", 16000L, 4, "PRECIO_ESTANCADO");
    }

    @Test
    void businessErrorsAreCaughtByBoundaryEvents() {
        check("ZAPATOS", 10000, 6, "ERROR", null, 0, "SIN_EXISTENCIAS");
        check("LIBRO", 10000, 6, "ERROR", null, 0, "PRODUCTO_DESCONOCIDO");
        check("CAMISA", 7000, 11, "ERROR", null, 0, "ENTRADA_INVALIDA");
    }

    @Test
    void invalidInputVariants() {
        check("CAMISA", 0, 6, "ERROR", null, 0, "ENTRADA_INVALIDA");
        check("CAMISA", -5, 6, "ERROR", null, 0, "ENTRADA_INVALIDA");
        check("CAMISA", 7000, 0, "ERROR", null, 0, "ENTRADA_INVALIDA");
    }

    @Test
    void boundaryRounds() {
        check("CAMISA", 7000, 5, "ACUERDO", 6561L, 5, null);
        check("CAMISA", 5900, 6, "SIN_ACUERDO", 6000L, 6, "MAX_RONDAS");
    }

    @Test
    void errorPathSkipsTheNegotiationLoop() {
        Run run = execute("LIBRO", 10000, 6);
        assertTrue(run.activities().contains("errorResult"));
        assertFalse(run.activities().contains("buyer"));
        assertFalse(run.activities().contains("seller"));
    }

    @Test
    void twoDifferentRequestsDoNotShareState() {
        Run first = execute("CAMISA", 7000, 6);
        Run second = execute("TRAJE", 20000, 10);
        Run third = execute("CAMISA", 7000, 6);

        assertEquals(6561L, ((Number) first.vars().get("ultimoPrecioCentimos")).longValue());
        assertEquals("PRECIO_ESTANCADO", second.vars().get("motivo"));
        assertEquals(6561L, ((Number) third.vars().get("ultimoPrecioCentimos")).longValue());
        assertFalse(first.processInstanceId().equals(third.processInstanceId()));
    }
}
