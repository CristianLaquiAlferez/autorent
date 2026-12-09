# Guia breve para explicar AutoRent

**Modelo:** define los datos y estados del negocio. `Auto`, `Reserva`, `Pago` y `Usuario` son modelos inmutables; `modelo.entidad` contiene clases JPA con getters y setters para guardar en MySQL.

**Conexion:** `ConexionMySQLConfig` utiliza el `DataSource` que Spring Boot configura con `application.properties`. `conexion.seguridad` define los permisos y `conexion.inicializacion` crea datos de demostracion si faltan.

**Repositorio:** interfaces como `AutoRepositoryPort` y `ReservaRepositoryPort`. Son los contratos que necesitan los servicios, sin depender de una tecnologia de base de datos.

**DAO:** adaptadores `JpaAutoAdapter`, `JpaReservaAdapter`, etc. Implementan los contratos; `dao.springdata` ejecuta consultas JPA y `dao.archivos` almacena fotos.

**Servicio:** contiene validaciones, calculos y decisiones. `ReservaService` controla el anticipo del 20 %, los pagos, la entrega y la devolucion. `AutoService` valida los datos y las imagenes.

**Controlador:** recibe las solicitudes del navegador, prepara datos de formularios y devuelve paginas Thymeleaf. No contiene las reglas de negocio: incluso el saldo de cada reserva y que reservas se pueden cancelar los calcula `ReservaService` (`calcularSaldos`, `reservasCancelables`, `reservasReintentables`).

**Ejemplo de flujo:** el administrador llena `autos/formulario.html` -> `AutoController.guardar` -> `AutoService.guardarConImagen` -> `AutoRepositoryPort` / `AutoImagenRepositoryPort` -> adaptadores DAO -> MySQL o carpeta de fotos.

**Reportes:** `ReporteController.descargarPdf` obtiene el resumen mediante el caso de uso de reportes y llama a `servicio.pdf.ReportePdfGenerator`.

**Importante:** se conserva la base de datos `autorent_db` y el proyecto es compatible con NetBeans. Los archivos HTML estan en `src/main/resources/templates` y los estilos en `static/css/app.css`.

## Tercera unidad: API REST, microservicio y asistente con IA

**Qué decir en una frase:** AutoRent expone una API REST, y el asistente con IA es un microservicio aparte que conversa con Gemini y saca los datos reales de esa API.

1. **API REST** (`controlador/api`):
   - `ApiCatalogoController` publica `/api/autos`, la disponibilidad, `/cotizacion` y `/api/reglas` en JSON.
   - `ApiInternaController` publica las reservas del cliente solo para el microservicio, con la cabecera `X-Clave-Servicio`.
   - Demostrar en Postman: `GET /api/autos/1/cotizacion?desde=...&hasta=...`, un error de 31 días, y `/api/interno/...` sin clave (401).
2. **Microservicio** (`AutoRent-Asistente`, puerto 8081):
   - Proyecto Spring Boot independiente, sin base de datos y sin estado.
   - `AsistenteController` recibe el mensaje.
   - `AsistenteService` habla con Gemini mediante `GeminiConversacionAdapter`.
   - Cuando Gemini pide una herramienta (`buscar_vehiculos`, `consultar_mis_reservas`...), `AutoRentApiAdapter` consulta la API de AutoRent.
3. **Integración**:
   - En AutoRent, `AsistenteAlquilerController` usa el puerto `AsistenteRemotoPort`.
   - El adaptador `AsistenteMicroservicioAdapter` hace el POST al microservicio con el usuario de la sesión.
   - El navegador nunca habla directo con el microservicio ni con Gemini.
4. **Seguridad**:
   - La IA no inventa precios ni disponibilidad: los calcula `BuscadorAlquiler` con datos de la API.
   - Una reserva ajena la rechaza AutoRent (`ConsultaReservaUseCase`) aunque Gemini la pida.
   - Las claves están solo en variables de entorno.
5. **Tolerancia a fallos**:
   - Sin Gemini responde el *Asistente local*.
   - Sin microservicio, el chat dice *Asistente no disponible* y todo lo demás sigue funcionando.
   - Conviene demostrarlo apagando el microservicio.

Para la demo del chat: una búsqueda con presupuesto, pedir otra alternativa, consultar las reservas de la cuenta y preguntar por el anticipo o la cancelación.
