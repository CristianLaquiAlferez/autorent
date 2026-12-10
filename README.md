# AutoRent - Proyecto Spring Boot para Apache NetBeans

Sistema de alquiler de vehiculos en **Java 17 + Spring Boot 3.5.6 + Thymeleaf + MySQL**.
El codigo esta distribuido en **seis paquetes principales**, con comentarios breves para explicar las responsabilidades de cada clase y las reglas de negocio.

## Arquitectura hexagonal adaptada a seis paquetes

```
pe.edu.upt.autorent
|-- AutoRentApplication.java       Entrada principal
|-- modelo/                        Objetos del dominio y entidades JPA
|   `-- entidad/                   Entidades con atributos, getters y setters
|-- conexion/                      Configuracion y acceso a MySQL
|   |-- ConexionMySQLConfig.java
|   |-- seguridad/                 Autenticacion y permisos
|   `-- inicializacion/            Datos de demostracion si no existen
|-- repositorio/                   Puertos de salida (interfaces de persistencia)
|-- dao/                           Adaptadores de los puertos y consultas JPA
|   |-- springdata/                Interfaces JpaRepository
|   |-- archivos/                  Almacenamiento de fotografias
|   `-- seguridad/                 Implementacion de BCrypt
|-- servicio/                      Reglas y casos de uso
|   |-- contrato/                  Puertos de entrada (interfaces de casos de uso)
|   `-- pdf/                       Generador de reportes PDF
`-- controlador/                   Peticiones HTTP y vistas HTML
    `-- formulario/                Datos de formularios
```

**Recorrido de una peticion:**
`HTML -> controlador -> servicio.contrato -> servicio -> repositorio -> dao -> MySQL`.
Las interfaces de `repositorio` no conocen JPA ni SQL; los adaptadores de `dao` implementan sus contratos. `modelo` define las reglas y datos del negocio; las entidades JPA de `modelo.entidad` se convierten con `JpaMapper`.

## Abrir en Apache NetBeans

1. Extrae el ZIP y abre la carpeta **AutoRent** desde **File > Open Project**.
2. Inicia **MySQL en XAMPP**. Mantiene la base de datos existente `autorent_db`; no importes ni borres datos.
3. Comprueba `src/main/resources/application.properties`:
   - URL: `jdbc:mysql://localhost:3306/autorent_db`
   - Usuario: `root`
   - Contrasena: vacia (ajustala si tu MySQL tiene clave)
4. Ejecuta **Clean and Build** y luego **Run**.
5. Abre `http://localhost:8080`.

La configuracion `spring.jpa.hibernate.ddl-auto=update` conserva las tablas existentes y aplica cambios compatibles cuando hacen falta. Se recomienda hacer una copia de seguridad antes de cualquier actualizacion.

## Cuentas de demostracion

| Rol | Usuario | Contrasena |
|---|---|---|
| Administrador | `admin` | `Admin123*` |
| Trabajador | `trabajador` | `Trabajador123*` |
| Cliente | `cliente` | `Cliente123*` |

Los usuarios de prueba solo se crean si aun no existen. En Railway las contrasenas de estas tres cuentas
se toman de las variables `CLAVE_ADMIN`, `CLAVE_TRABAJADOR` y `CLAVE_CLIENTE` (no se publican en el repositorio).
Se puede ingresar con el usuario o con el correo de la cuenta.

## Funciones conservadas

- Gestion de usuarios, clientes, roles y acceso por permisos.
- Catalogo, administracion y mantenimiento de vehiculos.
- Fotos mediante URL o seleccion de archivo JPG, PNG o WEBP (hasta 5 MB).
- Reservas en linea y presenciales, anticipo minimo del 20 %, pagos en efectivo, Yape, tarjeta Visa/Mastercard (pasarela de prueba) o PayPal Sandbox.
- Boleta electronica por cada pago y nota de credito por cada devolucion (modo de prueba o Nubefact).
- Tareas automaticas: pagos en linea abandonados, reservas vencidas sin pago y clientes no presentados.
- Confirmacion de pagos, entregas, recepciones, cancelaciones y devoluciones.
- Reportes con indicadores y descarga del historial completo en PDF.
- Validacion peruana: contactos de 6 a 9 digitos y celulares/Yape de 9 digitos empezando por 9.

