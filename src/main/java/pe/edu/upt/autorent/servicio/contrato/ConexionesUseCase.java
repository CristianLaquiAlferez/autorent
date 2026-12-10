package pe.edu.upt.autorent.servicio.contrato;

import pe.edu.upt.autorent.modelo.EstadoConexion;
import java.util.List;

/** Estado de los servicios externos que usa AutoRent (página "Conexiones" del administrador). */
public interface ConexionesUseCase {
    List<EstadoConexion> revisar();
}
