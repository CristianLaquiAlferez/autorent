package pe.edu.upt.autorent.servicio;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pe.edu.upt.autorent.modelo.MetodoPago;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Medios de pago que AutoRent acepta para pagos NUEVOS (propiedad autorent.pagos.metodos).
 * Por defecto solo efectivo y PayPal. Los pagos anteriores con Yape o tarjeta se siguen mostrando
 * en el historial, la caja y los reportes, y el personal puede terminar de validar los que quedaron pendientes.
 */
@Component
public class MetodosPagoHabilitados {
    private final Set<MetodoPago> habilitados;

    public MetodosPagoHabilitados(@Value("${autorent.pagos.metodos:EFECTIVO,PAYPAL}") String lista) {
        EnumSet<MetodoPago> s = EnumSet.noneOf(MetodoPago.class);
        Arrays.stream(lista.split(",")).map(String::trim).filter(t -> !t.isEmpty())
                .forEach(t -> s.add(MetodoPago.valueOf(t.toUpperCase(Locale.ROOT))));
        if (s.isEmpty()) s.add(MetodoPago.EFECTIVO);
        this.habilitados = s;
    }

    public boolean permitido(MetodoPago m) { return m != null && habilitados.contains(m); }

    /** Lo que puede elegir el cliente al reservar en la web. */
    public List<MetodoPago> paraClienteWeb(boolean payPalConfigurado) {
        return habilitados.stream().filter(m -> m != MetodoPago.PAYPAL || payPalConfigurado).toList();
    }

    /** Lo que se puede registrar en el mostrador (sin pasarela en línea). */
    public List<MetodoPago> paraMostrador() {
        return habilitados.stream().filter(m -> !m.esEnLinea()).toList();
    }

    /** Mensaje único para cualquier intento de usar un medio deshabilitado. */
    public String mensajeNoDisponible() {
        return "Ese medio de pago ya no está disponible. Paga en efectivo"
                + (habilitados.contains(MetodoPago.PAYPAL) ? " o con PayPal." : ".");
    }
}
