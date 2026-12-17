package com.saa.ejb.crd.service;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.ejb.crd.dao.DocumentoImpresoDaoService;
import com.saa.ejb.crd.serviceImpl.DocumentoImpresoServiceImpl;
import com.saa.model.crd.DocumentoImpreso;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.SolicitudPrestamo;

import jakarta.persistence.EntityManager;

/** Pruebas de «documentos que se imprimen por monto» (sql/490): reglas puras y el servicio con dobles. Sale con 1 si algo falla. */
public class DocumentoImpresoPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    static DocumentoImpreso fila(long id, String rprt, String aplica, long orden, Double desde, boolean exige, Long tpdj) {
        DocumentoImpreso d = new DocumentoImpreso();
        d.setCodigo(id);
        d.setModulo("crd");
        d.setNombreReporte(rprt);
        d.setEtiqueta("Etiqueta " + rprt);
        d.setAplica(aplica);
        d.setOrden(orden);
        d.setMontoDesde(desde);
        d.setExigeFirmado(exige ? 1L : 0L);
        d.setIdTipoAdjunto(tpdj);
        d.setLlevaUsuario(1L);
        d.setEstado(1L);
        return d;
    }

    // ---- dobles del servicio
    static final Set<Long> tiposConAdjunto = new HashSet<Long>();
    static final List<String> consultas = new ArrayList<String>();
    static Long solicitudDelPrestamo = null;
    static Prestamo prestamoDoble = null;
    static SolicitudPrestamo solicitudDoble = null;

    @SuppressWarnings("unchecked")
    static DocumentoImpresoServiceImpl servicio(final List<DocumentoImpreso> filas) throws Exception {
        DocumentoImpresoServiceImpl s = new DocumentoImpresoServiceImpl();
        Object dao = Proxy.newProxyInstance(DocumentoImpresoPruebas.class.getClassLoader(), new Class<?>[] { DocumentoImpresoDaoService.class },
            (p, m, a) -> m.getName().equals("selectActivos") ? filas : null);
        Object em = Proxy.newProxyInstance(DocumentoImpresoPruebas.class.getClassLoader(), new Class<?>[] { EntityManager.class }, (p, m, a) -> {
            if (m.getName().equals("find")) {
                Class<?> c = (Class<?>) a[0];
                return c == Prestamo.class ? prestamoDoble : c == SolicitudPrestamo.class ? solicitudDoble : null;
            }
            if (m.getName().equals("createQuery")) {
                final String jpql = (String) a[0];
                consultas.add(jpql);
                final Map<String, Object> params = new HashMap<String, Object>();
                return Proxy.newProxyInstance(DocumentoImpresoPruebas.class.getClassLoader(), new Class<?>[] { jakarta.persistence.TypedQuery.class }, (q, mq, aq) -> {
                    if (mq.getName().equals("setParameter")) {
                        params.put((String) aq[0], aq[1]);
                        return q;
                    }
                    if (mq.getName().equals("getSingleResult")) {
                        return Long.valueOf(tiposConAdjunto.contains(params.get("tipo")) ? 1L : 0L);
                    }
                    if (mq.getName().equals("getResultList")) {
                        return solicitudDelPrestamo != null ? Arrays.asList(solicitudDelPrestamo) : new ArrayList<Long>();
                    }
                    return null;
                });
            }
            return null;
        });
        poner(s, "documentoImpresoDaoService", dao);
        poner(s, "em", em);
        return s;
    }

    static void poner(Object o, String campo, Object valor) throws Exception {
        Field f = o.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(o, valor);
    }

    static Prestamo prestamo(long id, double monto) {
        Prestamo p = new Prestamo();
        p.setCodigo(id);
        p.setMontoSolicitado(monto);
        return p;
    }

    public static void main(String[] args) throws Throwable {
        // ---------- reglas puras
        System.clearProperty(ReglaDocumentoImpreso.PROPIEDAD);
        verifica("apagada por defecto", !ReglaDocumentoImpreso.activa());
        System.setProperty(ReglaDocumentoImpreso.PROPIEDAD, "true");
        verifica("se enciende", ReglaDocumentoImpreso.activa());
        System.clearProperty(ReglaDocumentoImpreso.PROPIEDAD);

        verifica("monto desde nulo: siempre", ReglaDocumentoImpreso.alcanzaMonto(null, 1.0));
        verifica("9.999,99 no alcanza 10.000", !ReglaDocumentoImpreso.alcanzaMonto(10000.0, 9999.99));
        verifica("10.000,00 alcanza (igual o mayor)", ReglaDocumentoImpreso.alcanzaMonto(10000.0, 10000.0));
        verifica("10.000,01 alcanza", ReglaDocumentoImpreso.alcanzaMonto(10000.0, 10000.01));
        verifica("9.999,999 se redondea a centavos y alcanza", ReglaDocumentoImpreso.alcanzaMonto(10000.0, 9999.999));
        verifica("monto nulo no alcanza un umbral", !ReglaDocumentoImpreso.alcanzaMonto(10000.0, null));

        verifica("S solo en solicitud", ReglaDocumentoImpreso.aplicaEnContexto("S", false) && !ReglaDocumentoImpreso.aplicaEnContexto("S", true));
        verifica("P solo en prestamo", ReglaDocumentoImpreso.aplicaEnContexto("P", true) && !ReglaDocumentoImpreso.aplicaEnContexto("P", false));
        verifica("A en las dos, minuscula tambien", ReglaDocumentoImpreso.aplicaEnContexto("A", true) && ReglaDocumentoImpreso.aplicaEnContexto("a", false));
        verifica("aplica nulo o raro: en ninguna", !ReglaDocumentoImpreso.aplicaEnContexto(null, true) && !ReglaDocumentoImpreso.aplicaEnContexto("X", true));

        verifica("fila valida", ReglaDocumentoImpreso.errorDeFila(fila(1, "RPRT_PRST_LCFN", "A", 50, 10000.0, true, 9L)) == null);
        DocumentoImpreso malo = fila(1, "RPRT_X", "A", 1, null, false, null);
        malo.setAplica("Z");
        verifica("aplica invalido", ReglaDocumentoImpreso.errorDeFila(malo).startsWith("PARAMETRO_INVALIDO"));
        verifica("exige firmado sin tipo de adjunto", ReglaDocumentoImpreso.errorDeFila(fila(1, "RPRT_X", "A", 1, null, true, null)).startsWith("PARAMETRO_INVALIDO"));
        verifica("monto negativo", ReglaDocumentoImpreso.errorDeFila(fila(1, "RPRT_X", "A", 1, -1.0, false, null)).startsWith("PARAMETRO_INVALIDO"));
        DocumentoImpreso sinRep = fila(1, " ", "A", 1, null, false, null);
        verifica("sin nombre de reporte", ReglaDocumentoImpreso.errorDeFila(sinRep).startsWith("PARAMETRO_INVALIDO"));

        verifica("sin faltantes no hay error", ReglaDocumentoImpreso.errorAlAprobar(new ArrayList<String>(), 5L, 12000.0) == null);
        String msg = ReglaDocumentoImpreso.errorAlAprobar(Arrays.asList("Formulario de licitud de fondos"), 5L, 12000.0);
        verifica("el mensaje lleva el codigo, el prestamo, el monto y el documento", msg.startsWith("LICITUD_SIN_FIRMA:") && msg.contains("préstamo 5")
            && msg.contains("USD 12000.00") && msg.contains("Formulario de licitud de fondos"));

        // ---------- servicio
        List<DocumentoImpreso> filas = Arrays.asList(
            fila(1, "RPRT_PRST_SLCT", "P", 10, null, false, null),
            fila(2, "RPRT_SLPR_SLCT", "S", 10, null, false, null),
            fila(3, "RPRT_PRST_PGRE", "P", 30, null, false, null),
            fila(4, "RPRT_PRST_LCFN", "A", 50, 10000.0, true, 9L));
        DocumentoImpresoServiceImpl s = servicio(filas);

        // aplicables de un prestamo de 12.000: los de prestamo + el formulario, en orden, con el parametro del prestamo
        prestamoDoble = prestamo(70L, 12000.0);
        solicitudDelPrestamo = null;
        tiposConAdjunto.clear();
        Map<String, Object> r = s.aplicablesDePrestamo(70L);
        List<Map<String, Object>> docs = (List<Map<String, Object>>) r.get("documentos");
        verifica("prestamo 12.000: 3 documentos (SLCT, PGRE, licitud)", docs.size() == 3 && "RPRT_PRST_SLCT".equals(docs.get(0).get("nombreReporte"))
            && "RPRT_PRST_PGRE".equals(docs.get(1).get("nombreReporte")) && "RPRT_PRST_LCFN".equals(docs.get(2).get("nombreReporte")));
        verifica("el parametro es P_PRSTCDGO con el id", ((Map<String, Object>) docs.get(2).get("parametros")).get("P_PRSTCDGO").equals(70L)
            && ((Map<String, Object>) docs.get(2).get("parametros")).size() == 1);
        verifica("el formulario exige firmado y no esta cargado: falta", Boolean.TRUE.equals(docs.get(2).get("exigeFirmado"))
            && Boolean.FALSE.equals(docs.get(2).get("firmadoCargado")) && Boolean.TRUE.equals(r.get("faltaFirmado")));
        verifica("los que no exigen no llevan firmadoCargado", docs.get(0).get("firmadoCargado") == null);
        tiposConAdjunto.add(9L);
        r = s.aplicablesDePrestamo(70L);
        docs = (List<Map<String, Object>>) r.get("documentos");
        verifica("con el adjunto cargado: firmadoCargado y ya no falta", Boolean.TRUE.equals(docs.get(2).get("firmadoCargado")) && Boolean.FALSE.equals(r.get("faltaFirmado")));

        // 9.999,99: sin el formulario
        prestamoDoble = prestamo(71L, 9999.99);
        tiposConAdjunto.clear();
        r = s.aplicablesDePrestamo(71L);
        docs = (List<Map<String, Object>>) r.get("documentos");
        verifica("prestamo 9.999,99: sin el formulario", docs.size() == 2 && Boolean.FALSE.equals(r.get("faltaFirmado")));
        prestamoDoble = prestamo(72L, 10000.0);
        r = s.aplicablesDePrestamo(72L);
        verifica("prestamo exacto 10.000,00: con el formulario", ((List<?>) r.get("documentos")).size() == 3);

        // solicitud: los de solicitud + el formulario con P_SLPRCDGO; el firmado del prestamo de la solicitud cuenta
        solicitudDoble = new SolicitudPrestamo();
        solicitudDoble.setMontoSolicitado(15000.0);
        solicitudDoble.setIdPrestamo(null);
        consultas.clear();
        tiposConAdjunto.clear();
        r = s.aplicablesDeSolicitud(500L);
        docs = (List<Map<String, Object>>) r.get("documentos");
        verifica("solicitud 15.000: SLPR_SLCT y licitud, no los de prestamo", docs.size() == 2 && "RPRT_SLPR_SLCT".equals(docs.get(0).get("nombreReporte"))
            && "RPRT_PRST_LCFN".equals(docs.get(1).get("nombreReporte")));
        verifica("el parametro es P_SLPRCDGO", ((Map<String, Object>) docs.get(1).get("parametros")).get("P_SLPRCDGO").equals(500L)
            && ((Map<String, Object>) docs.get(1).get("parametros")).size() == 1);
        verifica("sin prestamo la busqueda del firmado es solo por solicitud", consultas.size() == 1 && consultas.get(0).contains("a.idSolicitud = :s")
            && consultas.get(0).contains("1 = 0"));
        solicitudDoble.setIdPrestamo(77L);
        consultas.clear();
        s.aplicablesDeSolicitud(500L);
        verifica("con prestamo la busqueda cubre prestamo y solicitud", consultas.get(0).contains("a.prestamo.codigo = :p") && consultas.get(0).contains("a.idSolicitud = :s"));

        // errorAlAprobar
        prestamoDoble = prestamo(70L, 12000.0);
        Prestamo p12 = prestamo(70L, 12000.0);
        Prestamo p9 = prestamo(71L, 9999.99);
        tiposConAdjunto.clear();
        solicitudDelPrestamo = null;
        System.clearProperty(ReglaDocumentoImpreso.PROPIEDAD);
        consultas.clear();
        verifica("propiedad apagada: no bloquea ni consulta", s.errorAlAprobar(p12) == null && consultas.isEmpty());
        System.setProperty(ReglaDocumentoImpreso.PROPIEDAD, "true");
        String e = s.errorAlAprobar(p12);
        verifica("encendida, 12.000 sin firmado: bloquea con el codigo", e != null && e.startsWith("LICITUD_SIN_FIRMA:") && e.contains("Etiqueta RPRT_PRST_LCFN"));
        verifica("encendida, 9.999,99: no bloquea", s.errorAlAprobar(p9) == null);
        tiposConAdjunto.add(9L);
        verifica("encendida, 12.000 con firmado: pasa", s.errorAlAprobar(p12) == null);
        tiposConAdjunto.clear();
        List<DocumentoImpreso> inactiva = new ArrayList<DocumentoImpreso>(filas);
        verifica("una fila no exigente no bloquea (solo las 3 sin exigencia)", servicio(inactiva.subList(0, 3)).errorAlAprobar(p12) == null);
        verifica("prestamo nulo no bloquea", s.errorAlAprobar(null) == null);
        System.clearProperty(ReglaDocumentoImpreso.PROPIEDAD);

        try {
            s.aplicablesDePrestamo(999L);
            prestamoDoble = null;
            s.aplicablesDePrestamo(999L);
            verifica("prestamo inexistente falla", false);
        } catch (com.saa.basico.util.IncomeException ex) {
            verifica("prestamo inexistente: PRESTAMO_NO_ENCONTRADO", ex.getMessage().startsWith("PRESTAMO_NO_ENCONTRADO"));
        }

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
