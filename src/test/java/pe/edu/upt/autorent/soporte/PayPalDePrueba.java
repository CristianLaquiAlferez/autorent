package pe.edu.upt.autorent.soporte;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import pe.edu.upt.autorent.modelo.MetodoPago;
import pe.edu.upt.autorent.modelo.OrdenEnLinea;
import pe.edu.upt.autorent.modelo.ResultadoCobro;
import pe.edu.upt.autorent.modelo.ResultadoReembolso;
import pe.edu.upt.autorent.repositorio.PayPalPort;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * PayPal simulado para todas las pruebas (no sale a internet). Por defecto aprueba cada orden; una prueba puede
 * cambiar el modo para que rechace o cobre un monto distinto. Registra los reembolsos.
 */
@Component
@Primary
public class PayPalDePrueba implements PayPalPort {
    public enum Modo { APROBAR, RECHAZAR, MONTO_DISTINTO }

    public volatile Modo modo = Modo.APROBAR;
    public final Map<String, BigDecimal> ordenes = new ConcurrentHashMap<>();
    public final List<String> reembolsos = Collections.synchronizedList(new ArrayList<>());
    private final AtomicInteger secuencia = new AtomicInteger();

    @Override public boolean configurado() { return true; }
    @Override public String clientId() { return "falso"; }
    @Override public String moneda() { return "USD"; }
    @Override public BigDecimal convertir(BigDecimal soles) { return soles.divide(new BigDecimal("3.75"), 2, RoundingMode.HALF_UP); }

    @Override public OrdenEnLinea crearOrden(String referencia, BigDecimal montoSoles, String descripcion) {
        String id = "ORD-" + secuencia.incrementAndGet();
        ordenes.put(id, convertir(montoSoles));
        return new OrdenEnLinea(id, convertir(montoSoles), "USD");
    }

    @Override public ResultadoCobro capturar(String ordenId) {
        BigDecimal monto = ordenes.get(ordenId);
        if (monto == null) return ResultadoCobro.rechazado("La orden no existe.");
        return switch (modo) {
            case RECHAZAR -> ResultadoCobro.rechazado("PayPal rechazó el medio de pago. Elija otro.");
            case MONTO_DISTINTO -> new ResultadoCobro(true, "CAP-" + ordenId, MetodoPago.PAYPAL, "PayPal comprador@personal.example.com",
                    "ok", monto.subtract(new BigDecimal("1.00")), "USD");
            case APROBAR -> new ResultadoCobro(true, "CAP-" + ordenId, MetodoPago.PAYPAL, "PayPal comprador@personal.example.com",
                    "ok", monto, "USD");
        };
    }

    @Override public ResultadoReembolso reembolsar(String capturaId, BigDecimal montoSoles) {
        reembolsos.add(capturaId);
        return new ResultadoReembolso(true, "REF-" + capturaId, "ok");
    }
}
