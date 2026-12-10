package pe.edu.upt.autorent.servicio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import pe.edu.upt.autorent.modelo.EstadoReserva;
import pe.edu.upt.autorent.modelo.Reserva;
import pe.edu.upt.autorent.modelo.Usuario;
import pe.edu.upt.autorent.repositorio.ReservaRepositoryPort;
import pe.edu.upt.autorent.repositorio.TelegramPort;
import pe.edu.upt.autorent.repositorio.TelegramRepositoryPort;
import pe.edu.upt.autorent.repositorio.UsuarioRepositoryPort;
import pe.edu.upt.autorent.servicio.contrato.TelegramUseCase;
import pe.edu.upt.autorent.servicio.evento.AccionReservaEvento;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * Bot de Telegram de AutoRent. El cliente vincula su cuenta desde "Mis datos" con un enlace de un solo uso
 * (vence en 15 minutos) y desde ahí recibe un aviso en cada paso de sus reservas, más recordatorios
 * el día anterior al recojo y a la devolución. Sin token del bot, nada de esto se activa.
 */
@Service
public class TelegramService implements TelegramUseCase {
    private static final Logger log = LoggerFactory.getLogger(TelegramService.class);
    static final int MINUTOS_ENLACE = 15;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Set<EstadoReserva> TERMINADAS = Set.of(EstadoReserva.CANCELADA, EstadoReserva.VENCIDA,
            EstadoReserva.FINALIZADA, EstadoReserva.NO_PRESENTADO);
    private static final SecureRandom AZAR = new SecureRandom();

    private final TelegramPort bot;
    private final TelegramRepositoryPort telegram;
    private final UsuarioRepositoryPort usuarios;
    private final ReservaRepositoryPort reservas;
    private final Clock reloj;
    private final String urlPublica;
    private final String secretoWebhook;

    public TelegramService(TelegramPort bot, TelegramRepositoryPort telegram, UsuarioRepositoryPort usuarios,
                           ReservaRepositoryPort reservas, Clock reloj,
                           @Value("${autorent.url-publica:}") String urlPublica,
                           @Value("${autorent.telegram.token:}") String tokenBot) {
        this.secretoWebhook = sha256("autorent-webhook:" + (tokenBot == null ? "" : tokenBot.strip())).substring(0, 48);
        this.bot = bot; this.telegram = telegram; this.usuarios = usuarios; this.reservas = reservas; this.reloj = reloj;
        String u = urlPublica == null ? "" : urlPublica.strip();
        if (!u.isEmpty() && !u.startsWith("http")) u = "https://" + u;
        this.urlPublica = u.endsWith("/") ? u.substring(0, u.length() - 1) : u;
    }

    @Override public boolean activo() { return bot.configurado(); }

    /** Al arrancar en Railway (con dirección pública), le dice a Telegram adónde enviar los mensajes del bot. */
    @EventListener(ApplicationReadyEvent.class)
    public void registrarWebhook() {
        if (!activo()) return;
        // Se consulta el nombre del bot al arrancar: queda guardado y la página Conexiones responde al instante.
        bot.nombreBot();
        if (urlPublica.isEmpty()) {
            log.info("Telegram: sin dirección pública (autorent.url-publica); se envían avisos, pero el bot no recibe mensajes.");
            return;
        }
        bot.registrarWebhook(urlPublica + "/api/telegram/webhook", secreto());
    }

    @Override @Transactional(readOnly = true) public boolean vinculado(String username) {
        return usuarios.findByUsername(username).flatMap(u -> telegram.chatDe(u.id())).isPresent();
    }

    @Override @Transactional public String enlaceVinculacion(String username) {
        if (!activo()) throw new IllegalArgumentException("Los avisos por Telegram no están disponibles.");
        String nombre = bot.nombreBot().orElseThrow(() ->
                new IllegalArgumentException("El bot de Telegram no responde en este momento. Inténtalo en unos minutos."));
        Usuario u = usuarios.findByUsername(username).orElseThrow();
        byte[] b = new byte[24];
        AZAR.nextBytes(b);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        telegram.anularEnlaces(u.id());
        telegram.guardarEnlace(sha256(token), u.id(), LocalDateTime.now(reloj).plusMinutes(MINUTOS_ENLACE));
        return "https://t.me/" + nombre + "?start=" + token;
    }

