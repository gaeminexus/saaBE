package com.saa.ejb.crd.service;

import java.time.LocalDate;

/** Pruebas puras de la cuenta por cobrar a los herederos, sin framework. Sale con código 1 si algo falla. */
public class CuentaPorCobrarHerederosPruebas {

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
        // ---- registrar un movimiento
        verifica("cuenta vigente, valor dentro del saldo: pasa", ReglaCuentaPorCobrarHerederos.errorDeMovimiento(1L, 100.0, 40.0) == null);
        verifica("el valor igual al saldo pasa", ReglaCuentaPorCobrarHerederos.errorDeMovimiento(1L, 100.0, 100.0) == null);
        verifica("un centavo de tolerancia", ReglaCuentaPorCobrarHerederos.errorDeMovimiento(1L, 100.0, 100.01) == null);
        verifica("más que el saldo: VALOR_MAYOR_QUE_SALDO", ReglaCuentaPorCobrarHerederos.errorDeMovimiento(1L, 100.0, 150.0).startsWith("VALOR_MAYOR_QUE_SALDO"));
        verifica("valor cero o negativo: PARAMETRO_INVALIDO", ReglaCuentaPorCobrarHerederos.errorDeMovimiento(1L, 100.0, 0.0).startsWith("PARAMETRO_INVALIDO")
            && ReglaCuentaPorCobrarHerederos.errorDeMovimiento(1L, 100.0, -5.0) != null);
        verifica("cuenta cobrada, castigada o anulada: no admite movimientos",
            ReglaCuentaPorCobrarHerederos.errorDeMovimiento(2L, 100.0, 10.0).startsWith("ESTADO_NO_PERMITE") && ReglaCuentaPorCobrarHerederos.errorDeMovimiento(3L, 100.0, 10.0) != null
            && ReglaCuentaPorCobrarHerederos.errorDeMovimiento(4L, 100.0, 10.0) != null);

        // ---- la compensación: solo el tipo «excedente»; el sepelio, bloqueado con su código
        long sepelio = ReglaFallecimiento.TIPO_APORTE_VALOR_POR_ENTREGAR;
        verifica("compensar contra el excedente: pasa", ReglaCuentaPorCobrarHerederos.errorDeCompensacion(77L, 77L, sepelio) == null);
        verifica("compensar contra el sepelio: SEPELIO_NO_COMPENSABLE", ReglaCuentaPorCobrarHerederos.errorDeCompensacion(sepelio, 77L, sepelio).startsWith("SEPELIO_NO_COMPENSABLE"));
        verifica("el sepelio se bloquea aunque el tipo excedente no exista", ReglaCuentaPorCobrarHerederos.errorDeCompensacion(sepelio, null, sepelio).startsWith("SEPELIO_NO_COMPENSABLE"));
        verifica("cualquier otro tipo (cesantía): TIPO_NO_COMPENSABLE", ReglaCuentaPorCobrarHerederos.errorDeCompensacion(11L, 77L, sepelio).startsWith("TIPO_NO_COMPENSABLE"));
        verifica("sin tipo configurado: TIPO_NO_COMPENSABLE", ReglaCuentaPorCobrarHerederos.errorDeCompensacion(11L, null, sepelio).startsWith("TIPO_NO_COMPENSABLE"));
        verifica("sin tipo: PARAMETRO_INVALIDO", ReglaCuentaPorCobrarHerederos.errorDeCompensacion(null, 77L, sepelio).startsWith("PARAMETRO_INVALIDO"));
        verifica("no se compensa más de lo que hay por entregar", ReglaCuentaPorCobrarHerederos.errorDeSaldoPorEntregar(50.0, 80.0).startsWith("VALOR_MAYOR_QUE_SALDO")
            && ReglaCuentaPorCobrarHerederos.errorDeSaldoPorEntregar(80.0, 80.0) == null);

        // ---- el castigo exige la decisión escrita completa
        verifica("castigo sin nada: DECISION_CASTIGO_OBLIGATORIA", ReglaCuentaPorCobrarHerederos.errorDeCastigo(false, null, null).startsWith("DECISION_CASTIGO_OBLIGATORIA"));
        verifica("castigo sin documento", ReglaCuentaPorCobrarHerederos.errorDeCastigo(false, "gerente", "incobrable") != null);
        verifica("castigo sin responsable", ReglaCuentaPorCobrarHerederos.errorDeCastigo(true, " ", "incobrable") != null);
        verifica("castigo sin motivo", ReglaCuentaPorCobrarHerederos.errorDeCastigo(true, "gerente", null) != null);
        verifica("castigo con documento, responsable y motivo: pasa", ReglaCuentaPorCobrarHerederos.errorDeCastigo(true, "gerente", "incobrable") == null);

