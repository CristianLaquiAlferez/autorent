package pe.edu.upt.autorent.servicio;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;
import pe.edu.upt.autorent.modelo.*;
import pe.edu.upt.autorent.repositorio.CorreoPort;
import pe.edu.upt.autorent.repositorio.PasswordEncoderPort;
import pe.edu.upt.autorent.repositorio.UsuarioRepositoryPort;
import pe.edu.upt.autorent.repositorio.VerificacionRepositoryPort;
import pe.edu.upt.autorent.servicio.contrato.CuentaSeguraUseCase;
import pe.edu.upt.autorent.servicio.contrato.UsuarioUseCase;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Servicio de seguridad de cuentas.
 * - Código de 6 dígitos al azar (SecureRandom); se guarda solo su hash BCrypt, vence en 10 minutos,
 *   admite 5 intentos y se puede pedir otro cada 60 segundos.
 * - Recuperación de contraseña: siempre responde igual, exista o no el correo (no revela cuentas).
 * - Google: el correo ya viene verificado por Google; si existe una cuenta con ese correo se entra con ella,
 *   si no, se completa el registro con DNI, usuario y teléfono.
 */
@Service
public class CuentaSeguraService implements CuentaSeguraUseCase {
    private static final SecureRandom AZAR = new SecureRandom();

    private final UsuarioUseCase registro;
    private final UsuarioRepositoryPort usuarios;
    private final VerificacionRepositoryPort verificaciones;
    private final CorreoPort correo;
    private final PasswordEncoderPort encoder;
    private final Clock reloj;

    public CuentaSeguraService(UsuarioUseCase registro, UsuarioRepositoryPort usuarios, VerificacionRepositoryPort verificaciones,
                               CorreoPort correo, PasswordEncoderPort encoder, Clock reloj) {
        this.registro = registro;
        this.usuarios = usuarios;
        this.verificaciones = verificaciones;
        this.correo = correo;
        this.encoder = encoder;
        this.reloj = reloj;
    }

    @Override public boolean verificacionActiva() { return correo.configurado(); }

    @Override @Transactional
    public Usuario registrarCliente(String username, String password, String nombres, String apellidos,
                                    String documento, String correoCliente, String telefono, String direccion) {
        Usuario nuevo = registro.registrarCliente(username, password, nombres, apellidos, documento, correoCliente, telefono, direccion);
        if (verificacionActiva()) {
            verificaciones.marcarCorreo(nuevo.id(), false);
            enviarCodigo(nuevo, PropositoCodigo.VERIFICAR_CORREO);
        }
        return nuevo;
    }

    @Override @Transactional(readOnly = true) public boolean correoPorConfirmar(String username) {
        return usuarios.findByUsername(username).map(u -> !verificaciones.correoVerificado(u.id())).orElse(false);
    }

    @Override @Transactional(readOnly = true) public boolean correoVerificado(String username) {
        return porUsuarioOCorreo(username).map(u -> !verificaciones.ingresoBloqueado(u.id())).orElse(true);
    }

    @Override @Transactional public void reenviarCodigoVerificacion(String username) {
        Usuario u = pendiente(username);
        enviarCodigo(u, PropositoCodigo.VERIFICAR_CORREO);
    }

    @Override @Transactional(noRollbackFor = IllegalArgumentException.class)
    public void verificarCorreo(String username, String codigo) {
        Usuario u = pendiente(username);
        comprobar(u, PropositoCodigo.VERIFICAR_CORREO, codigo);
        verificaciones.marcarCorreo(u.id(), true);
    }

    @Override @Transactional public void solicitarRecuperacion(String correoIngresado) {
        if (!verificacionActiva()) throw new IllegalArgumentException("La recuperación por correo no está disponible. Pide ayuda al personal de AutoRent.");
        String c = correoIngresado == null ? "" : correoIngresado.strip().toLowerCase();
        ValidacionDatos.correo(c);
        Optional<Usuario> u = usuarios.findByCorreo(c).filter(Usuario::activo);
        if (u.isEmpty()) return; // misma respuesta para no revelar qué correos están registrados
        Optional<CodigoVerificacion> ultimo = verificaciones.ultimoVigente(u.get().id(), PropositoCodigo.RECUPERAR_CLAVE);
        if (ultimo.isPresent() && segundosDesde(ultimo.get()) < CodigoVerificacion.SEGUNDOS_ENTRE_ENVIOS) return;
        enviarCodigo(u.get(), PropositoCodigo.RECUPERAR_CLAVE);
    }

