package com.saa.ejb.crd.service;

/** P3-e1 D11/D16 fase 1: pruebas puras de ReglaCascadaCobros (sin framework; sale con 1 si algo falla). */
public class P3CascadaPruebas {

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
        System.clearProperty(ReglaCascadaCobros.PROPIEDAD_MENSAJE);
        verifica("mensaje detallado apagado por defecto", !ReglaCascadaCobros.mensajeDetalladoActivo());
        System.setProperty(ReglaCascadaCobros.PROPIEDAD_MENSAJE, "true");
        verifica("mensaje detallado encendido", ReglaCascadaCobros.mensajeDetalladoActivo());
        System.clearProperty(ReglaCascadaCobros.PROPIEDAD_MENSAJE);

        verifica("PAGO_MANUAL y PAGO_APORTES son pagos directos", ReglaCascadaCobros.esPagoDirecto("PAGO_MANUAL") && ReglaCascadaCobros.esPagoDirecto("PAGO_APORTES"));
        verifica("acuerdo, abono, precancelacion, reestructuracion y novacion no lo son",
            !ReglaCascadaCobros.esPagoDirecto("ACUERDO_CONDONACION") && !ReglaCascadaCobros.esPagoDirecto("ABONO_CAPITAL")
            && !ReglaCascadaCobros.esPagoDirecto("PRECANCELACION") && !ReglaCascadaCobros.esPagoDirecto("REESTRUCTURACION") && !ReglaCascadaCobros.esPagoDirecto("NOVACION"));
        verifica("un pago directo, sin CBCR y con meses abiertos es re-aplicable", ReglaCascadaCobros.motivoQueImpide(10L, "PAGO_MANUAL", false, true, true, "2026-10") == null);
        String m = ReglaCascadaCobros.motivoQueImpide(11L, "ACUERDO_CONDONACION", false, true, true, "2026-10");
        verifica("el acuerdo impide y el mensaje nombra al evento y al tipo", m != null && m.contains("11") && m.contains("acuerdo de condonación"));
        m = ReglaCascadaCobros.motivoQueImpide(12L, "PAGO_MANUAL", true, true, true, "2026-10");
        verifica("un cobro CBCR se rechaza y nombra al evento", m != null && m.contains("12") && m.contains("CBCR"));
        m = ReglaCascadaCobros.motivoQueImpide(13L, "PAGO_APORTES", false, false, true, "2026-08");
        verifica("mes cerrado para cartera nombra el mes", m != null && m.contains("13") && m.contains("2026-08") && m.contains("cartera"));
        m = ReglaCascadaCobros.motivoQueImpide(14L, "PAGO_APORTES", false, true, false, "2026-08");
        verifica("mes cerrado para contabilidad nombra el mes", m != null && m.contains("contabilidad") && m.contains("2026-08"));
        m = ReglaCascadaCobros.motivoQueImpide(15L, null, false, true, true, null);
        verifica("un tipo desconocido impide", m != null && m.contains("15"));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
