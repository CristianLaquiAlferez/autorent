package pe.edu.upt.autorent.conexion.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import pe.edu.upt.autorent.repositorio.UsuarioRepositoryPort;

import java.io.IOException;

/**
 * Si el administrador desactiva una cuenta mientras esa persona tiene la sesión abierta, en su siguiente clic
 * la sesión se cierra y vuelve al inicio de sesión (no sigue trabajando hasta que la sesión caduque).
 */
public class CuentaVigenteFilter extends OncePerRequestFilter {
    private final UsuarioRepositoryPort usuarios;

    public CuentaVigenteFilter(UsuarioRepositoryPort usuarios) { this.usuarios = usuarios; }

    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        String ruta = request.getRequestURI().substring(request.getContextPath().length());
        return ruta.startsWith("/css/") || ruta.startsWith("/js/") || ruta.startsWith("/img/") || ruta.equals("/favicon.ico");
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && usuarios.findByUsername(auth.getName()).map(u -> !u.activo()).orElse(false)) {
            SecurityContextHolder.clearContext();
            HttpSession sesion = request.getSession(false);
            if (sesion != null) sesion.invalidate();
            response.sendRedirect(request.getContextPath() + "/login?desactivada");
            return;
        }
        chain.doFilter(request, response);
    }
}
