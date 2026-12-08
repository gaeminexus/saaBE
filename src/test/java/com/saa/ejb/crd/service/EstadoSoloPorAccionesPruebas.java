package com.saa.ejb.crd.service;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

/** saa.crd.estadoSoloPorAcciones: pruebas puras de ReglaEstadoSoloPorAcciones (sin framework; sale con 1 si algo falla). */
public class EstadoSoloPorAccionesPruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    private static Long conservar(boolean activa, boolean existe, String entidad, Long cuerpo, Long guardado) {
        return ReglaEstadoSoloPorAcciones.conservar(activa, existe, entidad, 100L, "estado", cuerpo, guardado);
    }

    public static void main(String[] args) {
        System.clearProperty(ReglaEstadoSoloPorAcciones.PROPIEDAD);
        verifica("apagada por defecto", !ReglaEstadoSoloPorAcciones.activa());
        System.setProperty(ReglaEstadoSoloPorAcciones.PROPIEDAD, "true");
        verifica("encendida", ReglaEstadoSoloPorAcciones.activa());
        System.clearProperty(ReglaEstadoSoloPorAcciones.PROPIEDAD);
        verifica("se llama saa.crd.estadoSoloPorAcciones", "saa.crd.estadoSoloPorAcciones".equals(ReglaEstadoSoloPorAcciones.PROPIEDAD));

        // Los cinco: PRST, DTPR, ENTD, APRT, TPAP (la regla es la misma; la traza nombra la entidad).
        for (String entidad : new String[] { "PRST", "DTPR", "ENTD", "APRT", "TPAP" }) {
            verifica(entidad + ": un PUT con 7 sobre uno en 14 conserva el 14", conservar(true, true, entidad, 7L, 14L) == 14L);
            verifica(entidad + ": un PUT con 2 sobre uno en 14 conserva el 14", conservar(true, true, entidad, 2L, 14L) == 14L);
            verifica(entidad + ": apagada se comporta como hoy (guarda el 7)", conservar(false, true, entidad, 7L, 14L) == 7L);
            verifica(entidad + ": un alta (no existe) lleva el estado del cuerpo", conservar(true, false, entidad, 6L, null) == 6L);
            verifica(entidad + ": mismo estado: lo conserva", conservar(true, true, entidad, 14L, 14L) == 14L);
        }
        // El idAsoprep de PRST: el cuerpo no lo cambia ni lo borra.
        verifica("idAsoprep: un cuerpo que lo borra conserva el guardado", conservar(true, true, "PRST", null, 71181L) == 71181L);
        verifica("idAsoprep: un cuerpo con otro numero conserva el guardado", conservar(true, true, "PRST", 99999L, 71181L) == 71181L);
        verifica("idAsoprep apagada: lo que mande el cuerpo", conservar(false, true, "PRST", null, 71181L) == null);
        verifica("existente sin estado: se conserva el nulo, no el del cuerpo", conservar(true, true, "ENTD", 2L, null) == null);

        // La traza: una linea cuando el cuerpo trae otro estado; ninguna cuando es el mismo o esta apagada.
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buffer, true));
        conservar(true, true, "PRST", 7L, 14L);
        String conCambio = buffer.toString();
        buffer.reset();
        conservar(true, true, "PRST", 14L, 14L);
        conservar(false, true, "PRST", 7L, 14L);
        conservar(true, false, "PRST", 7L, null);
        String sinCambio = buffer.toString();
        System.setOut(original);
        verifica("deja una linea de traza con la entidad, el valor del cuerpo y el guardado",
            conCambio.contains("PRST") && conCambio.contains("estado=7") && conCambio.contains("(14)") && conCambio.trim().split("\n").length == 1);
        verifica("sin diferencia, apagada o alta: sin traza", sinCambio.isEmpty());

        // ---- cambio manual del participe (ENTD): destinos de la propiedad, origenes con salida propia
        System.clearProperty(ReglaEstadoManualParticipe.PROPIEDAD);
        verifica("sin la propiedad no se ofrece ningun estado manual", ReglaEstadoManualParticipe.permitidos().isEmpty());
        verifica("sin la propiedad, ningun destino pasa", ReglaEstadoManualParticipe.errorDeCambio(1L, 4L, ReglaEstadoManualParticipe.permitidos()) != null);
        System.setProperty(ReglaEstadoManualParticipe.PROPIEDAD, " 4, 6 ,7,x,,4");
        java.util.List<Long> manuales = ReglaEstadoManualParticipe.permitidos();
        verifica("la propiedad se parsea: 4, 6, 7 (sin repetidos ni basura)", manuales.size() == 3 && manuales.contains(4L) && manuales.contains(6L) && manuales.contains(7L));
        verifica("activo -> desafiliado (4): permitido", ReglaEstadoManualParticipe.errorDeCambio(1L, 4L, manuales) == null);
        verifica("cesante desafiliado -> jubilado pasivo (7): permitido", ReglaEstadoManualParticipe.errorDeCambio(4L, 7L, manuales) == null);
        verifica("activo en mora (8) -> 6: permitido", ReglaEstadoManualParticipe.errorDeCambio(8L, 6L, manuales) == null);
        verifica("hacia 2 (cesante) no es manual: tiene su accion", ReglaEstadoManualParticipe.errorDeCambio(1L, 2L, manuales).startsWith("ESTADO_NO_MANUAL"));
        verifica("hacia 5 (fallecido) no es manual", ReglaEstadoManualParticipe.errorDeCambio(1L, 5L, manuales).startsWith("ESTADO_NO_MANUAL"));
        verifica("hacia 1, 3, 8 y 9 no son manuales", ReglaEstadoManualParticipe.errorDeCambio(4L, 1L, manuales) != null
            && ReglaEstadoManualParticipe.errorDeCambio(4L, 3L, manuales) != null && ReglaEstadoManualParticipe.errorDeCambio(4L, 8L, manuales) != null
            && ReglaEstadoManualParticipe.errorDeCambio(4L, 9L, manuales) != null);
        verifica("desde 2 (cesante) no se sale a mano", ReglaEstadoManualParticipe.errorDeCambio(2L, 4L, manuales).startsWith("ESTADO_NO_MANUAL"));
        verifica("desde 3 (jubilado complementario) no se sale a mano", ReglaEstadoManualParticipe.errorDeCambio(3L, 4L, manuales) != null);
        verifica("desde 5 (fallecido) no se sale a mano", ReglaEstadoManualParticipe.errorDeCambio(5L, 6L, manuales) != null);
        verifica("al mismo estado: rechazado", ReglaEstadoManualParticipe.errorDeCambio(4L, 4L, manuales) != null);
        verifica("sin destino: parametro invalido", ReglaEstadoManualParticipe.errorDeCambio(1L, null, manuales).startsWith("PARAMETRO_INVALIDO"));
        System.clearProperty(ReglaEstadoManualParticipe.PROPIEDAD);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
