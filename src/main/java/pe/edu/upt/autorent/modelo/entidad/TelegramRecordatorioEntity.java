package pe.edu.upt.autorent.modelo.entidad;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Entidad JPA de la tabla telegram_recordatorios: evita enviar dos veces el mismo recordatorio. */
@Entity
@Table(name = "telegram_recordatorios", uniqueConstraints = @UniqueConstraint(columnNames = {"reservaId", "tipo"}))
public class TelegramRecordatorioEntity {
    public TelegramRecordatorioEntity() { }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long reservaId;
    @Column(nullable = false, length = 30) private String tipo;
    @Column(nullable = false) private LocalDateTime enviadoEn;

    public Long getId() { return id; }
    public Long getReservaId() { return reservaId; }
    public void setReservaId(Long reservaId) { this.reservaId = reservaId; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public LocalDateTime getEnviadoEn() { return enviadoEn; }
    public void setEnviadoEn(LocalDateTime enviadoEn) { this.enviadoEn = enviadoEn; }
}
