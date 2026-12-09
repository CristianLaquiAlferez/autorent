package pe.edu.upt.autorent.controlador.api;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import pe.edu.upt.autorent.modelo.*;
import pe.edu.upt.autorent.servicio.contrato.AutoUseCase;

/**
 * API REST pública de AutoRent (responde JSON). Se puede probar con Postman o con el navegador.
 * Solo expone datos públicos del catálogo: nada de clientes, pagos ni datos personales.
 *
 * GET /api/autos                         vehículos que se pueden reservar
 * GET /api/autos/{id}                    un vehículo
 * GET /api/autos/{id}/disponibilidad     días ocupados de un vehículo
 * GET /api/autos/{id}/cotizacion         precio y disponibilidad para unas fechas
 * GET /api/autos/ocupacion               días ocupados de toda la flota
 * GET /api/reglas                        reglas del negocio (anticipo, plazos)
 */
@RestController
@RequestMapping("/api")
public class ApiCatalogoController {

    /** Vehículo tal como se publica en la API (sin datos internos). */
    public record AutoApi(Long id, String placa, String marca, String modelo, int anio, String categoria,
                          String color, BigDecimal tarifaDiaria, String descripcion, EstadoAuto estado, String imagen) {
        static AutoApi de(Auto a) {
            return new AutoApi(a.id(), a.placa(), a.marca(), a.modelo(), a.anio(), a.categoria(), a.color(),
                    a.tarifaDiaria(), a.descripcion(), a.estado(), "/autos/" + a.id() + "/imagen");
        }
    }

    /** Periodo ocupado. finLibre = primer día en que el auto vuelve a estar libre. No muestra de quién es la reserva. */
    public record PeriodoApi(LocalDate inicio, LocalDate fin, LocalDate finLibre, String tipo) {
        static PeriodoApi de(PeriodoOcupado p) {
            return new PeriodoApi(p.inicio(), p.fin(), p.finLibre(), p.mantenimiento() ? "MANTENIMIENTO" : "RESERVA");
        }
    }

    public record Cotizacion(Long autoId, String vehiculo, LocalDate desde, LocalDate hasta, int dias,
                             BigDecimal tarifaDiaria, BigDecimal total, BigDecimal anticipoMinimo, boolean disponible) { }

    public record Reglas(int maximoDiasAlquiler, int maximoDiasAnticipacion, BigDecimal porcentajeAnticipoMinimo,
                         long horasParaPagarAnticipo, long minutosPagoEnLinea, int horasAntesParaCancelar) { }

    private final AutoUseCase autos;
    private final Clock reloj;
    private final long horasParaPagar;
    private final long minutosPagoEnLinea;

    public ApiCatalogoController(AutoUseCase autos, Clock reloj,
            @Value("${autorent.reservas.horas-para-pagar:24}") long horasParaPagar,
            @Value("${autorent.pagos.minutos-pago-en-linea:30}") long minutosPagoEnLinea) {
        this.autos = autos;
        this.reloj = reloj;
        this.horasParaPagar = horasParaPagar;
        this.minutosPagoEnLinea = minutosPagoEnLinea;
    }

    @GetMapping("/autos")
    public List<AutoApi> listar() {
        return autos.listarReservables().stream().map(AutoApi::de).toList();
    }

    @GetMapping("/autos/{id}")
    public AutoApi obtener(@PathVariable Long id) {
        return AutoApi.de(reservable(id));
    }

    @GetMapping("/autos/{id}/disponibilidad")
    public List<PeriodoApi> disponibilidad(@PathVariable Long id) {
        reservable(id);
        return autos.fechasOcupadas(id).stream().map(PeriodoApi::de).toList();
    }

    @GetMapping("/autos/ocupacion")
    public Map<Long, List<PeriodoApi>> ocupacion() {
        Map<Long, List<PeriodoApi>> mapa = new LinkedHashMap<>();
        autos.ocupacionDeLaFlota().forEach((id, periodos) -> mapa.put(id, periodos.stream().map(PeriodoApi::de).toList()));
        return mapa;
    }

    @GetMapping("/autos/{id}/cotizacion")
    public Cotizacion cotizar(@PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        Auto a = reservable(id);
        // Mismas reglas que el formulario de reserva: máximo 30 días y hasta 180 días de anticipación.
        int dias = ReglasAlquiler.validarPeriodo(desde, hasta, LocalDate.now(reloj));
        BigDecimal total = a.tarifaDiaria().multiply(BigDecimal.valueOf(dias));
        // Un periodo choca si empieza antes de la devolución y termina después del recojo.
        boolean libre = autos.fechasOcupadas(id).stream()
                .noneMatch(p -> p.inicio().isBefore(hasta) && p.finLibre().isAfter(desde));
        return new Cotizacion(a.id(), a.marca() + " " + a.modelo(), desde, hasta, dias, a.tarifaDiaria(), total,
                ReglasAlquiler.minimoAnticipo(total), libre);
    }

    @GetMapping("/reglas")
    public Reglas reglas() {
        return new Reglas(ReglasAlquiler.MAXIMO_DIAS_ALQUILER, ReglasAlquiler.MAXIMO_DIAS_ANTICIPACION,
                new BigDecimal("20"), horasParaPagar, minutosPagoEnLinea, 24);
    }

    /** Solo se publican los autos que el cliente puede reservar (no los dados de baja). */
    private Auto reservable(Long id) {
        return autos.listarReservables().stream().filter(a -> a.id().equals(id)).findFirst()
                .orElseThrow(() -> new RecursoNoEncontrado("Vehículo no encontrado."));
    }
}
