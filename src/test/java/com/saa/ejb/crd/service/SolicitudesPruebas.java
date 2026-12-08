package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.saa.ejb.crd.service.ReglaSolicitud.Cuota;
import com.saa.rubros.EstadoSolicitud;

/** saa.crd.solicitudesSeparadas: pruebas puras de ReglaSolicitud (sin framework; sale con 1 si algo falla). */
public class SolicitudesPruebas {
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

    private static List<Cuota> tabla(double total) {
        List<Cuota> t = new ArrayList<Cuota>();
        t.add(new Cuota(1, LocalDate.of(2026, 12, 31), 80.0, 20.0, 1.0, total));
        t.add(new Cuota(2, LocalDate.of(2027, 1, 31), 81.0, 19.0, 1.0, total));
        return t;
    }

    public static void main(String[] args) {
        // ---- propiedades apagadas por defecto
        System.clearProperty(ReglaSolicitud.PROPIEDAD);
        System.clearProperty(ReglaSolicitud.PROPIEDAD_SOLO_CAPITAL);
        verifica("solicitudesSeparadas apagada por defecto", !ReglaSolicitud.activa());
        verifica("reestructuraSoloCapital apagada por defecto", !ReglaSolicitud.soloCapitalActiva());
        System.setProperty(ReglaSolicitud.PROPIEDAD, "true");
        verifica("solicitudesSeparadas encendida", ReglaSolicitud.activa());
        System.clearProperty(ReglaSolicitud.PROPIEDAD);

        // ---- ciclo completo: ingresada -> en aprobacion -> aprobada; y los desvios
        verifica("1 -> 2 (enviar)", ReglaSolicitud.transicionValida(EstadoSolicitud.INGRESADA, EstadoSolicitud.EN_APROBACION));
        verifica("1 -> 6 (desistir)", ReglaSolicitud.transicionValida(EstadoSolicitud.INGRESADA, EstadoSolicitud.DESISTIDA));
        verifica("2 -> 4 (aprobar)", ReglaSolicitud.transicionValida(EstadoSolicitud.EN_APROBACION, EstadoSolicitud.APROBADA));
        verifica("2 -> 5 (rechazar)", ReglaSolicitud.transicionValida(EstadoSolicitud.EN_APROBACION, EstadoSolicitud.RECHAZADA));
        verifica("2 -> 3 (devolver)", ReglaSolicitud.transicionValida(EstadoSolicitud.EN_APROBACION, EstadoSolicitud.DEVUELTA));
        verifica("3 -> 2 (reenviar)", ReglaSolicitud.transicionValida(EstadoSolicitud.DEVUELTA, EstadoSolicitud.EN_APROBACION));
        verifica("3 -> 6 (desistir)", ReglaSolicitud.transicionValida(EstadoSolicitud.DEVUELTA, EstadoSolicitud.DESISTIDA));
        verifica("1 -> 4: no se aprueba sin enviar", !ReglaSolicitud.transicionValida(EstadoSolicitud.INGRESADA, EstadoSolicitud.APROBADA));
        verifica("1 -> 5: no se rechaza sin enviar", !ReglaSolicitud.transicionValida(EstadoSolicitud.INGRESADA, EstadoSolicitud.RECHAZADA));
        verifica("2 -> 6: en aprobacion no desiste (§3.5)", !ReglaSolicitud.transicionValida(EstadoSolicitud.EN_APROBACION, EstadoSolicitud.DESISTIDA));
        for (int fin : new int[] { EstadoSolicitud.APROBADA, EstadoSolicitud.RECHAZADA, EstadoSolicitud.DESISTIDA }) {
            for (int h = 1; h <= 6; h++) {
                verifica("el estado final " + fin + " no sale hacia " + h, !ReglaSolicitud.transicionValida(fin, h));
            }
        }
        verifica("el mensaje de transicion invalida nombra los estados",
            ReglaSolicitud.errorDeTransicion(5L, 2).contains("RECHAZADA (5)") && ReglaSolicitud.errorDeTransicion(5L, 2).contains("EN_APROBACION (2)"));
        verifica("transicion valida: sin error", ReglaSolicitud.errorDeTransicion(1L, 2) == null);
        verifica("solo 1 y 3 son editables", ReglaSolicitud.editable(1L) && ReglaSolicitud.editable(3L) && !ReglaSolicitud.editable(2L)
            && !ReglaSolicitud.editable(4L) && !ReglaSolicitud.editable(null));

        // ---- motivo obligatorio
        verifica("devolver sin motivo: error", ReglaSolicitud.errorDeMotivo(EstadoSolicitud.DEVUELTA, "  ") != null);
        verifica("rechazar sin motivo: error", ReglaSolicitud.errorDeMotivo(EstadoSolicitud.RECHAZADA, null) != null);
        verifica("desistir sin motivo: error", ReglaSolicitud.errorDeMotivo(EstadoSolicitud.DESISTIDA, "") != null);
        verifica("rechazar con motivo: pasa", ReglaSolicitud.errorDeMotivo(EstadoSolicitud.RECHAZADA, "no cumple") == null);
        verifica("enviar no pide motivo", ReglaSolicitud.errorDeMotivo(EstadoSolicitud.EN_APROBACION, null) == null);

        // ---- acta
        verifica("sin numero de acta: error", ReglaSolicitud.errorDeActa(null, HOY, HOY) != null);
        verifica("numero en blanco: error", ReglaSolicitud.errorDeActa("  ", HOY, HOY) != null);
        verifica("sin fecha de acta: error", ReglaSolicitud.errorDeActa("A-12", null, HOY) != null);
        verifica("fecha de acta futura: error", ReglaSolicitud.errorDeActa("A-12", HOY.plusDays(1), HOY) != null);
        verifica("acta completa: pasa", ReglaSolicitud.errorDeActa("A-12", HOY, HOY) == null);
        verifica("el codigo del error de acta es ACTA_OBLIGATORIA", ReglaSolicitud.errorDeActa(null, null, HOY).startsWith("ACTA_OBLIGATORIA"));

        // ---- idAsoprep: el mayor de PRST y de las solicitudes migradas
        verifica("idAsoprep: gana PRST", ReglaSolicitud.siguienteIdAsoprep(71000L, 70000L) == 71001L);
        verifica("idAsoprep con SLPRIDAS mayor: sigue del mayor (no repite el de la solicitud migrada)", ReglaSolicitud.siguienteIdAsoprep(71000L, 71242L) == 71243L);
        verifica("idAsoprep sin solicitudes migradas", ReglaSolicitud.siguienteIdAsoprep(71000L, null) == 71001L);
        verifica("idAsoprep sin nada: 1", ReglaSolicitud.siguienteIdAsoprep(null, null) == 1L);
        verifica("idAsoprep solo solicitudes", ReglaSolicitud.siguienteIdAsoprep(null, 5L) == 6L);

        // ---- tabla real contra simulada
        verifica("tablas iguales: sin diferencia", ReglaSolicitud.diferenciaDeTablas(tabla(101.0), tabla(101.0)) == null);
        verifica("tablas a un centavo: iguales", ReglaSolicitud.diferenciaDeTablas(tabla(101.0), tabla(101.004)) == null);
        verifica("tabla con otro total: difiere", ReglaSolicitud.diferenciaDeTablas(tabla(101.0), tabla(101.5)) != null);
        List<Cuota> corrida = tabla(101.0);
        corrida.set(0, new Cuota(1, LocalDate.of(2027, 1, 31), 80.0, 20.0, 1.0, 101.0));
        verifica("la fecha corrida difiere (la causa tipica)", ReglaSolicitud.diferenciaDeTablas(tabla(101.0), corrida).contains("vence"));
        List<Cuota> corta = tabla(101.0);
        corta.remove(1);
        verifica("otro numero de cuotas: difiere", ReglaSolicitud.diferenciaDeTablas(tabla(101.0), corta).contains("2 cuotas"));
        verifica("el error pide re-simular y trae el codigo",
            ReglaSolicitud.errorDeTablaDifiere("x").startsWith("TABLA_DIFIERE_DE_SIMULADA") && ReglaSolicitud.errorDeTablaDifiere("x").contains("simular"));
        verifica("sin diferencia: sin error", ReglaSolicitud.errorDeTablaDifiere(null) == null);
        verifica("dos tablas vacias son iguales", ReglaSolicitud.diferenciaDeTablas(null, new ArrayList<Cuota>()) == null);

        // ---- reestructuracion sin requisitos
        List<String> sinNada = ReglaSolicitud.faltantes(ReglaSolicitud.OPERACION_REESTRUCTURACION, true, false, null,
            new ArrayList<String>(), false, false, null, null);
        verifica("reestructuracion sin requisitos: faltan los dos", sinNada.size() == 2
            && sinNada.get(0).contains("SOLICITUD FIRMADA") && sinNada.get(1).contains("DOCUMENTO DE LA CAUSA"));
        verifica("el error de completitud trae el codigo", ReglaSolicitud.errorDeCompletitud(sinNada).startsWith("SOLICITUD_INCOMPLETA"));
        List<String> conUno = ReglaSolicitud.faltantes(3, true, false, null, Arrays.asList("Solicitud firmada"), false, false, null, null);
        verifica("con solo la solicitud firmada falta el documento de la causa (sin importar mayusculas)", conUno.size() == 1 && conUno.get(0).contains("CAUSA"));
        List<String> completos = ReglaSolicitud.faltantes(3, true, false, null,
            Arrays.asList("SOLICITUD FIRMADA", "Documento de la causa"), false, false, null, null);
        verifica("reestructuracion con los dos requisitos: completa", completos.isEmpty() && ReglaSolicitud.errorDeCompletitud(completos) == null);
        verifica("los requisitos se comparan sin tildes", ReglaSolicitud.normalizar("Garantía  vigente").equals("GARANTIA VIGENTE"));
        verifica("novacion y nuevo no piden los requisitos de la causa",
            ReglaSolicitud.faltantes(2, true, false, null, new ArrayList<String>(), false, false, null, null).isEmpty()
            && ReglaSolicitud.faltantes(1, true, false, null, new ArrayList<String>(), false, false, null, null).isEmpty());
        verifica("sin tabla simulada: falta", ReglaSolicitud.faltantes(1, false, false, null, null, false, false, null, null).get(0).contains("tabla simulada"));
        verifica("prendario sin valor asegurado: falta", ReglaSolicitud.faltantes(1, true, true, 0.0, null, false, false, null, null).size() == 1);

        // ---- informe legal (prendario o hipotecario, operacion 3)
        List<String> req = Arrays.asList(ReglaSolicitud.REQ_SOLICITUD_FIRMADA, ReglaSolicitud.REQ_DOCUMENTO_CAUSA);
        verifica("hipotecario sin informe legal: falta adjunto y las dos marcas",
            ReglaSolicitud.faltantes(3, true, false, null, req, true, false, null, null).size() == 3);
        verifica("informe subido pero sin marcas: faltan las dos marcas",
            ReglaSolicitud.faltantes(3, true, false, null, req, true, true, null, null).size() == 2);
        verifica("informe vigente pero no cubre el monto: falta una marca",
            ReglaSolicitud.faltantes(3, true, false, null, req, true, true, 1L, 0L).size() == 1);
        verifica("informe con las dos marcas: completa",
            ReglaSolicitud.faltantes(3, true, false, null, req, true, true, 1L, 1L).isEmpty());
        verifica("quirografario no pide informe legal",
            ReglaSolicitud.faltantes(3, true, false, null, req, false, false, null, null).isEmpty());

        // ---- monto de la reestructuracion
        verifica("reestructuracion con monto sobre el capital pendiente: error",
            ReglaSolicitud.errorDeMontoReestructuracion(3, 1050.0, 1000.0) != null);
        verifica("reestructuracion con monto igual al capital: pasa", ReglaSolicitud.errorDeMontoReestructuracion(3, 1000.0, 1000.0) == null);
        verifica("novacion no aplica la regla del capital", ReglaSolicitud.errorDeMontoReestructuracion(2, 1050.0, 1000.0) == null);

        // ---- opcion A: la reestructuracion no lleva interes ni mora (propiedad propia, apagada)
        verifica("reestructuracionSoloCapital se llama saa.crd.reestructuracionSoloCapital", ReglaSolicitud.PROPIEDAD_SOLO_CAPITAL.equals("saa.crd.reestructuracionSoloCapital"));
        verifica("propiedad apagada: el interes y la mora no impiden (RN7 de hoy)", ReglaSolicitud.errorDeInteresMora(false, 50.0, 10.0, 2.0) == null);
        verifica("propiedad encendida con interes: INTERES_MORA_PENDIENTE", ReglaSolicitud.errorDeInteresMora(true, 50.0, 0.0, 0.0).startsWith("INTERES_MORA_PENDIENTE"));
        verifica("propiedad encendida con mora: rechaza", ReglaSolicitud.errorDeInteresMora(true, 0.0, 0.5, 0.0) != null);
        verifica("propiedad encendida con seguros exigibles: rechaza", ReglaSolicitud.errorDeInteresMora(true, 0.0, 0.0, 1.0) != null);
        verifica("propiedad encendida solo con capital: pasa", ReglaSolicitud.errorDeInteresMora(true, 0.0, 0.0, 0.0) == null);
        verifica("un residuo menor a medio centavo no cuenta", ReglaSolicitud.errorDeInteresMora(true, 0.004, 0.0, 0.0) == null);

        // ---- capacidad de pago y excepcion
        List<String> noPasa = Arrays.asList("La cuota supera la capacidad de pago");
        verifica("capacidad insuficiente y sin excepcion: bloquea", ReglaSolicitud.errorDeCapacidad(noPasa, false, false).startsWith("CAPACIDAD_INSUFICIENTE"));
        verifica("capacidad insuficiente con excepcion del comite: avanza", ReglaSolicitud.errorDeCapacidad(noPasa, false, true) == null);
        verifica("sin remuneracion y sin excepcion: bloquea", ReglaSolicitud.errorDeCapacidad(new ArrayList<String>(), true, false) != null);
        verifica("capacidad suficiente: avanza sin excepcion", ReglaSolicitud.errorDeCapacidad(new ArrayList<String>(), false, false) == null);
        verifica("excepcion hecha por un nivel sin la marca de comite: rechazada",
            ReglaSolicitud.errorDeExcepcion(ReglaSolicitud.esNivelComite(0L), "motivo").startsWith("EXCEPCION_NO_PERMITIDA"));
        verifica("un nivel sin marca (nula) tampoco es comite", !ReglaSolicitud.esNivelComite(null));
        verifica("excepcion hecha por el nivel con NVAPCMTE = 1: pasa", ReglaSolicitud.errorDeExcepcion(ReglaSolicitud.esNivelComite(1L), "motivo") == null);
        verifica("el nombre ya no decide: un nivel llamado Comite sin marca no es comite", !ReglaSolicitud.esNivelComite(0L));
        verifica("excepcion del comite sin motivo: error", ReglaSolicitud.errorDeExcepcion(true, " ") != null);

        // ---- comportamiento de pago 12/24 meses (la fecha sale de los pagos, no de DTPRFCPG)
        LocalDate venc = LocalDate.of(2026, 9, 30);
        verifica("pagada el dia del vencimiento: a tiempo", ReglaComportamientoPago.A_TIEMPO.equals(ReglaComportamientoPago.clasifica(venc, true, venc, HOY, 5)));
        verifica("pagada dentro de la gracia (5 dias): a tiempo", ReglaComportamientoPago.A_TIEMPO.equals(ReglaComportamientoPago.clasifica(venc, true, venc.plusDays(5), HOY, 5)));
        verifica("pagada un dia despues de la gracia: atrasada", ReglaComportamientoPago.ATRASADA_PAGADA.equals(ReglaComportamientoPago.clasifica(venc, true, venc.plusDays(6), HOY, 5)));
        verifica("pagada antes del vencimiento: a tiempo", ReglaComportamientoPago.A_TIEMPO.equals(ReglaComportamientoPago.clasifica(venc, true, venc.minusDays(10), HOY, 0)));
        verifica("pagada sin ningun pago registrado: sin fecha, no se juzga", ReglaComportamientoPago.SIN_FECHA_DE_PAGO.equals(ReglaComportamientoPago.clasifica(venc, true, null, HOY, 5)));
        verifica("impaga y vencida: impaga", ReglaComportamientoPago.VENCIDA_IMPAGA.equals(ReglaComportamientoPago.clasifica(venc, false, null, HOY, 5)));
        verifica("impaga pero dentro de la gracia: todavia no cuenta", ReglaComportamientoPago.clasifica(HOY.minusDays(3), false, null, HOY, 5) == null);
        verifica("cuota que aun no vence: no cuenta", ReglaComportamientoPago.clasifica(HOY.plusDays(20), false, null, HOY, 5) == null);
        verifica("sin vencimiento: no cuenta", ReglaComportamientoPago.clasifica(null, true, venc, HOY, 5) == null);
        verifica("dias de atraso de una pagada tarde", ReglaComportamientoPago.diasDeAtraso(ReglaComportamientoPago.ATRASADA_PAGADA, venc, venc.plusDays(12), HOY) == 12L);
        verifica("dias de atraso de una impaga: hasta hoy", ReglaComportamientoPago.diasDeAtraso(ReglaComportamientoPago.VENCIDA_IMPAGA, venc, null, HOY) == 60L);
        verifica("a tiempo: 0 dias", ReglaComportamientoPago.diasDeAtraso(ReglaComportamientoPago.A_TIEMPO, venc, venc, HOY) == 0L);
        verifica("ventana de 12 meses: incluye hace 11 meses", ReglaComportamientoPago.enVentana(HOY.minusMonths(11), HOY, 12));
        verifica("ventana de 12 meses: no incluye hace 13", !ReglaComportamientoPago.enVentana(HOY.minusMonths(13), HOY, 12));
        verifica("ventana de 24 meses: incluye hace 13", ReglaComportamientoPago.enVentana(HOY.minusMonths(13), HOY, 24));
        verifica("ventana: el futuro no cuenta", !ReglaComportamientoPago.enVentana(HOY.plusDays(1), HOY, 12));
        verifica("porcentaje: 9 de 12 = 75", ReglaComportamientoPago.porcentajeATiempo(9, 2, 1) == 75.0);
        verifica("porcentaje sin cuotas juzgadas: nulo", ReglaComportamientoPago.porcentajeATiempo(0, 0, 0) == null);

        // ---- las hijas de la solicitud solo se escriben con la solicitud INGRESADA o DEVUELTA
        verifica("INGRESADA se puede editar", ReglaSolicitud.errorDeEdicion(1L) == null);
        verifica("DEVUELTA se puede editar", ReglaSolicitud.errorDeEdicion(3L) == null);
        verifica("EN_APROBACION, APROBADA, RECHAZADA y DESISTIDA: SOLICITUD_NO_EDITABLE",
            ReglaSolicitud.errorDeEdicion(2L).startsWith("SOLICITUD_NO_EDITABLE") && ReglaSolicitud.errorDeEdicion(4L) != null && ReglaSolicitud.errorDeEdicion(5L) != null && ReglaSolicitud.errorDeEdicion(6L) != null);
        verifica("sin estado no se edita", ReglaSolicitud.errorDeEdicion(null) != null);
        // ---- el filtro de nivel de la bandeja
        verifica("sin nivel pedido salen todas", ReglaSolicitud.cumpleNivel(null, 2L) && ReglaSolicitud.cumpleNivel(null, null));
        verifica("con nivel pedido solo las que lo tienen pendiente", ReglaSolicitud.cumpleNivel(2L, 2L) && !ReglaSolicitud.cumpleNivel(2L, 1L) && !ReglaSolicitud.cumpleNivel(2L, null));

        // ---- el boton de la excepcion de capacidad
        verifica("Comite, en aprobacion, evaluacion que no pasa, sin excepcion: se muestra", ReglaSolicitud.puedeExcepcion(true, 2L, false, false));
        verifica("tambien INGRESADA y DEVUELTA", ReglaSolicitud.puedeExcepcion(true, 1L, false, false) && ReglaSolicitud.puedeExcepcion(true, 3L, false, false));
        verifica("no es del Comite: no", !ReglaSolicitud.puedeExcepcion(false, 2L, false, false));
        verifica("la evaluacion pasa: no hace falta", !ReglaSolicitud.puedeExcepcion(true, 2L, true, false));
        verifica("nunca se evaluo: no se puede saber, no se muestra", !ReglaSolicitud.puedeExcepcion(true, 2L, null, false));
        verifica("ya hay una excepcion: no", !ReglaSolicitud.puedeExcepcion(true, 2L, false, true));
        verifica("aprobada, rechazada o desistida: no admite excepcion", !ReglaSolicitud.puedeExcepcion(true, 4L, false, false) && !ReglaSolicitud.puedeExcepcion(true, 5L, false, false)
            && !ReglaSolicitud.puedeExcepcion(true, 6L, false, false) && !ReglaSolicitud.puedeExcepcion(true, null, false, false));

        // ---- los datos del participe para el comite
        verifica("estado en texto", "ACTIVO".equals(ReglaSolicitud.nombreEstadoParticipe(1L)) && "JUBILADO APORTANTE".equals(ReglaSolicitud.nombreEstadoParticipe(6L))
            && "CESANTE FALLECIDO".equals(ReglaSolicitud.nombreEstadoParticipe(5L)) && "ACTIVO EN MORA".equals(ReglaSolicitud.nombreEstadoParticipe(8L)) && ReglaSolicitud.nombreEstadoParticipe(null) == null);
        verifica("condicion: activo, jubilado, cesante, fallecido", "ACTIVO".equals(ReglaSolicitud.condicionParticipe(1L)) && "ACTIVO".equals(ReglaSolicitud.condicionParticipe(8L))
            && "JUBILADO".equals(ReglaSolicitud.condicionParticipe(3L)) && "JUBILADO".equals(ReglaSolicitud.condicionParticipe(7L)) && "CESANTE".equals(ReglaSolicitud.condicionParticipe(2L))
            && "FALLECIDO".equals(ReglaSolicitud.condicionParticipe(5L)) && ReglaSolicitud.condicionParticipe(99L) == null);
        LocalDate hoyP = LocalDate.of(2026, 11, 29);
        verifica("anios cumplidos", ReglaSolicitud.aniosCumplidos(LocalDate.of(2000, 11, 30), hoyP) == 25 && ReglaSolicitud.aniosCumplidos(LocalDate.of(2000, 11, 29), hoyP) == 26
            && ReglaSolicitud.aniosCumplidos(null, hoyP) == null && ReglaSolicitud.aniosCumplidos(hoyP.plusDays(1), hoyP) == null);
        verifica("fecha de nacimiento: cuatro formatos y con hora", LocalDate.of(1980, 5, 17).equals(ReglaSolicitud.fechaNacimiento("1980-05-17")) && LocalDate.of(1980, 5, 17).equals(ReglaSolicitud.fechaNacimiento("17/05/1980"))
            && LocalDate.of(1980, 5, 17).equals(ReglaSolicitud.fechaNacimiento("1980/05/17")) && LocalDate.of(1980, 5, 17).equals(ReglaSolicitud.fechaNacimiento("17-05-1980"))
            && LocalDate.of(1980, 5, 17).equals(ReglaSolicitud.fechaNacimiento(" 1980-05-17 00:00:00")));
        verifica("fecha de nacimiento ilegible o vacia: null", ReglaSolicitud.fechaNacimiento(null) == null && ReglaSolicitud.fechaNacimiento("") == null && ReglaSolicitud.fechaNacimiento("sin dato") == null
            && ReglaSolicitud.fechaNacimiento("31/02/1980") == null);
        verifica("que movimientos cuentan como aporte", ReglaSolicitud.cuentaComoAporte(1L, 50.0) && ReglaSolicitud.cuentaComoAporte(8L, 10.0) && ReglaSolicitud.cuentaComoAporte(null, 10.0)
            && !ReglaSolicitud.cuentaComoAporte(2L, 10.0) && !ReglaSolicitud.cuentaComoAporte(3L, 10.0) && !ReglaSolicitud.cuentaComoAporte(4L, 10.0) && !ReglaSolicitud.cuentaComoAporte(5L, 10.0)
            && !ReglaSolicitud.cuentaComoAporte(1L, -5.0) && !ReglaSolicitud.cuentaComoAporte(1L, null));
        verifica("mes del aporte: el devengo si lo hay", "2026-09".equals(ReglaSolicitud.mesDeAporte(LocalDate.of(2026, 9, 1), java.time.LocalDateTime.of(2026, 10, 3, 0, 0)))
            && "2026-10".equals(ReglaSolicitud.mesDeAporte(null, java.time.LocalDateTime.of(2026, 10, 3, 0, 0))) && ReglaSolicitud.mesDeAporte(null, null) == null);
        verifica("ventana de 12 meses: de diciembre 2025 a noviembre 2026", ReglaSolicitud.enUltimosMeses("2026-11", hoyP, 12) && ReglaSolicitud.enUltimosMeses("2025-12", hoyP, 12)
            && !ReglaSolicitud.enUltimosMeses("2025-11", hoyP, 12) && !ReglaSolicitud.enUltimosMeses("2026-12", hoyP, 12) && !ReglaSolicitud.enUltimosMeses(null, hoyP, 12));
        verifica("el limite de capacidad es el 50 % de la remuneracion (ParametroOtorgamiento)", com.saa.rubros.ParametroOtorgamiento.PORCENTAJE_CAPACIDAD_PAGO == 0.50);

        java.time.LocalDateTime ini = java.time.LocalDateTime.of(2026, 12, 1, 0, 0);
        java.time.LocalDateTime fin = java.time.LocalDateTime.of(2029, 11, 30, 0, 0);
        verifica("fechaFin del prestamo: la de la solicitud manda", fin.equals(ReglaSolicitud.fechaFinParaPersistir(fin, ini, 12L)));
        verifica("fechaFin del prestamo: sin la de la solicitud, inicio + plazo", java.time.LocalDateTime.of(2029, 12, 1, 0, 0).equals(ReglaSolicitud.fechaFinParaPersistir(null, ini, 36L)));
        verifica("fechaFin del prestamo: sin nada no inventa", ReglaSolicitud.fechaFinParaPersistir(null, null, 36L) == null);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
