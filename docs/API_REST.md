# API REST de AutoRent (Unidad 3)

AutoRent publica una API REST en `/api/**` que responde **JSON**. Se prueba con Postman, con el navegador
o con la colección `docs/AutoRent_API.postman_collection.json` (Postman > *Import*).

- **Sin sesión y sin CSRF** (stateless): es una cadena de seguridad propia (`SecurityConfig.apiFilterChain`).
- **Solo lectura (GET)**: la API no crea, modifica ni borra datos. Cualquier POST/PUT/DELETE se rechaza.
- **Errores en JSON**: `{"error": "mensaje"}` con el código HTTP adecuado (`ApiErroresAdvice`).

## API pública (catálogo)

Controlador: `controlador/api/ApiCatalogoController.java`. No expone clientes, pagos ni datos personales.

| Método y ruta | Qué devuelve |
|---|---|
| `GET /api/autos` | Vehículos que se pueden reservar |
| `GET /api/autos/{id}` | Un vehículo (404 si no existe o está dado de baja) |
| `GET /api/autos/{id}/disponibilidad` | Periodos ocupados del vehículo (reserva o mantenimiento), sin decir de quién |
| `GET /api/autos/{id}/cotizacion?desde=2026-12-05&hasta=2026-12-08` | Días, tarifa, total, anticipo mínimo (20 %) y si está libre |
| `GET /api/autos/ocupacion` | Periodos ocupados de toda la flota (`{ idAuto: [periodos] }`) |
| `GET /api/reglas` | Reglas del negocio: máximo 30 días, 180 de anticipación, 20 % de anticipo, plazos de pago |

Ejemplo:

```
GET http://localhost:8080/api/autos/1/cotizacion?desde=2026-12-05&hasta=2026-12-08

200 OK
{"autoId":1,"vehiculo":"Toyota Corolla","desde":"2026-12-05","hasta":"2026-12-08","dias":3,
 "tarifaDiaria":150.00,"total":450.00,"anticipoMinimo":90.00,"disponible":true}
```

Errores de ejemplo:

| Caso | Respuesta |
|---|---|
| 31 días de alquiler | `400 {"error":"El alquiler puede durar como máximo 30 días."}` |
| Fecha mal escrita (`desde=mañana`) | `400 {"error":"Faltan parámetros o tienen un formato incorrecto. Las fechas van como yyyy-MM-dd."}` |
| Vehículo inexistente | `404 {"error":"Vehículo no encontrado."}` |
| `POST /api/autos` | `401` / `403`: la API es de solo lectura |

## API interna (solo para el microservicio)

Controlador: `controlador/api/ApiInternaController.java`. La usa el microservicio **AutoRent-Asistente**
para responder "¿cuánto me falta pagar?" con datos reales.

| Método y ruta | Qué devuelve |
|---|---|
| `GET /api/interno/clientes/{username}/reservas?filtro=todas` | Hasta 8 reservas: estado, total, pagado, saldo, devoluciones |
| `GET /api/interno/clientes/{username}/reservas/{id}` | Detalle de una reserva propia, con pagos y reembolsos |

Seguridad:

- Cada petición debe traer la cabecera **`X-Clave-Servicio`** con el valor de la variable de entorno
  `AUTORENT_CLAVE_SERVICIO`. `ClaveServicioFilter` la compara en tiempo constante y da el rol `SERVICIO`.
- Sin la cabecera, o con un valor incorrecto: `401`. Con la sesión de un cliente: `403`, porque esta API es solo para servicios.
- Si la variable no está configurada, la API interna queda **cerrada** para todos.
- `ConsultaReservaUseCase` vuelve a verificar que la reserva sea del cliente: una reserva ajena responde
  `400 {"error":"Esa reserva no pertenece a su cuenta."}`.
- Nunca se devuelven DNI, teléfonos, contraseñas ni datos de tarjeta.

Para probarla en Postman, agrega en *Headers* `X-Clave-Servicio` con la clave que configuraste.
No pongas la clave real en capturas de la exposición.

## Pruebas automáticas

`src/test/java/pe/edu/upt/autorent/ApiRestTest.java` comprueba:

- el catálogo sin sesión;
- la cotización con reserva cruzada;
- los errores en JSON;
- que la API sea de solo lectura;
- la clave de servicio y la propiedad de las reservas;
- el chat conectado al microservicio.
