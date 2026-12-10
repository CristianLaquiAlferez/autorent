package pe.edu.upt.autorent.dao;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.upt.autorent.dao.springdata.TelegramEnlaceJpaRepository;
import pe.edu.upt.autorent.dao.springdata.TelegramRecordatorioJpaRepository;
import pe.edu.upt.autorent.dao.springdata.TelegramVinculoJpaRepository;
import pe.edu.upt.autorent.modelo.entidad.TelegramEnlaceEntity;
import pe.edu.upt.autorent.modelo.entidad.TelegramRecordatorioEntity;
import pe.edu.upt.autorent.modelo.entidad.TelegramVinculoEntity;
import pe.edu.upt.autorent.repositorio.TelegramRepositoryPort;

import java.time.LocalDateTime;
import java.util.Optional;

/** Adaptador DAO de Telegram con JPA. */
@Repository
@Transactional
public class JpaTelegramAdapter implements TelegramRepositoryPort {
    private final TelegramVinculoJpaRepository vinculos;
    private final TelegramEnlaceJpaRepository enlaces;
    private final TelegramRecordatorioJpaRepository recordatorios;

    public JpaTelegramAdapter(TelegramVinculoJpaRepository vinculos, TelegramEnlaceJpaRepository enlaces,
                              TelegramRecordatorioJpaRepository recordatorios) {
        this.vinculos = vinculos; this.enlaces = enlaces; this.recordatorios = recordatorios;
    }

    @Override @Transactional(readOnly = true) public Optional<Long> chatDe(Long usuarioId) {
        return vinculos.findById(usuarioId).map(TelegramVinculoEntity::getChatId);
    }

    @Override @Transactional(readOnly = true) public Optional<Long> usuarioDelChat(long chatId) {
        return vinculos.findByChatId(chatId).map(TelegramVinculoEntity::getUsuarioId);
    }

    @Override public void vincular(Long usuarioId, long chatId, LocalDateTime ahora) {
        vinculos.borrarPorChat(chatId);
        vinculos.flush();
        TelegramVinculoEntity v = vinculos.findById(usuarioId).orElseGet(TelegramVinculoEntity::new);
        v.setUsuarioId(usuarioId); v.setChatId(chatId); v.setVinculadoEn(ahora);
        vinculos.save(v);
    }

    @Override public void desvincular(Long usuarioId) { vinculos.deleteById(usuarioId); }

    @Override public void guardarEnlace(String tokenHash, Long usuarioId, LocalDateTime expiraEn) {
        TelegramEnlaceEntity e = new TelegramEnlaceEntity();
        e.setTokenHash(tokenHash); e.setUsuarioId(usuarioId); e.setExpiraEn(expiraEn); e.setUsado(false);
        enlaces.save(e);
    }

    @Override public Optional<Long> usarEnlace(String tokenHash, LocalDateTime ahora) {
        Optional<TelegramEnlaceEntity> e = enlaces.findByTokenHash(tokenHash)
                .filter(x -> !x.isUsado() && x.getExpiraEn().isAfter(ahora));
        e.ifPresent(x -> { x.setUsado(true); enlaces.save(x); });
        return e.map(TelegramEnlaceEntity::getUsuarioId);
    }

    @Override public void anularEnlaces(Long usuarioId) { enlaces.anular(usuarioId); }

    @Override public boolean marcarRecordatorio(Long reservaId, String tipo, LocalDateTime ahora) {
        if (recordatorios.existsByReservaIdAndTipo(reservaId, tipo)) return false;
        TelegramRecordatorioEntity r = new TelegramRecordatorioEntity();
        r.setReservaId(reservaId); r.setTipo(tipo); r.setEnviadoEn(ahora);
        recordatorios.save(r);
        return true;
    }
}
