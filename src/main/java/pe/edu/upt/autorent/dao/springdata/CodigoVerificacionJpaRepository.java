package pe.edu.upt.autorent.dao.springdata;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.upt.autorent.modelo.PropositoCodigo;
import pe.edu.upt.autorent.modelo.entidad.CodigoVerificacionEntity;
import java.util.Optional;
/** Repositorio Spring Data JPA de los códigos enviados por correo. */

public interface CodigoVerificacionJpaRepository extends JpaRepository<CodigoVerificacionEntity, Long> {
    Optional<CodigoVerificacionEntity> findFirstByUsuarioIdAndPropositoAndUsadoFalseOrderByIdDesc(Long usuarioId, PropositoCodigo proposito);
    @Modifying
    @Query("update CodigoVerificacionEntity c set c.usado = true where c.usuarioId = :u and c.proposito = :p and c.usado = false")
    int anular(@Param("u") Long usuarioId, @Param("p") PropositoCodigo proposito);
}
