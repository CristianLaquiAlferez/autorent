package pe.edu.upt.autorent.servicio.evento;

import pe.edu.upt.autorent.modelo.AccionReserva;
import pe.edu.upt.autorent.modelo.EstadoReserva;

/** Se publica cada vez que se anota un paso en la bitácora de una reserva (lo usan los avisos por Telegram). */
public record AccionReservaEvento(Long reservaId, AccionReserva accion, EstadoReserva antes, EstadoReserva despues,
                                  String detalle) { }
