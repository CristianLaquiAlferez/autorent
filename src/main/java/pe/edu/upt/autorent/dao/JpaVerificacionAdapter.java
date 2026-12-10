package pe.edu.upt.autorent.dao;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.upt.autorent.dao.springdata.CodigoVerificacionJpaRepository;
import pe.edu.upt.autorent.dao.springdata.CorreoVerificadoJpaRepository;
import pe.edu.upt.autorent.modelo.CodigoVerificacion;
import pe.edu.upt.autorent.modelo.PropositoCodigo;
import pe.edu.upt.autorent.modelo.entidad.CodigoVerificacionEntity;
import pe.edu.upt.autorent.modelo.entidad.CorreoVerificadoEntity;
import pe.edu.upt.autorent.repositorio.VerificacionRepositoryPort;
import java.time.LocalDateTime;
import java.util.Optional;
/** Adaptador DAO: guarda los códigos de verificación y el estado del correo con JPA. */

@Repository
@Transactional
public class JpaVerificacionAdapter implements VerificacionRepositoryPort {
    private final CodigoVerificacionJpaRepository codigos;
    private final CorreoVerificadoJpaRepository correos;

    public JpaVerificacionAdapter(CodigoVerificacionJpaRepository codigos, CorreoVerificadoJpaRepository correos) {
        this.codigos = codigos;
        this.correos = correos;
    }

    @Override public CodigoVerificacion guardar(CodigoVerificacion c) {
        CodigoVerificacionEntity e = c.id() == null ? new CodigoVerificacionEntity() : codigos.findById(c.id()).orElseGet(CodigoVerificacionEntity::new);
        e.setUsuarioId(c.usuarioId()); e.setProposito(c.proposito()); e.setCodigoHash(c.codigoHash());
        e.setCreadoEn(c.creadoEn()); e.setExpiraEn(c.expiraEn()); e.setIntentos(c.intentos()); e.setUsado(c.usado());
        return aDominio(codigos.save(e));
    }

    @Override @Transactional(readOnly = true)
    public Optional<CodigoVerificacion> ultimoVigente(Long usuarioId, PropositoCodigo proposito) {
        return codigos.findFirstByUsuarioIdAndPropositoAndUsadoFalseOrderByIdDesc(usuarioId, proposito).map(JpaVerificacionAdapter::aDominio);
    }

    @Override public void anularPendientes(Long usuarioId, PropositoCodigo proposito) { codigos.anular(usuarioId, proposito); }

    @Override @Transactional(readOnly = true) public boolean correoVerificado(Long usuarioId) {
        return correos.findById(usuarioId).map(CorreoVerificadoEntity::isVerificado).orElse(true);
    }

    @Override public void marcarCorreo(Long usuarioId, boolean verificado) {
        CorreoVerificadoEntity e = correos.findById(usuarioId).orElseGet(CorreoVerificadoEntity::new);
        e.setUsuarioId(usuarioId);
        e.setVerificado(verificado);
        e.setVerificadoEn(verificado ? LocalDateTime.now() : null);
        e.setCambioDeCorreo(false);
        correos.save(e);
    }

    @Override public void marcarCambioDeCorreo(Long usuarioId) {
        CorreoVerificadoEntity e = correos.findById(usuarioId).orElseGet(CorreoVerificadoEntity::new);
        e.setUsuarioId(usuarioId);
        e.setVerificado(false);
        e.setVerificadoEn(null);
        e.setCambioDeCorreo(true);
        correos.save(e);
    }

    @Override @Transactional(readOnly = true) public boolean ingresoBloqueado(Long usuarioId) {
        return correos.findById(usuarioId).map(e -> !e.isVerificado() && !e.isCambioDeCorreo()).orElse(false);
    }

    private static CodigoVerificacion aDominio(CodigoVerificacionEntity e) {
        return new CodigoVerificacion(e.getId(), e.getUsuarioId(), e.getProposito(), e.getCodigoHash(),
                e.getCreadoEn(), e.getExpiraEn(), e.getIntentos(), e.isUsado());
    }
}
