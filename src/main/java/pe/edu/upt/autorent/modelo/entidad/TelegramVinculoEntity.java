package pe.edu.upt.autorent.modelo.entidad;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Entidad JPA de la tabla telegram_vinculos: el chat de Telegram de cada cuenta que activó los avisos. */
@Entity
@Table(name = "telegram_vinculos")
public class TelegramVinculoEntity {
    public TelegramVinculoEntity() { }

    @Id private Long usuarioId;
    @Column(nullable = false, unique = true) private Long chatId;
    @Column(nullable = false) private LocalDateTime vinculadoEn;

    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public Long getChatId() { return chatId; }
    public void setChatId(Long chatId) { this.chatId = chatId; }
    public LocalDateTime getVinculadoEn() { return vinculadoEn; }
    public void setVinculadoEn(LocalDateTime vinculadoEn) { this.vinculadoEn = vinculadoEn; }
}
