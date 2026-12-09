package pe.edu.upt.autorent;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pe.edu.upt.autorent.modelo.*;
import pe.edu.upt.autorent.repositorio.AsistenteRemotoPort;
import pe.edu.upt.autorent.repositorio.AsistenteRemotoPort.RespuestaAsistente;
import pe.edu.upt.autorent.servicio.contrato.*;

/** Unidad 3: API REST pública, API interna con clave de servicio y chat conectado al microservicio. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:autorent_api;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "autorent.servicio.clave=clave-de-prueba"})
class ApiRestTest {
    private static final AtomicInteger SEC = new AtomicInteger(5000);
    private static final String CLAVE = "X-Clave-Servicio";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AutoUseCase autos;
    @Autowired UsuarioUseCase usuarios;
    @Autowired ReservaUseCase reservas;
    @MockitoBean AsistenteRemotoPort asistente;

    private Auto auto() {
        return autos.guardar(new Auto(null, "API-" + SEC.incrementAndGet(), "Kia", "Picanto", 2024, "City", "Gris",
                new BigDecimal("50.00"), "x", EstadoAuto.DISPONIBLE));
    }

    private Usuario cliente() {
        int n = SEC.incrementAndGet();
        return usuarios.registrarCliente("api" + n, "Clave1234", "Ana", "Prueba", String.format("71%06d", n),
                "api" + n + "@prueba.pe", "997" + String.format("%06d", n), "Tacna");
    }

    @Test void catalogoPublicoEnJsonSinSesion() throws Exception {
        Auto a = auto();
        mvc.perform(get("/api/autos")).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$[*].id", hasItem(a.id().intValue())));
        mvc.perform(get("/api/autos/" + a.id())).andExpect(status().isOk())
                .andExpect(jsonPath("$.marca").value("Kia"))
                .andExpect(jsonPath("$.tarifaDiaria").value(50.00));
        mvc.perform(get("/api/reglas")).andExpect(status().isOk())
                .andExpect(jsonPath("$.maximoDiasAlquiler").value(30));
    }

    @Test void cotizaConLasMismasReglasYDetectaLaOcupacion() throws Exception {
        Auto a = auto();
        LocalDate d = LocalDate.now().plusDays(10);
        mvc.perform(get("/api/autos/" + a.id() + "/cotizacion").param("desde", d.toString()).param("hasta", d.plusDays(3).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dias").value(3))
                .andExpect(jsonPath("$.total").value(150.00))
                .andExpect(jsonPath("$.anticipoMinimo").value(30.00))
                .andExpect(jsonPath("$.disponible").value(true));
        reservas.crearReservaPresencial(cliente().id(), a.id(), d.plusDays(1), d.plusDays(2), new BigDecimal("50.00"),
                MetodoPago.EFECTIVO, null, null, "999111222", "trabajador");
        mvc.perform(get("/api/autos/" + a.id() + "/cotizacion").param("desde", d.toString()).param("hasta", d.plusDays(3).toString()))
                .andExpect(jsonPath("$.disponible").value(false));
        mvc.perform(get("/api/autos/" + a.id() + "/disponibilidad"))
                .andExpect(jsonPath("$[0].tipo").value("RESERVA"))
                .andExpect(jsonPath("$[0].reservaId").doesNotExist());
        // Errores en JSON: 31 días, fecha mal escrita y auto inexistente.
        mvc.perform(get("/api/autos/" + a.id() + "/cotizacion").param("desde", d.toString()).param("hasta", d.plusDays(31).toString()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error", containsString("30 días")));
        mvc.perform(get("/api/autos/" + a.id() + "/cotizacion").param("desde", "mañana").param("hasta", d.toString()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        mvc.perform(get("/api/autos/999999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Vehículo no encontrado."));
    }

    @Test void laApiPublicaNoModificaDatos() throws Exception {
        mvc.perform(post("/api/autos").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(delete("/api/autos/1")).andExpect(status().is4xxClientError());
    }

    @Test void laApiInternaExigeLaClaveDeServicioYRespetaAlDueño() throws Exception {
        Usuario c = cliente(), otro = cliente();
        Reserva r = reservas.crearReservaPresencial(c.id(), auto().id(), LocalDate.now().plusDays(3), LocalDate.now().plusDays(5),
                new BigDecimal("50.00"), MetodoPago.EFECTIVO, null, null, "999111222", "trabajador");
        String ruta = "/api/interno/clientes/" + c.username() + "/reservas";
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error").exists());
        mvc.perform(get(ruta).header(CLAVE, "incorrecta")).andExpect(status().isUnauthorized());
        // Una sesión de cliente tampoco abre la API interna: es solo para el microservicio.
        mvc.perform(get(ruta).with(user(c.username()).roles("CLIENTE"))).andExpect(status().isForbidden());

        mvc.perform(get(ruta).header(CLAVE, "clave-de-prueba")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(r.id().intValue()))
                .andExpect(jsonPath("$[0].total").value(100.00))
                .andExpect(jsonPath("$[0].pagado").value(50.00))
                .andExpect(jsonPath("$[0].saldo").value(50.00))
                .andExpect(jsonPath("$[0].dni").doesNotExist());
        mvc.perform(get(ruta + "/" + r.id()).header(CLAVE, "clave-de-prueba")).andExpect(status().isOk())
                .andExpect(jsonPath("$.pagos[0].metodo").exists());
        mvc.perform(get("/api/interno/clientes/" + otro.username() + "/reservas/" + r.id()).header(CLAVE, "clave-de-prueba"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error", containsString("no pertenece")));
    }

    @Test void elChatReenviaAlMicroservicioYGuardaElEstadoEnLaSesion() throws Exception {
        var estado1 = json.readTree("{\"interaccionId\":\"i1\",\"criterios\":{\"dias\":3}}");
        when(asistente.conversar(eq("cliente"), eq("hola"), isNull())).thenReturn(new RespuestaAsistente("IA · Gemini", "¡Hola!",
                json.readTree("[{\"id\":1,\"nombre\":\"Kia Picanto\"}]"), json.createArrayNode(), "https://otro-sitio.com", estado1));
        when(asistente.conversar(eq("cliente"), eq("otra"), eq(estado1))).thenReturn(new RespuestaAsistente("IA · Gemini", "Listo",
                json.createArrayNode(), json.createArrayNode(), "/mis-reservas/5", estado1));
        MockHttpSession sesion = new MockHttpSession();
        mvc.perform(post("/reservas/asistente").session(sesion).with(user("cliente").roles("CLIENTE")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mensaje\":\"hola\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ofertas[0].nombre").value("Kia Picanto"))
                .andExpect(jsonPath("$.enlaceMisReservas").doesNotExist())   // enlace externo descartado
                .andExpect(jsonPath("$.estado").doesNotExist());             // el estado no llega al navegador
        mvc.perform(post("/reservas/asistente").session(sesion).with(user("cliente").roles("CLIENTE")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mensaje\":\"otra\"}"))
                .andExpect(jsonPath("$.mensaje").value("Listo"))
                .andExpect(jsonPath("$.enlaceMisReservas").value("/mis-reservas/5"));
        verify(asistente).conversar(eq("cliente"), eq("otra"), eq(estado1));
    }

    @Test void siElMicroservicioNoRespondeElChatLoIndica() throws Exception {
        when(asistente.conversar(any(), any(), any())).thenThrow(new IllegalStateException("caído"));
        mvc.perform(post("/reservas/asistente").with(user("cliente").roles("CLIENTE")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mensaje\":\"hola\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modo").value("Asistente no disponible"));
        // Sin CSRF o sin rol de cliente no se puede usar.
        mvc.perform(post("/reservas/asistente").with(user("cliente").roles("CLIENTE"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mensaje\":\"hola\"}"))
                .andExpect(status().isForbidden());
    }
}
