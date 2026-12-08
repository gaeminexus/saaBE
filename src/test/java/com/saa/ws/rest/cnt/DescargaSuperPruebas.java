package com.saa.ws.rest.cnt;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.saa.ejb.cnt.estructura.ResultadoEstructura;
import com.saa.ejb.cnt.estructura.SolicitudEstructura;
import com.saa.ejb.cnt.service.EstadoPeriodoConsulta;
import com.saa.model.cnt.ParametrosBalance;

import jakarta.ws.rs.core.Response;

/**
 * Los archivos de la Superintendencia solo se descargan con el periodo contable CERRADO: POST /esrp/archivo y POST
 * /dtmt/generarArchivo dan 409 con el mes abierto y el archivo normal (sin _PRELIMINAR) con el mes cerrado; la vista JSON
 * (/esrp/generar) y el resto no se bloquean. Servicios en memoria, sin JUnit ni base. Sale con 1 si algo falla.
 */
public class DescargaSuperPruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    // estado del periodo que devuelve el doble: "cerrado", "abierto" o "inexistente"
    private static String periodo = "abierto";
    private static int consultas;
    private static Boolean preliminarVisto;
    private static int calculos;

    private static Object doble(Class<?> tipo, InvocationHandler h) {
        return Proxy.newProxyInstance(DescargaSuperPruebas.class.getClassLoader(), new Class<?>[] { tipo }, h);
    }

    private static void inyecta(Object destino, String campo, Class<?> tipo, InvocationHandler h) throws Exception {
        Field f = destino.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, doble(tipo, h));
    }

    private static InvocationHandler servicios() {
        return (p, m, a) -> {
            switch (m.getName()) {
                case "estadoPeriodo":
                    consultas++;
                    return new EstadoPeriodoConsulta.EstadoPeriodo(!"inexistente".equals(periodo), "cerrado".equals(periodo), 1, "x");
                case "calculaRenglones":
                    calculos++;
                    preliminarVisto = ((ParametrosBalance) a[0]).getPreliminar();
                    ResultadoEstructura r = new ResultadoEstructura();
                    r.setNombreArchivo("B17M3968_prueba.txt");
                    r.setContenidoArchivo("linea\r\n");
                    return r;
                default:
                    if (m.getReturnType() == boolean.class) return false;
                    return null;
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static String error(Response r) {
        return r.getEntity() instanceof Map ? String.valueOf(((Map<String, Object>) r.getEntity()).get("error")) : null;
    }

    private static void llama(String endpoint, java.util.function.Function<Boolean, Response> descarga) {
        periodo = "abierto";
        consultas = 0;
        calculos = 0;
        Response r = descarga.apply(null);
        verifica(endpoint + ": mes abierto -> 409", r.getStatus() == 409);
        verifica(endpoint + ": mensaje del periodo 2026-10", error(r) != null && error(r).startsWith("El período contable 2026-10 no está cerrado: los archivos de la Superintendencia solo se descargan con el mes cerrado")
            && error(r).contains("POST /prdo/cerrar"));
        verifica(endpoint + ": mes abierto no genera nada", calculos == 0);
        r = descarga.apply(true);
        verifica(endpoint + ": preliminar=true tampoco abre la descarga", r.getStatus() == 409 && calculos == 0);

        periodo = "inexistente";
        r = descarga.apply(null);
        verifica(endpoint + ": periodo inexistente -> 409", r.getStatus() == 409);

        periodo = "cerrado";
        r = descarga.apply(null);
        verifica(endpoint + ": mes cerrado -> archivo", r.getStatus() == 200 && r.getEntity() instanceof byte[] && calculos == 1);
        verifica(endpoint + ": el archivo sale sin preliminar", Boolean.FALSE.equals(preliminarVisto));
        r = descarga.apply(true);
        verifica(endpoint + ": mes cerrado con preliminar=true sale normal (no preliminar)", r.getStatus() == 200 && Boolean.FALSE.equals(preliminarVisto));
    }

    public static void main(String[] args) throws Exception {
        LocalDate corte = LocalDate.of(2026, 10, 31);

        EstructuraReporteRest esrp = new EstructuraReporteRest();
        inyecta(esrp, "tempReportesService", com.saa.ejb.cnt.service.TempReportesService.class, servicios());
        inyecta(esrp, "estadoPeriodoConsulta", EstadoPeriodoConsulta.class, servicios());
        llama("POST /esrp/archivo", pre -> {
            SolicitudEstructura s = new SolicitudEstructura();
            s.setEmpresa(1L);
            s.setCodigoEstructura("B17");
            s.setFechaCorte(corte);
            s.setPreliminar(pre);
            return esrp.archivo(s);
        });

        TempReportesRest dtmt = new TempReportesRest();
        inyecta(dtmt, "tempReportesService", com.saa.ejb.cnt.service.TempReportesService.class, servicios());
        inyecta(dtmt, "estadoPeriodoConsulta", EstadoPeriodoConsulta.class, servicios());
        llama("POST /dtmt/generarArchivo", pre -> {
            ParametrosBalance p = new ParametrosBalance();
            p.setEmpresa(1L);
            p.setCodigoEstructura("B17");
            p.setFechaFin(corte);
            p.setPreliminar(pre);
            return dtmt.generarArchivo(p);
        });

        // La vista JSON no se bloquea: con el mes abierto y preliminar = true sigue funcionando y no consulta el periodo.
        periodo = "abierto";
        consultas = 0;
        calculos = 0;
        SolicitudEstructura vista = new SolicitudEstructura();
        vista.setEmpresa(1L);
        vista.setCodigoEstructura("B17");
        vista.setFechaCorte(corte);
        vista.setPreliminar(true);
        Response r = esrp.generar(vista);
        verifica("POST /esrp/generar con mes abierto y preliminar=true: 200 (vista, no es archivo)", r.getStatus() == 200 && calculos == 1
            && Boolean.TRUE.equals(preliminarVisto));
        verifica("POST /esrp/generar no consulta el periodo", consultas == 0);

        System.out.println("DescargaSuper: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
