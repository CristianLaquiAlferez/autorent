package pe.edu.upt.autorent.repositorio;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Puerto de salida hacia el microservicio "AutoRent-Asistente" (asistente virtual con IA).
 * AutoRent no conversa con Gemini: le envía el mensaje del cliente al microservicio y muestra su respuesta.
 * Si el microservicio no responde, el adaptador lanza IllegalStateException.
 */
public interface AsistenteRemotoPort {

    /**
     * @param username cliente con sesión iniciada en AutoRent
     * @param estado   estado de la conversación devuelto en la respuesta anterior (null si es nueva)
     */
    RespuestaAsistente conversar(String username, String mensaje, JsonNode estado);

    /**
     * Respuesta del microservicio. ofertas y reservas son las tarjetas que dibuja el chat;
     * estado se guarda en la sesión y se reenvía con el siguiente mensaje (no se envía al navegador).
     */
    record RespuestaAsistente(String modo, String mensaje, JsonNode ofertas, JsonNode reservas,
                              String enlaceMisReservas, JsonNode estado) { }

    /** Consulta el estado del microservicio: null si no responde; si responde, si Gemini está configurado. */
    default Boolean geminiConfigurado() { return null; }
}