    @Override @Transactional public void desvincular(String username) {
        usuarios.findByUsername(username).ifPresent(u -> {
            telegram.chatDe(u.id()).ifPresent(chat -> bot.enviar(chat, "Desvinculaste tu cuenta de AutoRent. Ya no recibirás avisos aquí."));
            telegram.desvincular(u.id());
        });
    }

    @Override public boolean secretoValido(String recibido) {
        return activo() && recibido != null
                && MessageDigest.isEqual(secreto().getBytes(StandardCharsets.UTF_8), recibido.getBytes(StandardCharsets.UTF_8));
    }

    @Override @Transactional public void procesarMensaje(long chatId, String texto) {
        String t = texto == null ? "" : texto.strip();
        String comando = t.split("\\s+", 2)[0].toLowerCase();
        if (comando.contains("@")) comando = comando.substring(0, comando.indexOf('@'));
        var usuario = telegram.usuarioDelChat(chatId).flatMap(usuarios::findById);

        if (comando.equals("/start") && t.contains(" ")) {
            String token = t.substring(t.indexOf(' ') + 1).strip();
            var dueno = token.matches("[A-Za-z0-9_-]{16,64}")
                    ? telegram.usarEnlace(sha256(token), LocalDateTime.now(reloj)).flatMap(usuarios::findById)
                    : java.util.Optional.<Usuario>empty();
            if (dueno.isEmpty()) {
                bot.enviar(chatId, "Ese enlace ya se usó o venció (dura " + MINUTOS_ENLACE + " minutos). "
                        + "Genera uno nuevo en AutoRent > Mis datos > Vincular Telegram.");
                return;
            }
            Usuario u = dueno.get();
            telegram.vincular(u.id(), chatId, LocalDateTime.now(reloj));
            bot.enviar(chatId, "Listo, " + u.nombres() + ". Tu cuenta AutoRent (" + u.username() + ") quedó vinculada.\n"
                    + "Te avisaré aquí cada paso de tus reservas: creación, pagos, entrega, recepción, cancelaciones y "
                    + "devoluciones, y te recordaré el día anterior al recojo y a la devolución.\n\n" + AYUDA);
            return;
        }
        if (usuario.isEmpty()) {
            bot.enviar(chatId, "Hola, soy el asistente de avisos de AutoRent Tacna.\n"
                    + "Para recibir avisos de tus reservas, entra a AutoRent > Mis datos > Vincular Telegram.");
            return;
        }
        switch (comando) {
            case "/reservas" -> bot.enviar(chatId, misReservas(usuario.get()));
            case "/desvincular" -> {
                telegram.desvincular(usuario.get().id());
                bot.enviar(chatId, "Listo, ya no recibirás avisos de AutoRent aquí. Puedes volver a vincularte desde Mis datos.");
            }
            default -> bot.enviar(chatId, "Hola, " + usuario.get().nombres() + ".\n" + AYUDA);
        }
    }

    private static final String AYUDA = "Comandos:\n/reservas - tus reservas activas\n/desvincular - dejar de recibir avisos";

    private String misReservas(Usuario u) {
        List<Reserva> activas = reservas.findByClienteId(u.id()).stream()
                .filter(r -> !TERMINADAS.contains(r.estado()))
                .sorted(java.util.Comparator.comparing(Reserva::fechaInicio)).limit(5).toList();
        if (activas.isEmpty()) return "No tienes reservas activas. Puedes reservar en la web de AutoRent.";
        StringBuilder sb = new StringBuilder("Tus reservas activas:\n");
        for (Reserva r : activas) {
            sb.append("\nN.° ").append(r.id()).append(" · ").append(auto(r)).append("\n")
              .append(r.fechaInicio().format(FECHA)).append(" al ").append(r.fechaFin().format(FECHA))
              .append(" · ").append(estado(r.estado())).append("\n");
        }
        return sb.toString();
    }

