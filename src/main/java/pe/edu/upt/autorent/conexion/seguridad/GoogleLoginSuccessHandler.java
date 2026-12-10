package pe.edu.upt.autorent.conexion.seguridad;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import pe.edu.upt.autorent.modelo.CuentaGoogle;
import pe.edu.upt.autorent.modelo.Usuario;
import pe.edu.upt.autorent.servicio.contrato.CuentaSeguraUseCase;

import java.io.IOException;
import java.util.Optional;

/**
 * Después de que Google confirma la identidad:
 * - Si ya existe una cuenta AutoRent con ese correo, se inicia sesión con ESA cuenta y su rol.
 * - Si no existe, se guarda el correo y nombre en la sesión y se pide completar el registro
 *   (usuario, DNI, teléfono y dirección), que Google no entrega.
 * Se rechazan los correos que Google no marca como verificados y las cuentas desactivadas.
 */
public class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {
    public static final String SESION_GOOGLE = "autorent.google.pendiente";

    private final CuentaSeguraUseCase cuentas;
    private final CustomUserDetailsService detalles;
    private final SecurityContextRepository contextos = new HttpSessionSecurityContextRepository();

    public GoogleLoginSuccessHandler(CuentaSeguraUseCase cuentas, CustomUserDetailsService detalles) {
        this.cuentas = cuentas;
        this.detalles = detalles;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        // La sesión de Google solo sirve para identificar a la persona: se reemplaza por la cuenta AutoRent.
        SecurityContextHolder.clearContext();
        contextos.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
        if (!(authentication.getPrincipal() instanceof OidcUser oidc) || oidc.getEmail() == null
                || !Boolean.TRUE.equals(oidc.getEmailVerified())) {
            response.sendRedirect(request.getContextPath() + "/login?google_error");
            return;
        }
        CuentaGoogle google = new CuentaGoogle(oidc.getEmail().toLowerCase(),
                oidc.getGivenName() == null ? "" : oidc.getGivenName(),
                oidc.getFamilyName() == null ? "" : oidc.getFamilyName());
        Optional<Usuario> cuenta = cuentas.cuentaDeGoogle(google);
        if (cuenta.isEmpty()) {
            request.getSession(true).setAttribute(SESION_GOOGLE, google);
            response.sendRedirect(request.getContextPath() + "/registro/google");
            return;
        }
        if (!cuenta.get().activo()) {
            response.sendRedirect(request.getContextPath() + "/login?error");
            return;
        }
        iniciarSesion(cuenta.get().username(), request, response);
        response.sendRedirect(request.getContextPath() + "/inicio");
    }

    /** Inicia la sesión de una cuenta AutoRent (también al terminar el registro con Google). */
    public void iniciarSesion(String username, HttpServletRequest request, HttpServletResponse response) {
        UserDetails u = detalles.loadUserByUsername(username);
        if (request.getSession(false) != null) request.changeSessionId(); // evita la fijación de sesión
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(u, null, u.getAuthorities()));
        SecurityContextHolder.setContext(contexto);
        contextos.saveContext(contexto, request, response);
    }
}
