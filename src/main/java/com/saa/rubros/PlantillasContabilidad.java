package com.saa.rubros;

/**
 * C52: plantillas contables propias del modulo de contabilidad (CNT.PLNS, codigo alterno). El alterno 40 se reservo en
 * docs/logica-negocio/REGISTRO-RESERVAS-EQUIPOS.md §2c (los 1 a 39 estan ocupados por Plantillas*.java).
 */
public interface PlantillasContabilidad {

    /** «CNT REGULARIZACION SALDOS CONTRARIOS»: cuentas de la regularizacion de redondeos y de las propuestas. Semilla: cnt/sql/415. */
    int REGULARIZACION_SALDOS = 40;

    /** Papel 1 (DEBE), aux2 = 1, 2, ...: cuenta de redondeo de gasto con saldo acreedor que se lleva a otros ingresos. */
    int REDONDEO_ORIGEN = 1;
    /** Papel 2 (HABER), aux2 = 0: otros ingresos, destino de los redondeos. */
    int OTROS_INGRESOS_DESTINO = 2;
    /** Papel 3 (DEBE), aux2 = 0: contrapartida sugerida de un pasivo/patrimonio con saldo deudor (se reclasifica a un activo). */
    int CONTRA_PASIVO_DEUDOR = 3;
    /** Papel 4 (HABER), aux2 = 0: contrapartida sugerida de un activo con saldo acreedor (se reclasifica a un pasivo). */
    int CONTRA_ACTIVO_ACREEDOR = 4;

    /** N-1: «CNT CIERRE DEL EJERCICIO»: cuentas del cierre del ejercicio y del traslado del resultado (alterno 41; semilla cnt/sql/416). */
    int CIERRE_EJERCICIO = 41;

    /**
     * N-13b: «CNT CUENTAS DE CONTROL DEL SEMAFORO»: cuentas que los controles del semaforo /prdo/controlCierre leen por plantilla (alterno 42; semilla cnt/sql/417).
     * Una cuenta de control nueva va como papel nuevo en esta misma plantilla, nunca como numero en el codigo.
     */
    int CUENTAS_CONTROL_SEMAFORO = 42;

    /** Papel 1 (aux2 = 0) de la plantilla 42: cuenta de los jubilados (2.1.02.25.01, pensiones complementarias por pagar), contra el CJBM y la G44. */
    int CONTROL_CUENTA_JUBILADOS = 1;
}
