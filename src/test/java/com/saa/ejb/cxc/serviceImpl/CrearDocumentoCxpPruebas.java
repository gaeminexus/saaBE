package com.saa.ejb.cxc.serviceImpl;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cxp.service.ConflictoNegocioException;
import com.saa.model.cxc.LiquidacionCompra;
import com.saa.model.cxp.DocumentoCxp;
import com.saa.model.cxp.LiquidacionCompraCompra;
import com.saa.model.tsr.Titular;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Guardas de crearDocumentoCxp: solo autorizadas, y no duplicar lo que ya está en CXP. Corre el servicio real con un
 * EntityManager en memoria. Se ejecuta con tools/pruebas/correr-pruebas-creardocumentocxp.sh
 */
public class CrearDocumentoCxpPruebas {

    private static int total = 0;
    private static int fallos = 0;
    private static PrintStream salida;

    private static void verifica(String que, boolean ok) {
        total++;
        if (!ok) {
            fallos++;
            salida.println("FALLA: " + que);
        }
    }

    static final class Mundo {
        final LiquidacionCompraServiceImpl servicio = new LiquidacionCompraServiceImpl();
        final LiquidacionCompra liquidacion = new LiquidacionCompra();
        final List<String> llamadas = new ArrayList<>();
        final List<Object> lqccPorClave = new ArrayList<>();
        final List<Object> dcxpPorClave = new ArrayList<>();
        final List<Object> lqccSinClave = new ArrayList<>();
        final List<Object> dcxpSinClave = new ArrayList<>();
        LiquidacionCompraCompra lqccEnBase;
        Object[] anulacionCxp;
        String rechazoCxp;

        Mundo(Long estado, Long emision) throws Exception {
            liquidacion.setId(7L);
            liquidacion.setEstado(estado);
            liquidacion.setEstadoEmision(emision);
            liquidacion.setClave("CLAVE-DE-PRUEBA");
            liquidacion.setNumero("001-001-000000123");
            Titular proveedor = new Titular();
            proveedor.setCodigo(44L);
            liquidacion.setTitular(proveedor);
            com.saa.model.scp.Empresa empresa = new com.saa.model.scp.Empresa();
            empresa.setCodigo(1L);
            com.saa.model.cxc.Facturador facturador = new com.saa.model.cxc.Facturador();
            facturador.setId(1L);
            facturador.setEmpresa(empresa);
            liquidacion.setFacturador(facturador);
            for (Field f : LiquidacionCompraServiceImpl.class.getDeclaredFields()) {
                if (!f.getType().isInterface() || java.lang.reflect.Modifier.isStatic(f.getModifiers())
                        || !(f.getType() == EntityManager.class || f.getType().getName().startsWith("com.saa.")
                                || f.getType().getName().equals("jakarta.ejb.SessionContext"))) {
                    continue;
                }
                f.setAccessible(true);
                f.set(servicio, doble(f.getType()));
            }
        }

