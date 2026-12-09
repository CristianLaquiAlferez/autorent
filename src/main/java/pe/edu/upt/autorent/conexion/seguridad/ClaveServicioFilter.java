package pe.edu.upt.autorent.conexion.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Autenticación entre servicios: el microservicio del asistente envía la cabecera X-Clave-Servicio.
 * Si coincide con la variable de entorno AUTORENT_CLAVE_SERVICIO, la petición recibe el rol SERVICIO.
 * Sin clave configurada nadie obtiene ese rol, así que la API interna queda cerrada (401).
 * La clave no se escribe en el código: solo existe en las variables de entorno de ambos servicios.
 */
public class ClaveServicioFilter extends OncePerRequestFilter {
    public static final String CABECERA = "X-Clave-Servicio";
    private final byte[] clave;

    public ClaveServicioFilter(String clave) {
        this.clave = clave == null ? new byte[0] : clave.strip().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String enviada = request.getHeader(CABECERA);
        // MessageDigest.isEqual compara en tiempo constante (no revela cuántos caracteres acertó un atacante).
        if (clave.length > 0 && enviada != null
                && MessageDigest.isEqual(clave, enviada.strip().getBytes(StandardCharsets.UTF_8))) {
            var servicio = new UsernamePasswordAuthenticationToken("microservicio-asistente", null,
                    List.of(new SimpleGrantedAuthority("ROLE_SERVICIO")));
            SecurityContextHolder.getContext().setAuthentication(servicio);
        }
        chain.doFilter(request, response);
    }
}