Las imagenes subidas se almacenan por defecto en `${user.home}/AutoRent/imagenes` y no se pierden al sustituir el proyecto, siempre que se conserve esa carpeta.

## Pruebas

Los tests JUnit se encuentran en `src/test/java` y se ejecutan con **Clean and Build**. Cubren reglas del alquiler, archivos, telefonos, PDF, arranque de Spring Boot y flujos HTTP/JPA/Security con H2 en memoria.

El proyecto tiene 102 pruebas JUnit y todas pasan con **Clean and Build** en NetBeans. El detalle está en `docs/VERIFICACION.md`.

## Unidad 2: pagos, boletas y hosting

- `docs/INTEGRACIONES_PAGO_Y_BOLETAS.md`: tarjetas de prueba, cómo activar PayPal Sandbox y Nubefact.
- `docs/DESPLIEGUE_RAILWAY.md`: publicar la aplicación y MySQL en Railway.
- `database/autorent_db.sql`: script completo de la base de datos (8 tablas).

### Trazabilidad de cada operación

- **Detalle de la reserva** (`/mis-reservas/{id}` para el cliente, `/operaciones/reservas/{id}` para el personal):
  datos del alquiler, resumen económico (total, pagado, devuelto, saldo), pagos con quién los registró y quién los
  confirmó o rechazó, boletas y notas de crédito, devoluciones con su código de operación y la línea de tiempo completa.
  Se puede imprimir o guardar como PDF.
- **Bitácora** (`historial_reservas`): cada paso queda anotado con fecha, usuario, estado anterior y nuevo, y detalle.
  Las acciones automáticas (vencimientos, pasarela, facturación) se firman como `SISTEMA`.
- **Caja** (`/operaciones/caja`): historial de pagos con filtros por fecha, método y estado, y total por método.
- **Reglas que cierran huecos:** motivo obligatorio para rechazar un pago o anular una reserva; devolución completada
  solo con código de operación; entrega y recepción con kilometraje, combustible y estado del auto; cargos por daños
  con concepto; un cliente con deuda no puede reservar ni ser desactivado; tampoco con reservas en curso.

## Unidad 3 · API REST, microservicios y asistente virtual con IA

La unidad 3 agrega tres piezas que funcionan juntas:

1. **API REST** en `/api/**` (JSON, se prueba con Postman). Tiene una parte pública con catálogo, disponibilidad,
   cotización y reglas. Tiene otra interna, protegida con clave de servicio, para el microservicio. Ver `docs/API_REST.md`.
2. **Microservicio `AutoRent-Asistente`**: un segundo proyecto Spring Boot (puerto 8081) con el asistente.
   Se comunica con AutoRent solo por la API REST. Ver `docs/MICROSERVICIOS.md`.
3. **Asistente virtual con IA (Gemini)**, que vive dentro del microservicio. Se describe a continuación.


El asistente aparece en Inicio y Vehículos al ingresar con una cuenta de cliente. Ya no se limita a recomendar autos: es un chat de atención que puede:

- Interpretar solicitudes en lenguaje natural y recomendar vehículos por fecha, duración, modelo y presupuesto.
- Consultar disponibilidad real con las reservas y mantenimientos registrados en MySQL.
- Calcular tarifa diaria, costo total y anticipo mínimo del 20 %, y proponer alternativas cuando no alcanza el presupuesto.
- Consultar las reservas del cliente autenticado, sus estados, pagos confirmados y saldo pendiente.
- Abrir el detalle de una reserva propia y dirigir al cliente a Mis reservas.
- Explicar las políticas configuradas de anticipos, pagos, cancelaciones, devoluciones y plazos.
- Mantener el contexto de la conversación y permitir iniciar una conversación nueva.

