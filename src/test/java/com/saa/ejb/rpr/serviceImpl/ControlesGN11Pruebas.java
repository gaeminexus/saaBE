package com.saa.ejb.rpr.serviceImpl;

import com.saa.model.rpr.SujetoReportadoG45;

/**
 * N-11: pruebas sin framework de lo puro: las dos propiedades nuevas (apagadas por defecto), el filtro de estados de los PGPC de la G44 al
 * corte y SujetoReportadoG45.cuentaComoReportadoAntesDe con y sin saa.rpr.g45PendienteRequiereAcuse. Las reglas de validacion son SQL
 * contra la base: la prueba es la del lider. Correr: {@code sh tools/pruebas/correr-pruebas-n11.sh}.
 */
public class ControlesGN11Pruebas {

    private static int fallos = 0;
    private static int pruebas = 0;

    private static void verifica(String nombre, boolean condicion) {
        pruebas++;
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    private static SujetoReportadoG45 sujeto(String origen, Long periodo) {
        SujetoReportadoG45 s = new SujetoReportadoG45();
        s.setOrigen(origen);
        s.setPeriodo(periodo);
        return s;
    }

    public static void main(String[] args) {
        String p44 = GeneracionG44ServiceImpl.PROPIEDAD_JUBILADOS_AL_CORTE;
        String p45 = SujetoReportadoG45.PROPIEDAD_PENDIENTE_REQUIERE_ACUSE;
        String p49 = ValidacionEstructurasGServiceImpl.PROPIEDAD_G49_CONTRA_PRESENTADAS;
        String pAscii = ValidacionEstructurasGServiceImpl.PROPIEDAD_SOLO_ASCII;
        String ant44 = System.getProperty(p44), ant45 = System.getProperty(p45);
        String ant49 = System.getProperty(p49), antAscii = System.getProperty(pAscii);
        try {
            System.out.println("(c) saa.rpr.g49ContraPresentadas: apagada por defecto");
            verifica("el nombre de la propiedad", "saa.rpr.g49ContraPresentadas".equals(p49));
            System.clearProperty(p49);
            verifica("sin propiedad: la regla no corre", !ValidacionEstructurasGServiceImpl.g49ContraPresentadasActiva());
            System.setProperty(p49, "true");
            verifica("true: la regla corre", ValidacionEstructurasGServiceImpl.g49ContraPresentadasActiva());
            System.setProperty(p49, "no");
            verifica("valor que no es booleano: apagada", !ValidacionEstructurasGServiceImpl.g49ContraPresentadasActiva());

            System.out.println("(e) saa.rpr.gSoloAscii: apagada por defecto (ADVERTENCIA), encendida (ERROR)");
            verifica("el nombre de la propiedad", "saa.rpr.gSoloAscii".equals(pAscii));
            System.clearProperty(pAscii);
            verifica("sin propiedad: ADVERTENCIA", !ValidacionEstructurasGServiceImpl.soloAscii());
            System.setProperty(pAscii, "true");
            verifica("true: ERROR", ValidacionEstructurasGServiceImpl.soloAscii());
            System.setProperty(pAscii, "false");
            verifica("false: ADVERTENCIA", !ValidacionEstructurasGServiceImpl.soloAscii());

            System.out.println("(a) saa.rpr.g44JubiladosAlCorte: apagada por defecto");
            verifica("el nombre de la propiedad", "saa.rpr.g44JubiladosAlCorte".equals(p44));
            System.clearProperty(p44);
            verifica("sin propiedad: false", !GeneracionG44ServiceImpl.jubiladosAlCorte());
            System.setProperty(p44, "true");
            verifica("true: encendida", GeneracionG44ServiceImpl.jubiladosAlCorte());
            System.setProperty(p44, " TRUE ");
            verifica("' TRUE ' con espacios y mayusculas: encendida", GeneracionG44ServiceImpl.jubiladosAlCorte());
            System.setProperty(p44, "false");
            verifica("false: apagada", !GeneracionG44ServiceImpl.jubiladosAlCorte());
            System.setProperty(p44, "basura");
            verifica("valor que no es booleano: apagada", !GeneracionG44ServiceImpl.jubiladosAlCorte());

            System.out.println("(b) estados del PGPC que cuentan como jubilado del periodo");
            verifica("1 REGISTRADA entra", GeneracionG44ServiceImpl.estadoPensionDelPeriodo(1L));
            verifica("2 EN_PAGO entra", GeneracionG44ServiceImpl.estadoPensionDelPeriodo(2L));
            verifica("3 PAGADA entra", GeneracionG44ServiceImpl.estadoPensionDelPeriodo(3L));
            verifica("4 RECHAZADA entra (la pension se devengo)", GeneracionG44ServiceImpl.estadoPensionDelPeriodo(4L));
            verifica("5 ANULADA no entra", !GeneracionG44ServiceImpl.estadoPensionDelPeriodo(5L));
            verifica("6 SEGURO_GENERADO (stub sin la pension) no entra", !GeneracionG44ServiceImpl.estadoPensionDelPeriodo(6L));
            verifica("nulo no entra", !GeneracionG44ServiceImpl.estadoPensionDelPeriodo(null));
            verifica("un estado desconocido (9) no entra", !GeneracionG44ServiceImpl.estadoPensionDelPeriodo(9L));

            System.out.println("(d) saa.rpr.g45PendienteRequiereAcuse: apagada por defecto y cuentaComoReportadoAntesDe");
            verifica("el nombre de la propiedad", "saa.rpr.g45PendienteRequiereAcuse".equals(p45));
            System.clearProperty(p45);
            verifica("sin propiedad: apagada", !SujetoReportadoG45.pendienteRequiereAcuse());
            long actual = 202607L;
            verifica("apagada: HM45 cuenta", sujeto("HM45", null).cuentaComoReportadoAntesDe(actual));
            verifica("apagada: CONFIRMADO cuenta", sujeto("CONFIRMADO", null).cuentaComoReportadoAntesDe(actual));
            verifica("apagada: EJECUCION de un periodo anterior cuenta", sujeto("EJECUCION", 202606L).cuentaComoReportadoAntesDe(actual));
            verifica("apagada: PENDIENTE de un periodo anterior cuenta (como hoy)", sujeto("PENDIENTE", 202606L).cuentaComoReportadoAntesDe(actual));
            verifica("apagada: EJECUCION del mismo periodo no cuenta", !sujeto("EJECUCION", actual).cuentaComoReportadoAntesDe(actual));
            verifica("apagada: la SEMILLA no cuenta", !sujeto("SEMILLA", 202501L).cuentaComoReportadoAntesDe(actual));
            System.setProperty(p45, "true");
            verifica("encendida", SujetoReportadoG45.pendienteRequiereAcuse());
            verifica("encendida: HM45 sigue contando", sujeto("HM45", null).cuentaComoReportadoAntesDe(actual));
            verifica("encendida: CONFIRMADO sigue contando", sujeto("CONFIRMADO", null).cuentaComoReportadoAntesDe(actual));
            verifica("encendida: PENDIENTE de un periodo anterior ya no cuenta", !sujeto("PENDIENTE", 202606L).cuentaComoReportadoAntesDe(actual));
            verifica("encendida: EJECUCION de un periodo anterior (nunca confirmada) ya no cuenta", !sujeto("EJECUCION", 202606L).cuentaComoReportadoAntesDe(actual));
            verifica("encendida: la SEMILLA tampoco", !sujeto("SEMILLA", 202501L).cuentaComoReportadoAntesDe(actual));
        } finally {
            if (ant44 != null) System.setProperty(p44, ant44); else System.clearProperty(p44);
            if (ant45 != null) System.setProperty(p45, ant45); else System.clearProperty(p45);
            if (ant49 != null) System.setProperty(p49, ant49); else System.clearProperty(p49);
            if (antAscii != null) System.setProperty(pAscii, antAscii); else System.clearProperty(pAscii);
        }

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
