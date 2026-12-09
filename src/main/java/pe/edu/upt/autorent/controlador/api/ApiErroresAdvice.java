package pe.edu.upt.autorent.controlador.api;

import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Errores de la API en JSON ({"error": "..."}) en vez de la página HTML de error.
 * Solo aplica a los controladores de este paquete; las pantallas siguen usando ErrorOperacionControllerAdvice.
 */
@RestControllerAdvice(basePackageClasses = ApiErroresAdvice.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiErroresAdvice {

    @ExceptionHandler(RecursoNoEncontrado.class)
    public ResponseEntity<Map<String, String>> noEncontrado(RecursoNoEncontrado ex) {
        return error(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /** Regla de negocio incumplida (fechas inválidas, reserva ajena, etc.). */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> negocio(IllegalArgumentException ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Map<String, String>> parametros(Exception ex) {
        return error(HttpStatus.BAD_REQUEST, "Faltan parámetros o tienen un formato incorrecto. Las fechas van como yyyy-MM-dd.");
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).body(Map.of("error", mensaje == null ? "Solicitud inválida." : mensaje));
    }
}
