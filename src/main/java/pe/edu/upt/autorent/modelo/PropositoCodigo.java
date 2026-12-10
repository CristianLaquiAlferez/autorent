package pe.edu.upt.autorent.modelo;
/** Para qué se envía un código por correo. */

public enum PropositoCodigo {
    /** Confirmar que el correo de una cuenta nueva es de quien se registró. */
    VERIFICAR_CORREO,
    /** Restablecer la contraseña olvidada. */
    RECUPERAR_CLAVE
}
