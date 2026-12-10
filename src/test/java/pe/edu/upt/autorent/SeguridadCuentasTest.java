package pe.edu.upt.autorent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pe.edu.upt.autorent.conexion.seguridad.GoogleLoginSuccessHandler;
import pe.edu.upt.autorent.modelo.CuentaGoogle;
import pe.edu.upt.autorent.modelo.PropositoCodigo;
import pe.edu.upt.autorent.modelo.Usuario;
import pe.edu.upt.autorent.repositorio.CaptchaPort;
import pe.edu.upt.autorent.repositorio.CorreoPort;
import pe.edu.upt.autorent.repositorio.UsuarioRepositoryPort;
import pe.edu.upt.autorent.repositorio.VerificacionRepositoryPort;
import pe.edu.upt.autorent.servicio.contrato.CuentaSeguraUseCase;
import pe.edu.upt.autorent.servicio.contrato.UsuarioUseCase;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Unidad 3 — seguridad de cuentas: captcha en el ingreso y el registro, verificación del correo con un código
 * de 6 dígitos, recuperación de contraseña y cuentas creadas con Google. El correo y el captcha se reemplazan
 * por versiones de prueba (no se llama a Google ni a Brevo).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:autorent_cuentas;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
class SeguridadCuentasTest {

    /** Correo de prueba: guarda los mensajes en memoria para leer el código. */
    static class CorreoPrueba implements CorreoPort {
        final List<String[]> enviados = new ArrayList<>();
        @Override public boolean configurado() { return true; }
        @Override public synchronized void enviar(String para, String nombre, String asunto, String html) { enviados.add(new String[]{para, asunto, html}); }
        synchronized String ultimoCodigo(String para) {
            for (int i = enviados.size() - 1; i >= 0; i--)
                if (enviados.get(i)[0].equalsIgnoreCase(para)) {
                    Matcher m = Pattern.compile(">(\\d{6})<").matcher(enviados.get(i)[2]);
                    if (m.find()) return m.group(1);
                }
            return null;
        }
    }

    /** Captcha de prueba: solo acepta la respuesta "ok". */
    static class CaptchaPrueba implements CaptchaPort {
        @Override public boolean activo() { return true; }
        @Override public String claveSitio() { return "clave-sitio-prueba"; }
        @Override public boolean verificar(String respuesta, String ip) { return "ok".equals(respuesta); }
    }

    @TestConfiguration
    static class Config {
        @Bean @Primary CorreoPrueba correoPrueba() { return new CorreoPrueba(); }
        @Bean @Primary CaptchaPrueba captchaPrueba() { return new CaptchaPrueba(); }
    }

    private static final AtomicInteger SEC = new AtomicInteger(5000);
    @Autowired private MockMvc mvc;
    @Autowired private CorreoPrueba correo;
    @Autowired private CuentaSeguraUseCase cuentas;
    @Autowired private UsuarioUseCase registroDirecto;
    @Autowired private UsuarioRepositoryPort usuarios;
    @Autowired private VerificacionRepositoryPort verificaciones;

    @BeforeEach void limpiar() { correo.enviados.clear(); }

    private String[] datos() {
        int n = SEC.incrementAndGet();
        return new String[]{"cuenta" + n, String.format("71%06d", n), "cuenta" + n + "@prueba.pe", "997" + String.format("%06d", n)};
    }

    private MvcResult registrarPorFormulario(String[] d, String captcha) throws Exception {
        var req = post("/registro").with(csrf())
                .param("username", d[0]).param("password", "Clave1234").param("nombres", "Ana").param("apellidos", "Prueba")
                .param("documento", d[1]).param("correo", d[2]).param("telefono", d[3]).param("direccion", "Tacna");
        if (captcha != null) req.param("g-recaptcha-response", captcha);
        return mvc.perform(req).andReturn();
    }

