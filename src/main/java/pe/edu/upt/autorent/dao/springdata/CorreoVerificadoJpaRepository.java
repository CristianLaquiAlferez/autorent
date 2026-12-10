package pe.edu.upt.autorent.dao.springdata;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.upt.autorent.modelo.entidad.CorreoVerificadoEntity;
/** Repositorio Spring Data JPA del estado de verificación del correo de cada cuenta. */

public interface CorreoVerificadoJpaRepository extends JpaRepository<CorreoVerificadoEntity, Long> {
}
