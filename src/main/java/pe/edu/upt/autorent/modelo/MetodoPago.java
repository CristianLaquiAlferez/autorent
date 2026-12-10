package pe.edu.upt.autorent.modelo;

import java.util.List;

/**
 * Medios de pago de AutoRent. Hoy se aceptan solo EFECTIVO (en la sucursal) y PAYPAL (en línea, con cuenta PayPal o
 * tarjeta dentro de PayPal).
 * YAPE, TARJETA y YAPE_EN_LINEA son HISTÓRICOS: ya no se pueden usar, pero se conservan porque la base de datos guarda
 * pagos antiguos con esos valores (sin ellos no se podrían leer la caja, los reportes ni el historial).
 */
public enum MetodoPago {
    EFECTIVO("Efectivo"), PAYPAL("PayPal"),
    /** Histórico. */ YAPE("Yape (histórico)"),
    /** Histórico. */ TARJETA("Tarjeta (histórico)"),
    /** Histórico. */ YAPE_EN_LINEA("Yape en línea (histórico)");

    /** Mensaje para cualquier intento de pagar con un medio que ya no se acepta. */
    public static final String NO_DISPONIBLE = "Ese medio de pago ya no está disponible. Paga en efectivo o con PayPal.";

    private final String etiqueta;

    MetodoPago(String etiqueta) { this.etiqueta = etiqueta; }

    /** Texto para mostrar en pantallas, PDF y boletas. */
    public String getEtiqueta() { return etiqueta; }

    /** Pagos procesados por una pasarela en línea (no los confirma una persona). */
    public boolean esEnLinea() { return this == PAYPAL || this == TARJETA || this == YAPE_EN_LINEA; }

    /** ¿Se acepta hoy para un pago nuevo? */
    public boolean vigente() { return this == EFECTIVO || this == PAYPAL; }

    /** Medios que se aceptan hoy (filtros de caja y reportes). */
    public static List<MetodoPago> vigentes() { return List.of(EFECTIVO, PAYPAL); }

    /** Lo que puede elegir el cliente al reservar en la web (PayPal solo si está configurado). */
    public static List<MetodoPago> paraClienteWeb(boolean payPalConfigurado) {
        return payPalConfigurado ? List.of(EFECTIVO, PAYPAL) : List.of(EFECTIVO);
    }

    /** Lo que se puede cobrar en el mostrador (sin pasarela). */
    public static List<MetodoPago> paraMostrador() { return List.of(EFECTIVO); }
}
