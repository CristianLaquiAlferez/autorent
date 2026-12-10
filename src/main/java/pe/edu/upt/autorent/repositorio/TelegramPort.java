package pe.edu.upt.autorent.repositorio;

import java.util.Optional;

/** Puerto de salida hacia el bot de Telegram (API de bots de Telegram). */
public interface TelegramPort {
    /** ¿Hay token del bot configurado? */
    boolean configurado();
    /** Usuario público del bot (sin @), para armar el enlace t.me. Vacío si no hay token o Telegram no responde. */
    Optional<String> nombreBot();
    /** Envía un mensaje de texto a un chat. No lanza excepciones: si Telegram falla, solo se registra en el log. */
    void enviar(long chatId, String texto);
    /** Registra la dirección pública a la que Telegram enviará los mensajes del bot. */
    boolean registrarWebhook(String url, String secreto);
}
