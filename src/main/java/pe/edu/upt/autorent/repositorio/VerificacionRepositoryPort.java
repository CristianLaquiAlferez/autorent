package pe.edu.upt.autorent.repositorio;

import pe.edu.upt.autorent.modelo.CodigoVerificacion;
import pe.edu.upt.autorent.modelo.PropositoCodigo;
import java.util.Optional;
/** Puerto de salida: códigos enviados por correo y estado de verificación del correo de cada cuenta. */

public interface VerificacionRepositoryPort {
    /** Guarda un código nuevo o actualizado (intentos, usado). */
    CodigoVerificacion guardar(CodigoVerificacion codigo);
    /** Último código sin usar de ese usuario y propósito. */
    Optional<CodigoVerificacion> ultimoVigente(Long usuarioId, PropositoCodigo proposito);
    /** Marca como usados los códigos anteriores sin usar (al enviar uno nuevo solo vale el último). */
    void anularPendientes(Long usuarioId, PropositoCodigo proposito);
    /** true si el correo está verificado o si la cuenta es anterior a la verificación (sin registro). */
    boolean correoVerificado(Long usuarioId);
    /** Registra el estado de verificación del correo de una cuenta. */
    void marcarCorreo(Long usuarioId, boolean verificado);
    /** El cliente cambió su correo: queda sin confirmar, pero puede seguir entrando con su contraseña. */
    void marcarCambioDeCorreo(Long usuarioId);
    /** true si la cuenta no puede entrar todavía: se registró y aún no confirma su correo. */
    boolean ingresoBloqueado(Long usuarioId);
}
