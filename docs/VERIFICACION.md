# Verificación del proyecto

Comprobado con Apache NetBeans 25 (Clean and Build) y MySQL de XAMPP (MariaDB 10.4).

- **Pruebas JUnit:** 102 pruebas en `src/test/java`, todas correctas.

| Clase de prueba | Pruebas | Qué comprueba |
|---|---|---|
| `ReglasAlquilerTest` | 9 | Días, anticipo del 20 %, regla de 24 horas, máximo 30 días y 180 de anticipación, días de retraso |
| `ReservaServiceConsultasTest` | 4 | Saldos, reservas cancelables y reintentos de pago |
| `PasarelaTarjetaSimuladaAdapterTest` | 5 | Luhn, marca, vencimiento, CVV, rechazos simulados, número enmascarado |
| `FacturacionTest` | 4 | JSON de Nubefact (boleta y nota de crédito), cadena QR de SUNAT, monto en letras |
| `FlujosDeNegocioTest` | 13 | Pago con tarjeta + boleta, reembolso + nota de crédito, saldo en línea, seguridad entre clientes, pagos abandonados, vencimiento, no presentados, devolución tardía, anulación por el personal, mantenimiento, pantallas y PDF |
| `TrazabilidadTest` | 6 | Historial completo de un alquiler, deuda por daños que bloquea nuevas reservas, rechazo con motivo y usuario, intento de tarjeta rechazada registrado, anulación con motivo, devolución con evidencia, caja y expediente con permisos |
| `RobustezTest` | 12 | PayPal de punta a punta (aprobado, monto distinto con devolución, rechazo, orden ajena, doble captura), 10 personas reservando el mismo auto a la vez, un cliente enviando 6 reservas a la vez (límite de 2 pendientes), dos trabajadores confirmando el mismo Yape a la vez, doble clic al pagar, boletas en paralelo sin huecos, reglas en sus bordes, retraso + daños, IGV en 20 000 montos, monto en letras, simulación aleatoria con verificación de coherencia |
| `AdaptadoresExternosTest` | 11 | PayPal y Nubefact contra un servidor que responde como los reales: token, dólares, captura, rechazos, credenciales malas, caídas, reembolso, nota de crédito y recuperación de una boleta ya registrada |
| `SeguridadWebTest` | 6 | Acceso por rol, CSRF, documentos ajenos, inyección de HTML, cuenta desactivada, datos mal formados sin error 500 |
| `FormulariosTest` | 5 | Límites de fechas y anticipo en cada formulario, reglas de registro y de autos iguales a las del servidor, formulario que conserva lo escrito si hay error, ilustración de vehículos, patrones válidos en navegadores actuales |
| `TelefonoPeruTest` | 2 | Celulares y teléfonos peruanos |
| `ArchivoImagenesTest` | 2 | Guardado y lectura de fotos de vehículos |
| `ReportePdfTest` | 1 | PDF de reportes |
| `AutoRentApplicationTests` | 1 | Arranque de Spring Boot |
| `AutoRentIntegracionTest` | 21 | Pantallas, seguridad por rol y flujos con Yape y efectivo (HTTP + JPA sobre H2) |

- `FlujosDeNegocioTest` no usa `@Transactional`: cada operación se guarda de verdad, para que también se
  prueben los pasos posteriores (boleta, reembolso, nota de crédito). Usa un reloj ajustable para
  "adelantar el tiempo" y probar las tareas automáticas sin esperar.
- **Base de datos:** no se borra ni se recrea. Al arrancar, Spring Boot agrega las columnas nuevas
  (`pagos.detalle`, `pagos.procesado_por`, `pagos.observacion`, `devoluciones.codigo_operacion`) y las tablas
  `comprobantes` e `historial_reservas`. Las reservas creadas antes de esta versión no tienen bitácora; sus pagos y
  boletas sí se ven en el detalle. El script completo para una instalación nueva está en `database/autorent_db.sql`.

## Pruebas adicionales realizadas

