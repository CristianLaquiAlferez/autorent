# Asistente virtual IA de AutoRent

## Objetivo

Ofrecer al cliente una atención conversacional que entienda solicitudes escritas en lenguaje natural y consulte datos reales de AutoRent.

## Capacidades

1. Buscar vehículos por fecha de recojo, duración, fecha de devolución, modelo y presupuesto.
2. Consultar disponibilidad con reservas activas y periodos de mantenimiento.
3. Calcular tarifa diaria, total y anticipo mínimo con las reglas del dominio.
4. Proponer alternativas de vehículo, precio o duración cuando la primera búsqueda no cumple los criterios.
5. Consultar las reservas de la cuenta autenticada, con estado, fechas, pagos confirmados y saldo.
6. Consultar el detalle de una reserva propia. El servicio de consultas vuelve a verificar que pertenezca al cliente.
7. Explicar las reglas de anticipo, pagos, cancelación, devolución y plazos.
8. Mantener el contexto durante la sesión y permitir reiniciar la conversación.

## Arquitectura

Desde la versión de la unidad 3, el asistente es un **microservicio aparte**: el proyecto `AutoRent-Asistente`, en el puerto 8081.
El detalle está en `MICROSERVICIOS.md`.

En **AutoRent**:

- `AsistenteAlquilerController`: endpoint privado para clientes (`POST /reservas/asistente`). Guarda el estado de la conversación en la sesión.
- `AsistenteRemotoPort` y `AsistenteMicroservicioAdapter`: envían el mensaje al microservicio por HTTP (RestClient).
- `ApiCatalogoController` y `ApiInternaController`: la API REST de donde el microservicio saca los datos reales (`API_REST.md`).
- `fragments/asistente.html` y `static/js/asistente.js`: la interfaz del chat, con tarjetas de vehículos y de reservas.

En **AutoRent-Asistente**:

- `GeminiConversacionAdapter`: consume Gemini Interactions API y declara las herramientas (Function Calling).
- `AsistenteService`: orquesta la conversación y ejecuta las herramientas.
- `AutoRentApiAdapter`: consulta la API REST de AutoRent.
- `BuscadorAlquiler` e `InterpreteLocal`: reglas de búsqueda y cotización, y el modo local sin IA.

## Herramientas disponibles para Gemini

| Herramienta | Función | Restricción |
|---|---|---|
| `buscar_vehiculos` | Buscar, cotizar y proponer alternativas | Los importes y la disponibilidad se calculan en el backend |
| `consultar_mis_reservas` | Listar reservas propias | Se obtiene el cliente desde la sesión autenticada |
| `consultar_detalle_reserva` | Ver el detalle de una reserva | `ConsultaReservaUseCase` comprueba la propiedad |
| `consultar_politicas` | Responder preguntas frecuentes | Solo devuelve reglas registradas en el sistema |
| `ver_catalogo` | Guiar al catálogo | No modifica datos |

El asistente no ejecuta pagos, cancelaciones ni crea reservas directamente. La reserva se termina en el formulario habitual, que vuelve a validar disponibilidad y reglas del negocio.

## Configuración

Crear una clave en Google AI Studio. Hay dos formas de dársela al microservicio:

- **Recomendada en la PC:** agregar `asistente.ia.clave=SU_CLAVE` en `AutoRent-Asistente/config/application.properties`
  (esa carpeta no se sube a GitHub). No depende de variables de Windows ni de reiniciar NetBeans.
- Como variables de entorno de Windows (o de Railway):

- `GEMINI_API_KEY`: clave privada de Gemini. Solo la usa el microservicio.
- `GEMINI_MODEL`: opcional; por defecto `gemini-3.5-flash-lite` (el más rápido para chat).
- `GEMINI_MODEL_RESPALDO`: opcional; vacío por defecto. Si Gemini responde "saturado" (HTTP 503) o no contesta a tiempo, se reintenta una vez (con este modelo si se definió, o con el mismo). Si falla otra vez, responde el modo local.

La clave entre servicios (la misma en AutoRent y en el microservicio) va en la PC en `config/application.properties`
de cada proyecto, que no se sube a GitHub; en Railway va como variable `AUTORENT_CLAVE_SERVICIO`. Detalle en `MICROSERVICIOS.md`.

Reiniciar NetBeans después de modificar variables. No escribir claves en `src/main/resources/application.properties`, código fuente, capturas ni repositorios públicos.

## Pruebas manuales recomendadas

1. Como cliente, preguntar: `Quiero un auto para mañana por 3 días y tengo S/ 350 en total`.
2. Cambiar el límite: `Mejor hasta S/ 500`.
3. Pedir alternativas: `¿Tienes otra opción?`.
4. Eliminar el límite: `El presupuesto no importa`.
5. Consultar: `Quiero revisar mis reservas`.
6. Consultar saldo: `¿Cuánto me falta pagar?`.
7. Consultar políticas: `¿Cómo funciona la cancelación?`.
8. Probar un número de reserva que no pertenezca a la cuenta; el backend debe denegar el detalle.
9. Pulsar `Nueva conversación` y comprobar que se limpia el contexto.
10. Quitar temporalmente `GEMINI_API_KEY` y comprobar el modo local.
11. Detener el microservicio y comprobar que el chat muestra *Asistente no disponible*, mientras el resto de AutoRent sigue funcionando.

## Limitaciones conocidas

- La conversación avanzada requiere una clave válida de Gemini y conexión a Internet.
- Sin clave o ante una falla del proveedor se activa el modo local, que reconoce menos expresiones.
- El contexto conversacional está asociado a la sesión HTTP de AutoRent (el microservicio no guarda estado); no se guarda como historial permanente en MySQL. Gemini recibe el mensaje y los datos mínimos de vehículo/reserva necesarios para responder; no se envían contraseñas, DNI, teléfonos ni datos de tarjeta.
- El asistente no reemplaza al personal para validar documentos, autorizar pagos, cancelar reservas o resolver excepciones. No registra tickets de soporte ni deriva casos automáticamente.
- Las políticas documentales no están definidas completamente en el proyecto; el asistente no debe inventarlas.
