package pe.edu.upt.autorent.repositorio;
/** Puerto de salida: envío de correos (Brevo por HTTPS en Railway; simulado en la PC si no hay clave). */

public interface CorreoPort {
    /** true si hay un proveedor real configurado y los correos llegan de verdad. */
    boolean configurado();
    /** Envía un correo HTML. Lanza IllegalStateException si el proveedor lo rechaza. */
    void enviar(String para, String nombre, String asunto, String html);
}
