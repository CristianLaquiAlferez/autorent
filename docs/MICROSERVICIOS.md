# Arquitectura de microservicios (Unidad 3)

AutoRent quedó dividido en **dos aplicaciones Spring Boot independientes** que se comunican por HTTP/JSON:

| Servicio | Carpeta | Puerto en la PC | Responsabilidad | Base de datos |
|---|---|---|---|---|
| **AutoRent** (sistema principal) | `AutoRent/` | 8080 | Pantallas web, reservas, pagos, boletas, reportes, **API REST** | MySQL `autorent_db` |
| **AutoRent-Asistente** (microservicio) | `AutoRent-Asistente/` | 8081 | Asistente virtual con IA (Gemini) y modo local | No tiene: pide los datos a la API de AutoRent |

```
 Navegador del cliente
        │  POST /reservas/asistente  (sesión + CSRF)
        ▼
 ┌──────────────────────┐   POST /api/asistente/conversaciones   ┌───────────────────────────┐
 │  AutoRent :8080      │ ─────────────────────────────────────► │ AutoRent-Asistente :8081  │
 │  (monolito hexagonal)│        cabecera X-Clave-Servicio       │ (microservicio IA)        │
 │                      │ ◄───────────────────────────────────── │                           │
 │  API REST /api/**    │   GET /api/autos, /api/autos/ocupacion │   ──► Gemini Interactions │
 │                      │   GET /api/interno/clientes/.../...    │       API (Google)        │
 └──────────┬───────────┘                                        └───────────────────────────┘
            ▼
       MySQL autorent_db
```

## Flujo de un mensaje

1. El cliente escribe en el chat (`static/js/asistente.js`). AutoRent valida su sesión, su rol CLIENTE y el token CSRF.
2. `AsistenteAlquilerController` llama al puerto `AsistenteRemotoPort`. El adaptador `AsistenteMicroservicioAdapter`
   (RestClient) envía al microservicio: usuario de la sesión, mensaje y estado de la conversación.
3. En el microservicio, `AsistenteService` envía el mensaje a Gemini (`GeminiConversacionAdapter`, Function Calling).
4. Gemini pide una herramienta, por ejemplo `buscar_vehiculos`. El microservicio la ejecuta con datos reales que pide a la
   API REST de AutoRent (`AutoRentApiAdapter`): autos, ocupación y reservas del cliente.
5. Gemini redacta la respuesta. El microservicio devuelve el texto, las tarjetas y el nuevo estado.
6. AutoRent guarda el estado en la sesión del servidor y envía al navegador solo lo que se muestra.

## Por qué es un microservicio

- **Despliegue independiente:** es otro proyecto Maven con su propio `pom.xml`, su `Dockerfile` y su propio servicio en Railway.
  Se puede apagar o actualizar sin tocar AutoRent. Si el asistente está caído, AutoRent sigue funcionando y el chat
  muestra "Asistente no disponible".
- **Una sola responsabilidad:** la conversación con IA. No conoce MySQL ni JPA.
- **Sin estado (stateless):** no guarda sesiones. El estado de la conversación viaja en cada petición. Así se podrían
  levantar varias copias detrás de un balanceador.
- **Comunicación por API REST** con JSON y autenticación entre servicios (`X-Clave-Servicio`).
- **Su propio modelo:** `Auto`, `PeriodoOcupado` y `ResumenReserva` son copias de lo que publica la API, no las entidades de AutoRent.

## Paquetes del microservicio (misma organización que AutoRent)

| Paquete | Clases |
|---|---|
| `conexion` | `ConfiguracionGeneral` (reloj Lima, registro del filtro), `ClaveServicioFilter` |
| `controlador` | `AsistenteController` (`POST /api/asistente/conversaciones`, `GET /api/estado`), `ErroresAdvice` |
| `servicio` | `AsistenteService`, `contrato/AsistenteUseCase` |
| `repositorio` (puertos) | `AsistenteConversacionPort` (IA), `AutoRentApiPort` (datos) |
| `dao` (adaptadores) | `ia/GeminiConversacionAdapter`, `autorent/AutoRentApiAdapter` |
| `modelo` | `BuscadorAlquiler`, `InterpreteLocal`, `Criterios`, `ContextoOfertas`, `EstadoConversacion`, `ReglasAlquiler`, DTOs |

## Variables de entorno

| Variable | AutoRent | Asistente | Para qué |
|---|---|---|---|
| `AUTORENT_CLAVE_SERVICIO` | ✅ | ✅ | La **misma** clave larga en ambos; autentica las llamadas entre servicios |
| `ASISTENTE_URL` | ✅ | | Dirección del microservicio (por defecto `http://localhost:8081`) |
| `AUTORENT_URL` | | ✅ | Dirección de AutoRent (por defecto `http://localhost:8080`) |
| `GEMINI_API_KEY` | | ✅ | Clave de Google AI Studio. Sin ella responde el modo local |
| `GEMINI_MODEL` | | opcional | Por defecto `gemini-3.5-flash-lite` |
| `GEMINI_MODEL_RESPALDO` | | opcional | Por defecto `gemini-3.6-flash`; se usa si el principal está saturado |

La clave entre servicios se puede dar de dos formas (Spring Boot acepta ambas):

- **En la PC (NetBeans):** en `config/application.properties` de cada proyecto, que está en `.gitignore` y **no se sube a GitHub**.
  - `AutoRent/config/application.properties`: `autorent.servicio.clave=...`
  - `AutoRent-Asistente/config/application.properties`: `asistente.autorent.clave-servicio=...` (el **mismo** valor).
- **En Railway:** como variable de entorno `AUTORENT_CLAVE_SERVICIO` en los dos servicios.

Ninguna clave se escribe en el código fuente ni en `src/main/resources/application.properties`, que sí se sube a GitHub.
`GEMINI_API_KEY` siempre va como variable de entorno (de Windows en la PC, de Railway en la nube).

## Ejecutar los dos en NetBeans (Windows)

1. Clave entre servicios: comprobar que `config/application.properties` exista en **los dos** proyectos con el mismo valor
   (ver la sección anterior). Si falta, crearla con una frase larga inventada, de 30 caracteres o más.
2. Variable de usuario de Windows (*Editar las variables de entorno de tu cuenta* > *Nueva*): `GEMINI_API_KEY` con la clave
   de Google AI Studio. Cerrar NetBeans por completo y volver a abrirlo para que lea la variable.
3. *File > Open Project*: abrir **AutoRent** y también **AutoRent-Asistente**. Son dos proyectos Maven.
4. Iniciar MySQL en XAMPP.
5. Ejecutar **AutoRent-Asistente** (clic derecho > *Run*). En la salida debe verse `Started AsistenteApplication` (puerto 8081).
   Comprobar en el navegador `http://localhost:8081/api/estado`; debe decir `"geminiConfigurado": true`.
6. Ejecutar **AutoRent** (puerto 8080), entrar como cliente y abrir **Asistente virtual IA**.
   - El chat muestra **IA · Gemini** si responde Gemini.
   - Muestra **Asistente local** si no hay clave de Gemini.
   - Muestra **Asistente no disponible** si el microservicio está apagado o la clave de servicio no coincide.

## Pruebas automáticas

- AutoRent: `ApiRestTest` (6 pruebas) más las pruebas anteriores del sistema.
- AutoRent-Asistente:
  - `AsistenteAlquilerTest`: búsqueda, presupuesto, mantenimiento y alternativas.
  - `AsistenteServiceTest`: Function Calling con Gemini y API simulados, y los respaldos.
  - `AsistenteControllerTest`: clave de servicio, validación y estado que va y vuelve.
