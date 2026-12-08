package com.saa.ejb.crd.service;

import java.time.LocalDate;

/** Pruebas puras del pagare firmado (sql/447): registro, anulacion y candado. Sale con 1 si algo falla. */
public class PagareFirmadoPruebas {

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
        LocalDate hoy = LocalDate.of(2026, 12, 2);
        LocalDate aprob = LocalDate.of(2026, 11, 20);
        Long APR = Long.valueOf(14L);

        System.clearProperty(ReglaPagareFirmado.PROPIEDAD);
        verifica("apagada por defecto", !ReglaPagareFirmado.activa());
        System.setProperty(ReglaPagareFirmado.PROPIEDAD, "true");
        verifica("se enciende", ReglaPagareFirmado.activa());
        System.clearProperty(ReglaPagareFirmado.PROPIEDAD);

        verifica("registro valido", ReglaPagareFirmado.errorDeRegistro(APR, false, true, LocalDate.of(2026, 11, 25), hoy, aprob) == null);
        verifica("registro hoy y el dia de la aprobacion valen", ReglaPagareFirmado.errorDeRegistro(APR, false, true, hoy, hoy, aprob) == null
            && ReglaPagareFirmado.errorDeRegistro(APR, false, true, aprob, hoy, aprob) == null);
        verifica("solo con el prestamo APROBADO", ReglaPagareFirmado.errorDeRegistro(Long.valueOf(2L), false, true, hoy, hoy, aprob).startsWith("PAGARE_ESTADO")
            && ReglaPagareFirmado.errorDeRegistro(null, false, true, hoy, hoy, aprob).startsWith("PAGARE_ESTADO"));
        verifica("ya registrado", ReglaPagareFirmado.errorDeRegistro(APR, true, true, hoy, hoy, aprob).startsWith("PAGARE_YA_REGISTRADO"));
        verifica("sin adjunto vigente", ReglaPagareFirmado.errorDeRegistro(APR, false, false, hoy, hoy, aprob).startsWith("PAGARE_SIN_ARCHIVO"));
        verifica("fecha obligatoria", ReglaPagareFirmado.errorDeRegistro(APR, false, true, null, hoy, aprob).startsWith("PARAMETRO_INVALIDO"));
        verifica("fecha futura", ReglaPagareFirmado.errorDeRegistro(APR, false, true, hoy.plusDays(1), hoy, aprob).startsWith("PAGARE_FECHA"));
        verifica("fecha anterior a la aprobacion", ReglaPagareFirmado.errorDeRegistro(APR, false, true, aprob.minusDays(1), hoy, aprob).startsWith("PAGARE_FECHA"));
        verifica("sin fecha de aprobacion no se compara", ReglaPagareFirmado.errorDeRegistro(APR, false, true, LocalDate.of(2020, 1, 1), hoy, null) == null);

        verifica("anulacion valida", ReglaPagareFirmado.errorDeAnulacion(APR, true, "adjunto equivocado") == null);
        verifica("anular sin registro", ReglaPagareFirmado.errorDeAnulacion(APR, false, "x").startsWith("PAGARE_NO_REGISTRADO"));
        verifica("anular con la orden pagada (prestamo ya no APROBADO)", ReglaPagareFirmado.errorDeAnulacion(Long.valueOf(2L), true, "x").startsWith("PAGARE_ESTADO"));
        verifica("anular exige motivo", ReglaPagareFirmado.errorDeAnulacion(APR, true, " ").startsWith("PARAMETRO_INVALIDO")
            && ReglaPagareFirmado.errorDeAnulacion(APR, true, null).startsWith("PARAMETRO_INVALIDO"));

        verifica("candado apagado no bloquea", ReglaPagareFirmado.errorDeCandado(false, false, false, 10L, 55L) == null);
        verifica("candado encendido sin firma bloquea con el mensaje pedido", "PAGARE_SIN_FIRMA: Falta registrar la firma del pagare del prestamo 10 (operacion 55) en Credito; no se puede pagar el desembolso."
            .equals(ReglaPagareFirmado.errorDeCandado(true, false, false, 10L, 55L)));
        verifica("candado encendido con firma deja pagar", ReglaPagareFirmado.errorDeCandado(true, false, true, 10L, 55L) == null);
        verifica("la reestructuracion no tiene orden: no aplica", ReglaPagareFirmado.errorDeCandado(true, true, false, 10L, 55L) == null);
        verifica("sin numero de operacion el mensaje sigue claro", ReglaPagareFirmado.errorDeCandado(true, false, false, 10L, null).contains("(operacion sin numero)"));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