        // ---- ciclo del movimiento
        verifica("aprobar y rechazar solo desde REGISTRADO", ReglaCuentaPorCobrarHerederos.errorDeTransicion(1L, "aprobar") == null && ReglaCuentaPorCobrarHerederos.errorDeTransicion(1L, "rechazar") == null
            && ReglaCuentaPorCobrarHerederos.errorDeTransicion(2L, "aprobar") != null && ReglaCuentaPorCobrarHerederos.errorDeTransicion(3L, "rechazar") != null);
        verifica("anular desde REGISTRADO o APROBADO", ReglaCuentaPorCobrarHerederos.errorDeTransicion(1L, "anular") == null && ReglaCuentaPorCobrarHerederos.errorDeTransicion(2L, "anular") == null
            && ReglaCuentaPorCobrarHerederos.errorDeTransicion(3L, "anular") != null && ReglaCuentaPorCobrarHerederos.errorDeTransicion(4L, "anular") != null);

        // ---- estado de la cuenta según el saldo
        verifica("con saldo: VIGENTE", ReglaCuentaPorCobrarHerederos.estadoSegunSaldo(10.0, false) == 1L && ReglaCuentaPorCobrarHerederos.estadoSegunSaldo(10.0, true) == 1L);
        verifica("sin saldo y sin castigo: COBRADA", ReglaCuentaPorCobrarHerederos.estadoSegunSaldo(0.0, false) == 2L);
        verifica("sin saldo y con castigo: CASTIGADA", ReglaCuentaPorCobrarHerederos.estadoSegunSaldo(0.0, true) == 3L);
        verifica("medio centavo de saldo no cuenta", ReglaCuentaPorCobrarHerederos.estadoSegunSaldo(0.005, false) == 2L);

        // ---- antigüedad
        LocalDate hoy = LocalDate.of(2026, 12, 31);
        verifica("días de antigüedad", ReglaCuentaPorCobrarHerederos.antiguedadEnDias(LocalDate.of(2026, 12, 1), hoy) == 30L && ReglaCuentaPorCobrarHerederos.antiguedadEnDias(hoy, hoy) == 0L);
        verifica("una fecha futura da 0, sin fecha da 0", ReglaCuentaPorCobrarHerederos.antiguedadEnDias(hoy.plusDays(5), hoy) == 0L && ReglaCuentaPorCobrarHerederos.antiguedadEnDias(null, hoy) == 0L);
        verifica("tramos", "0-30".equals(ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(0)) && "0-30".equals(ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(30))
            && "31-90".equals(ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(31)) && "31-90".equals(ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(90))
            && "91-180".equals(ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(91)) && "181-360".equals(ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(181))
            && "181-360".equals(ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(360)) && "MAS_DE_360".equals(ReglaCuentaPorCobrarHerederos.tramoDeAntiguedad(361)));
        verifica("hay cinco tramos", ReglaCuentaPorCobrarHerederos.TRAMOS.length == 5);

        // ---- el documento de la decision del castigo
        verifica("adjunto correcto: pasa", ReglaCuentaPorCobrarHerederos.errorDeAdjuntoDeDecision(true, true, true, "DECISION DE CASTIGO") == null
            && ReglaCuentaPorCobrarHerederos.errorDeAdjuntoDeDecision(true, true, true, " decision de castigo ") == null);
        verifica("no existe, inactivo, de otro partícipe o de otro tipo: ADJUNTO_DECISION_INVALIDO",
            ReglaCuentaPorCobrarHerederos.errorDeAdjuntoDeDecision(false, false, false, null).startsWith("ADJUNTO_DECISION_INVALIDO")
            && ReglaCuentaPorCobrarHerederos.errorDeAdjuntoDeDecision(true, false, true, "DECISION DE CASTIGO") != null
            && ReglaCuentaPorCobrarHerederos.errorDeAdjuntoDeDecision(true, true, false, "DECISION DE CASTIGO") != null
            && ReglaCuentaPorCobrarHerederos.errorDeAdjuntoDeDecision(true, true, true, "ACTA DE DEFUNCION") != null
            && ReglaCuentaPorCobrarHerederos.errorDeAdjuntoDeDecision(true, true, true, null) != null);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
