package pe.edu.upt.autorent.repositorio;

import java.time.LocalDateTime;
import java.util.Optional;

/** Puerto de persistencia de Telegram: cuentas vinculadas, enlaces de un solo uso y recordatorios enviados. */
public interface TelegramRepositoryPort {
    Optional<Long> chatDe(Long usuarioId);
    Optional<Long> usuarioDelChat(long chatId);
    /** Vincula el chat a la cuenta. Un chat y una cuenta quedan con un solo vínculo. */
    void vincular(Long usuarioId, long chatId, LocalDateTime ahora);
    void desvincular(Long usuarioId);

    void guardarEnlace(String tokenHash, Long usuarioId, LocalDateTime expiraEn);
    /** Usa el enlace si existe, no se usó y no venció; devuelve la cuenta dueña. */
    Optional<Long> usarEnlace(String tokenHash, LocalDateTime ahora);
    void anularEnlaces(Long usuarioId);

    /** Registra el recordatorio; devuelve false si ya se había enviado (no se repite). */
    boolean marcarRecordatorio(Long reservaId, String tipo, LocalDateTime ahora);
}