    @Override @Transactional(noRollbackFor = IllegalArgumentException.class)
    public void restablecerClave(String correoIngresado, String codigo, String nueva, String confirmacion) {
        String c = correoIngresado == null ? "" : correoIngresado.strip().toLowerCase();
        Usuario u = usuarios.findByCorreo(c).filter(Usuario::activo)
                .orElseThrow(() -> new IllegalArgumentException("El código no es válido o ya venció. Solicita uno nuevo."));
        ValidacionDatos.contrasena(nueva);
        if (!nueva.equals(confirmacion)) throw new IllegalArgumentException("Las contraseñas no coinciden.");
        comprobar(u, PropositoCodigo.RECUPERAR_CLAVE, codigo);
        usuarios.save(new Usuario(u.id(), u.username(), encoder.encode(nueva), u.nombres(), u.apellidos(),
                u.documento(), u.correo(), u.telefono(), u.direccion(), u.rol(), u.activo()));
        verificaciones.marcarCorreo(u.id(), true); // recibió el código en su correo: el correo es suyo
    }

    @Override @Transactional public IngresoGoogle ingresarConGoogle(CuentaGoogle google) {
        Optional<Usuario> encontrada = usuarios.findByCorreo(google.correo().strip().toLowerCase());
        if (encontrada.isEmpty()) return new IngresoGoogle(IngresoGoogle.Resultado.REGISTRAR, null);
        Usuario u = encontrada.get();
        if (!u.activo()) return new IngresoGoogle(IngresoGoogle.Resultado.DESACTIVADA, u);
        // El personal entra siempre con usuario, contraseña y captcha: Google no da acceso a cuentas con más permisos.
        if (u.rol() != pe.edu.upt.autorent.modelo.Rol.CLIENTE) return new IngresoGoogle(IngresoGoogle.Resultado.PERSONAL, u);
        // Si la cuenta tiene ese correo SIN verificar, pudo crearla otra persona escribiendo un correo ajeno:
        // no se vincula. Su dueño la confirma con el código del correo o con "¿Olvidaste tu contraseña?".
        if (!verificaciones.correoVerificado(u.id())) return new IngresoGoogle(IngresoGoogle.Resultado.CORREO_PENDIENTE, u);
        return new IngresoGoogle(IngresoGoogle.Resultado.ENTRAR, u);
    }

    // Si el correo no sale (Brevo caído), el correo nuevo igual queda pendiente: se pide otro código desde la pantalla.
    @Override @Transactional(noRollbackFor = IllegalStateException.class) public boolean confirmarCambioDeCorreo(String username) {
        if (!verificacionActiva()) return false;
        Usuario u = usuarios.findByUsername(username).orElseThrow();
        verificaciones.anularPendientes(u.id(), PropositoCodigo.VERIFICAR_CORREO);
        // Sigue entrando con su contraseña (si escribió mal el correo no queda bloqueado), pero el correo nuevo
        // no sirve para Google hasta que lo confirme con el código.
        verificaciones.marcarCambioDeCorreo(u.id());
        enviarCodigo(u, PropositoCodigo.VERIFICAR_CORREO);
        return true;
    }

    @Override @Transactional
    public Usuario registrarConGoogle(CuentaGoogle google, String username, String nombres, String apellidos,
                                      String documento, String telefono, String direccion) {
        // Contraseña al azar que nadie conoce: la cuenta entra con Google (o puede fijar una con "¿Olvidaste tu contraseña?").
        String clave = "G" + Long.toString(Math.abs(AZAR.nextLong()), 36) + AZAR.nextInt(10) + "x" + Long.toString(Math.abs(AZAR.nextLong()), 36);
        Usuario nuevo = registro.registrarCliente(username, clave.substring(0, Math.min(60, clave.length())), nombres, apellidos,
                documento, google.correo(), telefono, direccion);
        verificaciones.marcarCorreo(nuevo.id(), true);
        return nuevo;
    }

    // ---------------------------------------------------------------------------------------------

    /** En el ingreso se puede escribir el usuario o el correo; aquí se acepta cualquiera de los dos. */
    private java.util.Optional<Usuario> porUsuarioOCorreo(String dato) {
        String d = dato == null ? "" : dato.strip();
        java.util.Optional<Usuario> u = usuarios.findByUsername(d);
        return u.isPresent() || !d.contains("@") ? u : usuarios.findByCorreo(d.toLowerCase(java.util.Locale.ROOT));
    }

    private Usuario pendiente(String username) {
        Usuario u = porUsuarioOCorreo(username)
                .orElseThrow(() -> new IllegalArgumentException("No encontramos esa cuenta. Vuelve a iniciar sesión."));
        if (verificaciones.correoVerificado(u.id())) throw new IllegalArgumentException("Tu correo ya está verificado. Ya puedes iniciar sesión.");
        return u;
    }

