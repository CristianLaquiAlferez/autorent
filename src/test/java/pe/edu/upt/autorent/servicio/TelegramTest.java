package pe.edu.upt.autorent.servicio;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pe.edu.upt.autorent.modelo.*;
import pe.edu.upt.autorent.repositorio.TelegramPort;
import pe.edu.upt.autorent.servicio.contrato.AutoUseCase;
import pe.edu.upt.autorent.servicio.contrato.ReservaUseCase;
import pe.edu.upt.autorent.servicio.contrato.TelegramUseCase;
import pe.edu.upt.autorent.servicio.contrato.UsuarioUseCase;

import java.math.BigDecimal;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Bot de Telegram con un Telegram simulado: vinculación con enlace de un solo uso (15 minutos), avisos en cada
 * paso de la reserva, recordatorios sin repetirse, comandos del bot y webhook protegido por la cabecera secreta.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:autorent_telegram;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "autorent.telegram.token=123456:TOKEN-DE-PRUEBA",
        "autorent.url-publica=autorent.test"})
class TelegramTest {

    static class BotPrueba implements TelegramPort {
        final List<Object[]> enviados = new ArrayList<>();
        String webhook;
        @Override public boolean configurado() { return true; }
        @Override public Optional<String> nombreBot() { return Optional.of("autorent_test_bot"); }
        @Override public synchronized void enviar(long chatId, String texto) { enviados.add(new Object[]{chatId, texto}); }
        @Override public boolean registrarWebhook(String url, String secreto) { webhook = url; return true; }
        synchronized List<String> a(long chat) { return enviados.stream().filter(e -> (long) e[0] == chat).map(e -> (String) e[1]).toList(); }
    }

    static class Reloj extends Clock {
        Instant ahora = Instant.now();
        @Override public ZoneId getZone() { return ZoneId.of("America/Lima"); }
        @Override public Clock withZone(ZoneId z) { return this; }
        @Override public Instant instant() { return ahora; }
    }

    @TestConfiguration
    static class Config {
        @Bean @Primary BotPrueba botPrueba() { return new BotPrueba(); }
        @Bean @Primary Reloj relojTelegram() { return new Reloj(); }
    }

    private static final AtomicInteger SEC = new AtomicInteger(300);
    @Autowired private BotPrueba bot;
    @Autowired private Reloj reloj;
    @Autowired private TelegramUseCase telegram;
    @Autowired private UsuarioUseCase usuarios;
    @Autowired private AutoUseCase autos;
    @Autowired private ReservaUseCase reservas;
    @Autowired private MockMvc mvc;

    @BeforeEach void reiniciar() { reloj.ahora = Instant.now(); }

    private Usuario cliente() {
        int n = SEC.incrementAndGet();
        return usuarios.registrarCliente("tg" + n, "Clave1234", "Nora", "Telegram", String.format("73%06d", n),
                "tg" + n + "@prueba.pe", "998" + String.format("%06d", n), "Tacna");
    }

    private Auto auto() {
        int n = SEC.incrementAndGet();
        return autos.guardar(new Auto(null, "TLG-" + n, "Nissan", "Versa", 2024, "Sedán", "Blanco",
                new BigDecimal("120.00"), "Auto de prueba", EstadoAuto.DISPONIBLE));
    }

    private static String token(String enlace) { return enlace.substring(enlace.indexOf("start=") + 6); }

    private long vincular(Usuario u) {
        long chat = 9_000_000L + SEC.incrementAndGet();
        telegram.procesarMensaje(chat, "/start " + token(telegram.enlaceVinculacion(u.username())));
        return chat;
    }

    @Test
    void elWebhookSeRegistraConLaDireccionPublica() {
        assertEquals("https://autorent.test/api/telegram/webhook", bot.webhook);
    }

    @Test
    void vinculacionConEnlaceDeUnSoloUso() {
        Usuario u = cliente();
        String enlace = telegram.enlaceVinculacion(u.username());
        assertTrue(enlace.startsWith("https://t.me/autorent_test_bot?start="), enlace);
        assertFalse(telegram.vinculado(u.username()));
        telegram.procesarMensaje(5551L, "/start " + token(enlace));
        assertTrue(telegram.vinculado(u.username()));
        assertTrue(bot.a(5551L).get(0).startsWith("Listo, Nora. Tu cuenta AutoRent (" + u.username() + ") quedó vinculada."));
        // El mismo enlace no sirve dos veces (otra persona no puede usarlo).
        telegram.procesarMensaje(5552L, "/start " + token(enlace));
        assertTrue(bot.a(5552L).get(0).startsWith("Ese enlace ya se usó o venció"));
        // Un enlace nuevo anula el anterior que no se usó.
        Usuario otro = cliente();
        String primero = telegram.enlaceVinculacion(otro.username());
        String segundo = telegram.enlaceVinculacion(otro.username());
        telegram.procesarMensaje(5553L, "/start " + token(primero));
        assertTrue(bot.a(5553L).get(0).startsWith("Ese enlace ya se usó o venció"));
        telegram.procesarMensaje(5553L, "/start " + token(segundo));
        assertTrue(telegram.vinculado(otro.username()));
    }

