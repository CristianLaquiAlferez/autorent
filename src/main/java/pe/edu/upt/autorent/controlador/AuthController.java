package pe.edu.upt.autorent.controlador;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.edu.upt.autorent.conexion.seguridad.GoogleLoginSuccessHandler;
import pe.edu.upt.autorent.controlador.formulario.RegistroForm;
import pe.edu.upt.autorent.modelo.CuentaGoogle;
import pe.edu.upt.autorent.modelo.Usuario;
import pe.edu.upt.autorent.repositorio.CaptchaPort;
import pe.edu.upt.autorent.servicio.contrato.CuentaSeguraUseCase;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Controlador web del registro público: cualquier persona puede crear su cuenta de CLIENTE.
 * - Con captcha "No soy un robot" (si hay claves de reCAPTCHA).
 * - Si el envío de correos está configurado, la cuenta queda pendiente hasta escribir el código del correo.
 * - Registro con Google: completa los datos que Google no entrega (usuario, DNI, teléfono, dirección).
 */
@Controller
@RequestMapping("/registro")
public class AuthController {
    private final CuentaSeguraUseCase cuentas;
    private final CaptchaPort captcha;
    private final GoogleLoginSuccessHandler sesionGoogle;

    public AuthController(CuentaSeguraUseCase cuentas, CaptchaPort captcha, GoogleLoginSuccessHandler sesionGoogle) {
        this.cuentas = cuentas;
        this.captcha = captcha;
        this.sesionGoogle = sesionGoogle;
    }

    /** Muestra el formulario "Crear cuenta". */
    @GetMapping public String formulario(Model model) {
        if (!model.containsAttribute("form")) model.addAttribute("form", new RegistroForm());
        return "auth/registro";
    }

    /** Registra al cliente; si hay un error, vuelve al formulario con el mensaje y los datos escritos. */
    @PostMapping public String registrar(@ModelAttribute("form") RegistroForm form,
                                         @RequestParam(name = "g-recaptcha-response", required = false) String respuestaCaptcha,
                                         HttpServletRequest request, RedirectAttributes flash) {
        try {
            if (!captcha.verificar(respuestaCaptcha, request.getRemoteAddr()))
                throw new IllegalArgumentException("Marca la casilla \"No soy un robot\" para continuar.");
            Usuario nuevo = cuentas.registrarCliente(form.getUsername(), form.getPassword(), form.getNombres(), form.getApellidos(),
                    form.getDocumento(), form.getCorreo(), form.getTelefono(), form.getDireccion());
            if (cuentas.verificacionActiva()) {
                flash.addFlashAttribute("ok", "Cuenta creada. Te enviamos un código de 6 dígitos a " + nuevo.correo() + ".");
                return "redirect:/verificar-correo?usuario=" + URLEncoder.encode(nuevo.username(), StandardCharsets.UTF_8);
            }
            flash.addFlashAttribute("ok", "Cuenta creada correctamente. Ya puede iniciar sesión.");
            return "redirect:/login";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            form.setPassword(null);                 // la contraseña nunca se devuelve al formulario
            flash.addFlashAttribute("form", form);  // lo demás se conserva para no tener que escribirlo de nuevo
            return "redirect:/registro";
        }
    }

    /** Completar el registro con Google: correo y nombre vienen de Google; faltan usuario, DNI y teléfono. */
    @GetMapping("/google") public String formularioGoogle(HttpSession sesion, Model model) {
        CuentaGoogle google = (CuentaGoogle) sesion.getAttribute(GoogleLoginSuccessHandler.SESION_GOOGLE);
        if (google == null) return "redirect:/login";
        model.addAttribute("google", google);
        if (!model.containsAttribute("form")) {
            RegistroForm form = new RegistroForm();
            form.setNombres(google.nombres());
            form.setApellidos(google.apellidos());
            String sugerido = google.correo().substring(0, google.correo().indexOf('@')).toLowerCase().replaceAll("[^a-z0-9._-]", "");
            form.setUsername(sugerido.length() >= 4 ? sugerido.substring(0, Math.min(60, sugerido.length())) : "");
            model.addAttribute("form", form);
        }
        return "auth/registro-google";
    }

    @PostMapping("/google") public String registrarGoogle(@ModelAttribute("form") RegistroForm form, HttpSession sesion,
                                                          HttpServletRequest request, HttpServletResponse response,
                                                          RedirectAttributes flash) {
        CuentaGoogle google = (CuentaGoogle) sesion.getAttribute(GoogleLoginSuccessHandler.SESION_GOOGLE);
        if (google == null) return "redirect:/login";
        try {
            Usuario nuevo = cuentas.registrarConGoogle(google, form.getUsername(), form.getNombres(), form.getApellidos(),
                    form.getDocumento(), form.getTelefono(), form.getDireccion());
            sesion.removeAttribute(GoogleLoginSuccessHandler.SESION_GOOGLE);
            sesionGoogle.iniciarSesion(nuevo.username(), request, response);
            flash.addFlashAttribute("ok", "¡Bienvenido a AutoRent! Tu cuenta quedó vinculada a Google.");
            return "redirect:/inicio";
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            flash.addFlashAttribute("form", form);
            return "redirect:/registro/google";
        }
    }
}
