package pe.edu.upt.autorent.controlador;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import pe.edu.upt.autorent.servicio.contrato.ConexionesUseCase;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** Página "Conexiones" del administrador: estado de PayPal, Nubefact, Gemini, Telegram, Google, reCAPTCHA y Brevo. */
@Controller
public class ConexionesController {
    private final ConexionesUseCase conexiones;

    public ConexionesController(ConexionesUseCase conexiones) { this.conexiones = conexiones; }

    @GetMapping("/admin/conexiones") public String ver(Model model) {
        model.addAttribute("conexiones", conexiones.revisar());
        model.addAttribute("revisadoEn", LocalDateTime.now(ZoneId.of("America/Lima")));
        return "admin/conexiones";
    }
}
