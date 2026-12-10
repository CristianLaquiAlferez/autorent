package pe.edu.upt.autorent.modelo;

import java.time.LocalDateTime;
/**
 * Código de 6 dígitos enviado por correo. Solo se guarda su hash (como una contraseña), vence a los 10 minutos
 * y admite como máximo 5 intentos.
 */
public record CodigoVerificacion(Long id, Long usuarioId, PropositoCodigo proposito, String codigoHash,
                                 LocalDateTime creadoEn, LocalDateTime expiraEn, int intentos, boolean usado) {
    public static final int MAXIMO_INTENTOS = 5;
    public static final int MINUTOS_VIGENCIA = 10;
    public static final int SEGUNDOS_ENTRE_ENVIOS = 60;

    public boolean vencido(LocalDateTime ahora) { return ahora.isAfter(expiraEn); }
    public boolean agotado() { return intentos >= MAXIMO_INTENTOS; }
    public CodigoVerificacion conIntentoFallido() {
        return new CodigoVerificacion(id, usuarioId, proposito, codigoHash, creadoEn, expiraEn, intentos + 1, usado);
    }
    public CodigoVerificacion marcadoUsado() {
        return new CodigoVerificacion(id, usuarioId, proposito, codigoHash, creadoEn, expiraEn, intentos, true);
    }
}
