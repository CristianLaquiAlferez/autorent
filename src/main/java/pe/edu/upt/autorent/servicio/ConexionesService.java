package pe.edu.upt.autorent.servicio;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pe.edu.upt.autorent.modelo.Comprobante;
import pe.edu.upt.autorent.modelo.EstadoComprobante;
import pe.edu.upt.autorent.modelo.EstadoConexion;
import pe.edu.upt.autorent.repositorio.*;
import pe.edu.upt.autorent.servicio.contrato.ConexionesUseCase;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Supplier;

/**
 * Revisa en paralelo cada servicio externo (máximo 8 segundos cada uno) y dice si está Conectado,
 * Sin configurar o con Error. Las claves nunca se muestran: solo el resultado.
 */
@Service
public class ConexionesService implements ConexionesUseCase {
    private static final long SEGUNDOS = 8;
    private final PayPalPort payPal;
    private final FacturacionElectronicaPort facturacion;
    private final ComprobanteRepositoryPort comprobantes;
    private final AsistenteRemotoPort asistente;
    private final TelegramPort telegram;
    private final CaptchaPort captcha;
    private final CorreoPort correo;
    private final DataSource baseDatos;
    private final boolean googleConfigurado;
    private final ExecutorService hilos = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "revision-conexiones"); t.setDaemon(true); return t;
    });

    public ConexionesService(PayPalPort payPal, FacturacionElectronicaPort facturacion, ComprobanteRepositoryPort comprobantes,
                             AsistenteRemotoPort asistente, TelegramPort telegram, CaptchaPort captcha, CorreoPort correo,
                             DataSource baseDatos,
                             @Value("${autorent.google.client-id:}") String googleId,
                             @Value("${autorent.google.client-secret:}") String googleSecreto) {
        this.payPal = payPal; this.facturacion = facturacion; this.comprobantes = comprobantes; this.asistente = asistente;
        this.telegram = telegram; this.captcha = captcha; this.correo = correo; this.baseDatos = baseDatos;
        this.googleConfigurado = googleId != null && !googleId.isBlank() && googleSecreto != null && !googleSecreto.isBlank();
    }

    @Override public List<EstadoConexion> revisar() {
        List<Supplier<EstadoConexion>> revisiones = List.of(
                this::baseDeDatos, this::payPal, this::nubefact, this::gemini, this::telegram,
                this::google, this::captcha, this::correo);
        List<String[]> nombres = List.of(
                new String[]{"Base de datos MySQL", "Datos del sistema"}, new String[]{"PayPal Sandbox", "Pagos en línea"},
                new String[]{"Nubefact (SUNAT)", "Boletas y notas de crédito"}, new String[]{"Gemini (asistente IA)", "Chat del cliente"},
                new String[]{"Telegram", "Avisos al cliente"}, new String[]{"Google", "Ingreso con Google"},
                new String[]{"reCAPTCHA", "Protección contra bots"}, new String[]{"Brevo", "Correos con códigos"});
        List<Future<EstadoConexion>> tareas = revisiones.stream().map(r -> hilos.submit((Callable<EstadoConexion>) r::get)).toList();
        List<EstadoConexion> r = new ArrayList<>();
        for (int i = 0; i < tareas.size(); i++) {
            try {
                r.add(tareas.get(i).get(SEGUNDOS, TimeUnit.SECONDS));
            } catch (TimeoutException ex) {
                tareas.get(i).cancel(true);
                r.add(EstadoConexion.error(nombres.get(i)[0], nombres.get(i)[1], "No respondió en " + SEGUNDOS + " segundos."));
            } catch (Exception ex) {
                r.add(EstadoConexion.error(nombres.get(i)[0], nombres.get(i)[1], "No se pudo revisar."));
            }
        }
        return r;
    }

    private EstadoConexion baseDeDatos() {
        String s = "Base de datos MySQL", p = "Datos del sistema";
        try (Connection c = baseDatos.getConnection()) {
            var m = c.getMetaData();
            return c.isValid(3) ? EstadoConexion.ok(s, p, m.getDatabaseProductName() + " " + m.getDatabaseProductVersion())
                    : EstadoConexion.error(s, p, "La conexión no es válida.");
        } catch (Exception ex) {
            return EstadoConexion.error(s, p, "No se pudo conectar.");
        }
    }

    private EstadoConexion payPal() {
        String s = "PayPal Sandbox", p = "Pagos en línea";
        if (!payPal.configurado()) return EstadoConexion.sinConfigurar(s, p, "Faltan PAYPAL_CLIENT_ID y PAYPAL_CLIENT_SECRET.");
        String error = payPal.probarConexion();
        return error == null ? EstadoConexion.ok(s, p, "Credenciales aceptadas por PayPal (" + payPal.moneda() + ").")
                : EstadoConexion.error(s, p, error);
    }

    private EstadoConexion nubefact() {
        String s = "Nubefact (SUNAT)", p = "Boletas y notas de crédito";
        if (!facturacion.envioReal()) return EstadoConexion.sinConfigurar(s, p, "Modo de prueba interno (faltan NUBEFACT_RUTA y NUBEFACT_TOKEN).");
        var ultimo = comprobantes.findAll().stream().filter(c -> "NUBEFACT".equalsIgnoreCase(c.proveedor()))
                .max(Comparator.comparing(Comprobante::id));
        if (ultimo.isEmpty()) return EstadoConexion.ok(s, p, "Configurado; todavía no hay comprobantes enviados.");
        Comprobante c = ultimo.get();
        return c.estado() == EstadoComprobante.ERROR || c.estado() == EstadoComprobante.RECHAZADO
                ? EstadoConexion.error(s, p, "El último envío (" + c.serieNumero() + ") falló: " + (c.mensaje() == null ? "sin detalle" : c.mensaje()))
                : EstadoConexion.ok(s, p, "Último comprobante " + c.serieNumero() + ": " + c.estado().name().toLowerCase() + ".");
    }

    private EstadoConexion gemini() {
        String s = "Gemini (asistente IA)", p = "Chat del cliente";
        Boolean gemini = asistente.geminiConfigurado();
        if (gemini == null) return EstadoConexion.error(s, p, "El microservicio AutoRent-Asistente no responde; el chat no está disponible.");
        return gemini ? EstadoConexion.ok(s, p, "Microservicio activo y Gemini configurado (si Gemini falla, responde en modo local).")
                : EstadoConexion.sinConfigurar(s, p, "Microservicio activo en modo local (falta GEMINI_API_KEY).");
    }

    private EstadoConexion telegram() {
        String s = "Telegram", p = "Avisos al cliente";
        if (!telegram.configurado()) return EstadoConexion.sinConfigurar(s, p, "Falta TELEGRAM_BOT_TOKEN.");
        return telegram.nombreBot().map(n -> EstadoConexion.ok(s, p, "Bot @" + n + " activo."))
                .orElseGet(() -> EstadoConexion.error(s, p, "Telegram no aceptó el token o no respondió."));
    }

    private EstadoConexion google() {
        String s = "Google", p = "Ingreso con Google";
        return googleConfigurado ? EstadoConexion.ok(s, p, "Botón \"Continuar con Google\" activo.")
                : EstadoConexion.sinConfigurar(s, p, "Faltan GOOGLE_CLIENT_ID y GOOGLE_CLIENT_SECRET.");
    }

    private EstadoConexion captcha() {
        String s = "reCAPTCHA", p = "Protección contra bots";
        if (!captcha.activo()) return EstadoConexion.sinConfigurar(s, p, "Faltan RECAPTCHA_SITE_KEY y RECAPTCHA_SECRET_KEY.");
        String error = captcha.probarConexion();
        return error == null ? EstadoConexion.ok(s, p, "Clave aceptada por Google; activo en ingreso, registro y recuperación.")
                : EstadoConexion.error(s, p, error);
    }

    private EstadoConexion correo() {
        String s = "Brevo", p = "Correos con códigos";
        if (!correo.configurado()) return EstadoConexion.sinConfigurar(s, p, "Faltan BREVO_API_KEY y CORREO_REMITENTE (los códigos se muestran en la consola).");
        String ultimo = correo.ultimoEnvio();
        if (ultimo == null) return EstadoConexion.ok(s, p, "Configurado; aún no se envían correos desde el último reinicio.");
        return correo.ultimoEnvioFallo() ? EstadoConexion.error(s, p, ultimo) : EstadoConexion.ok(s, p, ultimo);
    }
}
