package com.saa.ejb.crd.service;

/** Pruebas puras del canal de un pago sin evento: los casos de siempre no cambian y los nuevos se deducen solo de rastros. Sin framework: sale con 1 si algo falla. */
public class CanalPagoSinEventoPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;
    private static final long ARCH = 2L;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static CanalPagoSinEvento.Resultado c(String tipo, Long carga, Long filial, double aportes, double garante, double efectivo) {
        return CanalPagoSinEvento.clasificar(tipo, carga, filial, ARCH, aportes, garante, efectivo);
    }

    public static void main(String[] args) {
        // los casos de ANTES, intactos
        verifica("MIGRACION", "MIGRACION".equals(c("MIGRACION", null, null, 0, 0, 100).canal));
        verifica("DEP es migracion", "MIGRACION".equals(c("DEP", null, null, 0, 0, 100).canal));
        verifica("DESCUENTO_NOMINA es descuento de rol Petro", "DESCUENTO_ROL_PETRO".equals(c("DESCUENTO_NOMINA", 5L, null, 0, 0, 100).canal));
        verifica("carga con filial ARCH", "ARCH".equals(c(null, 5L, 2L, 0, 0, 100).canal));
        verifica("carga con otra filial es descuento de rol Petro", "DESCUENTO_ROL_PETRO".equals(c(null, 5L, 1L, 0, 0, 100).canal));
        verifica("la carga manda sobre los aportes (no cambia lo de antes)", "ARCH".equals(c(null, 5L, 2L, 50, 0, 50).canal) && "DESCUENTO_ROL_PETRO".equals(c(null, 5L, 1L, 50, 0, 50).canal));
        verifica("migracion manda sobre los aportes", "MIGRACION".equals(c("MIGRACION", null, null, 50, 0, 50).canal));

        // lo NUEVO: se deduce de los aportes (PGAP) o del tipo PAGO_APORTES
        verifica("pago sin evento ni carga con aportes del propio deudor: APORTES", "APORTES".equals(c(null, null, null, 100, 0, 0).canal));
        verifica("con aportes del garante: APORTES_GARANTE", "APORTES_GARANTE".equals(c(null, null, null, 100, 40, 0).canal));
        verifica("aportes y efectivo: MIXTO", "MIXTO".equals(c(null, null, null, 60, 0, 40).canal));
        verifica("tipo PAGO_APORTES sin rastro de PGAP: APORTES por el tipo", "APORTES".equals(c("PAGO_APORTES", null, null, 0, 0, 0).canal));
        verifica("aportes de un centavo no cuentan (tolerancia)", "SIN_DATO".equals(c(null, null, null, 0.004, 0, 10).canal));

        // lo que NO tiene rastro se queda SIN_DATO y dice por que
        CanalPagoSinEvento.Resultado cargaSinFilial = c(null, 77L, null, 0, 0, 100);
        verifica("carga sin filial: SIN_DATO con la causa", "SIN_DATO".equals(cargaSinFilial.canal) && cargaSinFilial.causa.contains("77") && cargaSinFilial.causa.contains("filial"));
        CanalPagoSinEvento.Resultado sinTipo = c(null, null, null, 0, 0, 100);
        verifica("sin tipo, sin carga, sin aportes: SIN_DATO con la causa", "SIN_DATO".equals(sinTipo.canal) && sinTipo.causa.contains("sin tipo"));
        CanalPagoSinEvento.Resultado otroTipo = c("PAGO_MANUAL", null, null, 0, 0, 100);
        verifica("pago de tipo PAGO_MANUAL sin evento ni carga: no se supone CAJA, SIN_DATO con el tipo", "SIN_DATO".equals(otroTipo.canal) && otroTipo.causa.contains("PAGO_MANUAL"));
        verifica("los canales con rastro no traen causa", c("MIGRACION", null, null, 0, 0, 0).causa == null && c(null, null, null, 100, 0, 0).causa == null && c(null, 5L, 2L, 0, 0, 0).causa == null);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
