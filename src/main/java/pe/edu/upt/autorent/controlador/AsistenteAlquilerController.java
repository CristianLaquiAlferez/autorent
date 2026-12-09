package pe.edu.upt.autorent.controlador;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.upt.autorent.repositorio.AsistenteRemotoPort;

/**
 * Chat del cliente (lo usa static/js/asistente.js). Solo clientes con sesión y token CSRF.
 * AutoRent no procesa el mensaje: lo reenvía al microservicio AutoRent-Asistente con el usuario de la sesión,
 * guarda en la sesión el estado de la conversación y devuelve al navegador solo lo que debe mostrar.
 */
@RestController
@RequestMapping("/reservas/asistente")
public class AsistenteAlquilerController {
    private static final String USUARIO = "autorent.asistente.usuario";
    private static final String ESTADO = "autorent.asistente.estado";

    private final AsistenteRemotoPort asistente;
    private final ObjectMapper json;

    public AsistenteAlquilerController(AsistenteRemotoPort asistente, ObjectMapper json) {
        this.asistente = asistente;
        this.json = json;
    }

    public record Pregunta(@NotBlank @Size(max = 500) String mensaje) { }

    public record RespuestaPublica(String modo, String mensaje, JsonNode ofertas, JsonNode reservas,
                                   String enlaceMisReservas) { }

    @PostMapping
    public RespuestaPublica consultar(@Valid @RequestBody Pregunta pregunta, Authentication authentication,
                                      HttpSession session) {
        String username = authentication.getName();
        // Si en el mismo navegador entra otro cliente, no hereda la conversación anterior.
        if (!username.equals(session.getAttribute(USUARIO))) limpiar(session);
        try {
            var r = asistente.conversar(username, pregunta.mensaje().strip(), leerEstado(session));
            session.setAttribute(USUARIO, username);
            // El estado se guarda como texto JSON en la sesión del servidor; el navegador no lo recibe.
            if (r.estado() == null || r.estado().isMissingNode() || r.estado().isNull()) session.removeAttribute(ESTADO);
            else session.setAttribute(ESTADO, r.estado().toString());
            return new RespuestaPublica(r.modo(), r.mensaje(), lista(r.ofertas()), lista(r.reservas()),
                    enlaceSeguro(r.enlaceMisReservas()));
        } catch (IllegalStateException ex) {
            return new RespuestaPublica("Asistente no disponible",
                    "En este momento no puedo conectarme con el asistente virtual. Puedes revisar el catálogo o tus reservas desde el menú.",
                    json.createArrayNode(), json.createArrayNode(), null);
        }
    }

    @PostMapping("/reiniciar")
    public Map<String, String> reiniciar(Authentication authentication, HttpSession session) {
        limpiar(session);
        session.setAttribute(USUARIO, authentication.getName());
        return Map.of("mensaje", "Conversación reiniciada.");
    }

    private JsonNode leerEstado(HttpSession session) {
        Object guardado = session.getAttribute(ESTADO);
        if (!(guardado instanceof String texto)) return null;
        try {
            return json.readTree(texto);
        } catch (Exception ex) {
            return null;
        }
    }

    private JsonNode lista(JsonNode nodo) {
        return nodo != null && nodo.isArray() ? nodo : json.createArrayNode();
    }

    /** Solo se aceptan enlaces internos a Mis reservas (nunca una dirección externa). */
    private static String enlaceSeguro(String enlace) {
        return enlace != null && enlace.matches("/mis-reservas(/\\d{1,10})?") ? enlace : null;
    }

    private static void limpiar(HttpSession session) {
        session.removeAttribute(ESTADO);
        session.removeAttribute(USUARIO);
    }
}
