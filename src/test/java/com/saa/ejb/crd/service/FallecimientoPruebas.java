package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** saa.crd.accionFallecimiento / saa.crd.sepelioUnico: pruebas puras de ReglaFallecimiento (sin framework; sale con 1 si algo falla). */
public class FallecimientoPruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    private static final LocalDate HOY = LocalDate.of(2026, 11, 29);

    private static String registro(long estado, LocalDate deceso, boolean acta) {
        return ReglaFallecimiento.errorDeRegistro(estado, deceso, HOY, acta);
    }

    public static void main(String[] args) {
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaFallecimiento.PROPIEDAD_SEPELIO_UNICO);
        verifica("accionFallecimiento apagada por defecto", !ReglaFallecimiento.activa());
        verifica("apagada: ACCION_NO_HABILITADA", ReglaFallecimiento.errorSiApagada().startsWith("ACCION_NO_HABILITADA"));
        verifica("sepelioUnico apagada por defecto", !ReglaFallecimiento.sepelioUnicoActivo());
        System.setProperty(ReglaFallecimiento.PROPIEDAD, "true");
        System.setProperty(ReglaFallecimiento.PROPIEDAD_SEPELIO_UNICO, "true");
        verifica("accionFallecimiento encendida", ReglaFallecimiento.activa() && ReglaFallecimiento.errorSiApagada() == null);
        verifica("sepelioUnico encendida", ReglaFallecimiento.sepelioUnicoActivo());
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaFallecimiento.PROPIEDAD_SEPELIO_UNICO);
        verifica("los nombres de las propiedades", "saa.crd.accionFallecimiento".equals(ReglaFallecimiento.PROPIEDAD)
            && "saa.crd.sepelioUnico".equals(ReglaFallecimiento.PROPIEDAD_SEPELIO_UNICO));

        // ---- origenes: 1, 2, 4, 6, 7, 8 y 9 si; 3 y 5 no
        for (long e : new long[] { 1, 2, 4, 6, 7, 8, 9 }) {
            verifica("desde " + e + " se registra el fallecimiento", registro(e, HOY, true) == null);
        }
        verifica("ya fallecido (5): YA_FALLECIDO", registro(5, HOY, true).startsWith("YA_FALLECIDO"));
        verifica("jubilado complementario (3): ESTADO_NO_PERMITE", registro(3, HOY, true).startsWith("ESTADO_NO_PERMITE"));
        // ---- fecha y acta
        verifica("sin fecha del deceso: FECHA_INVALIDA", registro(1, null, true).startsWith("FECHA_INVALIDA"));
        verifica("fecha del deceso futura: FECHA_INVALIDA", registro(1, HOY.plusDays(1), true).startsWith("FECHA_INVALIDA"));
        verifica("deceso de hoy: pasa", registro(1, HOY, true) == null);
        verifica("deceso anterior: pasa", registro(1, HOY.minusMonths(2), true) == null);
        verifica("sin acta: DOCUMENTO_OBLIGATORIO", registro(1, HOY, false).startsWith("DOCUMENTO_OBLIGATORIO"));
        verifica("los tipos de adjunto se llaman como los crea la semilla 432",
            "ACTA DE DEFUNCION".equals(ReglaFallecimiento.ADJUNTO_ACTA_DEFUNCION) && "DECISION DE CASTIGO".equals(ReglaFallecimiento.ADJUNTO_DECISION_CASTIGO) && "AVISO AL GARANTE".equals(ReglaFallecimiento.ADJUNTO_AVISO_GARANTE));

        // ---- sepelio unico
        verifica("sepelio: propiedad apagada, ya hay uno: se permite (como hoy)", ReglaFallecimiento.errorDeSepelioUnico(false, 1) == null);
        verifica("sepelio: encendida, no hay ninguno: se permite", ReglaFallecimiento.errorDeSepelioUnico(true, 0) == null);
        verifica("sepelio: encendida y ya hay uno vigente: SEPELIO_YA_REGISTRADO", ReglaFallecimiento.errorDeSepelioUnico(true, 1).startsWith("SEPELIO_YA_REGISTRADO"));
        verifica("sepelio: el mensaje manda anular la anterior si fue un error", ReglaFallecimiento.errorDeSepelioUnico(true, 1).contains("Anule"));

        // ---- control de cierre de la devolucion
        verifica("rendimientos retenidos: no cuentan", ReglaFallecimiento.esRendimiento(12L) && ReglaFallecimiento.esRendimiento(24L)
            && !ReglaFallecimiento.esRendimiento(11L) && !ReglaFallecimiento.esRendimiento(null));
        List<double[]> sinSaldo = new ArrayList<double[]>();
        sinSaldo.add(new double[] { 11, 0.0 });
        sinSaldo.add(new double[] { 9, 0.004 });
        sinSaldo.add(new double[] { 12, 350.0 });
        sinSaldo.add(new double[] { 24, 80.0 });
        verifica("solo quedan rendimientos y centavos: sin aviso", ReglaFallecimiento.saldoSinDevolver(sinSaldo, 0.01) == null);
        List<double[]> conSaldo = new ArrayList<double[]>(sinSaldo);
        conSaldo.add(new double[] { 27, 1000.0 });
        String aviso = ReglaFallecimiento.saldoSinDevolver(conSaldo, 0.01);
        verifica("queda el valor por entregar (27): avisa con el tipo y el valor", aviso != null && aviso.contains("tipo 27") && aviso.contains("1000.00"));
        List<double[]> cesantia = new ArrayList<double[]>();
        cesantia.add(new double[] { 11, 25.5 });
        verifica("queda cesantia: avisa", ReglaFallecimiento.saldoSinDevolver(cesantia, 0.01).contains("tipo 11"));
        verifica("sin saldos: sin aviso", ReglaFallecimiento.saldoSinDevolver(null, 0.01) == null);
        verifica("los tipos de aporte del diseno", ReglaFallecimiento.TIPO_APORTE_VALOR_POR_ENTREGAR == 27L && ReglaFallecimiento.TIPO_APORTE_CESANTIA == 11L
            && ReglaFallecimiento.TIPO_APORTE_JUBILACION == 9L);

        // ---- desgravamen (§1.2): el reparto de lo recibido contra el valor a la fecha del deceso
        ReglaDesgravamenFallecimiento.Reparto igual = ReglaDesgravamenFallecimiento.reparto(1000.0, 1000.0, 500.0, 300.0);
        verifica("recibido = valor: deuda extinguida, sin faltante ni exceso",
            igual.aplicadoDesgravamen == 1000.0 && igual.desdeCesantia == 0.0 && igual.desdeJubilacion == 0.0 && igual.porCobrar == 0.0 && igual.exceso == 0.0);
        ReglaDesgravamenFallecimiento.Reparto centavos = ReglaDesgravamenFallecimiento.reparto(1000.0, 999.995, 500.0, 300.0);
        verifica("una diferencia de medio centavo no es faltante", centavos.desdeCesantia == 0.0 && centavos.porCobrar == 0.0);
        ReglaDesgravamenFallecimiento.Reparto faltaPoco = ReglaDesgravamenFallecimiento.reparto(1000.0, 900.0, 500.0, 300.0);
        verifica("faltan 100: salen de la cesantia (hay 500)", faltaPoco.aplicadoDesgravamen == 900.0 && faltaPoco.desdeCesantia == 100.0
            && faltaPoco.desdeJubilacion == 0.0 && faltaPoco.porCobrar == 0.0);
        ReglaDesgravamenFallecimiento.Reparto faltaMedio = ReglaDesgravamenFallecimiento.reparto(1000.0, 400.0, 500.0, 300.0);
        verifica("faltan 600: 500 de cesantia y 100 de jubilacion, primero cesantia", faltaMedio.desdeCesantia == 500.0 && faltaMedio.desdeJubilacion == 100.0 && faltaMedio.porCobrar == 0.0);
        ReglaDesgravamenFallecimiento.Reparto condona = ReglaDesgravamenFallecimiento.reparto(1000.0, 100.0, 500.0, 300.0);
        verifica("faltan 900: 500 + 300 de la cuenta individual y 100 van a la cuenta por cobrar", condona.desdeCesantia == 500.0 && condona.desdeJubilacion == 300.0 && condona.porCobrar == 100.0);
        verifica("sin cuenta individual todo el faltante va a la cuenta por cobrar", ReglaDesgravamenFallecimiento.reparto(1000.0, 700.0, 0.0, 0.0).porCobrar == 300.0);
        verifica("todo cuadra: lo cubierto es siempre el valor a la fecha del deceso", condona.totalCubierto == 1000.0 && faltaMedio.totalCubierto == 1000.0 && igual.totalCubierto == 1000.0);
        ReglaDesgravamenFallecimiento.Reparto exceso = ReglaDesgravamenFallecimiento.reparto(1000.0, 1100.0, 500.0, 300.0);
        verifica("recibido 1100 contra 1000: aplica 1000 y el exceso es 100 (no toca la cuenta individual)",
            exceso.aplicadoDesgravamen == 1000.0 && exceso.exceso == 100.0 && exceso.desdeCesantia == 0.0 && exceso.porCobrar == 0.0);
        // ---- el exceso: destino obligatorio, nunca a depositos por identificar
        verifica("sin exceso no hace falta destino", ReglaDesgravamenFallecimiento.errorDeDestino(0.0, null, null, 1L) == null);
        verifica("exceso sin destino: DESTINO_EXCEDENTE_OBLIGATORIO", ReglaDesgravamenFallecimiento.errorDeDestino(100.0, null, null, 1L).startsWith("DESTINO_EXCEDENTE_OBLIGATORIO"));
        verifica("el mensaje nombra los tres destinos y prohibe depositos por identificar",
            ReglaDesgravamenFallecimiento.errorDeDestino(100.0, "", null, 1L).contains("OTRO_PRESTAMO") && ReglaDesgravamenFallecimiento.errorDeDestino(100.0, "", null, 1L).contains("nunca a depósitos por identificar"));
        verifica("destino desconocido (por identificar): rechazado", ReglaDesgravamenFallecimiento.errorDeDestino(100.0, "DEPOSITOS_POR_IDENTIFICAR", null, 1L).startsWith("PARAMETRO_INVALIDO"));
        verifica("destino BENEFICIARIOS: pasa", ReglaDesgravamenFallecimiento.errorDeDestino(100.0, "beneficiarios", null, 1L) == null);
        verifica("destino OTROS_INGRESOS: pasa", ReglaDesgravamenFallecimiento.errorDeDestino(100.0, "OTROS_INGRESOS", null, 1L) == null);
        verifica("OTRO_PRESTAMO sin prestamo destino: error", ReglaDesgravamenFallecimiento.errorDeDestino(100.0, "OTRO_PRESTAMO", null, 1L) != null);
        verifica("OTRO_PRESTAMO sobre el mismo prestamo: error", ReglaDesgravamenFallecimiento.errorDeDestino(100.0, "OTRO_PRESTAMO", 1L, 1L) != null);
        verifica("OTRO_PRESTAMO sobre otro prestamo: pasa", ReglaDesgravamenFallecimiento.errorDeDestino(100.0, "OTRO_PRESTAMO", 2L, 1L) == null);

        // ---- lo que Petro descuenta despues del deceso (§1.3): posterior al DIA del deceso
        LocalDate deceso = LocalDate.of(2026, 10, 15);
        verifica("el mismo dia del deceso no es posterior", !ReglaFallecimiento.esPosteriorAlDeceso(deceso.atTime(23, 59, 59), deceso));
        verifica("el dia siguiente al deceso es posterior", ReglaFallecimiento.esPosteriorAlDeceso(deceso.plusDays(1).atStartOfDay(), deceso));
        verifica("un descuento de diciembre es posterior a un deceso de octubre", ReglaFallecimiento.esPosteriorAlDeceso(LocalDate.of(2026, 12, 31).atStartOfDay(), deceso));
        verifica("antes del deceso no es posterior", !ReglaFallecimiento.esPosteriorAlDeceso(deceso.minusDays(3).atStartOfDay(), deceso));
        verifica("sin fecha no es posterior", !ReglaFallecimiento.esPosteriorAlDeceso(null, deceso) && !ReglaFallecimiento.esPosteriorAlDeceso(deceso.atStartOfDay(), null));

        // ---- ciclo del registro DSFL: aprobar y rechazar solo desde REGISTRADO; anular desde REGISTRADO o APROBADO
        verifica("aprobar desde REGISTRADO", ReglaDesgravamenFallecimiento.errorDeTransicion(1L, "aprobar") == null);
        verifica("rechazar desde REGISTRADO", ReglaDesgravamenFallecimiento.errorDeTransicion(1L, "rechazar") == null);
        verifica("anular desde REGISTRADO", ReglaDesgravamenFallecimiento.errorDeTransicion(1L, "anular") == null);
        verifica("anular desde APROBADO (se reversa el cobro)", ReglaDesgravamenFallecimiento.errorDeTransicion(2L, "anular") == null);
        verifica("no se aprueba lo ya aprobado", ReglaDesgravamenFallecimiento.errorDeTransicion(2L, "aprobar").startsWith("ESTADO_NO_PERMITE"));
        verifica("no se rechaza lo aprobado", ReglaDesgravamenFallecimiento.errorDeTransicion(2L, "rechazar") != null);
        verifica("no se anula lo rechazado ni lo anulado", ReglaDesgravamenFallecimiento.errorDeTransicion(3L, "anular") != null && ReglaDesgravamenFallecimiento.errorDeTransicion(4L, "anular") != null);
        verifica("no se aprueba lo rechazado", ReglaDesgravamenFallecimiento.errorDeTransicion(3L, "aprobar") != null);
        // ---- lo que contabilidad puede aprobar: el faltante a la cuenta por cobrar solo con su propiedad
        verifica("recibido = valor: se puede aprobar", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(igual, null) == null);
        verifica("faltante cubierto con la cuenta individual: se puede aprobar", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(faltaMedio, null) == null);
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaDesgravamenFallecimiento.PROPIEDAD_CUENTA_POR_COBRAR);
        verifica("faltante a la cuenta por cobrar con la propiedad apagada: FLUJO_NO_DISPONIBLE", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(condona, null).startsWith("FLUJO_NO_DISPONIBLE"));
        verifica("la propiedad de la cuenta por cobrar es propia y apagada", !ReglaDesgravamenFallecimiento.cuentaPorCobrarActiva()
            && "saa.crd.fallecimiento.cuentaPorCobrarHerederos".equals(ReglaDesgravamenFallecimiento.PROPIEDAD_CUENTA_POR_COBRAR));
        System.setProperty(ReglaDesgravamenFallecimiento.PROPIEDAD_CUENTA_POR_COBRAR, "true");
        verifica("sin accionFallecimiento no basta", !ReglaDesgravamenFallecimiento.cuentaPorCobrarActiva());
        System.setProperty(ReglaFallecimiento.PROPIEDAD, "true");
        verifica("con las dos encendidas el faltante a la cuenta por cobrar se puede aprobar", ReglaDesgravamenFallecimiento.cuentaPorCobrarActiva()
            && ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(condona, null) == null);
        verifica("tratamiento: por defecto o CUENTA_POR_COBRAR_HEREDEROS o GARANTE_SALDO_VIVO", ReglaDesgravamenFallecimiento.errorDeTratamiento(100.0, null) == null
            && ReglaDesgravamenFallecimiento.errorDeTratamiento(100.0, "cuenta_por_cobrar_herederos") == null && ReglaDesgravamenFallecimiento.errorDeTratamiento(100.0, "GARANTE_SALDO_VIVO") == null
            && ReglaDesgravamenFallecimiento.errorDeTratamiento(100.0, "OTRA").startsWith("PARAMETRO_INVALIDO") && ReglaDesgravamenFallecimiento.errorDeTratamiento(0.0, "OTRA") == null);
        verifica("el aviso con la cuenta encendida dice que el prestamo queda cancelado", ReglaDesgravamenFallecimiento.mensajeDelFaltante(100.0).contains("cancelado igual"));
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaDesgravamenFallecimiento.PROPIEDAD_CUENTA_POR_COBRAR);
        verifica("exceso a BENEFICIARIOS: se puede aprobar", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(exceso, "BENEFICIARIOS") == null);
        verifica("exceso a OTROS_INGRESOS: se puede aprobar", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(exceso, "otros_ingresos") == null);
        verifica("exceso a OTRO_PRESTAMO: se puede aprobar (segundo cobro)", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(exceso, "OTRO_PRESTAMO") == null);
        verifica("exceso a un destino desconocido: FLUJO_NO_DISPONIBLE", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(exceso, "DEPOSITOS_POR_IDENTIFICAR").startsWith("FLUJO_NO_DISPONIBLE"));
        verifica("exceso sin destino: no pasa", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(exceso, null) != null);
        verifica("la referencia del exceso lleva el sufijo -EXC y cabe en 100", ReglaDesgravamenFallecimiento.referenciaDelExceso(" 123 ").equals("123-EXC")
            && ReglaDesgravamenFallecimiento.referenciaDelExceso("x".repeat(100)).length() == 100 && ReglaDesgravamenFallecimiento.referenciaDelExceso("x".repeat(100)).endsWith("-EXC"));
        verifica("el tipo de aporte del exceso se llama como lo crea la semilla 434", "EXCEDENTE DE DESGRAVAMEN POR ENTREGAR".equals(ReglaDesgravamenFallecimiento.TIPO_APORTE_EXCEDENTE));
        // ---- registro desactualizado
        verifica("el valor a la fecha del deceso no cambio: se aprueba", ReglaDesgravamenFallecimiento.errorDeDesactualizado(1000.0, 1000.004) == null);
        verifica("el valor cambio: REGISTRO_DESACTUALIZADO", ReglaDesgravamenFallecimiento.errorDeDesactualizado(1000.0, 1000.50).startsWith("REGISTRO_DESACTUALIZADO"));
        verifica("los tipos y estados del registro", ReglaDesgravamenFallecimiento.TIPO_DESGRAVAMEN == 1L && ReglaDesgravamenFallecimiento.TIPO_DEVOLUCION_POST_DECESO == 2L
            && ReglaDesgravamenFallecimiento.ESTADO_APROBADO == 2L);

        // ---- tipo 2: el alcance es OBLIGATORIO y sin valor por defecto
        verifica("sin alcance: ALCANCE_OBLIGATORIO", ReglaFallecimiento.errorDeAlcance(null).startsWith("ALCANCE_OBLIGATORIO") && ReglaFallecimiento.errorDeAlcance("  ") != null);
        verifica("alcance desconocido: rechazado", ReglaFallecimiento.errorDeAlcance("LO_QUE_SEA") != null);
        verifica("TODO_POSTERIOR y SOLO_DESPUES_DEL_DESGRAVAMEN: validos (sin importar mayusculas)",
            ReglaFallecimiento.errorDeAlcance("todo_posterior") == null && ReglaFallecimiento.errorDeAlcance("SOLO_DESPUES_DEL_DESGRAVAMEN") == null);
        LocalDate desgravamenEn = LocalDate.of(2026, 11, 10);
        java.time.LocalDateTime entreMedio = LocalDate.of(2026, 11, 1).atStartOfDay();
        java.time.LocalDateTime despues = LocalDate.of(2026, 12, 1).atStartOfDay();
        verifica("TODO_POSTERIOR incluye lo posterior al deceso (antes y despues del desgravamen)",
            ReglaFallecimiento.incluyeMovimiento("TODO_POSTERIOR", entreMedio, deceso, desgravamenEn) && ReglaFallecimiento.incluyeMovimiento("TODO_POSTERIOR", despues, deceso, desgravamenEn));
        verifica("TODO_POSTERIOR no incluye lo anterior al deceso", !ReglaFallecimiento.incluyeMovimiento("TODO_POSTERIOR", deceso.minusDays(2).atStartOfDay(), deceso, desgravamenEn));
        verifica("SOLO_DESPUES_DEL_DESGRAVAMEN excluye lo que cayo entre el deceso y el desgravamen", !ReglaFallecimiento.incluyeMovimiento("SOLO_DESPUES_DEL_DESGRAVAMEN", entreMedio, deceso, desgravamenEn));
        verifica("SOLO_DESPUES_DEL_DESGRAVAMEN incluye lo posterior al desgravamen", ReglaFallecimiento.incluyeMovimiento("SOLO_DESPUES_DEL_DESGRAVAMEN", despues, deceso, desgravamenEn));
        verifica("SOLO_DESPUES_DEL_DESGRAVAMEN sin desgravamen: no incluye nada", !ReglaFallecimiento.incluyeMovimiento("SOLO_DESPUES_DEL_DESGRAVAMEN", despues, deceso, null));
        verifica("alcance nulo: no incluye nada", !ReglaFallecimiento.incluyeMovimiento(null, despues, deceso, desgravamenEn));
        java.util.List<Long> idsAp = java.util.Arrays.asList(11L, 12L, 13L);
        verifica("el detalle del registro tipo 2 va y viene", "APORTES:11,12,13".equals(ReglaFallecimiento.detalleDeAportes(idsAp)) && ReglaFallecimiento.idsDeAportes("APORTES:11,12,13").equals(idsAp)
            && ReglaFallecimiento.idsDeAportes(null).isEmpty() && ReglaFallecimiento.idsDeAportes("otra cosa").isEmpty());
        // ---- la propiedad de la devolucion: propia, apagada, ademas de accionFallecimiento
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaFallecimiento.PROPIEDAD_DEVOLVER_POST_DECESO);
        verifica("devolverPostDeceso apagada por defecto", !ReglaFallecimiento.devolverPostDecesoActiva());
        System.setProperty(ReglaFallecimiento.PROPIEDAD_DEVOLVER_POST_DECESO, "true");
        verifica("sin accionFallecimiento no basta", !ReglaFallecimiento.devolverPostDecesoActiva());
        System.setProperty(ReglaFallecimiento.PROPIEDAD, "true");
        verifica("con las dos encendidas, activa", ReglaFallecimiento.devolverPostDecesoActiva());
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaFallecimiento.PROPIEDAD_DEVOLVER_POST_DECESO);
        verifica("el nombre de la propiedad", "saa.crd.fallecimiento.devolverPostDeceso".equals(ReglaFallecimiento.PROPIEDAD_DEVOLVER_POST_DECESO));
        // ---- D18: la forma APORTE admite el tipo «excedente» solo con la marca; sin ella la regla es la de siempre
        System.setProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD, "true");
        System.setProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD_TRES_DESTINOS, "true");
        String normal = ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", "APORTE", 10.0, 10.0, "motivo", "usuario", false, 27L);
        verifica("D18 sin la marca: un tipo que no es 9 ni 11 se rechaza como siempre", normal != null && normal.startsWith("tipoAporte debe ser 9"));
        verifica("D18 con tipoExcedente=false es exactamente la regla de siempre", normal.equals(ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", "APORTE", 10.0, 10.0, "motivo", "usuario", false, 27L, false)));
        verifica("D18 con el tipo excedente: se admite", ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", "APORTE", 10.0, 10.0, "motivo", "usuario", false, 27L, true) == null);
        verifica("D18 con el tipo excedente: el resto de las reglas siguen (valor, motivo, usuario)",
            ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", "APORTE", 10.0, 10.0, " ", "usuario", false, 27L, true) != null
            && ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", "APORTE", 50.0, 10.0, "motivo", "usuario", false, 27L, true) != null);
        System.clearProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD);
        System.clearProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD_TRES_DESTINOS);

        // ---- el exceso a OTRO_PRESTAMO no pasa de lo que el destino puede recibir (nunca a depositos por identificar)
        verifica("exceso 100 y destino que recibe 500: cabe", ReglaDesgravamenFallecimiento.errorDeExcesoMayorQueElDestino(100.0, 500.0, 7L) == null);
        verifica("exceso igual a lo que recibe: cabe", ReglaDesgravamenFallecimiento.errorDeExcesoMayorQueElDestino(500.0, 500.0, 7L) == null);
        verifica("exceso a un centavo de lo que recibe: cabe (tolerancia)", ReglaDesgravamenFallecimiento.errorDeExcesoMayorQueElDestino(500.01, 500.0, 7L) == null);
        String sobra = ReglaDesgravamenFallecimiento.errorDeExcesoMayorQueElDestino(600.0, 500.0, 7L);
        verifica("exceso 600 y destino que recibe 500: EXCESO_MAYOR_QUE_PRESTAMO_DESTINO", sobra != null && sobra.startsWith("EXCESO_MAYOR_QUE_PRESTAMO_DESTINO"));
        verifica("el mensaje manda elegir BENEFICIARIOS u OTROS_INGRESOS o partir el registro", sobra.contains("BENEFICIARIOS") && sobra.contains("OTROS_INGRESOS") && sobra.contains("parta"));
        verifica("un destino que ya no debe nada no recibe exceso", ReglaDesgravamenFallecimiento.errorDeExcesoMayorQueElDestino(1.0, 0.0, 7L) != null);

        // ---- el faltante que este registro no cubre: el mensaje tiene que ser cierto y accionable
        String msjFalta = ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(condona, null);
        verifica("apagada: el faltante dice que no se puede aprobar, que no aplica nada y la propiedad que lo habilita",
            msjFalta.contains("no se puede aprobar") && msjFalta.contains("aplica nada") && msjFalta.contains("saa.crd.fallecimiento.cuentaPorCobrarHerederos") && msjFalta.contains("100.00"));
        verifica("la previa y el aprobar dicen lo mismo (una sola fuente)", ReglaDesgravamenFallecimiento.mensajeDelFaltante(100.0).equals(msjFalta.substring(msjFalta.indexOf(": ") + 2)));

        // ---- GARANTE_SALDO_VIVO: modalidad obligatoria, garante, deposito que cubre lo exigible
        ReglaDesgravamenFallecimiento.Reparto conFaltante = ReglaDesgravamenFallecimiento.reparto(1000.0, 400.0, 100.0, 50.0);
        verifica("el faltante que ni la cuenta individual cubre queda como porCobrar", conFaltante.porCobrar == 450.0 && conFaltante.desdeCesantia == 100.0 && conFaltante.desdeJubilacion == 50.0);
        verifica("GARANTE sin modalidad: MODALIDAD_OBLIGATORIA", ReglaDesgravamenFallecimiento.errorDeModalidad(450.0, "GARANTE_SALDO_VIVO", null).startsWith("MODALIDAD_OBLIGATORIA"));
        verifica("GARANTE con modalidad 3: MODALIDAD_OBLIGATORIA", ReglaDesgravamenFallecimiento.errorDeModalidad(450.0, "GARANTE_SALDO_VIVO", 3L) != null);
        verifica("GARANTE con modalidad 1 o 2: pasa", ReglaDesgravamenFallecimiento.errorDeModalidad(450.0, "garante_saldo_vivo", 1L) == null && ReglaDesgravamenFallecimiento.errorDeModalidad(450.0, "GARANTE_SALDO_VIVO", 2L) == null);
        verifica("la modalidad no se pide a la cuenta por cobrar ni sin faltante", ReglaDesgravamenFallecimiento.errorDeModalidad(450.0, "CUENTA_POR_COBRAR_HEREDEROS", null) == null
            && ReglaDesgravamenFallecimiento.errorDeModalidad(0.0, "GARANTE_SALDO_VIVO", null) == null && ReglaDesgravamenFallecimiento.errorDeModalidad(450.0, null, null) == null);
        verifica("GARANTE sin garante activo: SIN_GARANTE", ReglaDesgravamenFallecimiento.errorDeGarante(450.0, "GARANTE_SALDO_VIVO", false).startsWith("SIN_GARANTE")
            && ReglaDesgravamenFallecimiento.errorDeGarante(450.0, "GARANTE_SALDO_VIVO", true) == null && ReglaDesgravamenFallecimiento.errorDeGarante(450.0, "CUENTA_POR_COBRAR_HEREDEROS", false) == null);
        verifica("el deposito cubre lo exigible", ReglaDesgravamenFallecimiento.errorDeDepositoNoCubreExigible(500.0, 300.0) == null && ReglaDesgravamenFallecimiento.errorDeDepositoNoCubreExigible(300.0, 300.0) == null
            && ReglaDesgravamenFallecimiento.errorDeDepositoNoCubreExigible(299.995, 300.0) == null);
        String noCubre = ReglaDesgravamenFallecimiento.errorDeDepositoNoCubreExigible(200.0, 300.0);
        verifica("el deposito no cubre lo exigible: FLUJO_NO_DISPONIBLE con el mensaje claro", noCubre.startsWith("FLUJO_NO_DISPONIBLE") && noCubre.contains("el depósito no cubre lo exigible a la fecha del deceso: 300.00")
            && noCubre.contains("requiere pago con aportes, no disponible"));
        verifica("lo que queda del deposito para el abono", ReglaDesgravamenFallecimiento.depositoParaAbono(500.0, 300.0) == 200.0 && ReglaDesgravamenFallecimiento.depositoParaAbono(300.0, 300.0) == 0.0
            && ReglaDesgravamenFallecimiento.depositoParaAbono(200.0, 300.0) == 0.0);
        verifica("con aportes y sin deposito para el abono: FLUJO_NO_DISPONIBLE", ReglaDesgravamenFallecimiento.errorDeAbonoSinDeposito(0.0, 150.0).startsWith("FLUJO_NO_DISPONIBLE")
            && ReglaDesgravamenFallecimiento.errorDeAbonoSinDeposito(0.0, 0.0) == null && ReglaDesgravamenFallecimiento.errorDeAbonoSinDeposito(50.0, 150.0) == null);
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaCongelamientoFallecido.PROPIEDAD);
        System.clearProperty(ReglaCongelamientoFallecido.PROPIEDAD_REANUDACION);
        verifica("GARANTE apagada: FLUJO_NO_DISPONIBLE nombrando la propiedad", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(conFaltante, null, "GARANTE_SALDO_VIVO").contains("saa.crd.fallecimiento.garanteSaldoVivo"));
        System.setProperty(ReglaFallecimiento.PROPIEDAD, "true");
        System.setProperty(ReglaCongelamientoFallecido.PROPIEDAD, "true");
        System.setProperty(ReglaCongelamientoFallecido.PROPIEDAD_REANUDACION, "true");
        verifica("GARANTE encendida: el faltante se puede aprobar sin la cuenta por cobrar", ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(conFaltante, null, "GARANTE_SALDO_VIVO") == null
            && ReglaDesgravamenFallecimiento.errorDeFlujoNoDisponible(conFaltante, null, null) != null);
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaCongelamientoFallecido.PROPIEDAD);
        System.clearProperty(ReglaCongelamientoFallecido.PROPIEDAD_REANUDACION);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
