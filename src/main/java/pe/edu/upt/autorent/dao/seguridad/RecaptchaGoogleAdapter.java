package pe.edu.upt.autorent.dao.seguridad;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pe.edu.upt.autorent.repositorio.CaptchaPort;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Adaptador de Google reCAPTCHA v2 ("No soy un robot"). La página muestra la casilla con la clave pública;
 * el servidor confirma la respuesta con la clave secreta en https://www.google.com/recaptcha/api/siteverify.
 * Cuando Google sospecha de un bot, muestra él mismo el desafío de imágenes (semáforos, autos, etc.).
 * Sin RECAPTCHA_SITE_KEY y RECAPTCHA_SECRET_KEY el captcha queda desactivado.
 */
@Component
public class RecaptchaGoogleAdapter implements CaptchaPort {
    private static final Logger log = LoggerFactory.getLogger(RecaptchaGoogleAdapter.class);
    private static final String ENDPOINT = "https://www.google.com/recaptcha/api/siteverify";

    private final String claveSitio;
    private final String claveSecreta;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();

    public RecaptchaGoogleAdapter(ObjectMapper json,
            @Value("${autorent.captcha.clave-sitio:}") String claveSitio,
            @Value("${autorent.captcha.clave-secreta:}") String claveSecreta) {
        this.json = json;
        this.claveSitio = claveSitio == null ? "" : claveSitio.strip();
        this.claveSecreta = claveSecreta == null ? "" : claveSecreta.strip();
    }

    @Override public boolean activo() { return !claveSitio.isBlank() && !claveSecreta.isBlank(); }
    @Override public String claveSitio() { return claveSitio; }

    /** Envía una respuesta de prueba: si Google contesta "invalid-input-secret", la clave secreta está mal. */
    @Override public String probarConexion() {
        try {
            String formulario = "secret=" + URLEncoder.encode(claveSecreta, StandardCharsets.UTF_8) + "&response=prueba-conexion";
            HttpRequest solicitud = HttpRequest.newBuilder(URI.create(ENDPOINT)).timeout(Duration.ofSeconds(6))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(formulario)).build();
            JsonNode cuerpo = json.readTree(http.send(solicitud, HttpResponse.BodyHandlers.ofString()).body());
            return cuerpo.path("error-codes").toString().contains("invalid-input-secret") ? "Google rechazó la clave secreta." : null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return "Google no respondió.";
        } catch (Exception ex) {
            return "Google no respondió.";
        }
    }

    @Override public boolean verificar(String respuesta, String ipCliente) {
        if (!activo()) return true;
        if (respuesta == null || respuesta.isBlank() || respuesta.length() > 4000) return false;
        try {
            String formulario = "secret=" + URLEncoder.encode(claveSecreta, StandardCharsets.UTF_8)
                    + "&response=" + URLEncoder.encode(respuesta, StandardCharsets.UTF_8)
                    + (ipCliente == null ? "" : "&remoteip=" + URLEncoder.encode(ipCliente, StandardCharsets.UTF_8));
            HttpRequest solicitud = HttpRequest.newBuilder(URI.create(ENDPOINT))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(formulario))
                    .build();
            HttpResponse<String> r = http.send(solicitud, HttpResponse.BodyHandlers.ofString());
            JsonNode cuerpo = json.readTree(r.body());
            boolean valido = r.statusCode() == 200 && cuerpo.path("success").asBoolean(false);
            if (!valido) log.info("Captcha rechazado: {}", cuerpo.path("error-codes"));
            return valido;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception ex) {
            // Si Google no responde, se rechaza el intento (más seguro que dejar pasar a un posible bot).
            log.warn("No se pudo verificar el captcha con Google: {}", ex.getMessage());
            return false;
        }
    }
}
