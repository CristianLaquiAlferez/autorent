package pe.edu.upt.autorent.modelo.entidad;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Entidad JPA de la tabla correos_verificacion: estado de verificación del correo de cada cuenta creada desde
 * la Unidad 3. Las cuentas anteriores no tienen fila y se consideran verificadas (no se bloquea a nadie).
 */
@Entity
@Table(name = "correos_verificacion")
public class CorreoVerificadoEntity {
    public CorreoVerificadoEntity() { }

    @Id private Long usuarioId;
    @Column(nullable = false) private boolean verificado;
    private LocalDateTime verificadoEn;

    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public boolean isVerificado() { return verificado; }
    public void setVerificado(boolean verificado) { this.verificado = verificado; }
    public LocalDateTime getVerificadoEn() { return verificadoEn; }
    public void setVerificadoEn(LocalDateTime verificadoEn) { this.verificadoEn = verificadoEn; }
}
