package pe.edu.upt.autorent.dao.correo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** El correo se envía también en texto plano: debe conservar el código y no dejar etiquetas HTML. */
class BrevoCorreoAdapterTest {
    @Test
    void elTextoPlanoConservaElCodigoSinEtiquetas() {
        String html = "<div><h2>Hola Ana</h2><p>Tu código es:</p><div style='font-size:28px'>123456</div>"
                + "<p>Vence en 10 minutos.<br>AutoRent &amp; Tacna</p></div>";
        String texto = BrevoCorreoAdapter.textoPlano(html);
        assertEquals("Hola Ana\nTu código es:\n123456\nVence en 10 minutos.\nAutoRent & Tacna", texto);
        assertFalse(texto.contains("<"));
    }
}