    private void enviarCodigo(Usuario u, PropositoCodigo proposito) {
        Optional<CodigoVerificacion> ultimo = verificaciones.ultimoVigente(u.id(), proposito);
        if (ultimo.isPresent()) {
            long espera = CodigoVerificacion.SEGUNDOS_ENTRE_ENVIOS - segundosDesde(ultimo.get());
            if (espera > 0) throw new IllegalArgumentException("Espera " + espera + " segundos para pedir otro código.");
        }
        String codigo = String.format("%06d", AZAR.nextInt(1_000_000));
        LocalDateTime ahora = LocalDateTime.now(reloj);
        verificaciones.anularPendientes(u.id(), proposito);
        verificaciones.guardar(new CodigoVerificacion(null, u.id(), proposito, encoder.encode(codigo), ahora,
                ahora.plusMinutes(CodigoVerificacion.MINUTOS_VIGENCIA), 0, false));
        boolean recuperar = proposito == PropositoCodigo.RECUPERAR_CLAVE;
        correo.enviar(u.correo(), u.nombreCompleto(),
                recuperar ? "AutoRent: código para restablecer tu contraseña" : "AutoRent: verifica tu correo",
                plantilla(u, codigo, recuperar));
    }

    private void comprobar(Usuario u, PropositoCodigo proposito, String codigo) {
        CodigoVerificacion c = verificaciones.ultimoVigente(u.id(), proposito)
                .orElseThrow(() -> new IllegalArgumentException("El código no es válido o ya venció. Solicita uno nuevo."));
        String limpio = codigo == null ? "" : codigo.replaceAll("\\s", "");
        if (c.vencido(LocalDateTime.now(reloj)) || c.agotado()) {
            verificaciones.guardar(c.marcadoUsado());
            throw new IllegalArgumentException(c.agotado()
                    ? "Superaste los 5 intentos. Solicita un código nuevo."
                    : "El código venció (dura 10 minutos). Solicita uno nuevo.");
        }
        if (!limpio.matches("\\d{6}") || !encoder.matches(limpio, c.codigoHash())) {
            CodigoVerificacion fallido = c.conIntentoFallido();
            verificaciones.guardar(fallido.agotado() ? fallido.marcadoUsado() : fallido);
            int quedan = CodigoVerificacion.MAXIMO_INTENTOS - fallido.intentos();
            throw new IllegalArgumentException(quedan > 0
                    ? "Código incorrecto. Te quedan " + quedan + " intento" + (quedan == 1 ? "." : "s.")
                    : "Superaste los 5 intentos. Solicita un código nuevo.");
        }
        verificaciones.guardar(c.marcadoUsado());
    }

    private long segundosDesde(CodigoVerificacion c) {
        return Duration.between(c.creadoEn(), LocalDateTime.now(reloj)).getSeconds();
    }

    private static String plantilla(Usuario u, String codigo, boolean recuperar) {
        String nombre = HtmlUtils.htmlEscape(u.nombres() == null ? "" : u.nombres());
        String titulo = recuperar ? "Restablece tu contraseña" : "Verifica tu correo";
        String texto = recuperar
                ? "Recibimos una solicitud para restablecer la contraseña de tu cuenta <b>" + HtmlUtils.htmlEscape(u.username()) + "</b>."
                : "Gracias por crear tu cuenta en AutoRent. Para activarla, ingresa este código:";
        return """
            <div style="font-family:Arial,Helvetica,sans-serif;background:#f3f6fa;padding:24px">
              <div style="max-width:480px;margin:auto;background:#ffffff;border-radius:10px;overflow:hidden;border:1px solid #dde3ea">
                <div style="background:#1f3a5f;color:#ffffff;padding:18px 24px;font-size:20px;font-weight:bold">AutoRent</div>
                <div style="padding:24px;color:#1f2933">
                  <h2 style="margin:0 0 12px;font-size:18px">%s</h2>
                  <p>Hola %s,</p>
                  <p>%s</p>
                  <p style="font-size:32px;letter-spacing:8px;font-weight:bold;text-align:center;background:#eef3f8;padding:14px;border-radius:8px;margin:20px 0">%s</p>
                  <p style="color:#52606d;font-size:13px">El código vence en 10 minutos. Si no fuiste tú, ignora este correo: tu cuenta sigue segura.</p>
                </div>
                <div style="padding:12px 24px;background:#f8fafc;color:#7b8794;font-size:12px">AutoRent · Alquiler de vehículos en Tacna</div>
              </div>
            </div>
            """.formatted(titulo, nombre, texto, codigo);
    }
}
