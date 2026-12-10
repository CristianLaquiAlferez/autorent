package pe.edu.upt.autorent;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pe.edu.upt.autorent.conexion.seguridad.GoogleLoginSuccessHandler;
import pe.edu.upt.autorent.modelo.CuentaGoogle;
import pe.edu.upt.autorent.servicio.contrato.UsuarioUseCase;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Inicio de sesión con Google cuando hay credenciales configuradas: el botón aparece, lleva a Google con los
 * permisos correctos y, al volver, entra con la cuenta AutoRent del mismo correo o pide completar el registro.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:autorent_google;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "autorent.google.client-id=prueba-123.apps.googleusercontent.com",
        "autorent.google.client-secret=secreto-de-prueba"})
class GoogleLoginTest {
    @Autowired private MockMvc mvc;
    @Autowired private GoogleLoginSuccessHandler manejador;
    @Autowired private UsuarioUseCase usuarios;

    private static OAuth2AuthenticationToken tokenGoogle(String correo, boolean verificado) {
        Map<String, Object> claims = Map.of("sub", "123", "email", correo, "email_verified", verificado,
                "given_name", "Sofía", "family_name", "Quispe");
        OidcIdToken id = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(60), claims);
        DefaultOidcUser usuario = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("OIDC_USER")), id);
        return new OAuth2AuthenticationToken(usuario, usuario.getAuthorities(), "google");
    }

    @Test
    void elBotonDeGoogleApareceYLlevaAGoogle() throws Exception {
        mvc.perform(get("/login")).andExpect(content().string(containsString("/oauth2/authorization/google")))
                .andExpect(content().string(containsString("Continuar con Google")));
        mvc.perform(get("/registro")).andExpect(content().string(containsString("Registrarme con Google")));
        mvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("https://accounts.google.com/o/oauth2/v2/auth?")))
                .andExpect(header().string("Location", containsString("client_id=prueba-123.apps.googleusercontent.com")))
                .andExpect(header().string("Location", containsString("scope=openid%20profile%20email")))
                .andExpect(header().string("Location", containsString("prompt=select_account")))
                .andExpect(header().string("Location", containsString("redirect_uri=http://localhost/login/oauth2/code/google")));
    }

    @Test
    void cuentaExistenteEntraConSuRol() throws Exception {
        usuarios.registrarCliente("googlecliente", "Clave1234", "Sofia", "Quispe", "72000001", "sofia.google@prueba.pe", "987000001", "Tacna");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setSession(new MockHttpSession());
        MockHttpServletResponse res = new MockHttpServletResponse();
        manejador.onAuthenticationSuccess(req, res, tokenGoogle("Sofia.Google@prueba.pe", true));
        assertEquals("/inicio", res.getRedirectedUrl());
        SecurityContext ctx = (SecurityContext) req.getSession().getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertEquals("googlecliente", ctx.getAuthentication().getName());
        assertTrue(ctx.getAuthentication().getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CLIENTE")));
    }

    @Test
    void correoNuevoPideCompletarElRegistro() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        manejador.onAuthenticationSuccess(req, res, tokenGoogle("nuevo.google@gmail.com", true));
        assertEquals("/registro/google", res.getRedirectedUrl());
        CuentaGoogle g = (CuentaGoogle) req.getSession().getAttribute(GoogleLoginSuccessHandler.SESION_GOOGLE);
        assertEquals(new CuentaGoogle("nuevo.google@gmail.com", "Sofía", "Quispe"), g);
        // Mientras no complete el registro, no hay sesión de AutoRent.
        SecurityContext ctx = (SecurityContext) req.getSession().getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertTrue(ctx == null || ctx.getAuthentication() == null);
        // El formulario sugiere un usuario a partir del correo.
        mvc.perform(get("/registro/google").session((MockHttpSession) req.getSession()))
                .andExpect(content().string(containsString("value=\"nuevo.google\"")));
    }

    @Test
    void correoNoVerificadoPorGoogleSeRechaza() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        manejador.onAuthenticationSuccess(req, res, tokenGoogle("sin.verificar@gmail.com", false));
        assertEquals("/login?google_error", res.getRedirectedUrl());
    }

    @Test
    void sinCaptchaNiCorreoConfiguradosLasPantallasSiguenComoAntes() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(content().string(not(containsString("g-recaptcha"))))
                .andExpect(content().string(not(containsString("¿Olvidaste tu contraseña?"))));
        mvc.perform(get("/login?google_error")).andExpect(content().string(startsWith("<!DOCTYPE html>")))
                .andExpect(content().string(containsString("No se pudo ingresar con Google")));
    }

    @Test
    void lasPaginasDePrivacidadYTerminosSonPublicas() throws Exception {
        mvc.perform(get("/privacidad")).andExpect(status().isOk()).andExpect(content().string(containsString("Política de privacidad")))
                .andExpect(content().string(containsString("solo recibimos tu nombre y tu correo verificado")));
        mvc.perform(get("/terminos")).andExpect(status().isOk()).andExpect(content().string(containsString("Términos del servicio")));
        mvc.perform(get("/login")).andExpect(content().string(containsString("href=\"/privacidad\"")));
    }
}
