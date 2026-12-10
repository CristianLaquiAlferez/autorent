package pe.edu.upt.autorent.dao.correo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pe.edu.upt.autorent.repositorio.CorreoPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Adaptador de correo con Brevo (API HTTPS). Railway bloquea el SMTP en los planes Trial y Hobby, por eso
 * los correos se envían por HTTPS. Sin BREVO_API_KEY no envía nada y el código se muestra en la consola
 * (modo de prueba en la PC).
 */
@Component
public class BrevoCorreoAdapter implements CorreoPort {
    private static final Logger log = LoggerFactory.getLogger(BrevoCorreoAdapter.class);
    private static final String ENDPOINT = "https://api.brevo.com/v3/smtp/email";

    private final String clave;
    private final String remitente;
    private final String nombreRemitente;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();

    public BrevoCorreoAdapter(ObjectMapper json,
            @Value("${autorent.correo.brevo-clave:}") String clave,
            @Value("${autorent.correo.remitente:}") String remitente,
            @Value("${autorent.correo.nombre-remitente:AutoRent Tacna}") String nombreRemitente) {
        this.json = json;
        this.clave = clave == null ? "" : clave.strip();
        this.remitente = remitente == null ? "" : remitente.strip();
        this.nombreRemitente = nombreRemitente;
    }

    private volatile String ultimoEnvio;
    private volatile boolean ultimoEnvioFallo;

    @Override public String ultimoEnvio() { return ultimoEnvio; }
    @Override public boolean ultimoEnvioFallo() { return ultimoEnvioFallo; }

    private void anotarEnvio(boolean fallo, String texto) {
        ultimoEnvioFallo = fallo;
        ultimoEnvio = java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima"))
                .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm")) + " · " + texto;
    }

    @Override public boolean configurado() { return !clave.isBlank() && !remitente.isBlank(); }

    /** Convierte el HTML del correo en texto legible (saltos de línea en lugar de etiquetas). */
    static String textoPlano(String html) {
        return html.replaceAll("(?i)<br\\s*/?>|</(p|div|h[1-6]|tr|li)>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replaceAll("[ \t]+", " ")
                .replaceAll("\\s*\n\\s*", "\n")
                .strip();
    }

    @Override public void enviar(String para, String nombre, String asunto, String html) {
        if (!configurado()) {
            // Modo de prueba: no hay proveedor, se deja constancia en la consola de NetBeans.
            log.info("[CORREO SIMULADO] Para: {} | Asunto: {}\n{}", para, asunto, html.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").strip());
            return;
        }
        try {
            ObjectNode cuerpo = json.createObjectNode();
            cuerpo.putObject("sender").put("name", nombreRemitente).put("email", remitente);
            cuerpo.putArray("to").addObject().put("email", para).put("name", nombre == null || nombre.isBlank() ? para : nombre);
            cuerpo.put("subject", asunto);
            cuerpo.put("htmlContent", html);
            // Versión en texto plano y responder-a: los filtros de spam desconfían de los correos solo-HTML.
            cuerpo.put("textContent", textoPlano(html));
            cuerpo.putObject("replyTo").put("email", remitente).put("name", nombreRemitente);
            cuerpo.putArray("tags").add("autorent-codigo");
            HttpRequest solicitud = HttpRequest.newBuilder(URI.create(ENDPOINT))
                    .timeout(Duration.ofSeconds(15))
                    .header("api-key", clave)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(cuerpo)))
                    .build();
            HttpResponse<String> respuesta = http.send(solicitud, HttpResponse.BodyHandlers.ofString());
            if (respuesta.statusCode() / 100 != 2) {
                anotarEnvio(true, "Brevo rechazó el envío (HTTP " + respuesta.statusCode() + ")");
                log.warn("Brevo rechazó el correo a {}: HTTP {} {}", para, respuesta.statusCode(),
                        respuesta.body() == null ? "" : respuesta.body().substring(0, Math.min(300, respuesta.body().length())));
                throw new IllegalStateException("No se pudo enviar el correo en este momento. Inténtalo en unos minutos.");
            }
            anotarEnvio(false, "último correo enviado correctamente");
        } catch (IOException ex) {
            anotarEnvio(true, "no se pudo conectar con Brevo");
            log.warn("No se pudo conectar con Brevo: {}", ex.getMessage());
            throw new IllegalStateException("No se pudo enviar el correo en este momento. Inténtalo en unos minutos.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("El envío del correo fue interrumpido.");
        }
    }
}
