package pe.edu.upt.autorent.modelo;

/** Estado de un servicio externo en la página "Conexiones" del administrador. */
public record EstadoConexion(String servicio, String para, Estado estado, String detalle) {
    public enum Estado {
        CONECTADO("Conectado", "green"), SIN_CONFIGURAR("Sin configurar", "gray"), ERROR("Error", "red");
        private final String etiqueta; private final String color;
        Estado(String etiqueta, String color) { this.etiqueta = etiqueta; this.color = color; }
        public String getEtiqueta() { return etiqueta; }
        public String getColor() { return color; }
    }
    public static EstadoConexion ok(String s, String para, String d) { return new EstadoConexion(s, para, Estado.CONECTADO, d); }
    public static EstadoConexion sinConfigurar(String s, String para, String d) { return new EstadoConexion(s, para, Estado.SIN_CONFIGURAR, d); }
    public static EstadoConexion error(String s, String para, String d) { return new EstadoConexion(s, para, Estado.ERROR, d); }
}
