package pe.edu.upt.autorent.controlador;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.edu.upt.autorent.controlador.formulario.RegistroForm;
import pe.edu.upt.autorent.modelo.Usuario;
import pe.edu.upt.autorent.servicio.contrato.UsuarioUseCase;

/**
 * "Mis datos" del cliente: corrige su correo, teléfono y dirección.
 * Su nombre y DNI (los de sus boletas) los corrige el personal al ver su documento.
 */
@Controller
public class CuentaController {
    private final UsuarioUseCase usuarios;
    private final pe.edu.upt.autorent.servicio.contrato.TelegramUseCase telegram;
    private final pe.edu.upt.autorent.servicio.contrato.CuentaSeguraUseCase cuentas;

    public CuentaController(UsuarioUseCase usuarios, pe.edu.upt.autorent.servicio.contrato.TelegramUseCase telegram,
                            pe.edu.upt.autorent.servicio.contrato.CuentaSeguraUseCase cuentas) {
        this.usuarios = usuarios;
        this.telegram = telegram;
        this.cuentas = cuentas;
    }

    @GetMapping("/mi-cuenta") public String verDatos(Authentication auth, Model model) {
        Usuario u = usuarios.buscarPorUsername(auth.getName()).orElseThrow();
        if (!model.containsAttribute("form")) model.addAttribute("form", RegistroForm.de(u));
        model.addAttribute("usuario", u);
        model.addAttribute("titulo", "Mis datos");
        model.addAttribute("accion", "/mi-cuenta");
        model.addAttribute("volver", "/mis-reservas");
        model.addAttribute("soloContacto", true);
        model.addAttribute("telegramActivo", telegram.activo());
        model.addAttribute("correoPorConfirmar", cuentas.correoPorConfirmar(auth.getName()));
        model.addAttribute("telegramVinculado", telegram.activo() && telegram.vinculado(auth.getName()));
        return "usuarios/editar";
    }

    @PostMapping("/mi-cuenta") public String guardar(@ModelAttribute("form") RegistroForm form, Authentication auth,
                                                    RedirectAttributes flash) {
        Usuario u = usuarios.buscarPorUsername(auth.getName()).orElseThrow();
        try {
            // El servicio ignora nombre y DNI cuando el cliente edita su propia cuenta.
            usuarios.actualizarDatos(u.id(), u.nombres(), u.apellidos(), u.documento(), form.getCorreo(),
                    form.getTelefono(), form.getDireccion(), auth.getName());
            String correoNuevo = usuarios.buscarPorUsername(auth.getName()).orElseThrow().correo();
            // Un correo nuevo debe confirmarse con un código: así nadie se adueña de un correo ajeno.
            if (!correoNuevo.equalsIgnoreCase(u.correo())) {
                String verificar = "redirect:/verificar-correo?usuario=" + java.net.URLEncoder.encode(auth.getName(), java.nio.charset.StandardCharsets.UTF_8);
                try {
                    if (cuentas.confirmarCambioDeCorreo(auth.getName())) {
                        flash.addFlashAttribute("ok", "Sus datos se actualizaron. Le enviamos un código a " + correoNuevo
                                + " para confirmar el nuevo correo (revise también la carpeta de spam).");
                        return verificar;
                    }
                } catch (IllegalStateException ex) {
                    flash.addFlashAttribute("error", "Sus datos se actualizaron, pero no pudimos enviar el código al nuevo correo. "
                            + "Pulse «Enviar otro código» en unos minutos.");
                    return verificar;
                }
            }
            flash.addFlashAttribute("ok", "Sus datos se actualizaron.");
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            form.setNombres(u.nombres()); form.setApellidos(u.apellidos()); form.setDocumento(u.documento());
            flash.addFlashAttribute("form", form);
        }
        return "redirect:/mi-cuenta";
    }

    /** Abre Telegram con un enlace de un solo uso (15 minutos); al pulsar "Iniciar", el bot vincula la cuenta. */
    @PostMapping("/mi-cuenta/telegram/vincular") public String vincularTelegram(Authentication auth, RedirectAttributes flash) {
        try {
            return "redirect:" + telegram.enlaceVinculacion(auth.getName());
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/mi-cuenta";
        }
    }

    @PostMapping("/mi-cuenta/telegram/desvincular") public String desvincularTelegram(Authentication auth, RedirectAttributes flash) {
        telegram.desvincular(auth.getName());
        flash.addFlashAttribute("ok", "Desvinculaste Telegram. Ya no recibirás avisos allí.");
        return "redirect:/mi-cuenta";
    }
}
