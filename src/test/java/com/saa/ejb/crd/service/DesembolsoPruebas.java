package com.saa.ejb.crd.service;

import java.util.Arrays;
import java.util.Collections;

/** Pruebas puras de la orden de desembolso por acta (ReglaDesembolso): condiciones del §4, numero, niveles y estados. Sale con 1 si algo falla. */
public class DesembolsoPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static ReglaDesembolso.Entrada base() {
        ReglaDesembolso.Entrada e = new ReglaDesembolso.Entrada();
        e.idEstado = Long.valueOf(14L);
        e.operacion = "NUEVO";
        e.neto = 5000.0;
        e.idOrden = null;
        e.estadoOrden = null;
        e.pagareFirmado = true;
        e.enDesembolsoVigente = false;
        return e;
    }

    public static void main(String[] args) {
        // ---- §4: las cinco condiciones
        verifica("aprobado, con pagare y sin orden: por desembolsar", ReglaDesembolso.evaluar(base()).porDesembolsar());
        ReglaDesembolso.Entrada e = base();
        e.idEstado = Long.valueOf(2L);
        verifica("VIGENTE no esta por desembolsar", ReglaDesembolso.evaluar(e).motivos.equals(Arrays.asList("PRESTAMO_NO_APROBADO")));
        e.idEstado = null;
        verifica("sin estado no esta por desembolsar", !ReglaDesembolso.evaluar(e).porDesembolsar());
        verifica("entrada nula no esta por desembolsar", !ReglaDesembolso.evaluar(null).porDesembolsar());
        e = base();
        e.operacion = "REESTRUCTURACION";
        verifica("la reestructuracion no entra", ReglaDesembolso.evaluar(e).motivos.contains("REESTRUCTURACION_NO_DESEMBOLSA"));
        e = base();
        e.operacion = "NOVACION";
        e.neto = 1200.50;
        verifica("novacion con neto positivo entra", ReglaDesembolso.evaluar(e).porDesembolsar());
        e.neto = 0.0;
        verifica("novacion con neto 0 no entra", ReglaDesembolso.evaluar(e).motivos.contains("NETO_NO_POSITIVO"));
        e.neto = 0.004;
        verifica("neto menor al centavo no entra", ReglaDesembolso.evaluar(e).motivos.contains("NETO_NO_POSITIVO"));
        e = base();
        e.idOrden = Long.valueOf(77L);
        e.estadoOrden = Integer.valueOf(0);
        verifica("orden POR_APROBAR es orden viva", ReglaDesembolso.evaluar(e).motivos.contains("ORDEN_VIVA"));
        e.estadoOrden = Integer.valueOf(1);
        verifica("orden REGISTRADA es orden viva", ReglaDesembolso.evaluar(e).motivos.contains("ORDEN_VIVA"));
        e.estadoOrden = Integer.valueOf(2);
        verifica("orden EN_ARCHIVO es orden viva", ReglaDesembolso.evaluar(e).motivos.contains("ORDEN_VIVA"));
        e.estadoOrden = Integer.valueOf(3);
        verifica("orden CONFIRMADA es orden viva", ReglaDesembolso.evaluar(e).motivos.contains("ORDEN_VIVA"));
        e.estadoOrden = Integer.valueOf(4);
        verifica("orden RECHAZADA no es orden viva: vuelve a por desembolsar", ReglaDesembolso.evaluar(e).porDesembolsar());
        e.estadoOrden = Integer.valueOf(5);
        verifica("orden ANULADA no es orden viva: vuelve a por desembolsar", ReglaDesembolso.evaluar(e).porDesembolsar());
        e.estadoOrden = null;
        verifica("orden que no se encontro no bloquea", ReglaDesembolso.evaluar(e).porDesembolsar());
        e = base();
        e.pagareFirmado = false;
        ReglaDesembolso.Resultado sinPagare = ReglaDesembolso.evaluar(e);
        verifica("sin pagare no entra y va a la pestana sin pagare", !sinPagare.porDesembolsar() && sinPagare.faltaSoloPagare());
        e.enDesembolsoVigente = true;
        verifica("sin pagare y ya en un desembolso: no es solo el pagare", !ReglaDesembolso.evaluar(e).faltaSoloPagare());
        e = base();
        e.enDesembolsoVigente = true;
        verifica("ya esta en un desembolso vigente", ReglaDesembolso.evaluar(e).motivos.equals(Arrays.asList("YA_EN_DESEMBOLSO")));
        e = base();
        e.idEstado = Long.valueOf(1L);
        e.pagareFirmado = false;
        verifica("un GENERADO sin pagare no aparece ni en la pestana sin pagare", !ReglaDesembolso.evaluar(e).faltaSoloPagare());

        // ---- observados: aprobado que no pasa por algo distinto de «falta pagare» no puede quedar invisible
        e = base();
        e.operacion = "NOVACION";
        e.neto = 0.0;
        e.motivoNoNovable = "El original ya no se puede novar.";
        ReglaDesembolso.Resultado nn = ReglaDesembolso.evaluar(e);
        verifica("novacion no novable: motivo propio, no entra ni a por desembolsar ni a sin pagare", nn.motivos.equals(Arrays.asList("NOVACION_NO_NOVABLE")) && !nn.porDesembolsar() && !nn.faltaSoloPagare());
        verifica("novacion no novable: es observada con el texto de sustitucion", nn.observado() && ReglaDesembolso.textoDeMotivo("NOVACION_NO_NOVABLE", nn.detalleNoNovable).contains("El original ya no se puede novar."));
        e.pagareFirmado = false;
        verifica("novacion no novable sin pagare: sigue observada", ReglaDesembolso.evaluar(e).observado());
        e = base();
        e.neto = 0.0;
        verifica("nuevo con neto 0: observado", ReglaDesembolso.evaluar(e).observado());
        e = base();
        e.pagareFirmado = false;
        verifica("solo falta pagare: no es observado (va a sin pagare)", !ReglaDesembolso.evaluar(e).observado());
        e = base();
        verifica("por desembolsar: no es observado", !ReglaDesembolso.evaluar(e).observado());
        e = base();
        e.neto = 0.0;
        e.estadoOrden = Integer.valueOf(1);
        e.idOrden = Long.valueOf(7L);
        verifica("con orden viva: no es observado", !ReglaDesembolso.evaluar(e).observado());
        e = base();
        e.neto = 0.0;
        e.enDesembolsoVigente = true;
        verifica("ya en un desembolso: no es observado", !ReglaDesembolso.evaluar(e).observado());
        e = base();
        e.operacion = "REESTRUCTURACION";
        e.motivoNoNovable = "x";
        verifica("reestructuracion con motivo: no entra, no es observada", !ReglaDesembolso.evaluar(e).observado());
        e = base();
        e.idEstado = Long.valueOf(1L);
        e.neto = 0.0;
        verifica("no aprobado: no es observado", !ReglaDesembolso.evaluar(e).observado());

        // ---- operacion
        verifica("sin original es NUEVO", "NUEVO".equals(ReglaDesembolso.operacionDe(null, false)) && "NUEVO".equals(ReglaDesembolso.operacionDe(null, true)));
        verifica("con original y producto de novacion", "NOVACION".equals(ReglaDesembolso.operacionDe(Long.valueOf(9L), true)));
        verifica("con original y producto de reestructuracion", "REESTRUCTURACION".equals(ReglaDesembolso.operacionDe(Long.valueOf(9L), false)));

        // ---- numero
        verifica("numero con tres cifras", "DES-001-2026".equals(ReglaDesembolso.numero(1, 2026)));
        verifica("numero 12", "DES-012-2026".equals(ReglaDesembolso.numero(12, 2026)));
        verifica("numero 1000 no se corta", "DES-1000-2027".equals(ReglaDesembolso.numero(1000, 2027)));

        // ---- niveles
        verifica("nivel pendiente: el primero si nadie autorizo", Long.valueOf(1L).equals(ReglaDesembolso.nivelPendiente(Arrays.asList(1L, 2L, 3L), Collections.<Long>emptyList())));
        verifica("nivel pendiente: el siguiente", Long.valueOf(2L).equals(ReglaDesembolso.nivelPendiente(Arrays.asList(1L, 2L, 3L), Arrays.asList(1L))));
        verifica("nivel pendiente con lista desordenada", Long.valueOf(2L).equals(ReglaDesembolso.nivelPendiente(Arrays.asList(3L, 1L, 2L), Arrays.asList(1L))));
        verifica("nivel pendiente: ninguno si pasaron todos", ReglaDesembolso.nivelPendiente(Arrays.asList(1L, 2L), Arrays.asList(1L, 2L)) == null);
        verifica("nivel pendiente: sin niveles", ReglaDesembolso.nivelPendiente(Collections.<Long>emptyList(), Collections.<Long>emptyList()) == null);
        verifica("sin niveles activos: DESEMBOLSO_SIN_NIVELES", ReglaDesembolso.errorDeAutorizacion(0, null, true, false, null).startsWith("DESEMBOLSO_SIN_NIVELES"));
        verifica("usuario fuera del nivel", ReglaDesembolso.errorDeAutorizacion(2, Long.valueOf(1L), false, false, "Credito").startsWith("DESEMBOLSO_USUARIO_NO_AUTORIZA_NIVEL"));
        verifica("usuario que ya autorizo otro nivel", ReglaDesembolso.errorDeAutorizacion(2, Long.valueOf(2L), true, true, "Gerencia").startsWith("DESEMBOLSO_USUARIO_YA_AUTORIZO"));
        verifica("usuario en el nivel y sin otra autorizacion puede", ReglaDesembolso.errorDeAutorizacion(2, Long.valueOf(1L), true, false, "Credito") == null);
        verifica("quien arma puede autorizar el nivel 1 (no cuenta como otro nivel)", ReglaDesembolso.errorDeAutorizacion(1, Long.valueOf(1L), true, false, "Credito") == null);
        verifica("ya paso todos los niveles", ReglaDesembolso.errorDeAutorizacion(1, null, true, false, null).startsWith("DESEMBOLSO_SIN_NIVEL_PENDIENTE"));
        verifica("atajo con un nivel y usuario del nivel", ReglaDesembolso.atajoGenerarYAutorizar(1, true));
        verifica("sin atajo con un nivel y usuario ajeno", !ReglaDesembolso.atajoGenerarYAutorizar(1, false));
        verifica("sin atajo con dos niveles", !ReglaDesembolso.atajoGenerarYAutorizar(2, true));
        verifica("sin atajo sin niveles", !ReglaDesembolso.atajoGenerarYAutorizar(0, true));

        // ---- estados
        verifica("se edita en preparacion", ReglaDesembolso.errorDeEdicion(1) == null);
        verifica("no se edita en autorizacion", ReglaDesembolso.errorDeEdicion(2).startsWith("DESEMBOLSO_NO_EDITABLE"));
        verifica("no se edita autorizado ni anulado", ReglaDesembolso.errorDeEdicion(3) != null && ReglaDesembolso.errorDeEdicion(4) != null);
        verifica("se devuelve solo en autorizacion y con motivo", ReglaDesembolso.errorDeDevolucion(2, "falta un papel") == null
            && ReglaDesembolso.errorDeDevolucion(1, "x").startsWith("DESEMBOLSO_ESTADO")
            && ReglaDesembolso.errorDeDevolucion(3, "x").startsWith("DESEMBOLSO_ESTADO")
            && ReglaDesembolso.errorDeDevolucion(2, "  ").startsWith("PARAMETRO_INVALIDO"));
        verifica("se anula en 1, 2 y 3 con motivo", ReglaDesembolso.errorDeAnulacion(1, "m") == null && ReglaDesembolso.errorDeAnulacion(2, "m") == null
            && ReglaDesembolso.errorDeAnulacion(3, "m") == null);
        verifica("no se anula dos veces ni sin motivo", ReglaDesembolso.errorDeAnulacion(4, "m").startsWith("DESEMBOLSO_ESTADO")
            && ReglaDesembolso.errorDeAnulacion(1, null).startsWith("PARAMETRO_INVALIDO"));
        verifica("se retira solo de un autorizado y con motivo", ReglaDesembolso.errorDeRetiro(3, "m") == null
            && ReglaDesembolso.errorDeRetiro(1, "m").startsWith("DESEMBOLSO_ESTADO") && ReglaDesembolso.errorDeRetiro(3, "").startsWith("PARAMETRO_INVALIDO"));

        // ---- la orden de Tesoreria al anular o retirar
        verifica("orden POR_APROBAR se puede anular", ReglaDesembolso.errorDeOrden(0, 5L) == null && ReglaDesembolso.ordenParaAnular(0));
        verifica("orden REGISTRADA se puede anular", ReglaDesembolso.errorDeOrden(1, 5L) == null && ReglaDesembolso.ordenParaAnular(1));
        verifica("orden EN_ARCHIVO bloquea", ReglaDesembolso.errorDeOrden(2, 5L).startsWith("DESEMBOLSO_ORDEN_EN_CURSO"));
        verifica("orden CONFIRMADA bloquea", ReglaDesembolso.errorDeOrden(3, 5L).startsWith("DESEMBOLSO_ORDEN_EN_CURSO"));
        verifica("orden ya rechazada o anulada: nada que anular y no bloquea", ReglaDesembolso.errorDeOrden(4, 5L) == null && ReglaDesembolso.errorDeOrden(5, 5L) == null
            && !ReglaDesembolso.ordenParaAnular(4) && !ReglaDesembolso.ordenParaAnular(5));
        verifica("sin orden no bloquea", ReglaDesembolso.errorDeOrden(null, null) == null && !ReglaDesembolso.ordenParaAnular(null));

        // ---- valores
        verifica("centavo redondea", ReglaDesembolso.centavo(10.005) >= 10.0 && ReglaDesembolso.centavo(10.126) == 10.13);
        verifica("mismo neto al centavo", ReglaDesembolso.mismoNeto(1000.00, 1000.004) && !ReglaDesembolso.mismoNeto(1000.00, 1000.02));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