    @Test
    void elIngresoExigeElCaptchaAntesDeRevisarLaContrasena() throws Exception {
        mvc.perform(post("/login").with(csrf()).param("username", "admin").param("password", "Admin123*"))
                .andExpect(redirectedUrl("/login?captcha")).andExpect(unauthenticated());
        mvc.perform(post("/login").with(csrf()).param("username", "admin").param("password", "Admin123*").param("g-recaptcha-response", "falso"))
                .andExpect(redirectedUrl("/login?captcha")).andExpect(unauthenticated());
        mvc.perform(post("/login").with(csrf()).param("username", "admin").param("password", "Admin123*").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/inicio")).andExpect(authenticated().withUsername("admin"));
        // La página de ingreso muestra la casilla con la clave pública.
        mvc.perform(get("/login")).andExpect(content().string(org.hamcrest.Matchers.containsString("data-sitekey=\"clave-sitio-prueba\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("recaptcha/api.js")));
    }

    @Test
    void elRegistroSinCaptchaNoCreaLaCuenta() throws Exception {
        String[] d = datos();
        MvcResult r = registrarPorFormulario(d, null);
        assertEquals("/registro", r.getResponse().getRedirectedUrl());
        assertTrue(usuarios.findByUsername(d[0]).isEmpty());
        assertTrue(correo.enviados.isEmpty());
    }

    @Test
    void registroConCodigoPorCorreoHastaPoderIngresar() throws Exception {
        String[] d = datos();
        MvcResult r = registrarPorFormulario(d, "ok");
        assertEquals("/verificar-correo?usuario=" + d[0], r.getResponse().getRedirectedUrl());
        assertEquals(1, correo.enviados.size());
        assertEquals("AutoRent: verifica tu correo", correo.enviados.get(0)[1]);
        String codigo = correo.ultimoCodigo(d[2]);
        assertNotNull(codigo);
        Long id = usuarios.findByUsername(d[0]).orElseThrow().id();
        assertFalse(verificaciones.correoVerificado(id));
        // El código no se guarda en texto plano.
        assertNotEquals(codigo, verificaciones.ultimoVigente(id, PropositoCodigo.VERIFICAR_CORREO).orElseThrow().codigoHash());

        // Con la contraseña correcta pero sin verificar: lleva a escribir el código. Con una incorrecta: error general.
        mvc.perform(post("/login").with(csrf()).param("username", d[0]).param("password", "Clave1234").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/verificar-correo?usuario=" + d[0])).andExpect(unauthenticated());
        mvc.perform(post("/login").with(csrf()).param("username", d[0]).param("password", "Otra12345").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/login?error"));

        // Código incorrecto: avisa cuántos intentos quedan.
        String malo = codigo.equals("000000") ? "111111" : "000000";
        mvc.perform(post("/verificar-correo").with(csrf()).param("usuario", d[0]).param("codigo", malo))
                .andExpect(redirectedUrl("/verificar-correo?usuario=" + d[0]))
                .andExpect(flash().attribute("error", "Código incorrecto. Te quedan 4 intentos."));
        // Código correcto.
        mvc.perform(post("/verificar-correo").with(csrf()).param("usuario", d[0]).param("codigo", codigo))
                .andExpect(redirectedUrl("/login?verificado"));
        assertTrue(verificaciones.correoVerificado(id));
        mvc.perform(post("/login").with(csrf()).param("username", d[0]).param("password", "Clave1234").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/inicio")).andExpect(authenticated().withUsername(d[0]));
        // Un código ya usado no sirve otra vez.
        assertThrows(IllegalArgumentException.class, () -> cuentas.verificarCorreo(d[0], codigo));
    }

    @Test
    void cincoIntentosFallidosAnulanElCodigoYHayQuePedirOtro() throws Exception {
        String[] d = datos();
        cuentas.registrarCliente(d[0], "Clave1234", "Luis", "Prueba", d[1], d[2], d[3], "Tacna");
        String codigo = correo.ultimoCodigo(d[2]);
        String malo = codigo.equals("123456") ? "654321" : "123456";
        for (int i = 1; i <= 4; i++) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> cuentas.verificarCorreo(d[0], malo));
            assertTrue(ex.getMessage().startsWith("Código incorrecto"), ex.getMessage());
        }
        IllegalArgumentException quinto = assertThrows(IllegalArgumentException.class, () -> cuentas.verificarCorreo(d[0], malo));
        assertEquals("Superaste los 5 intentos. Solicita un código nuevo.", quinto.getMessage());
        // Ni siquiera el código correcto sirve ya.
        assertThrows(IllegalArgumentException.class, () -> cuentas.verificarCorreo(d[0], codigo));
        assertFalse(cuentas.correoVerificado(d[0]));
        // Textos que no son 6 dígitos también cuentan como intento fallido, sin errores 500.
        assertThrows(IllegalArgumentException.class, () -> cuentas.verificarCorreo(d[0], "<script>"));
    }

    @Test
    void reenviarCodigoTieneEsperaDeUnMinuto() throws Exception {
        String[] d = datos();
        cuentas.registrarCliente(d[0], "Clave1234", "Rosa", "Prueba", d[1], d[2], d[3], "Tacna");
        mvc.perform(post("/verificar-correo/reenviar").with(csrf()).param("usuario", d[0]))
                .andExpect(redirectedUrl("/verificar-correo?usuario=" + d[0]))
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.startsWith("Espera ")));
        assertEquals(1, correo.enviados.size());
        // Una cuenta ya verificada no pide código.
        String codigo = correo.ultimoCodigo(d[2]);
        cuentas.verificarCorreo(d[0], codigo);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> cuentas.reenviarCodigoVerificacion(d[0]));
        assertTrue(ex.getMessage().contains("ya está verificado"));
    }

    @Test
    void lasCuentasAnterioresNoQuedanBloqueadas() throws Exception {
        // Cuentas creadas antes de esta función (o por el personal): no tienen verificación pendiente.
        String[] d = datos();
        registroDirecto.registrarCliente(d[0], "Clave1234", "Juan", "Antiguo", d[1], d[2], d[3], "Tacna");
        assertTrue(cuentas.correoVerificado(d[0]));
        mvc.perform(post("/login").with(csrf()).param("username", d[0]).param("password", "Clave1234").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/inicio"));
    }

    @Test
    void recuperarContrasenaConCodigoPorCorreo() throws Exception {
        String[] d = datos();
        registroDirecto.registrarCliente(d[0], "Clave1234", "Eva", "Prueba", d[1], d[2], d[3], "Tacna");

        // Sin captcha no se envía nada.
        mvc.perform(post("/recuperar").with(csrf()).param("correo", d[2])).andExpect(redirectedUrl("/recuperar"));
        assertTrue(correo.enviados.isEmpty());
        // Un correo que no existe recibe la misma respuesta (no se revela qué cuentas existen) y no se envía nada.
        mvc.perform(post("/recuperar").with(csrf()).param("correo", "noexiste@prueba.pe").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/recuperar/codigo?correo=noexiste%40prueba.pe"));
        assertTrue(correo.enviados.isEmpty());

        mvc.perform(post("/recuperar").with(csrf()).param("correo", d[2].toUpperCase()).param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/recuperar/codigo?correo=" + d[2].replace("@", "%40")));
        assertEquals("AutoRent: código para restablecer tu contraseña", correo.enviados.get(0)[1]);
        String codigo = correo.ultimoCodigo(d[2]);

        // Contraseña débil o que no coincide: no se cambia y el código sigue sirviendo.
        mvc.perform(post("/recuperar/codigo").with(csrf()).param("correo", d[2]).param("codigo", codigo)
                        .param("password", "corta").param("confirmacion", "corta"))
                .andExpect(flash().attribute("error", "La contraseña debe tener como mínimo 8 caracteres."));
        mvc.perform(post("/recuperar/codigo").with(csrf()).param("correo", d[2]).param("codigo", codigo)
                        .param("password", "Nueva2026x").param("confirmacion", "Nueva2026y"))
                .andExpect(flash().attribute("error", "Las contraseñas no coinciden."));
        mvc.perform(post("/recuperar/codigo").with(csrf()).param("correo", d[2]).param("codigo", codigo)
                        .param("password", "Nueva2026x").param("confirmacion", "Nueva2026x"))
                .andExpect(redirectedUrl("/login?restablecida"));

        mvc.perform(post("/login").with(csrf()).param("username", d[0]).param("password", "Clave1234").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/login?error"));
        mvc.perform(post("/login").with(csrf()).param("username", d[0]).param("password", "Nueva2026x").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/inicio"));
        // El mismo código no se puede volver a usar.
        assertThrows(IllegalArgumentException.class, () -> cuentas.restablecerClave(d[2], codigo, "Otra2026x", "Otra2026x"));
    }

    @Test
    void googleEntraConLaCuentaExistenteOCompletaElRegistro() throws Exception {
        // 1) Hay una cuenta con ese correo SIN verificar: Google no la toma (pudo crearla otra persona con un correo ajeno).
        String[] d = datos();
        cuentas.registrarCliente(d[0], "Clave1234", "Pia", "Prueba", d[1], d[2], d[3], "Tacna");
        assertFalse(cuentas.correoVerificado(d[0]));
        CuentaGoogle dePia = new CuentaGoogle(d[2].toUpperCase(), "Pia", "Prueba");
        assertEquals(CuentaSeguraUseCase.IngresoGoogle.Resultado.CORREO_PENDIENTE, cuentas.ingresarConGoogle(dePia).resultado());
        assertFalse(cuentas.correoVerificado(d[0]), "Google no verifica una cuenta que no confirmó su correo");
        // Cuando su dueño confirma el correo con el código, Google ya entra con esa cuenta.
        cuentas.verificarCorreo(d[0], correo.ultimoCodigo(d[2]));
        var ingreso = cuentas.ingresarConGoogle(dePia);
        assertEquals(CuentaSeguraUseCase.IngresoGoogle.Resultado.ENTRAR, ingreso.resultado());
        assertEquals(d[0], ingreso.usuario().username());
        // El personal no entra con Google (solo con usuario, contraseña y captcha).
        assertEquals(CuentaSeguraUseCase.IngresoGoogle.Resultado.PERSONAL,
                cuentas.ingresarConGoogle(new CuentaGoogle("admin@autorent.demo", "A", "B")).resultado());
        // Una cuenta desactivada tampoco.
        String[] x = datos();
        Usuario inactiva = registroDirecto.registrarCliente(x[0], "Clave1234", "Ivo", "Prueba", x[1], x[2], x[3], "Tacna");
        registroDirecto.cambiarEstado(inactiva.id(), false);
        assertEquals(CuentaSeguraUseCase.IngresoGoogle.Resultado.DESACTIVADA,
                cuentas.ingresarConGoogle(new CuentaGoogle(x[2], "Ivo", "Prueba")).resultado());

        // 2) Correo nuevo: sin datos de Google en la sesión no se puede abrir el formulario.
        mvc.perform(get("/registro/google")).andExpect(redirectedUrl("/login"));
        String[] n = datos();
        CuentaGoogle google = new CuentaGoogle(n[2], "Carla", "Mendoza");
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(GoogleLoginSuccessHandler.SESION_GOOGLE, google);
        mvc.perform(get("/registro/google").session(sesion))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(n[2])))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"Carla\"")));
        // DNI repetido: vuelve con el error y sin crear nada.
        mvc.perform(post("/registro/google").session(sesion).with(csrf()).param("username", n[0]).param("nombres", "Carla")
                        .param("apellidos", "Mendoza").param("documento", d[1]).param("telefono", n[3]))
                .andExpect(redirectedUrl("/registro/google"))
                .andExpect(flash().attribute("error", "Ese documento ya está registrado."));
        mvc.perform(post("/registro/google").session(sesion).with(csrf()).param("username", n[0]).param("nombres", "Carla")
                        .param("apellidos", "Mendoza").param("documento", n[1]).param("telefono", n[3]).param("direccion", "Tacna"))
                .andExpect(redirectedUrl("/inicio"))
                .andExpect(authenticated().withUsername(n[0]).withRoles("CLIENTE"));
        Usuario nuevo = usuarios.findByUsername(n[0]).orElseThrow();
        assertEquals(n[2], nuevo.correo());
        assertTrue(cuentas.correoVerificado(n[0]));
        assertNull(sesion.getAttribute(GoogleLoginSuccessHandler.SESION_GOOGLE));
    }

    @Test
    void lasPaginasPublicasNuevasCarganSinSesion() throws Exception {
        mvc.perform(get("/recuperar")).andExpect(status().isOk());
        mvc.perform(get("/recuperar/codigo").param("correo", "a@b.pe")).andExpect(status().isOk());
        mvc.perform(get("/recuperar/codigo")).andExpect(redirectedUrl("/recuperar"));
        mvc.perform(get("/verificar-correo").param("usuario", "alguien")).andExpect(status().isOk());
        mvc.perform(get("/verificar-correo")).andExpect(redirectedUrl("/login"));
        // Inyección de HTML en el parámetro: se muestra como texto, no se ejecuta.
        mvc.perform(get("/verificar-correo").param("usuario", "<script>x</script>"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("<script>x</script>"))));
        mvc.perform(get("/login")).andExpect(content().string(org.hamcrest.Matchers.containsString("¿Olvidaste tu contraseña?")));
    }

    @Test
    void sePuedeIngresarConElCorreoYLaSesionQuedaConElUsuario() throws Exception {
        String[] d = datos();
        registroDirecto.registrarCliente(d[0], "Clave1234", "Leo", "Correo", d[1], d[2], d[3], "Tacna");
        mvc.perform(post("/login").with(csrf()).param("username", d[2].toUpperCase()).param("password", "Clave1234").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/inicio")).andExpect(authenticated().withUsername(d[0]));
        mvc.perform(post("/login").with(csrf()).param("username", d[2]).param("password", "Mala12345").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/login?error"));
        mvc.perform(get("/login")).andExpect(content().string(org.hamcrest.Matchers.containsString("Usuario o correo")));
    }

    @Test
    void cuentaSinVerificarQueIngresaConCorreoPuedeEscribirElCodigo() throws Exception {
        String[] d = datos();
        cuentas.registrarCliente(d[0], "Clave1234", "Lia", "Correo", d[1], d[2], d[3], "Tacna");
        String codigo = correo.ultimoCodigo(d[2]);
        mvc.perform(post("/login").with(csrf()).param("username", d[2]).param("password", "Clave1234").param("g-recaptcha-response", "ok"))
                .andExpect(redirectedUrl("/verificar-correo?usuario=" + d[2].replace("@", "%40")));
        mvc.perform(post("/verificar-correo").with(csrf()).param("usuario", d[2]).param("codigo", codigo))
                .andExpect(redirectedUrl("/login?verificado"));
        assertTrue(cuentas.correoVerificado(d[0]));
    }

    @Test
    void cambiarElCorreoEnMisDatosPideConfirmarloConUnCodigo() throws Exception {
        String[] d = datos();
        registroDirecto.registrarCliente(d[0], "Clave1234", "Teo", "Correo", d[1], d[2], d[3], "Tacna");
        String nuevo = "nuevo." + d[2];
        mvc.perform(post("/mi-cuenta").with(csrf()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(d[0]).roles("CLIENTE"))
                        .param("correo", nuevo).param("telefono", d[3]).param("direccion", "Tacna"))
                .andExpect(redirectedUrl("/verificar-correo?usuario=" + d[0]));
        assertTrue(cuentas.correoPorConfirmar(d[0]), "el correo nuevo queda pendiente");
        assertTrue(cuentas.correoVerificado(d[0]), "pero puede seguir entrando (si escribió mal el correo no queda bloqueado)");
        mvc.perform(get("/mi-cuenta").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(d[0]).roles("CLIENTE")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Tu correo aún no está confirmado")));
        String codigo = correo.ultimoCodigo(nuevo);
        assertNotNull(codigo, "el código llega al correo NUEVO");
        // Mientras no lo confirme, Google con ese correo no entra a la cuenta.
        assertEquals(CuentaSeguraUseCase.IngresoGoogle.Resultado.CORREO_PENDIENTE,
                cuentas.ingresarConGoogle(new CuentaGoogle(nuevo, "Teo", "Correo")).resultado());
        mvc.perform(post("/verificar-correo").with(csrf()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(d[0]).roles("CLIENTE"))
                        .param("usuario", d[0]).param("codigo", codigo))
                .andExpect(redirectedUrl("/mi-cuenta"));
        assertFalse(cuentas.correoPorConfirmar(d[0]));
        assertEquals(CuentaSeguraUseCase.IngresoGoogle.Resultado.ENTRAR,
                cuentas.ingresarConGoogle(new CuentaGoogle(nuevo, "Teo", "Correo")).resultado());
        // Guardar sin cambiar el correo no pide nada.
        mvc.perform(post("/mi-cuenta").with(csrf()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(d[0]).roles("CLIENTE"))
                        .param("correo", nuevo).param("telefono", d[3]).param("direccion", "Av. Bolognesi 123"))
                .andExpect(redirectedUrl("/mi-cuenta"));
        assertTrue(cuentas.correoVerificado(d[0]));
    }

    @Test
    void siDesactivanLaCuentaConLaSesionAbiertaSeCierraEnElSiguienteClic() throws Exception {
        String[] d = datos();
        Usuario u = registroDirecto.registrarCliente(d[0], "Clave1234", "Ana", "Sesion", d[1], d[2], d[3], "Tacna");
        var sesion = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(d[0]).roles("CLIENTE");
        mvc.perform(get("/mis-reservas").with(sesion)).andExpect(status().isOk());
        registroDirecto.cambiarEstado(u.id(), false);
        mvc.perform(get("/mis-reservas").with(sesion)).andExpect(redirectedUrl("/login?desactivada"));
    }
}
