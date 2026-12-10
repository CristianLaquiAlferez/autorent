(() => {
    const chat = document.getElementById('asistente-alquiler');
    if (!chat) return;

    const panel = document.getElementById('panel-asesor');
    const abrir = document.getElementById('abrir-asesor');
    const cerrar = document.getElementById('cerrar-asesor');
    const reiniciar = document.getElementById('nueva-conversacion');
    const historial = document.getElementById('mensajes-asesor');
    const formulario = document.getElementById('pregunta-asesor');
    const entrada = document.getElementById('texto-asesor');
    const enviar = formulario.querySelector('button[type="submit"]');
    const modo = document.getElementById('modo-asesor');
    const moneda = new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' });
    const fecha = iso => iso ? iso.split('-').reverse().join('/') : 'Fecha no indicada';
    let consultando = false;

    function mostrar(abierto) {
        panel.hidden = !abierto;
        abrir.setAttribute('aria-expanded', String(abierto));
        (abierto ? entrada : abrir).focus();
    }

    abrir.addEventListener('click', () => mostrar(panel.hidden));
    cerrar.addEventListener('click', () => mostrar(false));
    // El menú "Asistente IA" lleva a #asistente: abre el chat al llegar o al pulsarlo en la misma página.
    const abrirSiCorresponde = () => { if (location.hash === '#asistente') mostrar(true); };
    window.addEventListener('hashchange', abrirSiCorresponde);
    abrirSiCorresponde();
    panel.addEventListener('keydown', e => { if (e.key === 'Escape') mostrar(false); });

    // Muestra el texto de la respuesta de forma segura (sin innerHTML): respeta los saltos de línea,
    // convierte **negritas** en <strong> y deja solo el texto de los enlaces [texto](url) si la IA los usa.
    function escribirTexto(p, texto) {
        const limpio = texto.replace(/\[([^\]]+)\]\([^)]*\)/g, '$1').replace(/^#{1,6}\s+/gm, '');
        limpio.split('\n').forEach((linea, i) => {
            if (i > 0) p.append(document.createElement('br'));
            linea.split('**').forEach((parte, j) => {
                if (!parte) return;
                if (j % 2 === 1) {
                    const fuerte = document.createElement('strong');
                    fuerte.textContent = parte;
                    p.append(fuerte);
                } else {
                    p.append(document.createTextNode(parte));
                }
            });
        });
    }

    function mensaje(texto, clase) {
        const p = document.createElement('p');
        p.className = clase;
        escribirTexto(p, texto || 'No recibí una respuesta. Inténtalo nuevamente.');
        historial.append(p);
        historial.scrollTop = historial.scrollHeight;
        return p;
    }

    function enlace(texto, url) {
        const a = document.createElement('a');
        a.className = 'asesor-enlace';
        a.href = url;
        a.textContent = texto;
        historial.append(a);
    }

    function tarjetaOferta(oferta) {
        const bloque = document.createElement('article');
        bloque.className = 'asesor-oferta';
        const nombre = document.createElement('strong');
        nombre.textContent = oferta.nombre;
        const periodo = document.createElement('span');
        periodo.textContent = fecha(oferta.inicio) + ' – ' + fecha(oferta.fin);
        const tarifa = document.createElement('span');
        tarifa.textContent = moneda.format(oferta.tarifa) + ' por día';
        const importe = document.createElement('strong');
        importe.textContent = 'Total: ' + moneda.format(oferta.total);
        const anticipo = document.createElement('span');
        anticipo.textContent = 'Anticipo mínimo: ' + moneda.format(oferta.anticipo);
        const url = chat.dataset.reservar + encodeURIComponent(oferta.id) + '?' +
            new URLSearchParams({ desde: oferta.inicio, hasta: oferta.fin });
        const reservar = document.createElement('a');
        reservar.href = url;
        reservar.textContent = 'Ver y reservar este vehículo';
        bloque.append(nombre, periodo, tarifa, importe, anticipo, reservar);
        historial.append(bloque);
    }

    function estadoLegible(estado) {
        const nombres = {
            PENDIENTE_PAGO: 'Pendiente de pago',
            PENDIENTE_VALIDACION: 'Pendiente de validación',
            CONFIRMADA: 'Confirmada', EN_CURSO: 'Alquiler en curso',
            FINALIZADA: 'Finalizada', CANCELADA: 'Cancelada',
            VENCIDA: 'Vencida', NO_PRESENTADO: 'No presentado'
        };
        return nombres[estado] || String(estado || 'Sin estado').replaceAll('_', ' ').toLowerCase();
    }

    function tarjetaReserva(reserva) {
        const bloque = document.createElement('article');
        bloque.className = 'asesor-oferta asesor-reserva';
        const nombre = document.createElement('strong');
        nombre.textContent = 'Reserva #' + reserva.id + ' · ' + reserva.vehiculo;
        const periodo = document.createElement('span');
        periodo.textContent = fecha(reserva.inicio) + ' – ' + fecha(reserva.fin);
        const estado = document.createElement('span');
        estado.textContent = 'Estado: ' + estadoLegible(reserva.estado);
        const total = document.createElement('span');
        total.textContent = 'Total: ' + moneda.format(reserva.total);
        const pagado = document.createElement('span');
        pagado.textContent = 'Pagos confirmados: ' + moneda.format(reserva.pagado);
        const saldo = document.createElement('strong');
        saldo.textContent = 'Saldo pendiente: ' + moneda.format(reserva.saldo);
        const devuelto = document.createElement('span');
        devuelto.textContent = 'Devoluciones registradas: ' + moneda.format(reserva.devuelto || 0);
        const detalle = document.createElement('a');
        detalle.href = '/mis-reservas/' + encodeURIComponent(reserva.id);
        detalle.textContent = 'Ver detalle de la reserva';
        bloque.append(nombre, periodo, estado, total, pagado, saldo, devuelto);
        if (reserva.tieneDevolucionPendiente) {
            const reembolso = document.createElement('span');
            reembolso.textContent = 'Tienes una devolución pendiente de completar.';
            bloque.append(reembolso);
        }
        if (reserva.tienePagoPendiente) {
            const pendiente = document.createElement('span');
            pendiente.textContent = 'Tienes un pago pendiente de validación o procesamiento.';
            bloque.append(pendiente);
        }
        bloque.append(detalle);
        historial.append(bloque);
    }

    async function enviarTexto(texto) {
        if (!texto || consultando) return;
        consultando = true;
        enviar.disabled = true;
        mensaje(texto, 'asesor-pregunta');
        modo.textContent = 'Estoy revisando la información…';
        const indicador = mensaje('Un momento, estoy consultando AutoRent.', 'asesor-escribiendo');
        try {
            const r = await fetch(chat.dataset.url, {
                method: 'POST', credentials: 'same-origin',
                headers: {
                    'Content-Type': 'application/json', 'Accept': 'application/json',
                    [chat.dataset.header]: chat.dataset.token
                },
                body: JSON.stringify({ mensaje: texto })
            });
            if (r.redirected || r.status === 401 || r.status === 403)
                throw new Error('Tu sesión terminó. Vuelve a ingresar como cliente.');
            if (!r.ok) throw new Error('No se pudo consultar AutoRent. Inténtalo otra vez.');
            const datos = await r.json();
            indicador.remove();
            mensaje(datos.mensaje, 'asesor-respuesta');
            (datos.ofertas || []).forEach(tarjetaOferta);
            (datos.reservas || []).forEach(tarjetaReserva);
            if (datos.enlaceMisReservas) {
                const textoEnlace = datos.enlaceMisReservas === '/mis-reservas'
                    ? 'Abrir todas mis reservas' : 'Abrir el detalle completo';
                enlace(textoEnlace, datos.enlaceMisReservas);
            }
            modo.textContent = datos.modo || 'Asistente AutoRent';
        } catch (error) {
            indicador.remove();
            mensaje(error.message || 'No se pudo completar la consulta.', 'asesor-respuesta');
            modo.textContent = '';
        } finally {
            consultando = false;
            enviar.disabled = false;
            entrada.focus();
        }
    }

    formulario.addEventListener('submit', async e => {
        e.preventDefault();
        const texto = entrada.value.trim();
        if (!texto || consultando) return;
        entrada.value = '';
        await enviarTexto(texto);
    });

    document.querySelectorAll('#panel-asesor [data-prompt]').forEach(boton => {
        boton.addEventListener('click', () => enviarTexto(boton.dataset.prompt));
    });

    reiniciar.addEventListener('click', async () => {
        if (consultando) return;
        reiniciar.disabled = true;
        try {
            const r = await fetch(chat.dataset.reiniciar, {
                method: 'POST', credentials: 'same-origin',
                headers: { 'Accept': 'application/json', [chat.dataset.header]: chat.dataset.token }
            });
            if (!r.ok) throw new Error('No se pudo reiniciar la conversación.');
            historial.replaceChildren();
            mensaje('¡Empecemos de nuevo! Puedo ayudarte a elegir un vehículo, revisar tus reservas o resolver dudas sobre el alquiler. ¿Qué necesitas?', 'asesor-respuesta');
            modo.textContent = '';
        } catch (error) {
            mensaje(error.message, 'asesor-respuesta');
        } finally {
            reiniciar.disabled = false;
            entrada.focus();
        }
    });
})();