La integración usa **Gemini Function Calling**: el modelo decide qué consulta necesita y Spring Boot ejecuta únicamente las herramientas permitidas. El backend valida fechas, precios, disponibilidad y propiedad de las reservas; Gemini no inventa esos datos. El asistente no confirma pagos, no cancela ni registra reservas directamente. Para reservar, el cliente abre el formulario normal y AutoRent vuelve a validar la disponibilidad.

### Activar Gemini en NetBeans (Windows)

1. Crea una clave en [Google AI Studio](https://aistudio.google.com/apikey).
2. En Windows busca **Editar las variables de entorno de tu cuenta**. En **Variables de usuario → Nueva** crea:
   - **GEMINI_API_KEY**, con tu clave como valor.

   La clave entre servicios (la usan AutoRent y el microservicio para reconocerse) va en `config/application.properties`
   de cada proyecto, con el mismo valor; esa carpeta no se sube a GitHub. En Railway se usa la variable `AUTORENT_CLAVE_SERVICIO`.
   Nunca pongas claves en el código ni las compartas.
3. Cierra NetBeans por completo y vuelve a abrirlo. Abre los dos proyectos, **AutoRent** y **AutoRent-Asistente**, e inicia MySQL en XAMPP.
   Ejecuta primero **AutoRent-Asistente** y luego **AutoRent**. Si ya usabas AutoRent en esta PC, puedes utilizar la misma base; no es necesario volver a importar el SQL.
4. Ingresa con una cuenta cliente. En la demo local puedes usar usuario **cliente**, contraseña **Cliente123*** si esa cuenta de demostración existe en tu base.
5. Abre **Asistente virtual IA** en Inicio o Vehículos. Cuando la API responda, el chat mostrará **IA · Gemini**. Si la clave de Gemini falta o el proveedor no responde, aparecerá **Asistente local** y seguirán disponibles las consultas locales básicas. Si el microservicio está apagado, aparecerá **Asistente no disponible** y el resto de AutoRent funciona normalmente.

El modelo predeterminado es `gemini-3.5-flash-lite` (si no responde a tiempo, se reintenta una vez y luego responde el modo local). Puedes cambiarlo mediante la variable de entorno **GEMINI_MODEL**. La clave se lee al iniciar Spring Boot, por lo que debes reiniciar el proyecto después de modificarla.

### Pruebas para la exposición

- **Búsqueda:** «Quiero un auto para mañana por 3 días y tengo S/ 350 en total». Si falta algún dato, el asistente pregunta antes de consultar la flota.
- **Alternativas:** «¿Tienes otra opción?» o «el presupuesto no importa». El asistente conserva o elimina filtros según lo que pidas.
- **Reserva:** «Quiero consultar mis reservas». El asistente muestra únicamente las reservas de la cuenta que inició sesión.
- **Saldo:** «¿Cuánto me falta pagar?». El asistente consulta los pagos confirmados y calcula el saldo con los datos del sistema.
- **Políticas:** «¿Cómo funciona la cancelación?» o «¿cuánto es el anticipo?». Las respuestas se basan en las reglas registradas en AutoRent.
- **Privacidad:** intenta consultar una reserva que no pertenece a la cuenta. El backend debe rechazar el acceso aunque se conozca el número.

El chat utiliza el endpoint de Interactions de Gemini para mantener el contexto y ejecutar herramientas del backend. Gemini recibe los mensajes y los datos mínimos de vehículo/reserva necesarios para responder; no se envían contraseñas, DNI, teléfonos ni datos de tarjeta. En el modo local, la aplicación conserva búsqueda básica y respuestas de políticas; la consulta conversacional avanzada de Gemini requiere una clave válida y conexión a Internet. Esta versión es de chat escrito: no incluye voz ni registro automático de tickets de soporte.

## Unidad 3 · Seguridad de cuentas, Telegram y conexiones

### Arquitectura desplegada (Railway)

```
                 Internet (navegador, Postman, Telegram)
                                │ HTTPS
                ┌───────────────▼────────────────┐
                │  AutoRent (Spring Boot, 8080)  │  web + API REST /api/** + webhook del bot
                │  hexagonal: modelo · repositorio (puertos) · dao (adaptadores) · servicio · controlador · conexion
                └───┬───────────┬───────────┬────┘
   red privada      │           │           │  HTTPS (adaptadores de salida)
   X-Clave-Servicio │           │           ├── PayPal Sandbox · Nubefact (SUNAT) · Brevo (correo)
┌───────────────────▼──┐   ┌────▼─────┐     └── Google (OAuth + reCAPTCHA) · Telegram Bot API
│ AutoRent-Asistente   │   │  MySQL   │
│ (8081, IA con Gemini)│   │ (volumen)│
└──────────────────────┘   └──────────┘
```

- El microservicio del asistente **no es público**: solo AutoRent lo llama por la red privada de Railway, con la
  cabecera `X-Clave-Servicio`. Desde internet, `/api/interno/**` responde 401 sin esa clave.
- Cada integración externa es un **adaptador** detrás de un **puerto** (`repositorio/*Port`). Sin su variable de
  entorno, la función queda apagada y el resto del sistema sigue igual.

### Funciones nuevas

| Función | Variables | Cómo se usa |
|---|---|---|
| Captcha "No soy un robot" (reCAPTCHA v2) en ingreso, registro y recuperación | `RECAPTCHA_SITE_KEY`, `RECAPTCHA_SECRET_KEY` | Se valida en el servidor antes de revisar la contraseña |
| Ingreso y registro con Google | `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Si el Gmail ya tiene cuenta entra directo; si no, completa DNI y celular |
| Código de 6 dígitos por correo (verificar cuenta y recuperar contraseña) | `BREVO_API_KEY`, `CORREO_REMITENTE` | Vence en 10 min, 5 intentos, se guarda cifrado (BCrypt) |
| Avisos por Telegram | `TELEGRAM_BOT_TOKEN` | Mis datos → Vincular Telegram (enlace de un solo uso, 15 min) |
| Ingreso con usuario **o** correo | — | Siempre activo |
| Página **Conexiones** del administrador | — | Admin → Conexiones: Conectado / Sin configurar / Error |
| Pagos solo en efectivo (sucursal) y PayPal (en línea, con cuenta o tarjeta) | — | Yape y la tarjeta simulada se eliminaron del código; `YAPE`, `TARJETA` y `YAPE_EN_LINEA` quedan en el enum solo para leer pagos antiguos |

### Bot de Telegram

1. En Telegram, habla con **@BotFather** → `/newbot` → elige nombre y usuario (debe terminar en `bot`).
2. Copia el token en la variable `TELEGRAM_BOT_TOKEN` del servicio `autorent` en Railway y despliega.
3. Al arrancar, AutoRent registra solo su webhook (`/api/telegram/webhook`, protegido con una cabecera secreta).
4. El cliente entra a **Mis datos → Vincular Telegram**, pulsa **Iniciar** en el bot y queda vinculado.

El bot avisa: reserva creada, pago confirmado o rechazado, entrega, recepción, cargo adicional, cancelación,
vencimiento, no presentado y devoluciones de dinero. Además envía recordatorios el día anterior al recojo y a la
devolución (una sola vez cada uno). Comandos: `/reservas` y `/desvincular`.

### Series de comprobantes

Con Nubefact se usan las series registradas en la cuenta de Nubefact (en la cuenta demo, `BBB1`). Para usar
`B001` (boletas) y `BC01` (notas de crédito) primero hay que crear esas series en el panel de Nubefact y después
definir `NUBEFACT_SERIE_BOLETA=B001` y `NUBEFACT_SERIE_NOTA=BC01`. En el modo de prueba interno ya se usan B001 y BC01.
