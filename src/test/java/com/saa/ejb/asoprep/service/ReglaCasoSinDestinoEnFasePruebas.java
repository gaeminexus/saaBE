package com.saa.ejb.asoprep.service;

import java.util.ArrayList;
import java.util.List;

/** Pruebas puras del criterio de la pre-validacion de la aplicacion Petro. Sin framework: sale con 1 si algo falla. */
public class ReglaCasoSinDestinoEnFasePruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    public static void main(String[] args) {
        // HS sin seguro en la cuota (el caso de la carga que fallo al final)
        verifica("HS con cuota sin seguro y sin AVPC ni destino: se rechaza", ReglaCasoSinDestinoEnFase.hsSinSeguroEnCuota(30.0, false, true, 0.0, false));
        verifica("la cuota SI trae seguro: no es caso", !ReglaCasoSinDestinoEnFase.hsSinSeguroEnCuota(30.0, false, true, 30.0, false));
        verifica("seguro de un centavo o menos cuenta como cero", ReglaCasoSinDestinoEnFase.hsSinSeguroEnCuota(30.0, false, true, 0.01, false));
        verifica("sin HS en la fila: no es caso", !ReglaCasoSinDestinoEnFase.hsSinSeguroEnCuota(0.0, false, true, 0.0, false) && !ReglaCasoSinDestinoEnFase.hsSinSeguroEnCuota(0.01, false, true, 0.0, false));
        verifica("con afectacion manual (AVPC): tiene destino", !ReglaCasoSinDestinoEnFase.hsSinSeguroEnCuota(30.0, true, true, 0.0, false));
        verifica("con destino del sobrante vigente: tiene destino", !ReglaCasoSinDestinoEnFase.hsSinSeguroEnCuota(30.0, false, true, 0.0, true));
        verifica("sin cuota a pagar la fase no registra esta novedad: no es caso", !ReglaCasoSinDestinoEnFase.hsSinSeguroEnCuota(30.0, false, false, 0.0, false));

        // linea ARCH
        verifica("ARCH con prestamo ya no activo, sin AVPC ni destino: se rechaza", ReglaCasoSinDestinoEnFase.lineaArchSinPrestamoActivo(true, false, false, false));
        verifica("ARCH con prestamo activo: no es caso", !ReglaCasoSinDestinoEnFase.lineaArchSinPrestamoActivo(true, true, false, false));
        verifica("sin prestamo en la linea (Petro): no es caso", !ReglaCasoSinDestinoEnFase.lineaArchSinPrestamoActivo(false, false, false, false));
        verifica("ARCH con AVPC o destino: tiene destino", !ReglaCasoSinDestinoEnFase.lineaArchSinPrestamoActivo(true, false, true, false) && !ReglaCasoSinDestinoEnFase.lineaArchSinPrestamoActivo(true, false, false, true));

        // mensaje: lista completa, sin recorte
        List<String> casos = new ArrayList<String>();
        for (int i = 1; i <= 35; i++) {
            casos.add("Rol " + i + " (PH): HS de $10,00 ... requiere distribución manual (AVPC)");
        }
        String m = ReglaCasoSinDestinoEnFase.mensaje(casos);
        verifica("el mensaje cuenta los casos y dice «requiere distribución manual»", m.startsWith("No se puede procesar el archivo: hay 35 caso(s)") && m.contains("requieren distribución manual"));
        verifica("lista los 35 casos completos (sin el recorte de 20)", m.split("\n  - ").length - 1 == 35 && m.contains("Rol 35 (PH)") && !m.contains("registro(s) más"));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
