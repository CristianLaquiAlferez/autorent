package pe.edu.upt.autorent.servicio.contrato;

/** Avisos por Telegram al cliente: vinculación de la cuenta, mensajes del bot y recordatorios. */
public interface TelegramUseCase {
    /** ¿Hay bot configurado? (si no, la opción no aparece en "Mis datos"). */
    boolean activo();
    boolean vinculado(String username);
    /** Crea un enlace t.me de un solo uso (vence en 15 minutos) para vincular la cuenta. */
    String enlaceVinculacion(String username);
    void desvincular(String username);
    /** Compara la cabecera secreta que Telegram envía en cada mensaje al webhook. */
    boolean secretoValido(String recibido);
    /** Atiende un mensaje que llegó al bot (/start con enlace, /reservas, /desvincular, ayuda). */
    void procesarMensaje(long chatId, String texto);
    /** Recordatorios de recojo y devolución del día siguiente. Devuelve cuántos se enviaron. */
    int enviarRecordatorios();
}
