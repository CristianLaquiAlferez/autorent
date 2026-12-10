package pe.edu.upt.autorent.soporte;

import pe.edu.upt.autorent.modelo.ResultadoCobro;
import pe.edu.upt.autorent.servicio.contrato.PagoEnLineaUseCase;

/** Paga en línea con el PayPal simulado: crea la orden (como el botón de PayPal) y la captura (como el servidor). */
public final class PagosDePrueba {
    private PagosDePrueba() { }

    public static ResultadoCobro pagarConPayPal(PagoEnLineaUseCase pagos, String username, Long pagoId) {
        var orden = pagos.crearOrdenPayPal(username, pagoId);
        return pagos.capturarPayPal(username, pagoId, orden.id());
    }
}
