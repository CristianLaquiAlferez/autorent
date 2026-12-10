package pe.edu.upt.autorent;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El asistente con IA está en el menú del cliente (y solo del cliente); el formulario de autos acepta fotos de 10 MB. */
@SpringBootTest
@AutoConfigureMockMvc
class MenuClienteTest {
    @Autowired private MockMvc mvc;

    @Test
    void elClienteTieneElAsistenteEnElMenu() throws Exception {
        mvc.perform(get("/inicio").with(user("cliente").roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/inicio#asistente\"")))
                .andExpect(content().string(containsString("id=\"asistente-alquiler\"")));
        mvc.perform(get("/inicio").with(user("trabajador").roles("TRABAJADOR")))
                .andExpect(content().string(not(containsString("/inicio#asistente"))))
                .andExpect(content().string(not(containsString("id=\"asistente-alquiler\""))));
    }

    @Test
    void lasFotosDeAutosAceptanHasta10MB() throws Exception {
        mvc.perform(get("/admin/autos/nuevo").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("máximo 10 MB")))
                .andExpect(content().string(containsString("URL de imagen")));
    }
}
