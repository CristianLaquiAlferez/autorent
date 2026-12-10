# AutoRent: guía para mejorar el diseño (interfaz)

Este archivo es para la persona del grupo que trabaje el diseño, y para su Claude. Pásale este archivo a Claude al empezar.

## Qué es el proyecto

- **AutoRent:** sistema de alquiler de autos (Tacna). Usa Spring Boot 3.5, Java 17, Thymeleaf, Spring Security y MySQL.
- **Repositorio:** github.com/CristianLaquiAlferez/autorent. Cada cambio en la rama `main` se publica solo en Railway:
  https://autorent-production-5aa64c61.up.railway.app
- **Asistente:** es un microservicio aparte (repositorio AutoRent-Asistente). El diseño no lo necesita.

## Dónde está la interfaz (lo único que hay que tocar para el diseño)

- `src/main/resources/static/css/app.css`: todo el estilo (unas 700 líneas).
- `src/main/resources/templates/`: las 34 pantallas en HTML con Thymeleaf.
  - `fragments/`: barra de navegación, alertas y partes comunes. Conviene empezar por aquí.
  - `inicio.html`, `autos/`, `reservas/`, `pagos/` y `auth/` (login, registro, verificar correo, recuperar).
  - `operaciones/`, `admin/` (incluye Conexiones), `reportes/` y `usuarios/` (incluye "Mis datos" con el panel de Telegram).
- `src/main/resources/static/js/`: hay 3 scripts.
  - `asistente.js`: el chat del asistente.
  - `validaciones.js` y `telefono-peru.js`: validan los formularios.

## Reglas para no romper nada (importante)

1. **No cambies** los atributos `th:field`, `th:action`, `name`, `th:if` ni `th:each`, ni las rutas de los formularios. El servidor depende de ellos. Cambia clases, estructura visual y CSS.
2. **No borres** estos elementos de las pantallas donde están:
   - el campo oculto CSRF que Thymeleaf agrega solo;
   - el bloque del captcha (`g-recaptcha`);
   - el botón "Continuar con Google";
   - el botón de PayPal en `pagos/checkout.html`.
3. **No toques** el código Java (`src/main/java`), salvo que haga falta y lo expliques.
4. **Sin librerías de internet nuevas** que la página cargue en cada visita. Si quieres una fuente, usa Google Fonts.
5. **Verifica antes de entregar.** Ejecuta `mvn test`: las 259 pruebas deben pasar, porque algunas revisan textos de las pantallas.
6. **Los secretos no van al repositorio.** No hay ninguno en él: las claves están en las variables de Railway. No las pidas ni las agregues.

## Cómo trabajar y devolver el resultado

### Opción A (recomendada): GitHub, sin pasar zips

1. **Cristian:** en GitHub, entra a autorent → Settings → Collaborators → Add people y agrega a tu compañero.
2. **Tu compañero:** abre Claude Code (claude.ai/code o la app de Claude), conecta su GitHub y elige el repositorio `autorent`. Luego le pide a Claude: "Lee GUIA_DISENO_PARA_CLAUDE.md, crea la rama `diseno` y mejora la interfaz".
   - Trabajar en la rama `diseno` no cambia la web publicada.
3. **Tu compañero:** al terminar, abre un Pull Request de `diseno` hacia `main`.
4. **Cristian:** en GitHub revisa el Pull Request y pulsa **Merge**. Railway publica el nuevo diseño solo, en unos 3 minutos.
5. **Muy importante:** antes de volver a usar `SUBIR_1_AutoRent_a_GitHub.bat`, actualiza tu carpeta `Unidad3\AutoRent` con lo que está en GitHub (Code → Download ZIP, y reemplazas la carpeta `src`).
   - SUBIR_1 copia tu carpeta encima del repositorio.
   - Si tu carpeta tiene la versión vieja, **borraría el diseño nuevo**.

### Opción B: con un zip

1. **Cristian:** comprime la carpeta `Unidad3\AutoRent`, sin `target` ni `config`, y se la pasa a su compañero.
2. **Tu compañero:** trabaja con su Claude y devuelve en un zip solo estas dos carpetas: `src/main/resources/templates` y `src/main/resources/static`.
3. **Cristian:** reemplaza esas dos carpetas en `Unidad3\AutoRent` y ejecuta `SUBIR_1_AutoRent_a_GitHub.bat`.