    @Test
    void elEnlaceVenceALos15Minutos() {
        Usuario u = cliente();
        String enlace = telegram.enlaceVinculacion(u.username());
        reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(16));
        telegram.procesarMensaje(5560L, "/start " + token(enlace));
        assertFalse(telegram.vinculado(u.username()));
        assertTrue(bot.a(5560L).get(0).contains("venció (dura 15 minutos)"));
    }

    @Test
    void avisaCadaPasoSoloAlClienteVinculado() {
        Usuario u = cliente(); Auto a = auto();
        long chat = vincular(u);
        Usuario sinTelegram = cliente();
        LocalDate hoy = LocalDate.now(reloj);
        Reserva r = reservas.crearReservaPresencial(u.id(), a.id(), hoy.plusDays(5), hoy.plusDays(7),
                new BigDecimal("100.00"), MetodoPago.EFECTIVO, null, null, "999111333", "trabajador");
        List<String> recibidos = bot.a(chat);
        assertTrue(recibidos.stream().anyMatch(m -> m.contains("Reserva N.° " + r.id()) && m.contains("Reserva registrada: Nissan Versa")),
                recibidos.toString());
        assertTrue(recibidos.stream().anyMatch(m -> m.contains("Pago confirmado.")), recibidos.toString());
        int antes = bot.enviados.size();
        reservas.cancelarReserva(r.id(), "trabajador", "El cliente cambió de planes.");
        assertTrue(bot.a(chat).stream().anyMatch(m -> m.contains("fue cancelada")));
        // Otro cliente sin Telegram: su reserva no genera mensajes.
        int total = bot.enviados.size();
        reservas.crearReservaPresencial(sinTelegram.id(), a.id(), hoy.plusDays(20), hoy.plusDays(21),
                new BigDecimal("50.00"), MetodoPago.EFECTIVO, null, null, "999111444", "trabajador");
        assertEquals(total, bot.enviados.size());
        assertTrue(total > antes);
    }

    @Test
    void recordatoriosDelDiaAnteriorSinRepetir() {
        Usuario u = cliente(); Auto a = auto();
        long chat = vincular(u);
        LocalDate manana = LocalDate.now(reloj).plusDays(1);
        reservas.crearReservaPresencial(u.id(), a.id(), manana, manana.plusDays(2),
                new BigDecimal("120.00"), MetodoPago.EFECTIVO, null, null, "999111555", "trabajador");
        assertTrue(telegram.enviarRecordatorios() >= 1);
        assertTrue(bot.a(chat).stream().anyMatch(m -> m.contains("mañana") && m.contains("recoges el Nissan Versa")));
        long antes = bot.a(chat).size();
        telegram.enviarRecordatorios();
        assertEquals(antes, bot.a(chat).size(), "el recordatorio no se repite");
    }

    @Test
    void comandosDelBot() {
        Usuario u = cliente(); Auto a = auto();
        long chat = vincular(u);
        LocalDate hoy = LocalDate.now(reloj);
        reservas.crearReservaPresencial(u.id(), a.id(), hoy.plusDays(30), hoy.plusDays(31),
                new BigDecimal("100.00"), MetodoPago.EFECTIVO, null, null, "999111666", "trabajador");
        telegram.procesarMensaje(chat, "/reservas");
        assertTrue(bot.a(chat).get(bot.a(chat).size() - 1).startsWith("Tus reservas activas:"));
        telegram.procesarMensaje(chat, "/desvincular");
        assertFalse(telegram.vinculado(u.username()));
        telegram.procesarMensaje(chat, "hola");
        assertTrue(bot.a(chat).get(bot.a(chat).size() - 1).contains("Vincular Telegram"));
    }

    @Test
    void elWebhookExigeLaCabeceraSecreta() throws Exception {
        String cuerpo = "{\"message\":{\"chat\":{\"id\":7771,\"type\":\"private\"},\"text\":\"hola\"}}";
        mvc.perform(post("/api/telegram/webhook").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token", "falso")
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isForbidden());
        assertTrue(bot.a(7771).isEmpty());
        String secreto = TelegramService.sha256("autorent-webhook:123456:TOKEN-DE-PRUEBA").substring(0, 48);
        mvc.perform(post("/api/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token", secreto)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk());
        assertTrue(bot.a(7771).get(0).contains("Vincular Telegram"));
        // Mensajes que no son de un chat privado (grupos) se ignoran.
        mvc.perform(post("/api/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token", secreto)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":{\"chat\":{\"id\":7772,\"type\":\"group\"},\"text\":\"/reservas\"}}"))
                .andExpect(status().isOk());
        assertTrue(bot.a(7772).isEmpty());
    }

    @Test
    void misDatosMuestraLaOpcionYElEnlaceAbreTelegram() throws Exception {
        Usuario u = cliente();
        mvc.perform(get("/mi-cuenta").with(user(u.username()).roles("CLIENTE")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Vincular Telegram")));
        mvc.perform(post("/mi-cuenta/telegram/vincular").with(csrf()).with(user(u.username()).roles("CLIENTE")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("https://t.me/autorent_test_bot?start=")));
        vincular(u);
        mvc.perform(get("/mi-cuenta").with(user(u.username()).roles("CLIENTE")))
                .andExpect(content().string(containsString("Desvincular Telegram")));
        mvc.perform(post("/mi-cuenta/telegram/desvincular").with(csrf()).with(user(u.username()).roles("CLIENTE")))
                .andExpect(redirectedUrl("/mi-cuenta"));
        assertFalse(telegram.vinculado(u.username()));
    }
}