- **Simulación aleatoria ampliada:** la simulación de `RobustezTest` se ejecutó con 20 semillas distintas
  (unas 8 000 operaciones al azar: reservas, pagos buenos y malos, Yape validados y rechazados, entregas,
  recepciones con daños, cancelaciones, anulaciones, vencimientos y no presentados). En todas se cumplieron
  las reglas de coherencia: nunca se cobra más del total ni se devuelve más de lo cobrado, cada pago confirmado
  tiene exactamente una boleta y cada devolución su nota de crédito, la numeración no tiene huecos, ningún auto
  tiene reservas cruzadas y el historial de cada reserva termina en su estado actual.
  Para repetirla: `-Dautorent.simulacion.semillas=20`.
- **Recorrido en navegador real (Chrome):** 14 pasos del guion de la exposición con cliente, trabajador y
  administrador, verificando cada pantalla, sin errores de JavaScript, más la vista en celular.
- **Código QR de las boletas:** se leyó con un lector de QR y contiene la cadena en el orden de SUNAT
  (RUC | 03 | serie | número | IGV | total | fecha | tipo doc. | DNI | hash).

## Falla de concurrencia encontrada en MySQL y corregida

La prueba de carga sobre la versión publicada (MySQL 9 en Railway) mostró que 10 solicitudes simultáneas
para el mismo auto y fechas creaban 10 reservas. Causa: MySQL usa por defecto REPEATABLE READ, que toma una
"foto" de los datos en la primera lectura de la transacción; la verificación de cruce, hecha después del
candado, leía esa foto vieja. Las pruebas no lo detectaban porque H2 usa READ COMMITTED.

Corrección:
- Los servicios que toman candados usan `@Transactional(isolation = Isolation.READ_COMMITTED)`
  (también configurado en `spring.datasource.hikari.transaction-isolation`).
- Al crear una reserva se bloquea también al cliente, para que el límite de reservas pendientes y la regla
  de deuda no se puedan saltar con solicitudes simultáneas.
- Al tomar un candado se vacía la memoria de JPA, para que todo lo leído después venga de la base de datos.

Las pruebas de concurrencia y la simulación de 20 semillas se ejecutan ahora en los dos modos
(READ COMMITTED y REPEATABLE READ) y pasan en ambos.

## Validaciones en el navegador (revisión de formularios)

Se revisaron todos los formularios para que el navegador solo deje ingresar lo que el servidor acepta
(el servidor sigue validando todo). `static/js/validaciones.js` revisa cada fecha al elegirla, porque
Safari en iPhone no respeta `min`/`max` en su calendario. Comprobado en Chrome: 21 de 21 casos
(fechas pasadas, devolución entre 1 y 30 días, anticipo entre 20 % y 100 %, registro, mantenimiento,
formulario que conserva lo escrito tras un error, ilustraciones del catálogo).

## Unidad 3: API REST, microservicio y asistente IA (verificado el 09/12/2026)

Comprobado con **Java 17** y **MariaDB 10.11** (la misma familia de base que usa XAMPP), con los dos servicios
corriendo a la vez: AutoRent en 8080 y AutoRent-Asistente en 8081.

- **Pruebas JUnit:** AutoRent **225** correctas; AutoRent-Asistente **20** correctas (3 nuevas para fechas relativas).
- **Scripts SQL:** `autorent_db.sql` y `autorent_db_completa.sql` se importan sin errores en una base vacía.
- **Base antigua con columnas ENUM:** al arrancar, AutoRent las convierte solas a VARCHAR (Hibernate y `AjusteEsquemaMySql`).
  Es la corrección pendiente de Railway: se aplica sola al desplegar esta versión.
- **Prueba integral por HTTP (64 casos):**
  - API pública: catálogo, detalle, 404 en JSON, disponibilidad, ocupación, cotización (total = tarifa x días);
    errores 400 en JSON para 31 días, fechas invertidas, pasadas o mal escritas; POST y DELETE bloqueados.
  - API interna: 401 sin clave, con clave errónea o vacía; filtros de reservas; reserva ajena rechazada
    (`400 Esa reserva no pertenece a su cuenta`).
  - Microservicio directo: 401 sin clave; 400 con mensaje vacío, JSON roto o mensaje gigante; estado manipulado sin error 500.
  - Chat web: bloqueado sin sesión, sin token CSRF y para el rol TRABAJADOR; 21 mensajes distintos (presupuestos, alternativas,
    fechas imposibles, 60 días, pasado, 2 años, montos negativos, HTML, SQL, emojis, intento de pedir reservas ajenas);
    mensajes vacíos o de más de 500 caracteres rechazados; reiniciar conversación.
