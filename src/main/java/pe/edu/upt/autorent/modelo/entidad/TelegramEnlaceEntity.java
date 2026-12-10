package pe.edu.upt.autorent.modelo.entidad;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Entidad JPA de la tabla telegram_enlaces: enlaces de vinculación de un solo uso (vencen a los 15 minutos).
 * Se guarda el SHA-256 del enlace, nunca el enlace mismo.
 */
@Entity
@Table(name = "telegram_enlaces")
public class TelegramEnlaceEntity {
    public TelegramEnlaceEntity() { }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true, length = 64) private String tokenHash;
    @Column(nullable = false) private Long usuarioId;
    @Column(nullable = false) private LocalDateTime expiraEn;
    @Column(nullable = false) private boolean usado;

    public Long getId() { return id; }
    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public LocalDateTime getExpiraEn() { return expiraEn; }
    public void setExpiraEn(LocalDateTime expiraEn) { this.expiraEn = expiraEn; }
    public boolean isUsado() { return usado; }
    public void setUsado(boolean usado) { this.usado = usado; }
}
