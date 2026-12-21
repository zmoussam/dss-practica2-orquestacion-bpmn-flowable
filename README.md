# Práctica 2 · Orquestación de servicios REST con BPMN 2.0 y Flowable

Desarrollo de Software Basado en Componentes y Servicios · Máster en Ingeniería Informática (UGR) · Curso 2026/27

Alumno: Zakaria Moussammi

Aplicación Spring Boot que ejecuta dos procesos BPMN con Flowable: la reserva de vuelos con dos aerolíneas consultadas en paralelo y una negociación de precio entre comprador y vendedor.

## Versiones

| Herramienta | Versión |
| --- | --- |
| Java | 21 |
| Spring Boot | 3.4.5 |
| Flowable | 7.2.0 |
| Maven | 3.9 o superior |
| Base de datos | H2 en memoria |

## Arranque y pruebas

Desde la carpeta que contiene `pom.xml`:

```
mvn spring-boot:run     # la API queda en http://localhost:8080
mvn test                # ejecuta todas las pruebas
```

Para lanzar las pruebas hay que parar antes la aplicación: `FlightIntegrationTest` levanta su propio servidor en el puerto 8080.

## Procesos

| Proceso | Fichero | Qué hace |
| --- | --- | --- |
| `flightBooking` | `src/main/resources/processes/flight-booking.bpmn20.xml` | Comprueba al empleado y, si está autorizado, pide precio a Iberia y Vueling en paralelo y elige la oferta más barata |
| `priceNegotiation` | `src/main/resources/processes/price-negotiation.bpmn20.xml` | Negocia el precio de un producto con un bucle de rondas modelado en BPMN |

Los dos ficheros llevan información gráfica (BPMN DI) y se abren en https://demo.bpmn.io/.

### Reserva de vuelos

`POST /api/bookings` con el cuerpo de cualquiera de los ficheros de `requests/`.

| Petición | Resultado |
| --- | --- |
| `authorized.json` (EMP001, AMS) | QUOTED, VUELING, 275 EUR |
| `rejected.json` (EMP999, AMS) | REJECTED, sin consultar aerolíneas |
| `no-offer.json` (EMP001, NONE) | NO_OFFER, sin aerolínea ni precio |
| `outage.json` (EMP001, FAIL) | QUOTED, IBERIA, 170 EUR (Vueling responde 503) |
| EMP002, AMS | QUOTED, VUELING, 550 EUR |
| Fecha de vuelta anterior a la de ida | HTTP 400 |

Ejemplo:

```
curl -i -X POST http://localhost:8080/api/bookings -H 'Content-Type: application/json' --data-binary @requests/authorized.json
```

Los empleados y las aerolíneas son endpoints simulados de la propia aplicación (`/mock`), que `HttpPartners` invoca por HTTP.

### Negociación de precio

Se inicia desde las pruebas con `RuntimeService` (clave `priceNegotiation`) y no tiene endpoint REST.

Entrada: `producto`, `presupuestoCentimos` (Long) y `maxRondas` (Integer, de 1 a 10). Salida: `estado` (ACUERDO, SIN_ACUERDO o ERROR), `ultimoPrecioCentimos`, `rondasEvaluadas` y `motivo`.

Catálogo local en `ProductCatalog`: CAMISA (stock 10, 10000, mínimo 6000), TRAJE (3, 20000, 16000) y ZAPATOS (0, 8000, 5000). Importes en céntimos.

## Estructura

```
src/main/java/es/ugr/dss/flight/
  FlightApplication, BookingController, ProvidersController, HttpPartners, Models   (proyecto de partida)
  WorkflowDelegates     checkEmployee, rejectEmployee, quoteIberia, quoteVueling, chooseOffer
  OfferSelector         regla de selección de oferta
  negotiation/
    NegotiationServices   ProductCatalog, BuyerPolicy, SellerPolicy
    NegotiationDelegates  validateNegotiation, checkStock, initNegotiation, evaluateBuyer,
                          nextOffer, applyOffer, buildAgreement, buildMaxRounds,
                          buildStagnated, buildError
src/test/java/es/ugr/dss/flight/
  FlightIntegrationTest, OfferSelectorTest
  negotiation/NegotiationPolicyTest, NegotiationProcessTest
requests/    peticiones JSON de la reserva de vuelos
evidencias/  regateo.txt (se genera con mvn test) y postman/ (capturas de la API de vuelos)
```

## Evidencias

`NegotiationProcessTest` escribe en `evidencias/regateo.txt`, por cada ejecución, la entrada, el resultado esperado, el obtenido, el `processInstanceId` y las actividades recorridas.

En `evidencias/postman/` hay una captura por cada caso de la API de vuelos lanzado con Postman: autorizado, rechazado, sin oferta, caída de Vueling, clase business, fechas inválidas y empleado desconocido.

## Uso de herramientas de IA

Para este trabajo se ha utilizado un asistente de inteligencia artificial en la redacción de esta memoria y en la
revisión del proyecto
