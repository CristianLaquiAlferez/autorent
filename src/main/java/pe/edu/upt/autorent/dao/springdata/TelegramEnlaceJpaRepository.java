package pe.edu.upt.autorent.dao.springdata;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import pe.edu.upt.autorent.modelo.entidad.TelegramEnlaceEntity;
import java.util.Optional;

/** Repositorio Spring Data JPA de los enlaces de vinculación de Telegram. */
public interface TelegramEnlaceJpaRepository extends JpaRepository<TelegramEnlaceEntity, Long> {
    Optional<TelegramEnlaceEntity> findByTokenHash(String tokenHash);
    @Modifying @Query("update TelegramEnlaceEntity e set e.usado = true where e.usuarioId = :usuarioId and e.usado = false")
    void anular(Long usuarioId);
}
