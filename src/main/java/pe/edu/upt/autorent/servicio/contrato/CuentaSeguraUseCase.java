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
    /** Resultado de "Continuar con Google". */
    record IngresoGoogle(Resultado resultado, Usuario usuario) {
        public enum Resultado {
            /** Entra con la cuenta de cliente que tiene ese correo. */ ENTRAR,
            /** No hay cuenta con ese correo: debe completar el registro. */ REGISTRAR,
            /** La cuenta está desactivada. */ DESACTIVADA,
            /** Es una cuenta del personal: entra con usuario, contraseña y captcha. */ PERSONAL,
            /** La cuenta con ese correo no lo verificó: no se vincula (evita que otro la haya creado con ese correo). */ CORREO_PENDIENTE
        }
    }
    /** Decide qué pasa cuando alguien entra con Google con ese correo (ya verificado por Google). */
    IngresoGoogle ingresarConGoogle(CuentaGoogle google);
    /**
     * El cliente cambió su correo en "Mis datos": el correo nuevo queda pendiente y se le envía un código.
     * Devuelve false si la verificación por correo no está activa (en ese caso no se pide nada).
     */
    boolean confirmarCambioDeCorreo(String username);
    /** true si el cliente cambió su correo y todavía no lo confirma con el código. */
    boolean correoPorConfirmar(String username);
    /** Crea la cuenta de cliente con los datos de Google más DNI, usuario, teléfono y dirección. */
    Usuario registrarConGoogle(CuentaGoogle google, String username, String nombres, String apellidos,
                               String documento, String telefono, String direccion);
}
