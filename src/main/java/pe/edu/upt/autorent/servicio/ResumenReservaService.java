package pe.edu.upt.autorent.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.upt.autorent.modelo.*;
import pe.edu.upt.autorent.repositorio.DevolucionRepositoryPort;
import pe.edu.upt.autorent.repositorio.PagoRepositoryPort;
import pe.edu.upt.autorent.repositorio.ReservaRepositoryPort;
import pe.edu.upt.autorent.repositorio.UsuarioRepositoryPort;
import pe.edu.upt.autorent.servicio.contrato.ConsultaReservaUseCase;
import pe.edu.upt.autorent.servicio.contrato.ResumenReservaUseCase;

/** Arma los resúmenes de reservas que la API interna entrega al microservicio del asistente. */
@Service
@Transactional(readOnly = true)
public class ResumenReservaService implements ResumenReservaUseCase {
    private final ReservaRepositoryPort reservas;
    private final PagoRepositoryPort pagos;
    private final DevolucionRepositoryPort devoluciones;
    private final UsuarioRepositoryPort usuarios;
    private final ConsultaReservaUseCase consultas;
    private final Clock reloj;

    public ResumenReservaService(ReservaRepositoryPort reservas, PagoRepositoryPort pagos,
            DevolucionRepositoryPort devoluciones, UsuarioRepositoryPort usuarios,
            ConsultaReservaUseCase consultas, Clock reloj) {
        this.reservas = reservas;
        this.pagos = pagos;
        this.devoluciones = devoluciones;
        this.usuarios = usuarios;
        this.consultas = consultas;
        this.reloj = reloj;
    }

    @Override
    public List<ResumenReserva> reservasDelCliente(String username, String filtro) {
        Usuario cliente = cliente(username);
        LocalDate hoy = LocalDate.now(reloj);
        String f = filtro == null ? "todas" : filtro.toLowerCase(Locale.ROOT);
        return reservas.findByClienteId(cliente.id()).stream()
                .filter(r -> switch (f) {
                    case "proximas" -> !r.fechaInicio().isBefore(hoy) && r.estado().esActiva();
                    case "activas" -> r.estado().esActiva() || r.estado() == EstadoReserva.EN_CURSO;
                    case "pendientes" -> r.estado() == EstadoReserva.PENDIENTE_PAGO || r.estado() == EstadoReserva.PENDIENTE_VALIDACION;
                    default -> true;
                })
                .sorted(Comparator.comparing(Reserva::creadoEn).reversed())
                .limit(8)
                .map(r -> resumen(r, pagos.findByReservaId(r.id())))
                .toList();
    }

    @Override
    public DetalleResumen detalle(Long reservaId, String username) {
        cliente(username);
        // ConsultaReservaUseCase vuelve a comprobar que la reserva pertenezca a este cliente.
        var d = consultas.detalle(reservaId, username);
        return new DetalleResumen(resumen(d.reserva(), d.pagos()),
                d.pagos().stream().map(p -> new PagoResumen(p.monto(), p.metodo().getEtiqueta(),
                        p.tipo().name(), p.estado().name())).toList(),
                d.devoluciones().stream().map(x -> new ReembolsoResumen(x.monto(), x.metodo().getEtiqueta(),
                        x.estado().name())).toList());
    }

    private ResumenReserva resumen(Reserva r, List<Pago> pagosReserva) {
        BigDecimal pagado = pagosReserva.stream().filter(p -> p.estado() == EstadoPago.CONFIRMADO)
                .map(Pago::monto).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        boolean cerrada = r.estado() == EstadoReserva.CANCELADA || r.estado() == EstadoReserva.VENCIDA
                || r.estado() == EstadoReserva.NO_PRESENTADO;
        BigDecimal saldo = cerrada ? BigDecimal.ZERO.setScale(2)
                : r.total().subtract(pagado).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        boolean pendiente = pagosReserva.stream().anyMatch(p -> p.estado() == EstadoPago.PENDIENTE);
        List<Devolucion> reembolsos = devoluciones.findByReservaId(r.id());
        BigDecimal devuelto = reembolsos.stream().map(Devolucion::monto)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        boolean reembolsoPendiente = reembolsos.stream().anyMatch(d -> d.estado() == EstadoDevolucion.PENDIENTE);
        return new ResumenReserva(r.id(), r.auto().marca() + " " + r.auto().modelo(), r.fechaInicio(), r.fechaFin(),
                r.estado(), r.total(), pagado, saldo, pendiente, devuelto, reembolsoPendiente);
    }

    private Usuario cliente(String username) {
        Usuario u = usuarios.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("No pude identificar tu cuenta. Vuelve a iniciar sesión."));
        if (u.rol() != Rol.CLIENTE) throw new IllegalArgumentException("Esta consulta está disponible para cuentas de cliente.");
        return u;
    }
}