    /** Aviso al cliente cuando la acción ya quedó guardada (después del COMMIT). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void alAnotarAccion(AccionReservaEvento e) {
        if (!activo()) return;
        try {
            reservas.findById(e.reservaId()).ifPresent(r -> telegram.chatDe(r.cliente().id()).ifPresent(chat -> {
                String m = mensaje(e, r);
                if (m != null) bot.enviar(chat, m);
            }));
        } catch (RuntimeException ex) {
            log.warn("No se pudo preparar el aviso de Telegram de la reserva {}: {}", e.reservaId(), ex.getMessage());
        }
    }

    String mensaje(AccionReservaEvento e, Reserva r) {
        String cab = "AutoRent · Reserva N.° " + r.id() + "\n";
        String fechas = r.fechaInicio().format(FECHA) + " al " + r.fechaFin().format(FECHA);
        String detalle = e.detalle() == null || e.detalle().isBlank() ? "" : "\n" + e.detalle();
        return switch (e.accion()) {
            case CREADA -> cab + "Reserva registrada: " + auto(r) + ", del " + fechas + ".\nTotal: S/ " + r.total()
                    + "\nEstado: " + estado(r.estado()) + ".";
            case PAGO_CONFIRMADO -> cab + "Pago confirmado." + detalle
                    + (e.despues() == EstadoReserva.CONFIRMADA ? "\nTu reserva está CONFIRMADA." : "");
            case PAGO_RECHAZADO -> cab + "Pago rechazado." + detalle;
            case ENTREGA -> cab + "Te entregamos el " + auto(r) + ". Devuélvelo el " + r.fechaFin().format(FECHA) + ". ¡Buen viaje!";
            case RECEPCION -> cab + "Recibimos el " + auto(r) + ". Gracias por alquilar con AutoRent." + detalle;
            case CARGO_ADICIONAL -> cab + "Se registró un cargo adicional." + detalle;
            case CANCELADA, ANULADA -> cab + "Tu reserva del " + auto(r) + " (" + fechas + ") fue cancelada." + detalle;
            case VENCIDA -> cab + "Tu reserva venció porque no se registró el pago a tiempo.";
            case NO_PRESENTADO -> cab + "No te presentaste a recoger el " + auto(r) + " el " + r.fechaInicio().format(FECHA) + ".";
            case DEVOLUCION_REGISTRADA -> cab + "Registramos la devolución de tu dinero." + detalle;
            case DEVOLUCION_COMPLETADA -> cab + "Tu devolución de dinero se completó." + detalle;
            default -> null;   // pagos registrados, intentos en línea y comprobantes: el cliente los ve en pantalla
        };
    }

    @Override @Transactional public int enviarRecordatorios() {
        if (!activo()) return 0;
        LocalDate manana = LocalDate.now(reloj).plusDays(1);
        int enviados = 0;
        for (Reserva r : reservas.findByEstadoIn(List.of(EstadoReserva.CONFIRMADA, EstadoReserva.EN_CURSO))) {
            String tipo = null, texto = null;
            if (r.estado() == EstadoReserva.CONFIRMADA && r.fechaInicio().equals(manana)) {
                tipo = "RECOJO";
                texto = "Recordatorio: mañana " + manana.format(FECHA) + " recoges el " + auto(r)
                        + " (reserva N.° " + r.id() + "). Trae tu DNI y tu licencia de conducir.";
            } else if (r.estado() == EstadoReserva.EN_CURSO && r.fechaFin().equals(manana)) {
                tipo = "DEVOLUCION";
                texto = "Recordatorio: mañana " + manana.format(FECHA) + " devuelves el " + auto(r)
                        + " (reserva N.° " + r.id() + "). Devuélvelo a tiempo para evitar cargos.";
            }
            if (tipo == null) continue;
            var chat = telegram.chatDe(r.cliente().id());
            if (chat.isEmpty()) continue;
            if (telegram.marcarRecordatorio(r.id(), tipo, LocalDateTime.now(reloj))) {
                bot.enviar(chat.get(), "AutoRent\n" + texto);
                enviados++;
            }
        }
        return enviados;
    }

    private static String auto(Reserva r) {
        return r.auto().marca() + " " + r.auto().modelo() + " (" + r.auto().placa() + ")";
    }

    private static String estado(EstadoReserva e) {
        return switch (e) {
            case PENDIENTE_PAGO -> "pendiente de pago";
            case PENDIENTE_VALIDACION -> "pago en validación";
            case CONFIRMADA -> "confirmada";
            case EN_CURSO -> "en curso";
            default -> e.name().toLowerCase().replace('_', ' ');
        };
    }

    /** Clave que Telegram repite en cada mensaje al webhook; se deriva del token, así no hay otra variable. */
    private String secreto() { return secretoWebhook; }

    static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) { throw new IllegalStateException(ex); }
    }
}
