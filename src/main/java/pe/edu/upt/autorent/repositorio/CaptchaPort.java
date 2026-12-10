package pe.edu.upt.autorent.repositorio;
/** Puerto de salida: verificación del captcha "No soy un robot" (Google reCAPTCHA v2). */

public interface CaptchaPort {
    /** true si hay claves configuradas; si no, los formularios no muestran el captcha. */
    boolean activo();
    /** Clave pública que va en la página. */
    String claveSitio();
    /** Pregunta a Google si la respuesta del captcha es válida. */
    boolean verificar(String respuesta, String ipCliente);

    /** Prueba la clave secreta con Google. Devuelve null si está bien o el error. */
    default String probarConexion() { return null; }
}
