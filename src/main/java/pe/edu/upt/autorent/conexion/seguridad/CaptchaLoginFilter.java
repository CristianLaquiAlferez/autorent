package pe.edu.upt.autorent.conexion.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;
import pe.edu.upt.autorent.repositorio.CaptchaPort;

import java.io.IOException;

/**
 * Exige el captcha "No soy un robot" antes de comprobar usuario y contraseña (POST /login).
 * Así un programa no puede probar miles de contraseñas. Si el captcha está desactivado (sin claves), no hace nada.
 */
public class CaptchaLoginFilter extends OncePerRequestFilter {
    private final CaptchaPort captcha;
    public CaptchaLoginFilter(CaptchaPort captcha) { this.captcha = captcha; }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String ruta = request.getRequestURI().substring(request.getContextPath().length());
        return !captcha.activo() || !"POST".equalsIgnoreCase(request.getMethod()) || !"/login".equals(ruta);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!captcha.verificar(request.getParameter("g-recaptcha-response"), request.getRemoteAddr())) {
            response.sendRedirect(request.getContextPath() + "/login?captcha");
            return;
        }
        chain.doFilter(request, response);
    }
}
