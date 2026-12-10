package pe.edu.upt.autorent.dao.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pe.edu.upt.autorent.repositorio.TelegramPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/**
 * Adaptador del bot de Telegram (https://core.telegram.org/bots/api) con el cliente HTTP de Java.
 * Sin TELEGRAM_BOT_TOKEN no hace nada (el resto del sistema funciona igual).
 * Los mensajes se envían en segundo plano (sendAsync): un aviso nunca demora una reserva ni un pago.
 */
@Component
public class TelegramBotAdapter implements TelegramPort {
    private static final Logger log = LoggerFactory.getLogger(TelegramBotAdapter.class);
    private final String token;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();
    private volatile String nombreBot;

    public TelegramBotAdapter(ObjectMapper json, @Value("${autorent.telegram.token:}") String token) {
        this.json = json;
        this.token = token == null ? "" : token.strip();
    }

    @Override public boolean configurado() { return !token.isBlank(); }

    @Override public Optional<String> nombreBot() {
        if (!configurado()) return Optional.empty();
        if (nombreBot == null) {
            try {
                JsonNode r = llamar("getMe", json.createObjectNode());
                if (r != null && r.path("ok").asBoolean()) nombreBot = r.path("result").path("username").asText(null);
            } catch (Exception ex) {
                log.warn("Telegram getMe falló: {}", ex.getMessage());
            }
        }
        return Optional.ofNullable(nombreBot);
    }

    @Override public void enviar(long chatId, String texto) {
        if (!configurado()) return;
        try {
            ObjectNode cuerpo = json.createObjectNode().put("chat_id", chatId).put("text", texto)
                    .put("disable_web_page_preview", true);
            http.sendAsync(solicitud("sendMessage", cuerpo), HttpResponse.BodyHandlers.ofString())
                    .thenAccept(r -> { if (r.statusCode() / 100 != 2) log.warn("Telegram rechazó el mensaje: HTTP {} {}", r.statusCode(), recortar(r.body())); })
                    .exceptionally(ex -> { log.warn("No se pudo enviar el mensaje de Telegram: {}", ex.getMessage()); return null; });
        } catch (Exception ex) {
            log.warn("No se pudo preparar el mensaje de Telegram: {}", ex.getMessage());
        }
    }

    @Override public boolean registrarWebhook(String url, String secreto) {
        if (!configurado()) return false;
        try {
            ObjectNode cuerpo = json.createObjectNode().put("url", url).put("secret_token", secreto)
                    .put("drop_pending_updates", true);
            cuerpo.putArray("allowed_updates").add("message");
            JsonNode r = llamar("setWebhook", cuerpo);
            boolean ok = r != null && r.path("ok").asBoolean();
            if (ok) log.info("Webhook de Telegram registrado en {}", url);
            else log.warn("Telegram no aceptó el webhook: {}", r);
            return ok;
        } catch (Exception ex) {
            log.warn("No se pudo registrar el webhook de Telegram: {}", ex.getMessage());
            return false;
        }
    }

    private JsonNode llamar(String metodo, ObjectNode cuerpo) throws Exception {
        HttpResponse<String> r = http.send(solicitud(metodo, cuerpo), HttpResponse.BodyHandlers.ofString());
        return json.readTree(r.body());
    }

    private HttpRequest solicitud(String metodo, ObjectNode cuerpo) throws Exception {
        return HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + token + "/" + metodo))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(cuerpo)))
                .build();
    }

    private static String recortar(String s) { return s == null ? "" : s.substring(0, Math.min(200, s.length())); }
}
