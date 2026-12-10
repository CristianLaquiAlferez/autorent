package pe.edu.upt.autorent.dao.microservicio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import pe.edu.upt.autorent.conexion.seguridad.ClaveServicioFilter;
import pe.edu.upt.autorent.repositorio.AsistenteRemotoPort;

/**
 * Adaptador de salida: llama por HTTP (RestClient) al microservicio del asistente.
 * POST {ASISTENTE_URL}/api/asistente/conversaciones con la cabecera X-Clave-Servicio.
 */
@Component
public class AsistenteMicroservicioAdapter implements AsistenteRemotoPort {
    private static final Logger log = LoggerFactory.getLogger(AsistenteMicroservicioAdapter.class);
    private final RestClient http;
    private final ObjectMapper json;

    public AsistenteMicroservicioAdapter(RestClient.Builder builder, ObjectMapper json,
            @Value("${autorent.asistente.url:http://localhost:8081}") String url,
            @Value("${autorent.servicio.clave:}") String claveServicio) {
        this.json = json;
        var fabrica = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4)).build());
        // La IA puede tardar: varias rondas de herramientas con Gemini y, si está saturado, un modelo de respaldo.
        // El microservicio corta cada llamada a Gemini antes, así que siempre contesta dentro de este plazo.
        fabrica.setReadTimeout(Duration.ofSeconds(120));
        this.http = builder.baseUrl(url.replaceAll("/+$", ""))
                .requestFactory(fabrica)
                .defaultHeader(ClaveServicioFilter.CABECERA, claveServicio == null ? "" : claveServicio.strip())
                .build();
    }

    @Override
    public RespuestaAsistente conversar(String username, String mensaje, JsonNode estado) {
        var cuerpo = json.createObjectNode().put("username", username).put("mensaje", mensaje);
        if (estado != null && !estado.isNull()) cuerpo.set("estado", estado);
        try {
            JsonNode r = http.post().uri("/api/asistente/conversaciones")
                    .contentType(MediaType.APPLICATION_JSON).body(cuerpo)
                    .retrieve().body(JsonNode.class);
            if (r == null) throw new IllegalStateException("El asistente devolvió una respuesta vacía.");
            return new RespuestaAsistente(r.path("modo").asText("Asistente AutoRent"), r.path("mensaje").asText(""),
                    r.path("ofertas"), r.path("reservas"),
                    r.hasNonNull("enlaceMisReservas") ? r.get("enlaceMisReservas").asText() : null, r.path("estado"));
        } catch (RestClientResponseException ex) {
            log.warn("El microservicio del asistente respondió HTTP {}: {}", ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw new IllegalStateException("El asistente no está disponible.", ex);
        } catch (RestClientException ex) {
            log.warn("No se pudo conectar con el microservicio del asistente: {}", ex.getMessage());
            throw new IllegalStateException("El asistente no está disponible.", ex);
        }
    }

    @Override public Boolean geminiConfigurado() {
        try {
            JsonNode r = http.get().uri("/api/estado").retrieve().body(JsonNode.class);
            return r != null && r.path("geminiConfigurado").asBoolean(false);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
