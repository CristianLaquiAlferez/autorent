package pe.edu.upt.autorent.conexion.seguridad;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import pe.edu.upt.autorent.modelo.Usuario;
import pe.edu.upt.autorent.repositorio.UsuarioRepositoryPort;
import pe.edu.upt.autorent.repositorio.VerificacionRepositoryPort;
/**
 * Carga las credenciales y roles de usuario para Spring Security.
 * Si el correo de la cuenta todavía no está verificado, la cuenta se marca con "credenciales vencidas":
 * Spring lo comprueba DESPUÉS de validar la contraseña, así no se revela nada a quien no la conoce, y el
 * ingreso redirige a la pantalla para escribir el código.
 */

@Service
public class CustomUserDetailsService implements UserDetailsService {
    private final UsuarioRepositoryPort usuarios;
    private final VerificacionRepositoryPort verificaciones;
    public CustomUserDetailsService(UsuarioRepositoryPort usuarios, VerificacionRepositoryPort verificaciones) {
        this.usuarios = usuarios;
        this.verificaciones = verificaciones;
    }

    /** Se puede ingresar con el usuario o con el correo de la cuenta. La sesión siempre queda con el usuario. */
    @Override public UserDetails loadUserByUsername(String usuarioOCorreo) throws UsernameNotFoundException {
        String dato = usuarioOCorreo == null ? "" : usuarioOCorreo.strip();
        Usuario u = usuarios.findByUsername(dato)
                .or(() -> dato.contains("@") ? usuarios.findByCorreo(dato) : java.util.Optional.empty())
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        return User.withUsername(u.username()).password(u.passwordHash()).roles(u.rol().name())
                .disabled(!u.activo()).credentialsExpired(!verificaciones.correoVerificado(u.id())).build();
    }
}
