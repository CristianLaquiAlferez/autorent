package pe.edu.upt.autorent.controlador.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.upt.autorent.servicio.contrato.TelegramUseCase;

/**
 * Webhook del bot: Telegram llama aquí con cada mensaje que recibe el bot.
 * Solo se acepta si trae la cabecera secreta registrada con setWebhook (nadie más puede usar esta ruta).
 * Siempre responde 200 a Telegram (si no, Telegram reintenta el mismo mensaje una y otra vez).
 */
@RestController
@RequestMapping("/api/telegram")
public class TelegramWebhookController {
    private static final Logger log = LoggerFactory.getLogger(TelegramWebhookController.class);
    private final TelegramUseCase telegram;

    public TelegramWebhookController(TelegramUseCase telegram) { this.telegram = telegram; }

    @PostMapping("/webhook")
    public ResponseEntity<Void> recibir(@RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secreto,
                                        @RequestBody(required = false) JsonNode actualizacion) {
        if (!telegram.secretoValido(secreto)) return ResponseEntity.status(403).build();
        try {
            JsonNode mensaje = actualizacion == null ? null : actualizacion.path("message");
            if (mensaje != null && mensaje.has("chat") && mensaje.has("text")
                    && "private".equals(mensaje.path("chat").path("type").asText())) {
                telegram.procesarMensaje(mensaje.path("chat").path("id").asLong(), mensaje.path("text").asText());
            }
        } catch (RuntimeException ex) {
            log.warn("No se pudo atender el mensaje de Telegram: {}", ex.getMessage());
        }
        return ResponseEntity.ok().build();
    }
}
