package pe.edu.upt.autorent.dao.springdata;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import pe.edu.upt.autorent.modelo.entidad.TelegramVinculoEntity;
import java.util.Optional;

/** Repositorio Spring Data JPA de los chats de Telegram vinculados. */
public interface TelegramVinculoJpaRepository extends JpaRepository<TelegramVinculoEntity, Long> {
    Optional<TelegramVinculoEntity> findByChatId(Long chatId);
    @Modifying @Query("delete from TelegramVinculoEntity v where v.chatId = :chatId")
    void borrarPorChat(Long chatId);
}
