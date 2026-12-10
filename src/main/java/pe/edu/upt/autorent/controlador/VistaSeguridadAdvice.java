package pe.edu.upt.autorent.controlador;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import pe.edu.upt.autorent.repositorio.CaptchaPort;
import pe.edu.upt.autorent.servicio.contrato.CuentaSeguraUseCase;

/** Datos para las pantallas de ingreso y registro: si se muestran el captcha, Google y la recuperación por correo. */
@ControllerAdvice(assignableTypes = {HomeController.class, AuthController.class, VerificacionController.class})
public class VistaSeguridadAdvice {
    private final CaptchaPort captcha;
    private final ObjectProvider<ClientRegistrationRepository> google;
    private final CuentaSeguraUseCase cuentas;

    public VistaSeguridadAdvice(CaptchaPort captcha, ObjectProvider<ClientRegistrationRepository> google, CuentaSeguraUseCase cuentas) {
        this.captcha = captcha;
        this.google = google;
        this.cuentas = cuentas;
    }

    @ModelAttribute public void agregar(Model model) {
        model.addAttribute("captchaActivo", captcha.activo());
        model.addAttribute("captchaClave", captcha.claveSitio());
        model.addAttribute("googleActivo", google.getIfAvailable() != null);
        model.addAttribute("correoActivo", cuentas.verificacionActiva());
    }
}