- **Fallos:** microservicio apagado, clave distinta o sin clave → *Asistente no disponible*; AutoRent caído visto desde el
  microservicio → mensaje claro; error de Gemini → *Asistente local · Gemini no disponible*. En todos, el resto de AutoRent sigue funcionando.
- **Navegador (Chrome):** 33 pantallas por rol (anónimo, cliente, trabajador, administrador) sin errores de JavaScript; los accesos
  no permitidos muestran *Acceso denegado*; un cliente no puede abrir la reserva de otro; el chat funciona en la página.

Corregido durante esta verificación (modo local del asistente):
- «del 20 al 23 del próximo mes», «este mes» y «dentro de 2 semanas / un mes / 2 años» ahora se entienden
  (antes conservaba la fecha anterior sin avisar).
- «para ayer» ahora responde que la fecha ya pasó.
- Tiempo máximo por llamada a Gemini: 20 s (4 llamadas = 80 s, menos que los 90 s que espera AutoRent), para que una demora
  de Gemini termine en el modo local y no en *Asistente no disponible*.

**Falta comprobar (requiere las claves y la cuenta del equipo):**
1. Gemini real: crear `GEMINI_API_KEY`, abrir `http://localhost:8081/api/estado` (`geminiConfigurado: true`) y ver **IA · Gemini** en el chat
   con los mensajes de `ASISTENTE_IA.md`.
2. Railway: desplegar AutoRent-Asistente (sección 7 de `DESPLIEGUE_RAILWAY.md`) y repetir la prueba del chat en la dirección pública.
3. Casos por tiempo en Railway con la cuenta de trabajador: devolución tardía, NO_PRESENTADO y VENCIDA.

### Prueba con Gemini real en la PC (09/12/2026, tarde)

Con la clave en `AutoRent-Asistente/config/application.properties`, MySQL de XAMPP y los dos proyectos ejecutados desde NetBeans:

- `http://localhost:8081/api/estado` → `geminiConfigurado: true`; el chat muestra **IA · Gemini**.
- Conversación probada desde la ventana del chat: búsqueda con presupuesto (Swift S/ 300, Rio S/ 330), subir presupuesto
  (agrega Corolla S/ 450), reservas del cliente (4 canceladas, coincide con *Mis reservas*), pedido de una reserva ajena
  (se niega), "para ayer" (explica que ya pasó), plazo de cancelación (24 h, coincide con `/api/reglas`).
- Tiempos con `gemini-3.5-flash-lite`: entre 4 y 15 segundos por mensaje.

Problemas encontrados y corregidos en esta prueba:
1. El cliente HTTP/2 de Java se quedaba esperando respuestas de Google → el adaptador usa **HTTP/1.1**.
2. Gemini 3 razona en nivel `high` por defecto y tardaba demasiado → se envía `thinking_level: low` (recomendado por Google para chat).
3. `gemini-3.8-flash` respondía HTTP 503 (demanda alta) o no contestaba → modelo principal **gemini-3.5-flash-lite**
   (2 a 5 s por mensaje). Si una llamada no responde en 14 s se **reintenta una vez**; si vuelve a fallar responde el
   modo local. (`gemini-3.6-flash` se probó como respaldo y no respondió nunca, por eso ya no se usa.)
4. Gemini respondía con Markdown y el chat mostraba los asteriscos → se le pide texto plano y `asistente.js` muestra
   saltos de línea y negritas de forma segura (sin `innerHTML`).
5. Los errores de conexión o tiempo con Gemini no se registraban → ahora aparecen como `WARN` en la salida de NetBeans.
6. Tiempos: 14 s por llamada a Gemini (con un reintento) y 120 s de espera en AutoRent, para que siempre responda la IA o el modo local.
