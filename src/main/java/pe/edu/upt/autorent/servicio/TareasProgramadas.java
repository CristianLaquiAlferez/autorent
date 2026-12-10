package pe.edu.upt.autorent.servicio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pe.edu.upt.autorent.servicio.contrato.AutoUseCase;
import pe.edu.upt.autorent.servicio.contrato.ReservaUseCase;

/**
 * Tareas automáticas que mantienen el sistema ordenado sin que nadie tenga que acordarse:
 * cada 5 minutos libera pagos en línea abandonados, vence reservas sin anticipo, marca no presentados
 * y pasa al taller los mantenimientos programados cuyo día llegó.
 * Se pueden desactivar con autorent.tareas.habilitadas=false (por ejemplo, en las pruebas).
 */
@Component
@ConditionalOnProperty(name = "autorent.tareas.habilitadas", havingValue = "true", matchIfMissing = true)
public class TareasProgramadas {
    private static final Logger log = LoggerFactory.getLogger(TareasProgramadas.class);
    private final ReservaUseCase reservas;
    private final AutoUseCase autos;
    private final pe.edu.upt.autorent.servicio.contrato.TelegramUseCase telegram;

    public TareasProgramadas(ReservaUseCase reservas, AutoUseCase autos, pe.edu.upt.autorent.servicio.contrato.TelegramUseCase telegram) {
        this.reservas = reservas; this.autos = autos; this.telegram = telegram;
    }

    /**
     * Recordatorios por Telegram del recojo y la devolución del día siguiente. Corre cada hora de 8:00 a 20:00
     * (hora de Lima); cada recordatorio se envía una sola vez aunque la tarea corra varias veces o el sistema se reinicie.
     */
    @Scheduled(cron = "${autorent.telegram.recordatorios-cron:0 0 8-20 * * *}", zone = "America/Lima")
    public void recordatoriosTelegram() {
        try {
            int n = telegram.enviarRecordatorios();
            if (n > 0) log.info("Recordatorios de Telegram enviados: {}", n);
        } catch (RuntimeException ex) {
            log.warn("Error al enviar recordatorios de Telegram: {}", ex.getMessage());
        }
    }

    @Scheduled(initialDelayString = "${autorent.tareas.retraso-inicial-ms:60000}", fixedDelayString = "${autorent.tareas.intervalo-ms:300000}")
    public void ejecutar() {
        try {
            reservas.liberarPagosEnLineaAbandonados();
            reservas.vencerReservasSinPago();
            reservas.marcarNoPresentados();
            autos.activarMantenimientosProgramados();
        } catch (RuntimeException ex) {
            log.warn("Error en las tareas automáticas: {}", ex.getMessage());
        }
    }
}
