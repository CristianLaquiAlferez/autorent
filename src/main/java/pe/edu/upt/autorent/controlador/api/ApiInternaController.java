package pe.edu.upt.autorent.controlador.api;

import java.util.List;
import org.springframework.web.bind.annotation.*;
import pe.edu.upt.autorent.servicio.contrato.ResumenReservaUseCase;
import pe.edu.upt.autorent.servicio.contrato.ResumenReservaUseCase.DetalleResumen;
import pe.edu.upt.autorent.servicio.contrato.ResumenReservaUseCase.ResumenReserva;

/**
 * API REST interna: solo la usa el microservicio del asistente virtual.
 * Cada llamada debe traer la cabecera X-Clave-Servicio (ver ClaveServicioFilter); sin ella responde 401.
 * El usuario lo indica AutoRent al microservicio a partir de la sesión iniciada, nunca el navegador.
 *
 * GET /api/interno/clientes/{username}/reservas?filtro=todas|proximas|activas|pendientes
 * GET /api/interno/clientes/{username}/reservas/{id}
 */
@RestController
@RequestMapping("/api/interno/clientes/{username}/reservas")
public class ApiInternaController {
    private final ResumenReservaUseCase resumenes;

    public ApiInternaController(ResumenReservaUseCase resumenes) {
        this.resumenes = resumenes;
    }

    @GetMapping
    public List<ResumenReserva> reservas(@PathVariable String username,
                                         @RequestParam(defaultValue = "todas") String filtro) {
        return resumenes.reservasDelCliente(username, filtro);
    }

    @GetMapping("/{id}")
    public DetalleResumen detalle(@PathVariable String username, @PathVariable Long id) {
        return resumenes.detalle(id, username);
    }
}
