package pe.edu.upt.autorent.modelo;
/** Datos que entrega Google al iniciar sesión con Gmail (el correo ya viene verificado por Google). */

public record CuentaGoogle(String correo, String nombres, String apellidos) implements java.io.Serializable {
}