        Object doble(Class<?> tipo) {
            return Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] { tipo }, (p, metodo, args) -> {
                String nombre = metodo.getName();
                llamadas.add(nombre);
                if ("find".equals(nombre)) {
                    if (args[0] == LiquidacionCompraCompra.class) return lqccEnBase;
                    return args[0] == LiquidacionCompra.class ? liquidacion : null;
                }
                if ("selectById".equals(nombre)) return liquidacion;
                if ("validar".equals(nombre)) return args[0];
                if ("selectActivasByLiquidacion".equals(nombre)) return new ArrayList<>();
                if ("anularLiquidacionCompra".equals(nombre)) {
                    anulacionCxp = args.clone();
                    if (rechazoCxp != null) throw new IncomeException(rechazoCxp);
                    Map<String, Object> ok = new java.util.HashMap<>();
                    ok.put("exito", true);
                    ok.put("asientoAnulado", 900L);
                    ok.put("movimientosReversados", 2);
                    ok.put("documentosCxpAnulados", List.of(31L));
                    return ok;
                }
                if ("createQuery".equals(nombre)) {
                    String q = String.valueOf(args[0]);
                    List<Object> filas;
                    if (q.startsWith("select x from LiquidacionCompraCompra x where x.clave = ")) filas = lqccPorClave;
                    else if (q.startsWith("select x from LiquidacionCompraCompra x where x.titular")) filas = lqccSinClave;
                    else if (q.startsWith("select d from DocumentoCxp d where d.claveAcceso = ")) filas = dcxpPorClave;
                    else if (q.startsWith("select d from DocumentoCxp d where (d.claveAcceso is null")) filas = dcxpSinClave;
                    else filas = new ArrayList<>();
                    Class<?> tq = TypedQuery.class;
                    return Proxy.newProxyInstance(tq.getClassLoader(), new Class<?>[] { tq }, (x, mq, aq) ->
                            "getResultList".equals(mq.getName()) ? new ArrayList<>(filas) : x);
                }
                Class<?> r = metodo.getReturnType();
                if (r == boolean.class) return false;
                if (r == int.class) return 0;
                if (r == long.class) return 0L;
                if (r == double.class) return 0d;
                return null;
            });
        }

        /** null si pasó las guardas (llega hasta la falta de detalles); el mensaje si la frenaron. */
        String conflicto() {
            try {
                servicio.crearDocumentoCxp(7L);
                return "no lanzo nada";
            } catch (ConflictoNegocioException e) {
                return e.getMessage();
            } catch (IncomeException e) {
                return e.getMessage() != null && e.getMessage().contains("no tiene detalles activos") ? null : e.getMessage();
            } catch (Throwable e) {
                return e.toString();
            }
        }

        boolean noEscribio() {
            return !llamadas.contains("persist") && !llamadas.contains("merge") && !llamadas.contains("save") && !llamadas.contains("flush");
        }
    }

    private static LiquidacionCompraCompra lqcc(long id, String numero, String est, String pto, String sec) {
        LiquidacionCompraCompra x = new LiquidacionCompraCompra();
        x.setId(id);
        x.setNumero(numero);
        x.setNumEstablecimiento(est);
        x.setNumPtoEmision(pto);
        x.setSecuencial(sec);
        return x;
    }

    private static DocumentoCxp dcxp(long id, String serie) {
        DocumentoCxp d = new DocumentoCxp();
        d.setId(id);
        d.setSerieComprobante(serie);
        return d;
    }

    private static void frena(String et, Mundo m, String... trozos) {
        String msg = m.conflicto();
        boolean ok = msg != null;
        for (String t : trozos) ok = ok && msg.contains(t);
        verifica(et + ": 409 [" + msg + "]", ok);
        verifica(et + ": no crea nada", m.noEscribio());
    }

    public static void main(String[] args) throws Throwable {
        salida = System.out;
        PrintStream err = System.err;
        System.setOut(new PrintStream(java.io.OutputStream.nullOutputStream()));
        System.setErr(new PrintStream(java.io.OutputStream.nullOutputStream()));

        // 1. no autorizada o anulada
        Long[][] noAutorizadas = { { 3L, 1L }, { 4L, 1L }, { 6L, 2L }, { 5L, null }, { 5L, 2L }, { null, null } };
        for (Long[] e : noAutorizadas) {
            frena("estado " + e[0] + "/" + e[1], new Mundo(e[0], e[1]), "LIQUIDACION_NO_AUTORIZADA");
        }
        Long[][] anuladas = { { 0L, 3L }, { 0L, 1L }, { 5L, 3L } };
        for (Long[] e : anuladas) {
            frena("estado " + e[0] + "/" + e[1], new Mundo(e[0], e[1]), "LIQUIDACION_ANULADA");
        }

        // 2. ya existe en CXP
        Mundo m = new Mundo(5L, 1L);
        m.lqccPorClave.add(lqcc(91L, "x", null, null, null));
        frena("LQCC con la misma clave", m, "LIQUIDACION_YA_EN_CXP", "liquidación de compra 91", "misma clave de acceso");

        m = new Mundo(5L, 1L);
        m.dcxpPorClave.add(dcxp(92L, null));
        frena("DCXP con la misma clave", m, "LIQUIDACION_YA_EN_CXP", "documento 92 de la bandeja", "misma clave de acceso");

        String[] formas = { "001-001-000000123", "1-1-123", "001001000000123" };
        for (String f : formas) {
            m = new Mundo(5L, 1L);
            m.lqccSinClave.add(lqcc(93L, f, null, null, null));
            frena("LQCC manual sin clave, numero " + f, m, "LIQUIDACION_YA_EN_CXP", "liquidación de compra 93", "mismo proveedor y número");
        }
        m = new Mundo(5L, 1L);
        m.lqccSinClave.add(lqcc(94L, null, "001", "001", "000000123"));
        frena("LQCC manual sin clave ni numero, solo sus tres partes", m, "liquidación de compra 94", "mismo proveedor y número");

        m = new Mundo(5L, 1L);
        m.dcxpSinClave.add(dcxp(95L, "001-001-000000123"));
        frena("DCXP sin clave con la misma serie", m, "documento 95 de la bandeja", "misma serie");

        // 3. se crea: autorizada y sin nada en CXP (es tambien el caso de la emision automatica)
        verifica("autorizada sin nada en CXP: pasa", new Mundo(5L, 1L).conflicto() == null);

        m = new Mundo(5L, 1L);
        m.lqccSinClave.add(lqcc(96L, "001-001-000000124", "001", "001", "000000124"));
        m.dcxpSinClave.add(dcxp(97L, "001-002-000000123"));
        verifica("mismo proveedor con otro numero, y otra serie en la bandeja: pasa", m.conflicto() == null);

        m = new Mundo(5L, 1L);
        m.liquidacion.setDocumentoCxp(lqcc(98L, null, null, null, null));
        Map<String, Object> r = m.servicio.crearDocumentoCxp(7L);
        verifica("ya enlazada: responde yaExistia como antes", Boolean.TRUE.equals(r.get("yaExistia")) && Long.valueOf(98L).equals(r.get("idDocumentoCxp")));

        m = new Mundo(0L, 3L);
        m.liquidacion.getFacturador().setEmpresa(null);
        Map<String, Object> sinEmpresa = m.servicio.crearDocumentoCxp(7L);
        verifica("facturador sin empresa: no aplica, como antes", Boolean.FALSE.equals(sinEmpresa.get("aplica")));

        // ---- anular la liquidacion emitida: su LQCC se anula con el servicio de cxp
        for (boolean cascada : new boolean[] { false, true }) {
            m = new Mundo(5L, 1L);
            m.lqccEnBase = lqcc(91L, "x", null, null, null);
            m.lqccEnBase.setEstadoEmision(1L);
            m.liquidacion.setDocumentoCxp(m.lqccEnBase);
            r = m.servicio.anularLiquidacion(7L, "no procede", "PRUEBA", 1L, cascada);
            String et = "anular con LQCC, cascada " + cascada;
            verifica(et + ": llama al servicio de cxp con los mismos datos", m.anulacionCxp != null
                    && java.util.Arrays.equals(m.anulacionCxp, new Object[] { 91L, "no procede", "PRUEBA", 1L, cascada }));
            verifica(et + ": la liquidacion queda anulada", m.liquidacion.getEstado() == 0L && m.liquidacion.getEstadoEmision() == 3L);
            verifica(et + ": no anula asientos por su cuenta", !m.llamadas.contains("anulaAsientoDeDocumento") && !m.llamadas.contains("revertirAplicacion"));
            verifica(et + ": devuelve lo que hizo cxp", Long.valueOf(91L).equals(r.get("documentoCxpAnulado"))
                    && Long.valueOf(900L).equals(r.get("asientoAnulado")) && Integer.valueOf(2).equals(r.get("movimientosProveedorReversados"))
                    && List.of(31L).equals(r.get("documentosCxpAnulados")));
        }

        m = new Mundo(5L, 1L);
        m.lqccEnBase = lqcc(91L, "x", null, null, null);
        m.liquidacion.setDocumentoCxp(m.lqccEnBase);
        m.rechazoCxp = "No se puede anular la liquidación de compra 91: tiene 1 pago(s) programado(s) vigente(s) [812 (estado 1)].";
        String msg = null;
        try {
            m.servicio.anularLiquidacion(7L, "no procede", "PRUEBA", 1L, true);
        } catch (IncomeException e) {
            msg = e.getMessage();
        }
        verifica("anular con LQCC que no se puede: IncomeException (409) con el motivo de cxp", msg != null
                && msg.startsWith("No se puede anular la liquidación 7 por su documento en cuentas por pagar: ") && msg.contains("812 (estado 1)"));
        verifica("anular con LQCC que no se puede: la liquidacion no se toca", m.liquidacion.getEstado() == 5L && m.liquidacion.getEstadoEmision() == 1L);

        m = new Mundo(5L, 1L);
        m.lqccEnBase = lqcc(91L, "x", null, null, null);
        m.lqccEnBase.setEstadoEmision(3L);
        m.liquidacion.setDocumentoCxp(m.lqccEnBase);
        m.servicio.anularLiquidacion(7L, "no procede", "PRUEBA", 1L, false);
        verifica("anular con la LQCC ya anulada: no llama a cxp y anula la liquidacion", m.anulacionCxp == null && m.liquidacion.getEstado() == 0L);

        m = new Mundo(5L, 1L);
        m.servicio.anularLiquidacion(7L, "no procede", "PRUEBA", 1L, false);
        verifica("anular sin LQCC: no llama a cxp y anula la liquidacion", m.anulacionCxp == null && m.liquidacion.getEstado() == 0L);

        System.setOut(salida);
        System.setErr(err);
        salida.println("CrearDocumentoCxpPruebas: " + total + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
