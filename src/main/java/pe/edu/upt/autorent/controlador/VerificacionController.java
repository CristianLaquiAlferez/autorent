package pe.edu.upt.autorent.controlador;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.edu.upt.autorent.repositorio.CaptchaPort;
import pe.edu.upt.autorent.servicio.contrato.CuentaSeguraUseCase;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Pantallas públicas de seguridad de cuentas:
 * - /verificar-correo: escribir el código de 6 dígitos que llegó al correo (o pedir otro).
 * - /recuperar: "¿Olvidaste tu contraseña?" (con captcha) y /recuperar/codigo para fijar una nueva.
 */
@Controller
public class VerificacionController {
    private final CuentaSeguraUseCase cuentas;
    private final CaptchaPort captcha;

    public VerificacionController(CuentaSeguraUseCase cuentas, CaptchaPort captcha) {
        this.cuentas = cuentas;
        this.captcha = captcha;
    }

    @GetMapping("/verificar-correo") public String verificar(@RequestParam(required = false) String usuario, Model model) {
        if (usuario == null || usuario.isBlank()) return "redirect:/login";
        model.addAttribute("usuario", usuario.strip());
        return "auth/verificar-correo";
    }

    @PostMapping("/verificar-correo") public String confirmar(@RequestParam String usuario, @RequestParam(required = false) String codigo,
                                                              org.springframework.security.core.Authentication auth, RedirectAttributes flash) {
        try {
            cuentas.verificarCorreo(usuario, codigo);
            // Si ya tenía la sesión abierta (cambió su correo en "Mis datos"), vuelve a sus datos.
            if (auth != null && auth.isAuthenticated() && auth.getName().equals(usuario.strip())) {
                flash.addFlashAttribute("ok", "Correo confirmado.");
                return "redirect:/mi-cuenta";
            }
            return "redirect:/login?verificado";
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/verificar-correo?usuario=" + url(usuario);
        }
    }

    @PostMapping("/verificar-correo/reenviar") public String reenviar(@RequestParam String usuario, RedirectAttributes flash) {
        try {
            cuentas.reenviarCodigoVerificacion(usuario);
            flash.addFlashAttribute("ok", "Te enviamos un código nuevo. Revisa también la carpeta de spam.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/verificar-correo?usuario=" + url(usuario);
    }

    @GetMapping("/recuperar") public String recuperar() { return "auth/recuperar"; }

    @PostMapping("/recuperar") public String solicitar(@RequestParam(required = false) String correo,
                                                       @RequestParam(name = "g-recaptcha-response", required = false) String respuestaCaptcha,
                                                       HttpServletRequest request, RedirectAttributes flash) {
        try {
            if (!captcha.verificar(respuestaCaptcha, request.getRemoteAddr()))
                throw new IllegalArgumentException("Marca la casilla \"No soy un robot\" para continuar.");
            cuentas.solicitarRecuperacion(correo);
            flash.addFlashAttribute("ok", "Si el correo está registrado, te llegará un código de 6 dígitos en unos segundos. Revisa también la carpeta de spam.");
            return "redirect:/recuperar/codigo?correo=" + url(correo.strip().toLowerCase());
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/recuperar";
        }
    }

    @GetMapping("/recuperar/codigo") public String formularioCodigo(@RequestParam(required = false) String correo, Model model) {
        if (correo == null || correo.isBlank()) return "redirect:/recuperar";
        model.addAttribute("correo", correo.strip());
        return "auth/recuperar-codigo";
    }

    @PostMapping("/recuperar/codigo") public String restablecer(@RequestParam String correo, @RequestParam(required = false) String codigo,
                                                                @RequestParam(required = false) String password,
                                                                @RequestParam(required = false) String confirmacion,
                                                                RedirectAttributes flash) {
        try {
            cuentas.restablecerClave(correo, codigo, password, confirmacion);
            return "redirect:/login?restablecida";
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/recuperar/codigo?correo=" + url(correo);
        }
    }

    private static String url(String texto) { return URLEncoder.encode(texto == null ? "" : texto.strip(), StandardCharsets.UTF_8); }
}
