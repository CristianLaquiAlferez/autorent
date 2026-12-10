package pe.edu.upt.autorent;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import pe.edu.upt.autorent.modelo.EstadoConexion;
import pe.edu.upt.autorent.servicio.contrato.ConexionesUseCase;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Página "Conexiones": sin claves configuradas, cada servicio externo aparece como "Sin configurar" y no hay errores 500. */
@SpringBootTest
@AutoConfigureMockMvc
class ConexionesTest {
    @Autowired private MockMvc mvc;
    @Autowired private ConexionesUseCase conexiones;

    @Test
    void cadaServicioTieneSuEstado() {
        List<EstadoConexion> lista = conexiones.revisar();
        assertEquals(8, lista.size());
        Map<String, EstadoConexion.Estado> e = lista.stream().collect(Collectors.toMap(EstadoConexion::servicio, EstadoConexion::estado));
        assertEquals(EstadoConexion.Estado.CONECTADO, e.get("Base de datos MySQL"));
        // En las pruebas PayPal es el simulado (PayPalDePrueba): responde como conectado.
        assertEquals(EstadoConexion.Estado.CONECTADO, e.get("PayPal Sandbox"));
        for (String s : List.of("Nubefact (SUNAT)", "Telegram", "Google", "reCAPTCHA", "Brevo"))
            assertEquals(EstadoConexion.Estado.SIN_CONFIGURAR, e.get(s), s);
        // En las pruebas el microservicio del asistente no está levantado: se informa como error, sin romper la página.
        assertEquals(EstadoConexion.Estado.ERROR, e.get("Gemini (asistente IA)"));
    }

    @Test
    void soloElAdministradorVeLaPagina() throws Exception {
        mvc.perform(get("/admin/conexiones").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sin configurar")))
                .andExpect(content().string(containsString("Telegram")))
                .andExpect(content().string(not(containsString("TOKEN-"))));
        mvc.perform(get("/admin/conexiones").with(user("trabajador").roles("TRABAJADOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/inicio").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("/admin/conexiones")));
    }
}
