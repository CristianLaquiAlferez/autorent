package pe.edu.upt.autorent.modelo.entidad;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import pe.edu.upt.autorent.modelo.PropositoCodigo;
import java.time.LocalDateTime;

/** Entidad JPA de la tabla codigos_verificacion: códigos enviados por correo (solo su hash). */
@Entity
@Table(name = "codigos_verificacion", indexes = @Index(name = "ix_codigo_usuario", columnList = "usuarioId, proposito"))
public class CodigoVerificacionEntity {
    public CodigoVerificacionEntity() { }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long usuarioId;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR) @Column(nullable = false, length = 30)
    private PropositoCodigo proposito;
    @Column(nullable = false, length = 100) private String codigoHash;
    @Column(nullable = false) private LocalDateTime creadoEn;
    @Column(nullable = false) private LocalDateTime expiraEn;
    @Column(nullable = false) private int intentos;
    @Column(nullable = false) private boolean usado;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public PropositoCodigo getProposito() { return proposito; }
    public void setProposito(PropositoCodigo proposito) { this.proposito = proposito; }
    public String getCodigoHash() { return codigoHash; }
    public void setCodigoHash(String codigoHash) { this.codigoHash = codigoHash; }
    public LocalDateTime getCreadoEn() { return creadoEn; }
    public void setCreadoEn(LocalDateTime creadoEn) { this.creadoEn = creadoEn; }
    public LocalDateTime getExpiraEn() { return expiraEn; }
    public void setExpiraEn(LocalDateTime expiraEn) { this.expiraEn = expiraEn; }
    public int getIntentos() { return intentos; }
    public void setIntentos(int intentos) { this.intentos = intentos; }
    public boolean isUsado() { return usado; }
    public void setUsado(boolean usado) { this.usado = usado; }
}
