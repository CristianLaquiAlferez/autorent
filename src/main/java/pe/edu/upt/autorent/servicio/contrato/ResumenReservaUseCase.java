package pe.edu.upt.autorent.servicio.contrato;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import pe.edu.upt.autorent.modelo.EstadoReserva;

/**
 * Puerto de entrada: resúmenes de reservas de un cliente para la API interna.
 * Lo usa el microservicio del asistente virtual (por HTTP) para responder "¿cuánto me falta pagar?".
 * Solo devuelve datos mínimos: nunca DNI, teléfono, contraseña ni datos de tarjeta.
 */
public interface ResumenReservaUseCase {

    /** Reservas del cliente (máximo 8, las más recientes). filtro: todas, proximas, activas o pendientes. */
    List<ResumenReserva> reservasDelCliente(String username, String filtro);

    /** Detalle de una reserva; si no es del cliente lanza IllegalArgumentException. */
    DetalleResumen detalle(Long reservaId, String username);

    record ResumenReserva(Long id, String vehiculo, LocalDate inicio, LocalDate fin,
            EstadoReserva estado, BigDecimal total, BigDecimal pagado, BigDecimal saldo,
            boolean tienePagoPendiente, BigDecimal devuelto, boolean tieneDevolucionPendiente) { }

    record PagoResumen(BigDecimal monto, String metodo, String tipo, String estado) { }

    record ReembolsoResumen(BigDecimal monto, String metodo, String estado) { }

    record DetalleResumen(ResumenReserva reserva, List<PagoResumen> pagos, List<ReembolsoResumen> reembolsos) { }
}
