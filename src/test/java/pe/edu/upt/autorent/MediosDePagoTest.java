package pe.edu.upt.autorent;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pe.edu.upt.autorent.modelo.*;
import pe.edu.upt.autorent.servicio.contrato.AutoUseCase;
import pe.edu.upt.autorent.servicio.contrato.ReservaUseCase;
import pe.edu.upt.autorent.servicio.contrato.UsuarioUseCase;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Medios de pago: solo efectivo (sucursal) y PayPal (en línea). Yape y la tarjeta simulada ya no existen en las
 * pantallas ni se aceptan en el servidor; sus valores quedan solo para leer pagos antiguos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:autorent_medios;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
class MediosDePagoTest {
    @Autowired private MockMvc mvc;
    @Autowired private ReservaUseCase reservas;
    @Autowired private AutoUseCase autos;
    @Autowired private UsuarioUseCase usuarios;

    @Test
    void soloEfectivoYPayPal() {
        assertEquals(List.of(MetodoPago.EFECTIVO, MetodoPago.PAYPAL), MetodoPago.paraClienteWeb(true));
        assertEquals(List.of(MetodoPago.EFECTIVO), MetodoPago.paraClienteWeb(false));
        assertEquals(List.of(MetodoPago.EFECTIVO), MetodoPago.paraMostrador());
        assertEquals(List.of(MetodoPago.EFECTIVO, MetodoPago.PAYPAL), MetodoPago.vigentes());
        for (MetodoPago historico : List.of(MetodoPago.YAPE, MetodoPago.TARJETA, MetodoPago.YAPE_EN_LINEA))
            assertFalse(historico.vigente(), historico.name());
    }

    @Test
    void elServidorRechazaLosMediosHistoricos() {
        Usuario c = usuarios.registrarCliente("medios.cliente", "Clave1234", "Rosa", "Medios", "71999001",
                "medios@prueba.pe", "999555111", "Tacna");
        Auto a = autos.guardar(new Auto(null, "MDP-001", "Kia", "Picanto", 2024, "Compacto", "Rojo",
                new BigDecimal("100.00"), "Auto de prueba", EstadoAuto.DISPONIBLE));
        LocalDate inicio = LocalDate.now().plusDays(5);
        for (MetodoPago m : List.of(MetodoPago.YAPE, MetodoPago.TARJETA, MetodoPago.YAPE_EN_LINEA)) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> reservas.crearReservaOnline(
                    c.username(), a.id(), inicio, inicio.plusDays(1), new BigDecimal("50.00"), m, "999555111"));
            assertEquals("Ese medio de pago ya no está disponible. Paga en efectivo o con PayPal.", ex.getMessage(), m.name());
            assertThrows(IllegalArgumentException.class, () -> reservas.crearReservaPresencial(c.id(), a.id(), inicio,
                    inicio.plusDays(1), new BigDecimal("50.00"), m, "999555111", "trabajador"));
        }
        assertNotNull(reservas.crearReservaOnline(c.username(), a.id(), inicio, inicio.plusDays(1),
                new BigDecimal("50.00"), MetodoPago.EFECTIVO, "999555111").id());
    }

    @Test
    void lasPantallasYaNoMencionanYapeNiLaTarjetaSimulada() throws Exception {
        Auto a = autos.guardar(new Auto(null, "MDP-002", "Kia", "Rio", 2024, "Compacto", "Gris",
                new BigDecimal("110.00"), "Auto de prueba", EstadoAuto.DISPONIBLE));
        mvc.perform(get("/reservas/nueva/" + a.id()).with(user("cliente").roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"EFECTIVO\"")))
                .andExpect(content().string(containsString("value=\"PAYPAL\"")))
                .andExpect(content().string(not(containsString("Yape"))))
                .andExpect(content().string(not(containsString("value=\"TARJETA\""))));
        mvc.perform(get("/operaciones/reservas/nueva").with(user("trabajador").roles("TRABAJADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Yape"))));
        mvc.perform(get("/operaciones/reservas").with(user("trabajador").roles("TRABAJADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<option value=\"YAPE\""))))
                .andExpect(content().string(not(containsString("Número Yape"))));
        mvc.perform(get("/operaciones/caja").with(user("trabajador").roles("TRABAJADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("value=\"YAPE\""))))
                .andExpect(content().string(not(containsString("value=\"TARJETA\""))));
        mvc.perform(get("/mis-reservas").with(user("cliente").roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("código Yape"))));
    }
}
