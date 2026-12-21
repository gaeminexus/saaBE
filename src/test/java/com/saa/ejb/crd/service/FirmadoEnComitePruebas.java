package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.List;

import com.saa.model.crd.DocumentoImpreso;

/** Pruebas puras de la subida del firmado exigido con la solicitud en aprobación. Sin framework: sale con 1 si algo falla. */
public class FirmadoEnComitePruebas {

    private static int pruebas = 0;
    private static int fallos = 0;
    private static final Long FIRMADO = 7L;
    private static final Long OTRO = 9L;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static DocumentoImpreso fila(long estado, long exige, Long tipo, String aplica) {
        DocumentoImpreso d = new DocumentoImpreso();
        d.setEstado(estado);
        d.setExigeFirmado(exige);
        d.setIdTipoAdjunto(tipo);
        d.setAplica(aplica);
        return d;
    }

    private static List<DocumentoImpreso> una(DocumentoImpreso d) {
        List<DocumentoImpreso> l = new ArrayList<DocumentoImpreso>();
        l.add(d);
        return l;
    }

    public static void main(String[] args) {
        // Regla de estado: 1 y 3 siempre; 2 solo con el firmado; los demás no.
        for (long estado = 1; estado <= 6; estado++) {
            boolean abierto = estado == 1 || estado == 3;
            verifica("estado " + estado + " firmado", (ReglaSolicitud.errorDeEdicionAdjunto(estado, true) == null) == (abierto || estado == 2));
            verifica("estado " + estado + " otro tipo", (ReglaSolicitud.errorDeEdicionAdjunto(estado, false) == null) == abierto);
        }
        verifica("estado null no pasa", ReglaSolicitud.errorDeEdicionAdjunto(null, true) != null);
        verifica("error es SOLICITUD_NO_EDITABLE", ReglaSolicitud.errorDeEdicionAdjunto(2L, false).startsWith("SOLICITUD_NO_EDITABLE"));
        verifica("mismo mensaje que errorDeEdicion", ReglaSolicitud.errorDeEdicionAdjunto(4L, true).equals(ReglaSolicitud.errorDeEdicion(4L)));
        verifica("errorDeEdicion no cambia (2 sigue cerrado)", ReglaSolicitud.errorDeEdicion(2L) != null);

        // Regla de DOIM.
        verifica("activa, exige, aplica S", ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 1, FIRMADO, "S")), FIRMADO));
        verifica("aplica A", ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 1, FIRMADO, "A")), FIRMADO));
        verifica("aplica minúscula", ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 1, FIRMADO, "s")), FIRMADO));
        verifica("aplica P no", !ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 1, FIRMADO, "P")), FIRMADO));
        verifica("inactiva no", !ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(0, 1, FIRMADO, "S")), FIRMADO));
        verifica("exigeFirmado 0 no", !ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 0, FIRMADO, "S")), FIRMADO));
        verifica("tipo distinto no", !ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 1, FIRMADO, "S")), OTRO));
        verifica("tipo null no", !ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 1, FIRMADO, "S")), null));
        verifica("sin filas no", !ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(new ArrayList<DocumentoImpreso>(), FIRMADO));
        verifica("lista null no", !ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(null, FIRMADO));
        verifica("fila sin tipo no", !ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 1, null, "S")), FIRMADO));
        List<DocumentoImpreso> varias = una(fila(1, 1, OTRO, "P"));
        varias.add(fila(0, 1, FIRMADO, "S"));
        varias.add(fila(1, 1, FIRMADO, "A"));
        verifica("basta una fila que cumpla entre varias", ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(varias, FIRMADO));

        // Combinado: estado 2 con tipo según la fila.
        boolean firmado = ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 1, FIRMADO, "S")), FIRMADO);
        boolean otro = ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(una(fila(1, 1, FIRMADO, "S")), OTRO);
        verifica("estado 2 + firmado pasa", ReglaSolicitud.errorDeEdicionAdjunto(2L, firmado) == null);
        verifica("estado 2 + otro tipo no pasa", ReglaSolicitud.errorDeEdicionAdjunto(2L, otro) != null);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
