package pe.edu.upt.autorent.servicio.contrato;

import pe.edu.upt.autorent.modelo.CuentaGoogle;
import pe.edu.upt.autorent.modelo.Usuario;
import java.util.Optional;
/**
 * Caso de uso: seguridad de las cuentas (Unidad 3).
 * Verificación del correo con un código, recuperación de contraseña y cuentas creadas con Google.
 */
public interface CuentaSeguraUseCase {
    /** true si hay un proveedor de correo real: solo entonces se exige verificar el correo. */
    boolean verificacionActiva();
    /** Registra al cliente; si la verificación está activa, le envía el código y la cuenta queda pendiente. */
    Usuario registrarCliente(String username, String password, String nombres, String apellidos,
                             String documento, String correo, String telefono, String direccion);
    /** true si la cuenta puede entrar (correo verificado, o cuenta anterior a la verificación). */
    boolean correoVerificado(String username);
    /** Envía otra vez el código de verificación (como máximo uno por minuto). */
    void reenviarCodigoVerificacion(String username);
    /** Comprueba el código y marca el correo como verificado. */
    void verificarCorreo(String username, String codigo);
    /** Envía un código para restablecer la contraseña. No revela si el correo existe. */
    void solicitarRecuperacion(String correo);
    /** Cambia la contraseña si el código es correcto. */
    void restablecerClave(String correo, String codigo, String nueva, String confirmacion);
    /** Cuenta existente con ese correo de Google (y la marca como verificada). */
    Optional<Usuario> cuentaDeGoogle(CuentaGoogle google);
    /** Crea la cuenta de cliente con los datos de Google más DNI, usuario, teléfono y dirección. */
    Usuario registrarConGoogle(CuentaGoogle google, String username, String nombres, String apellidos,
                               String documento, String telefono, String direccion);
}
