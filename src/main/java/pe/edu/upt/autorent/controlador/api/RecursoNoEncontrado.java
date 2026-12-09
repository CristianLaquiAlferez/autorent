package pe.edu.upt.autorent.controlador.api;

/** El recurso pedido a la API no existe (se responde 404). */
public class RecursoNoEncontrado extends RuntimeException {
    public RecursoNoEncontrado(String mensaje) {
        super(mensaje);
    }
}
