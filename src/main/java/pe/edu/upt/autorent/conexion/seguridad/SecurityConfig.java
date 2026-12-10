package pe.edu.upt.autorent.conexion.seguridad;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import pe.edu.upt.autorent.repositorio.CaptchaPort;
import pe.edu.upt.autorent.servicio.contrato.CuentaSeguraUseCase;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
/** Configura el inicio de sesión (Spring Security) y qué rol puede entrar a cada ruta. */

@Configuration
public class SecurityConfig {
    /** BCrypt: cifra las contraseñas con un algoritmo de una sola vía (no se pueden descifrar). */
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    /**
     * Reglas de acceso, de la más específica a la más general:
     * - Público: catálogo, login, registro, estilos y fotos de autos.
     * - ADMIN: /admin/** (vehículos, usuarios, mantenimiento).
     * - ADMIN y TRABAJADOR: /operaciones/** y /reportes.
     * - CLIENTE: /reservas/**, /mis-reservas y la pantalla de pago en línea /pagos/**.
     * - Cualquier usuario con sesión: /comprobantes/{id}/pdf (el servicio valida que sea suyo).
     * Si alguien entra a una ruta sin permiso, se le muestra /acceso-denegado.
     */
    /**
     * API REST (/api/**), evaluada antes que las pantallas:
     * - Sin sesión ni CSRF (stateless): Postman o el microservicio llaman directo.
     * - Solo GET: la API pública no modifica datos.
     * - /api/interno/** exige el rol SERVICIO, que da ClaveServicioFilter con la cabecera X-Clave-Servicio.
     * - Si falta la clave responde 401 en JSON (no redirige al login).
     */
    @Bean
    @Order(1)
    SecurityFilterChain apiFilterChain(HttpSecurity http,
            @Value("${autorent.servicio.clave:}") String claveServicio) throws Exception {
        http
            .securityMatcher("/api/**")
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .addFilterBefore(new ClaveServicioFilter(claveServicio), UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/interno/**").hasRole("SERVICIO")
                .requestMatchers(HttpMethod.GET, "/api/autos", "/api/autos/**", "/api/reglas").permitAll()
                // Webhook del bot de Telegram: lo protege la cabecera secreta (la valida TelegramWebhookController).
                .requestMatchers(HttpMethod.POST, "/api/telegram/webhook").permitAll()
                .anyRequest().denyAll())
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) -> json(res, 401, "Falta la clave de servicio o no es válida."))
                .accessDeniedHandler((req, res, e) -> json(res, 403, "Operación no permitida en la API.")));
        return http.build();
    }

    private static void json(jakarta.servlet.http.HttpServletResponse res, int estado, String mensaje) throws java.io.IOException {
        res.setStatus(estado);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write("{\"error\":\"" + mensaje + "\"}");
    }

    /** Inicio de sesión con Google: después de que Google confirma a la persona, entra con su cuenta AutoRent. */
    @Bean
    GoogleLoginSuccessHandler googleLoginSuccessHandler(CuentaSeguraUseCase cuentas, CustomUserDetailsService detalles) {
        return new GoogleLoginSuccessHandler(cuentas, detalles);
    }

    /**
     * Seguridad de cuentas (Unidad 3):
     * - Captcha "No soy un robot" antes de comprobar la contraseña (CaptchaLoginFilter), si hay claves de reCAPTCHA.
     * - Si la contraseña es correcta pero el correo no está verificado, lleva a escribir el código enviado por correo.
     * - "Continuar con Google" solo aparece si hay credenciales de Google (GoogleOAuthConfig).
     */
    @Bean
    @Order(2)
    SecurityFilterChain securityFilterChain(HttpSecurity http, CaptchaPort captcha,
            ObjectProvider<ClientRegistrationRepository> google, GoogleLoginSuccessHandler googleExito,
            pe.edu.upt.autorent.repositorio.UsuarioRepositoryPort usuarios) throws Exception {
        if (google.getIfAvailable() != null) {
            // Google siempre muestra la elección de cuenta (importante en una PC compartida): prompt=select_account.
            var resolutor = new org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver(
                    google.getIfAvailable(), "/oauth2/authorization");
            resolutor.setAuthorizationRequestCustomizer(c -> c.additionalParameters(p -> p.put("prompt", "select_account")));
            http.oauth2Login(o -> o.loginPage("/login")
                    .authorizationEndpoint(a -> a.authorizationRequestResolver(resolutor))
                    .successHandler(googleExito)
                    .failureHandler((req, res, e) -> res.sendRedirect(req.getContextPath() + "/login?google_error")));
        }
        http
            .addFilterBefore(new CaptchaLoginFilter(captcha), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(new CuentaVigenteFilter(usuarios), org.springframework.security.web.access.intercept.AuthorizationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/login", "/registro", "/registro/google", "/verificar-correo", "/verificar-correo/**",
                        "/recuperar", "/recuperar/**", "/oauth2/**", "/login/oauth2/**",
                        "/css/**", "/js/**", "/autos", "/error", "/acceso-denegado", "/privacidad", "/terminos").permitAll()
                .requestMatchers(HttpMethod.GET, "/autos/*/imagen", "/autos/*/ilustracion.svg").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/operaciones/**", "/reportes", "/reportes/**").hasAnyRole("ADMIN", "TRABAJADOR")
                .requestMatchers("/reservas/**", "/mis-reservas", "/mis-reservas/**", "/pagos/**", "/mi-cuenta", "/mi-cuenta/**").hasRole("CLIENTE")
                .requestMatchers("/inicio").authenticated()
                .anyRequest().authenticated())
            .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/inicio", true)
                    .failureHandler(fallaIngreso()).permitAll())
            .logout(logout -> logout.logoutSuccessUrl("/login?logout").permitAll())
            .exceptionHandling(ex -> ex.accessDeniedHandler(manejadorAccesoDenegado()));
        return http.build();
    }

    /**
     * Ingreso fallido: si la contraseña era correcta pero falta verificar el correo, se pide el código;
     * en cualquier otro caso, el mensaje general "Usuario o contraseña incorrectos".
     */
    private AuthenticationFailureHandler fallaIngreso() {
        return (request, response, ex) -> {
            String destino = "/login?error";
            if (ex instanceof CredentialsExpiredException) {
                String usuario = request.getParameter("username") == null ? "" : request.getParameter("username").strip();
                destino = "/verificar-correo?usuario=" + URLEncoder.encode(usuario, StandardCharsets.UTF_8);
            }
            response.sendRedirect(request.getContextPath() + destino);
        };
    }

    /**
     * Acceso denegado:
     * - Si falla el código CSRF de alguien sin sesión (la página de ingreso quedó abierta mucho tiempo o el
     *   servidor se reinició), no es un ataque: se le devuelve al ingreso con el aviso "la página expiró".
     * - En cualquier otro caso (ruta de otro rol, o un envío sin código CSRF con sesión activa) se muestra
     *   la página "Acceso denegado" con estado 403.
     */
    private AccessDeniedHandler manejadorAccesoDenegado() {
        AccessDeniedHandlerImpl paginaDenegado = new AccessDeniedHandlerImpl();
        paginaDenegado.setErrorPage("/acceso-denegado");
        return (request, response, ex) -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            boolean sinSesion = auth == null || auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated();
            if (ex instanceof CsrfException && sinSesion) {
                // Vuelve al mismo formulario público (registro) o al ingreso, sin guardar nada de lo enviado.
                String ruta = request.getRequestURI().substring(request.getContextPath().length());
                String destino = ruta.startsWith("/registro") ? "/registro?expirada"
                        : ruta.startsWith("/recuperar") ? "/recuperar?expirada" : "/login?expirada";
                response.sendRedirect(request.getContextPath() + destino);
                return;
            }
            paginaDenegado.handle(request, response, ex);
        };
    }
}
