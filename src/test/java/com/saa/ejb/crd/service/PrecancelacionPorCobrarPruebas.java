package com.saa.ejb.crd.service;

/** Pruebas puras del tercer componente de la precancelación (cuenta por cobrar a los herederos), sin framework. Sale con código 1 si algo falla. */
public class PrecancelacionPorCobrarPruebas {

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
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaDesgravamenFallecimiento.PROPIEDAD_CUENTA_POR_COBRAR);
        verifica("apagada por defecto", !ReglaPrecancelacionPorCobrar.activa());

        // ---- con 0 todo es igual que antes (la propiedad apagada no cambia nada)
        verifica("valorEnviado con 0 es efectivo + aportes", ReglaPrecancelacionPorCobrar.valorEnviado(700.0, 300.0, 0.0) == 1000.0);
        double[][] casos = {{500, 0}, {500, 200}, {500, 500}, {500, 800}, {0, 100}, {0, 0}, {1234.56, 78.9}};
        boolean igual = true;
        for (double[] c : casos) {
            double bruto = c[0], aportes = c[1];
            double efectivoAntes = Math.round(Math.max(0.0, bruto - aportes) * 100.0) / 100.0;
            double tramoAntes = Math.round(Math.max(0.0, aportes - bruto) * 100.0) / 100.0;
            igual &= ReglaPrecancelacionPorCobrar.capitalFuturoEfectivo(bruto, aportes, 0.0) == efectivoAntes
                && ReglaPrecancelacionPorCobrar.tramoAbiertoSinDeposito(bruto, aportes, 0.0, true) == tramoAntes
                && ReglaPrecancelacionPorCobrar.tramoAbiertoSinDeposito(bruto, aportes, 0.0, false) == 0.0;
        }
        verifica("con porCobrar = 0 el capital futuro efectivo y el tramo dan EXACTAMENTE la fórmula de siempre", igual);

        // ---- la imputación al capital futuro
        verifica("capital futuro 500, aportes 100, por cobrar 150: efectivo 250", ReglaPrecancelacionPorCobrar.capitalFuturoEfectivo(500.0, 100.0, 150.0) == 250.0);
        verifica("el faltante cubre todo el capital futuro: efectivo 0", ReglaPrecancelacionPorCobrar.capitalFuturoEfectivo(500.0, 0.0, 500.0) == 0.0);
        verifica("lo que no es depósito supera el capital futuro: efectivo 0 y el resto es tramo abierto",
            ReglaPrecancelacionPorCobrar.capitalFuturoEfectivo(500.0, 400.0, 300.0) == 0.0 && ReglaPrecancelacionPorCobrar.tramoAbiertoSinDeposito(500.0, 400.0, 300.0, true) == 200.0);
        verifica("sin corrida previa no hay tramo que cerrar", ReglaPrecancelacionPorCobrar.tramoAbiertoSinDeposito(500.0, 400.0, 300.0, false) == 0.0);
        verifica("el faltante nunca aumenta el capital futuro efectivo", ReglaPrecancelacionPorCobrar.capitalFuturoEfectivo(500.0, 100.0, 50.0) <= ReglaPrecancelacionPorCobrar.capitalFuturoEfectivo(500.0, 100.0, 0.0));

        // ---- el cuadre del asiento: haber (valor total) = aportes + por cobrar + depósito, con cualquier reparto
        double total = 1000.0, aportes = 300.0, porCobrar = 150.0, deposito = total - aportes - porCobrar;
        verifica("valorEnviado = depósito + aportes + por cobrar = valor de precancelación", ReglaPrecancelacionPorCobrar.valorEnviado(deposito, aportes, porCobrar) == total);

        // ---- validación de la línea
        verifica("0 siempre es válido, apagada o no", ReglaPrecancelacionPorCobrar.errorDeLinea("PAGO_CUOTA", 0.0, false) == null && ReglaPrecancelacionPorCobrar.errorDeLinea("PRECANCELACION", 0.0, false) == null);
        verifica("negativo: PARAMETRO_INVALIDO", ReglaPrecancelacionPorCobrar.errorDeLinea("PRECANCELACION", -1.0, true).startsWith("PARAMETRO_INVALIDO"));
        verifica("solo PRECANCELACION", ReglaPrecancelacionPorCobrar.errorDeLinea("ABONO_CAPITAL", 10.0, true).startsWith("PARAMETRO_INVALIDO"));
        verifica("apagada: FLUJO_NO_DISPONIBLE nombrando la propiedad", ReglaPrecancelacionPorCobrar.errorDeLinea("PRECANCELACION", 10.0, false).startsWith("FLUJO_NO_DISPONIBLE")
            && ReglaPrecancelacionPorCobrar.errorDeLinea("PRECANCELACION", 10.0, false).contains("saa.crd.fallecimiento.cuentaPorCobrarHerederos"));
        verifica("encendida y PRECANCELACION: pasa", ReglaPrecancelacionPorCobrar.errorDeLinea("PRECANCELACION", 10.0, true) == null);

        // ---- el tope: no puede pasar del capital futuro
        verifica("dentro del capital futuro: cabe", ReglaPrecancelacionPorCobrar.errorDeTope(100.0, 500.0) == null && ReglaPrecancelacionPorCobrar.errorDeTope(500.0, 500.0) == null);
        verifica("un centavo de tolerancia", ReglaPrecancelacionPorCobrar.errorDeTope(500.01, 500.0) == null);
        String excede = ReglaPrecancelacionPorCobrar.errorDeTope(600.0, 500.0);
        verifica("más que el capital futuro: POR_COBRAR_EXCEDE_CAPITAL_FUTURO", excede != null && excede.startsWith("POR_COBRAR_EXCEDE_CAPITAL_FUTURO"));
        verifica("sin faltante no hay tope", ReglaPrecancelacionPorCobrar.errorDeTope(0.0, 0.0) == null);
        verifica("préstamo sin capital futuro y con faltante: no cabe", ReglaPrecancelacionPorCobrar.errorDeTope(50.0, 0.0) != null);

        // ---- con las dos propiedades, activa
        System.setProperty(ReglaFallecimiento.PROPIEDAD, "true");
        System.setProperty(ReglaDesgravamenFallecimiento.PROPIEDAD_CUENTA_POR_COBRAR, "true");
        verifica("encendidas las dos: activa", ReglaPrecancelacionPorCobrar.activa());
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaDesgravamenFallecimiento.PROPIEDAD_CUENTA_POR_COBRAR);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
