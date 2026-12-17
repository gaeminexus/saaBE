package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.saa.ejb.crd.service.ReglaOtorgamiento.Documento;
import com.saa.ejb.crd.service.dto.ResultadoRegla;
import com.saa.rubros.ReglaOtorgamientoCodigos;

/** Pruebas de las reglas de otorgamiento (ReglaOtorgamiento, pura): memo de crédito del 2026-11-30. Sin framework: sale con 1 si algo falla. */
public class ReglasOtorgamientoPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static boolean estado(ResultadoRegla r, String esperado) {
        return r != null && esperado.equals(r.estado);
    }

    public static void main(String[] args) {
        LocalDate hoy = LocalDate.of(2026, 12, 10);

        // ---- propiedad apagada por defecto
        verifica("la propiedad esta apagada por defecto", !ReglaOtorgamiento.activa());

        // ---- aplicabilidad
        verifica("edad aplica a las tres operaciones", ReglaOtorgamiento.aplica("EDAD_MAXIMA", 3, "ACTIVO") && ReglaOtorgamiento.aplica("EDAD_MAXIMA", 1, "JUBILADO"));
        verifica("aportaciones: solo activo", ReglaOtorgamiento.aplica("MINIMO_APORTACIONES", 1, "ACTIVO") && !ReglaOtorgamiento.aplica("MINIMO_APORTACIONES", 1, "JUBILADO"));
        verifica("meses de trabajo: solo activo", !ReglaOtorgamiento.aplica("MINIMO_MESES_TRABAJO", 2, "JUBILADO") && ReglaOtorgamiento.aplica("MINIMO_MESES_TRABAJO", 2, "ACTIVO"));
        verifica("endeudamiento: solo activo", !ReglaOtorgamiento.aplica("PORCENTAJE_ENDEUDAMIENTO", 1, "JUBILADO"));
        verifica("cuota del jubilado: solo jubilado", ReglaOtorgamiento.aplica("MONTO_CUOTA_JUBILADO", 1, "JUBILADO") && !ReglaOtorgamiento.aplica("MONTO_CUOTA_JUBILADO", 1, "ACTIVO"));
        verifica("cuotas vencidas: activo y jubilado, no la reestructuracion", ReglaOtorgamiento.aplica("CUOTAS_VENCIDAS", 1, "JUBILADO") && !ReglaOtorgamiento.aplica("CUOTAS_VENCIDAS", 3, "ACTIVO"));
        verifica("cuotas pagadas: solo novacion", ReglaOtorgamiento.aplica("CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION", 2, "ACTIVO") && !ReglaOtorgamiento.aplica("CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION", 1, "ACTIVO"));
        verifica("plazo maximo: todas las operaciones", ReglaOtorgamiento.aplica("PLAZO_MAXIMO", 3, "JUBILADO"));
        verifica("una regla sin definicion no se evalua", !ReglaOtorgamiento.evaluable("MONTO_CREDITO_JUBILADO") && !ReglaOtorgamiento.evaluable("CXC_PENDIENTE") && !ReglaOtorgamiento.evaluable(null));
        verifica("un cesante no aplica a las del activo y jubilado", !ReglaOtorgamiento.aplica("EDAD_MAXIMA", 1, "CESANTE"));
        verifica("el motivo de no aplica empieza con no aplica", ReglaOtorgamiento.motivoNoAplica("MINIMO_APORTACIONES", 1, "JUBILADO").startsWith("no aplica"));
        verifica("el codigo de cuotas pagadas por tipo", "CUOTAS_PAGADAS_HIPOTECARIO_NOVACION".equals(ReglaOtorgamiento.codigoCuotasPagadas("hipotecario "))
            && "CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION".equals(ReglaOtorgamiento.codigoCuotasPagadas("QUIROGRAFARIO")) && ReglaOtorgamiento.codigoCuotasPagadas("EMERGENTE") == null);

        // ---- regla 3: imposiciones consecutivas hasta el ultimo mes cerrado
        verifica("consecutivas: 6 meses seguidos", ReglaOtorgamiento.mesesConsecutivos(Arrays.asList("2026-11", "2026-10", "2026-09", "2026-08", "2026-07", "2026-06"), hoy) == 6);
        verifica("consecutivas: el mes en curso no cuenta", ReglaOtorgamiento.mesesConsecutivos(Arrays.asList("2026-12", "2026-11"), hoy) == 1);
        verifica("consecutivas: un hueco corta la racha", ReglaOtorgamiento.mesesConsecutivos(Arrays.asList("2026-11", "2026-10", "2026-08", "2026-07", "2026-06"), hoy) == 2);
        verifica("consecutivas: sin el ultimo mes cerrado es cero", ReglaOtorgamiento.mesesConsecutivos(Arrays.asList("2026-10", "2026-09"), hoy) == 0);
        verifica("consecutivas: cruza el cambio de anio", ReglaOtorgamiento.mesesConsecutivos(Arrays.asList("2026-01", "2025-12", "2025-11"), LocalDate.of(2026, 2, 3)) == 3);
        verifica("aportaciones: 4 de 6 no cumple y el texto lo dice", estado(ReglaOtorgamiento.minimoAportaciones("Minimo", 6L, 4), "NO_CUMPLE")
            && ReglaOtorgamiento.minimoAportaciones("Minimo", 6L, 4).motivo.contains("4") && ReglaOtorgamiento.minimoAportaciones("Minimo", 6L, 4).motivo.contains("se exigen 6"));
        verifica("aportaciones: 6 de 6 cumple", estado(ReglaOtorgamiento.minimoAportaciones("Minimo", 6L, 6), "CUMPLE"));
        verifica("aportaciones: sin valor en la tabla no se evalua", estado(ReglaOtorgamiento.minimoAportaciones("Minimo", null, 6), "NO_EVALUADA"));

        // ---- regla 6: meses de trabajo
        verifica("meses de trabajo: 12 exactos cumple", estado(ReglaOtorgamiento.minimoMesesTrabajo("T", 12L, LocalDate.of(2025, 12, 10), hoy), "CUMPLE"));
        verifica("meses de trabajo: 11 no cumple", estado(ReglaOtorgamiento.minimoMesesTrabajo("T", 12L, LocalDate.of(2025, 12, 11), hoy), "NO_CUMPLE"));
        verifica("meses de trabajo: sin fecha no se evalua y avisa, no bloquea", estado(ReglaOtorgamiento.minimoMesesTrabajo("T", 12L, null, hoy), "NO_EVALUADA")
            && ReglaOtorgamiento.aviso(ReglaOtorgamiento.minimoMesesTrabajo("T", 12L, null, hoy)) != null && ReglaOtorgamiento.mensaje(ReglaOtorgamiento.minimoMesesTrabajo("T", 12L, null, hoy)) == null);

        // ---- reglas 10 a 12: cuotas pagadas del original
        verifica("racha de pagadas: 1,2,3 y 5,6 -> 3", ReglaOtorgamiento.cuotasPagadasSeguidas(Arrays.asList(1.0, 2.0, 3.0, 5.0, 6.0)) == 3);
        verifica("racha de pagadas: salteadas no suman", ReglaOtorgamiento.cuotasPagadasSeguidas(Arrays.asList(1.0, 3.0, 5.0)) == 1);
        verifica("racha de pagadas: vacia o con la cuota cero", ReglaOtorgamiento.cuotasPagadasSeguidas(new ArrayList<Double>()) == 0 && ReglaOtorgamiento.cuotasPagadasSeguidas(Arrays.asList(0.0)) == 0);
        verifica("una cuota parcial (6) no es pagada", !ReglaOtorgamiento.cuotaPagada(2.0, 6L, true) && ReglaOtorgamiento.cuotaPagada(2.0, 4L, true));
        verifica("una cuota pagada sin fecha de pago no cuenta; la cuota 0 tampoco", !ReglaOtorgamiento.cuotaPagada(2.0, 4L, false) && !ReglaOtorgamiento.cuotaPagada(0.0, 4L, true));
        verifica("quirografario: 5 seguidas de 6 no cumple y dice seguidas", estado(ReglaOtorgamiento.cuotasPagadas("CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION", "Q", 6L, 5, true), "NO_CUMPLE")
            && ReglaOtorgamiento.cuotasPagadas("CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION", "Q", 6L, 5, true).motivo.contains("seguidas"));
        verifica("hipotecario: 12 de 12 cumple", estado(ReglaOtorgamiento.cuotasPagadas("CUOTAS_PAGADAS_HIPOTECARIO_NOVACION", "H", 12L, 12, false), "CUMPLE"));

        // ---- regla 19: edad + plazo/12 al vencimiento
        verifica("edad al vencimiento: 60 + 60/12 = 65", Math.abs(ReglaOtorgamiento.edadAlVencimiento(60, 60) - 65.0) < 1e-9);
        verifica("edad 70 con 60 cuotas (75) cumple", estado(ReglaOtorgamiento.edadMaxima("E", 75L, 70, 60L), "CUMPLE"));
        verifica("edad 71 con 60 cuotas (76) no cumple", estado(ReglaOtorgamiento.edadMaxima("E", 75L, 71, 60L), "NO_CUMPLE"));
        verifica("edad: el mensaje trae edad, anios y maximo", ReglaOtorgamiento.edadMaxima("E", 75L, 71, 60L).motivo.contains("71") && ReglaOtorgamiento.edadMaxima("E", 75L, 71, 60L).motivo.contains("75"));
        verifica("edad: sin fecha de nacimiento o sin plazo no se evalua", estado(ReglaOtorgamiento.edadMaxima("E", 75L, null, 60L), "NO_EVALUADA") && estado(ReglaOtorgamiento.edadMaxima("E", 75L, 40, null), "NO_EVALUADA"));
        verifica("edad: el valor oficial 81 de antes ya no es el de la semilla (la regla usa el valor de la tabla)", estado(ReglaOtorgamiento.edadMaxima("E", 81L, 76, 60L), "CUMPLE"));

        // ---- regla 21: cero cuotas vencidas, sin dias de gracia
        verifica("cuota vencida: ayer vencio", ReglaOtorgamiento.cuotaVencida(hoy.minusDays(1), hoy));
        verifica("cuota vencida: hoy no (sin gracia, pero tampoco es futura)", !ReglaOtorgamiento.cuotaVencida(hoy, hoy));
        verifica("cuota vencida: sin fecha no", !ReglaOtorgamiento.cuotaVencida(null, hoy));
        verifica("cuotas vencidas: una sola ya no cumple", estado(ReglaOtorgamiento.cuotasVencidas("V", 1), "NO_CUMPLE") && estado(ReglaOtorgamiento.cuotasVencidas("V", 0), "CUMPLE"));

        // ---- plazo maximo
        verifica("plazo 84 cumple, 85 no", estado(ReglaOtorgamiento.plazoMaximo("P", 84L, 84L), "CUMPLE") && estado(ReglaOtorgamiento.plazoMaximo("P", 84L, 85L), "NO_CUMPLE"));
        verifica("plazo sin dato no se evalua", estado(ReglaOtorgamiento.plazoMaximo("P", 84L, null), "NO_EVALUADA"));

        // ---- solicitud pendiente
        verifica("solicitud pendiente: una en tramite no cumple, ninguna cumple", estado(ReglaOtorgamiento.solicitudPendiente("S", 1), "NO_CUMPLE") && estado(ReglaOtorgamiento.solicitudPendiente("S", 0), "CUMPLE"));

        // ---- capacidad
        verifica("porcentaje: apagada o sin fila usa 0,50", ReglaOtorgamiento.porcentajeCapacidad(false, 80L) == 0.50 && ReglaOtorgamiento.porcentajeCapacidad(true, null) == 0.50);
        verifica("porcentaje: con la regla activa manda la tabla (50 -> 0,5; 80 -> 0,8)", ReglaOtorgamiento.porcentajeCapacidad(true, 80L) == 0.80 && ReglaOtorgamiento.porcentajeCapacidad(true, 50L) == 0.50);
        verifica("el texto del porcentaje: 50 y 62,5", "50".equals(ReglaOtorgamiento.textoPorcentaje(0.5)) && "62,5".equals(ReglaOtorgamiento.textoPorcentaje(0.625)));
        verifica("capacidad sobre el neto: 50 % de 1.000 = 500", Math.abs(ReglaOtorgamiento.capacidadSobreNeto(0.5, 1000.0, 0.0) - 500.0) < 1e-9);
        verifica("novacion: resta la anterior y suma la nueva (neto 1.000 + anterior 200, 50 % = 600)", Math.abs(ReglaOtorgamiento.capacidadSobreNeto(0.5, 1000.0, 200.0) - 600.0) < 1e-9);
        // ---- capacidad con egresos de la ficha (script 492): vacio/0 = exactamente como antes
        boolean igualQueAntes = true;
        double[] bases = { 0.0, 150.5, 1000.0, 1234.56, 2850.0, 9999.99 };
        double[] fracs = { 0.5, 0.625, 0.4 };
        Double[] vacios = { null, Double.valueOf(0.0), Double.valueOf(-30.0) };
        for (double b : bases) {
            for (double f : fracs) {
                for (Double e : vacios) {
                    igualQueAntes = igualQueAntes && ReglaOtorgamiento.capacidadConEgresos(f, b, e) == f * b
                        && ReglaOtorgamiento.capacidadSobreNeto(f, b, 200.0, e) == f * (b + 200.0)
                        && ReglaOtorgamiento.capacidadSobreNeto(f, b, 200.0) == f * (b + 200.0);
                }
            }
        }
        verifica("egresos vacios, 0 o negativos: la capacidad es identica a la de antes (remuneracion, neto y pension)", igualQueAntes);
        verifica("remuneracion 1.000, egresos 300, 50 %: 350", Math.abs(ReglaOtorgamiento.capacidadConEgresos(0.5, 1000.0, 300.0) - 350.0) < 1e-9);
        verifica("egresos mayores que la base: capacidad 0, nunca negativa", ReglaOtorgamiento.capacidadConEgresos(0.5, 1000.0, 1500.0) == 0.0);
        verifica("neto 1.000 + anterior 200, egresos 300, 50 %: 450", Math.abs(ReglaOtorgamiento.capacidadSobreNeto(0.5, 1000.0, 200.0, 300.0) - 450.0) < 1e-9);
        verifica("pension 800, egresos 100, 40 %: 280", Math.abs(ReglaOtorgamiento.capacidadConEgresos(0.4, 800.0, 100.0) - 280.0) < 1e-9);
        verifica("con egresos la cuota que cabia deja de caber", ReglaOtorgamiento.cuotaCabe(450.0, 0.0, ReglaOtorgamiento.capacidadConEgresos(0.5, 1000.0, 0.0))
            && !ReglaOtorgamiento.cuotaCabe(450.0, 0.0, ReglaOtorgamiento.capacidadConEgresos(0.5, 1000.0, 300.0)));
        verifica("egresosAplicables: null, 0 y negativo = 0; positivo = el valor", ReglaOtorgamiento.egresosAplicables(null) == 0.0 && ReglaOtorgamiento.egresosAplicables(-5.0) == 0.0
            && ReglaOtorgamiento.egresosAplicables(250.0) == 250.0);
        verifica("el mensaje no cambia sin egresos y los nombra con egresos", "".equals(ReglaOtorgamiento.textoEgresos(null, "0,00")) && "".equals(ReglaOtorgamiento.textoEgresos(0.0, "0,00"))
            && ReglaOtorgamiento.textoEgresos(300.0, "300,00").contains("300,00"));
        verifica("la cuota que cabe justo, con tolerancia", ReglaOtorgamiento.cuotaCabe(500.0, 0.0, 500.0) && ReglaOtorgamiento.cuotaCabe(500.005, 0.0, 500.0) && !ReglaOtorgamiento.cuotaCabe(500.5, 0.0, 500.0));
        verifica("tope de la excepcion: 70 % de 1.000 = 700", !ReglaOtorgamiento.excedeTopeExcepcion(700.0, 1000.0, 70L) && ReglaOtorgamiento.excedeTopeExcepcion(701.0, 1000.0, 70L));
        verifica("tope sin fila, sin valor o sin base no se aplica", !ReglaOtorgamiento.excedeTopeExcepcion(900.0, 1000.0, null) && !ReglaOtorgamiento.excedeTopeExcepcion(900.0, null, 70L) && !ReglaOtorgamiento.excedeTopeExcepcion(null, 1000.0, 70L));
        ResultadoRegla tope = ReglaOtorgamiento.excedeTope("Tope", 70L, 800.0, 1000.0);
        verifica("el resultado del tope no se salva con el Comite", estado(tope, "NO_CUMPLE") && tope.motivo.contains("Comité") && tope.valorParticipe == 80.0);
        verifica("el mensaje de la capacidad del neto trae los datos", ReglaOtorgamiento.mensajeCapacidadNeto("600,00", "500,00", "1.000,00", null, 0.5).contains("50 % del ingreso neto")
            && ReglaOtorgamiento.mensajeCapacidadNeto("600,00", "600,00", "1.000,00", "200,00", 0.5).contains("cuota anterior"));
        verifica("capacidad: sin medir no evalua", estado(ReglaOtorgamiento.capacidad("PORCENTAJE_ENDEUDAMIENTO", "C", 50L, null, null, "falta la cuota", null), "NO_EVALUADA"));
        verifica("capacidad: cumple y no cumple", estado(ReglaOtorgamiento.capacidad("PORCENTAJE_ENDEUDAMIENTO", "C", 50L, true, 40.0, null, null), "CUMPLE")
            && estado(ReglaOtorgamiento.capacidad("PORCENTAJE_ENDEUDAMIENTO", "C", 50L, false, 60.0, null, "no alcanza"), "NO_CUMPLE"));

        // ---- mensajes y avisos
        ResultadoRegla incumple = ReglaOtorgamiento.minimoAportaciones("Mínimo de aportaciones", 6L, 4);
        verifica("el mensaje que bloquea lleva el nombre de la regla", ReglaOtorgamiento.mensaje(incumple).startsWith("Regla «Mínimo de aportaciones»: tiene 4"));
        verifica("una regla que cumple no genera mensaje ni aviso", ReglaOtorgamiento.mensaje(ReglaOtorgamiento.minimoAportaciones("M", 6L, 6)) == null && ReglaOtorgamiento.aviso(ReglaOtorgamiento.minimoAportaciones("M", 6L, 6)) == null);
        verifica("una fila sin definicion no genera mensaje ni aviso", ReglaOtorgamiento.mensaje(ReglaOtorgamiento.sinDefinicion("X", "x", 1L)) == null && ReglaOtorgamiento.aviso(ReglaOtorgamiento.sinDefinicion("X", "x", 1L)) == null);
        verifica("una regla que no aplica no genera aviso", ReglaOtorgamiento.aviso(ReglaOtorgamiento.noAplica("MINIMO_APORTACIONES", "M", 6L, "no aplica al partícipe jubilado")) == null);

        // ---- comite: cualquier nivel comite de cualquier regla activa
        verifica("usuario en algun nivel comite", ReglaOtorgamiento.usuarioEnAlgunNivelComite(7L, Arrays.asList(3L, 7L)));
        verifica("usuario que no esta en ningun nivel comite", !ReglaOtorgamiento.usuarioEnAlgunNivelComite(8L, Arrays.asList(3L, 7L)) && !ReglaOtorgamiento.usuarioEnAlgunNivelComite(null, Arrays.asList(3L)) && !ReglaOtorgamiento.usuarioEnAlgunNivelComite(3L, null));

        // ---- documentos obligatorios
        Documento firmada = new Documento(1L, "SOLICITUD_FIRMADA", "SOLICITUD FIRMADA", false, false, true, "T");
        Documento causa = new Documento(2L, "DOCUMENTO_CAUSA", "DOCUMENTO DE LA CAUSA", false, false, true, "T");
        Documento carne = new Documento(3L, "CARNE_JUBILACION", "CARNE DE JUBILACION", true, true, false, "J");
        Documento rol = new Documento(4L, "ROL_PAGOS", "ROL DE PAGOS", true, true, false, "A");
        Documento cedula = new Documento(5L, null, "CEDULA", true, false, false, null);
        List<Documento> todos = Arrays.asList(firmada, causa, carne, rol, cedula);
        Set<Long> ninguno = new HashSet<Long>();
        Set<String> sinReq = new HashSet<String>();
        verifica("nuevo activo: rol y cedula, no el carne", ReglaOtorgamiento.documentosFaltantes(1, "ACTIVO", todos, ninguno, sinReq).size() == 2);
        verifica("nuevo jubilado: carne y cedula, no el rol", ReglaOtorgamiento.documentosFaltantes(1, "JUBILADO", todos, ninguno, sinReq).toString().contains("CARNE")
            && !ReglaOtorgamiento.documentosFaltantes(1, "JUBILADO", todos, ninguno, sinReq).toString().contains("ROL"));
        verifica("sin aplicacion vale para todos (cedula)", ReglaOtorgamiento.documentosFaltantes(1, "JUBILADO", todos, ninguno, sinReq).toString().contains("CEDULA"));
        verifica("novacion: no pide la cedula (no obligatoria)", !ReglaOtorgamiento.documentosFaltantes(2, "ACTIVO", todos, ninguno, sinReq).toString().contains("CEDULA"));
        verifica("reestructuracion: pide los dos documentos", ReglaOtorgamiento.documentosFaltantes(3, "ACTIVO", todos, ninguno, sinReq).size() == 2);
        verifica("con el adjunto presente ya no falta", ReglaOtorgamiento.documentosFaltantes(3, "ACTIVO", todos, new HashSet<Long>(Arrays.asList(1L, 2L)), sinReq).isEmpty());
        verifica("el requisito validado del mismo codigo tambien los cubre (transicion Q16)", ReglaOtorgamiento.documentosFaltantes(3, "ACTIVO", todos, ninguno,
            new HashSet<String>(Arrays.asList("SOLICITUD_FIRMADA", "DOCUMENTO_CAUSA"))).isEmpty());
        verifica("el requisito no cubre un documento que no es de la transicion", !ReglaOtorgamiento.documentosFaltantes(1, "ACTIVO", todos, ninguno, new HashSet<String>(Arrays.asList("ROL_PAGOS"))).isEmpty());
        verifica("los requisitos por nombre salen de la lista", ReglaOtorgamiento.sinRequisitosPorNombre(Arrays.asList("la tabla simulada", "el requisito «SOLICITUD FIRMADA»", "el requisito «DOCUMENTO DE LA CAUSA»", "el adjunto «INFORME LEGAL DE GARANTIA»"))
            .equals(Arrays.asList("la tabla simulada", "el adjunto «INFORME LEGAL DE GARANTIA»")));

        // ---- con la propiedad apagada, nada cambia en faltantes()
        List<String> faltanApagada = ReglaSolicitud.faltantes(ReglaSolicitud.OPERACION_REESTRUCTURACION, true, false, null, new ArrayList<String>(), false, false, null, null);
        verifica("apagada: faltantes sigue exigiendo los dos requisitos por nombre", faltanApagada.size() == 2 && faltanApagada.get(0).contains("SOLICITUD FIRMADA") && faltanApagada.get(1).contains("DOCUMENTO DE LA CAUSA"));

        // ---- el tope de la excepcion en ReglaSolicitud
        List<String> msg = Arrays.asList("no alcanza");
        verifica("con excepcion registrada la capacidad pasa", ReglaSolicitud.errorDeCapacidad(msg, false, true, false) == null);
        verifica("con excepcion pero sobre el tope, igual bloquea", ReglaSolicitud.errorDeCapacidad(msg, false, true, true) != null);
        verifica("sin excepcion bloquea como siempre", ReglaSolicitud.errorDeCapacidad(msg, false, false, false) != null);
        verifica("la excepcion no se puede registrar sobre el tope", ReglaSolicitud.errorDeExcepcionTope(true) != null && ReglaSolicitud.errorDeExcepcionTope(false) == null);
        verifica("puedeExcepcion: sobre el tope no se muestra el boton", !ReglaSolicitud.puedeExcepcion(true, 2L, false, false, true) && ReglaSolicitud.puedeExcepcion(true, 2L, false, false, false));

        // ---- TPDJ: las columnas NOT NULL del 438 nunca viajan en null (ORA-01400)
        com.saa.model.crd.TipoAdjunto nuevoTipo = new com.saa.model.crd.TipoAdjunto();
        verifica("un TipoAdjunto nuevo ya trae 0/0/0 y T", nuevoTipo.getObligatorioNuevo() == 0L && nuevoTipo.getObligatorioNovacion() == 0L && nuevoTipo.getObligatorioReestructuracion() == 0L && "T".equals(nuevoTipo.getAplicacion()));
        nuevoTipo.setObligatorioNuevo(null);
        nuevoTipo.setObligatorioNovacion(null);
        nuevoTipo.setObligatorioReestructuracion(null);
        nuevoTipo.setAplicacion(null);
        nuevoTipo.normalizar();
        verifica("un JSON con null explicito se normaliza a 0/0/0 y T", nuevoTipo.getObligatorioNuevo() == 0L && nuevoTipo.getObligatorioNovacion() == 0L && nuevoTipo.getObligatorioReestructuracion() == 0L && "T".equals(nuevoTipo.getAplicacion()));
        nuevoTipo.setAplicacion("  ");
        nuevoTipo.normalizar();
        verifica("la aplicacion en blanco es T", "T".equals(nuevoTipo.getAplicacion()));
        nuevoTipo.setObligatorioNuevo(1L);
        nuevoTipo.setAplicacion("J");
        nuevoTipo.normalizar();
        verifica("los valores puestos no se pisan", nuevoTipo.getObligatorioNuevo() == 1L && "J".equals(nuevoTipo.getAplicacion()));
        com.saa.model.crd.TipoRequisitoPrestamo requisito = new com.saa.model.crd.TipoRequisitoPrestamo();
        verifica("TPRQCDAL es opcional: un requisito sin codigo alterno es valido", requisito.getCodigoAlterno() == null);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
