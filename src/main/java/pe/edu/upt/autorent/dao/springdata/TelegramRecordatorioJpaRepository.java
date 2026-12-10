package pe.edu.upt.autorent.dao.springdata;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.upt.autorent.modelo.entidad.TelegramRecordatorioEntity;

/** Repositorio Spring Data JPA de los recordatorios de Telegram ya enviados. */
public interface TelegramRecordatorioJpaRepository extends JpaRepository<TelegramRecordatorioEntity, Long> {
    boolean existsByReservaIdAndTipo(Long reservaId, String tipo);
}
