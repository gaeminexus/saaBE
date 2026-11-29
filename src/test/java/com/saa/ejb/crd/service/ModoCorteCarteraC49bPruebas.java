package com.saa.ejb.crd.service;

/** C49b: pruebas sin framework de la fecha del cobro del ④/④b según la propiedad saa.cartera.objetivo1402Plantilla. Correr: {@code sh tools/pruebas/correr-pruebas-c49b.sh}. */
public class ModoCorteCarteraC49bPruebas {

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

    public static void main(String[] args) {
        System.out.println("(a) la expresión de la fecha del cobro");
        verifica("sin la propiedad: LEAST(PGPRFCHA, PGPRFCRG) de C33, como hoy", "LEAST(PGPRFCHA, NVL(PGPRFCRG, PGPRFCHA))".equals(ModoCorteCartera.fechaCobroSqlDevengo(false)));
        verifica("con la propiedad: PGPRFCHA, la de la plantilla del cuadre", "PGPRFCHA".equals(ModoCorteCartera.fechaCobroSqlDevengo(true)));

        System.out.println("(b) la propiedad: apagada por defecto");
        System.clearProperty(ModoCorteCartera.PROPIEDAD_OBJETIVO_1402_PLANTILLA);
        verifica("sin propiedad: apagada y conserva la regla C33", !ModoCorteCartera.objetivo1402PlantillaActivo() && ModoCorteCartera.fechaCobroSqlDevengo().startsWith("LEAST"));
        System.setProperty(ModoCorteCartera.PROPIEDAD_OBJETIVO_1402_PLANTILLA, "true");
        verifica("encendida: la fecha de la plantilla", ModoCorteCartera.objetivo1402PlantillaActivo() && "PGPRFCHA".equals(ModoCorteCartera.fechaCobroSqlDevengo()));
        System.setProperty(ModoCorteCartera.PROPIEDAD_OBJETIVO_1402_PLANTILLA, "false");
        verifica("en false: apagada", !ModoCorteCartera.objetivo1402PlantillaActivo());
        System.clearProperty(ModoCorteCartera.PROPIEDAD_OBJETIVO_1402_PLANTILLA);

        System.out.println("(c) ejemplo: pago de migración fechado al vencimiento (FCHA 2026-09-15) registrado antes (FCRG 2026-07-10), corte 31-jul");
        java.time.LocalDate fcha = java.time.LocalDate.of(2026, 9, 15);
        java.time.LocalDate fcrg = java.time.LocalDate.of(2026, 7, 10);
        java.time.LocalDate corteSig = java.time.LocalDate.of(2026, 8, 1);
        boolean cobradoConLeast = (fcha.isBefore(fcrg) ? fcha : fcrg).isBefore(corteSig);
        boolean cobradoConPlantilla = fcha.isBefore(corteSig);
        verifica("con LEAST cuenta como cobrado al corte; con la plantilla no (es la diferencia que la propiedad cambia)", cobradoConLeast && !cobradoConPlantilla);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
