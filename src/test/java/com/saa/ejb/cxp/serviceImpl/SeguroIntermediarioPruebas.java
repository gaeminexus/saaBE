package com.saa.ejb.cxp.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.serviceImpl.AsientoContableServiceImpl;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.cxp.DocumentoCxp;
import com.saa.model.cxp.FacturaCompra;
import com.saa.model.cxp.GrupoProductoPago;
import com.saa.model.cxp.ProductoPago;
import com.saa.model.scp.Empresa;
import com.saa.model.scp.Usuario;
import com.saa.model.tsr.PersonaCuentaContable;
import com.saa.model.tsr.Titular;

/**
 * Seguros con intermediario y cambio de la marca al recontabilizar. Servicios reales con dependencias en memoria,
 * sin JUnit ni base. Datos inventados. Sale con 1 si algo falla.
 */
public class SeguroIntermediarioPruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    /** La base simulada. */
    private static final class Mundo {
        final DocumentoCxp doc = new DocumentoCxp();
        final FacturaCompra factura = new FacturaCompra();
        final ProductoPago producto = new ProductoPago();
        final GrupoProductoPago grupo = new GrupoProductoPago();
        Usuario usuario = new Usuario();
        int asientos;
        boolean conPagos;

        Mundo() {
            usuario.setNombre("usuario.prueba");
            Empresa empresa = new Empresa();
            empresa.setCodigo(1L);
            doc.setEmpresa(empresa);
            doc.setEstadoDocumento(2L);
            doc.setTipoTablaDestino("FACTURA_COMPRA");
            doc.setIdDocumentoBD(5L);
            factura.setId(5L);
            factura.setTotal(115.0);
            Titular titular = new Titular();
            titular.setCodigo(9L);
            titular.setNombre("Proveedor de prueba");
            factura.setTitular(titular);
            PlanCuenta cuenta = new PlanCuenta();
            cuenta.setCuentaContable("1.0.00.01");
            cuenta.setNombre("Cuenta de prueba");
            grupo.setNombre("Grupo de prueba");
            grupo.setPlanCuenta(cuenta);
            producto.setNombre("Producto de prueba");
            producto.setGrupoProducto(grupo);
        }
    }

    private static Object doble(Class<?> tipo, InvocationHandler h) {
        return Proxy.newProxyInstance(SeguroIntermediarioPruebas.class.getClassLoader(), new Class<?>[] { tipo }, h);
    }

    private static Object vacio(Class<?> r) {
        if (r == boolean.class) {
            return false;
        }
        if (r == int.class) {
            return Integer.valueOf(0);
        }
        if (r == long.class) {
            return Long.valueOf(0L);
        }
        return List.class.isAssignableFrom(r) ? new ArrayList<>() : null;
    }

    private static void inyectar(Object bean, Class<?> clase, InvocationHandler h) throws Exception {
        for (Field f : clase.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()
                    || f.getType().getName().startsWith("java.")) {
                continue;
            }
            f.setAccessible(true);
            f.set(bean, doble(f.getType(), h));
        }
    }

    private static ProcesoCargaDocumentosServiceImpl servicio(Mundo w) throws Exception {
        ProcesoCargaDocumentosServiceImpl s = new ProcesoCargaDocumentosServiceImpl();
        inyectar(s, ProcesoCargaDocumentosServiceImpl.class, (p, m, args) -> {
            switch (m.getName()) {
                case "find":
                    Class<?> c = (Class<?>) args[0];
                    if (c == Usuario.class) {
                        return w.usuario;
                    }
                    if (c == ProductoPago.class) {
                        return w.producto;
                    }
                    return c == FacturaCompra.class ? w.factura : null;
                case "tienePagos":
                    return w.conPagos;
                case "selectById":
                    return w.doc;
                case "generarAsientoFacturaCompra":
                    w.asientos++;
                    return new Asiento();
                default:
                    return vacio(m.getReturnType());
            }
        });
        return s;
    }

    /** El error (IncomeException) de recontabilizarComo, o null si salio bien. */
    private static String recontabilizar(Mundo w, Boolean esIntermediario, Long idProducto) throws Exception {
        try {
            servicio(w).recontabilizarComo(1L, esIntermediario, idProducto, null, 3L);
            return null;
        } catch (IncomeException e) {
            return e.getMessage();
        } catch (Throwable e) {
            return "OTRO " + e;
        }
    }

    private static void rechaza(String nombre, Mundo w, String error, String texto) {
        verifica(nombre + ": rechaza con '" + texto + "': " + error, error != null && error.contains(texto) && !error.startsWith("OTRO"));
        verifica(nombre + ": ni marca ni asiento", w.factura.getEsIntermediario().longValue() == 0L && w.asientos == 0);
    }

    private static Object registrar(Mundo w) throws Exception {
        Method m = ProcesoCargaDocumentosServiceImpl.class.getDeclaredMethod("registrarFacturaCompra", DocumentoCxp.class, String.class,
                Long.class, Long.class, boolean.class, Long.class, boolean.class, Long.class);
        m.setAccessible(true);
        try {
            return m.invoke(servicio(w), w.doc, "<factura/>", 1L, 3L, true, 7L, true, null);
        } catch (InvocationTargetException e) {
            return e.getCause();
        }
    }

    private static void registro() throws Exception {
        // Con la cuenta mal, el registro seguro+intermediario llega a los bloqueantes del intermediario.
        Mundo w = new Mundo();
        w.grupo.setPlanCuenta(null);
        Object r = registrar(w);
        verifica("registro seguro+intermediario llega a la validacion del producto: " + r,
                r instanceof Map && String.valueOf(((Map<?, ?>) r).get("bloqueantes")).contains("INTERMEDIARIO_SIN_CUENTA_CONTABLE"));
        // Con el producto bien, pasa las validaciones y sigue con el registro (aqui con un XML vacio).
        r = registrar(new Mundo());
        verifica("registro seguro+intermediario no se rechaza por la marca: " + r,
                !String.valueOf(r).contains("no puede ser de intermediario") && !(r instanceof IncomeException));
    }

    private static void cambioDeMarca() throws Exception {
        Mundo w = new Mundo();
        w.usuario = null;
        rechaza("usuario inexistente", w, recontabilizar(w, true, 7L), "No se encontró el usuario");

        w = new Mundo();
        w.doc.setEstadoDocumento(3L);
        rechaza("estado distinto de 2", w, recontabilizar(w, true, 7L), "XML_CARGADO");

        w = new Mundo();
        w.doc.setTipoTablaDestino("NOTA_CREDITO_COMPRA");
        rechaza("no es factura", w, recontabilizar(w, true, 7L), "facturas de compra");

        w = new Mundo();
        w.grupo.setPlanCuenta(null);
        rechaza("producto sin cuenta", w, recontabilizar(w, true, 7L), "INTERMEDIARIO_SIN_CUENTA_CONTABLE");

        w = new Mundo();
        rechaza("sin producto", w, recontabilizar(w, true, null), "INTERMEDIARIO_SIN_PRODUCTO");

        w = new Mundo();
        rechaza("sin esIntermediario", w, recontabilizar(w, null, 7L), "esIntermediario");

        w = new Mundo();
        w.factura.setEstadoSeguro(1L);
        String error = recontabilizar(w, true, 7L);
        verifica("marcar: sale bien " + error, error == null && w.asientos == 1);
        verifica("marcar: graba marca y producto", w.factura.getEsIntermediario() == 1L && Long.valueOf(7L).equals(w.factura.getIdProductoIntermediario()));
        verifica("marcar: el documento queda registrado y seguros no cambia", w.doc.getEstadoDocumento() == 3L && w.factura.getEstadoSeguro() == 1L);

        w = new Mundo();
        w.factura.setEsIntermediario(1L);
        w.factura.setIdProductoIntermediario(7L);
        error = recontabilizar(w, false, null);
        verifica("quitar: apaga marca y producto " + error,
                error == null && w.factura.getEsIntermediario() == 0L && w.factura.getIdProductoIntermediario() == null && w.asientos == 1);
    }

    /** El resultado de recontabilizarComo con esSeguro, o el texto del error. */
    private static Object seguro(Mundo w, boolean esIntermediario, Long idProducto, Boolean esSeguro) throws Exception {
        try {
            return servicio(w).recontabilizarComo(1L, esIntermediario, idProducto, esSeguro, 3L);
        } catch (IncomeException e) {
            return e.getMessage();
        } catch (Throwable e) {
            return "OTRO " + e;
        }
    }

    private static boolean marcado(Object r, Mundo w, long estado, boolean conAviso) {
        return r instanceof Map && w.factura.getEstadoSeguro() == estado && Long.valueOf(estado).equals(((Map<?, ?>) r).get("estadoSeguro"))
                && (((Map<?, ?>) r).get("aviso") != null) == conAviso && w.asientos == 1;
    }

    private static void marcaDeSeguros() throws Exception {
        String sinProducto = "Una factura de seguros se contabiliza por el total: elija el producto de la póliza";
        Mundo w = new Mundo();
        rechaza("seguro sin intermediario", w, (String) seguro(w, false, null, true), sinProducto);
        w = new Mundo();
        rechaza("seguro sin producto", w, (String) seguro(w, true, null, true), sinProducto);
        w = new Mundo();
        w.grupo.setPlanCuenta(null);
        rechaza("seguro con producto sin cuenta", w, (String) seguro(w, true, 7L, true), "INTERMEDIARIO_SIN_CUENTA_CONTABLE");
        verifica("rechazos: la marca de seguros no cambia", w.factura.getEstadoSeguro() == null || w.factura.getEstadoSeguro() == 0L);

        w = new Mundo();
        Object r = seguro(w, true, 7L, true);
        verifica("seguro sin pagos: bloqueada " + r, marcado(r, w, 1L, false) && w.factura.getIdDocumentoSeguro() == null);
        w = new Mundo();
        w.conPagos = true;
        r = seguro(w, true, 7L, true);
        verifica("seguro con pagos: liberada con aviso " + r, marcado(r, w, 2L, true));
        w = new Mundo();
        w.factura.setEstadoSeguro(2L);
        r = seguro(w, true, 7L, true);
        verifica("ya liberada: no se vuelve a bloquear " + r, marcado(r, w, 2L, false));

        w = new Mundo();
        w.factura.setEstadoSeguro(1L);
        w.factura.setIdDocumentoSeguro(44L);
        r = seguro(w, false, null, false);
        rechaza("quitar seguro enlazado", w, (String) r, "enlazada a una póliza");
        verifica("enlazada: sigue igual", w.factura.getEstadoSeguro() == 1L && w.factura.getIdDocumentoSeguro() == 44L);
        w = new Mundo();
        w.factura.setEstadoSeguro(1L);
        r = seguro(w, false, null, false);
        verifica("quitar seguro sin enlace: queda en 0 " + r, marcado(r, w, 0L, false));
        w = new Mundo();
        w.factura.setEstadoSeguro(1L);
        w.factura.setIdDocumentoSeguro(44L);
        r = seguro(w, true, 7L, null);
        verifica("sin esSeguro: no se toca " + r, marcado(r, w, 1L, false) && w.factura.getIdDocumentoSeguro() == 44L);

        // La marca de la DCXP sigue a la decision explicita; sin ella no cambia, y su enlace no se toca.
        w = new Mundo();
        w.doc.setIdDocumentoSeguro(44L);
        seguro(w, true, 7L, true);
        verifica("DCXP: esSeguro=true la marca", w.doc.getEsSeguro() == 1L && w.doc.getIdDocumentoSeguro() == 44L);
        w = new Mundo();
        w.doc.setEsSeguro(1L);
        w.doc.setIdDocumentoSeguro(44L);
        seguro(w, false, null, false);
        verifica("DCXP: esSeguro=false la apaga", w.doc.getEsSeguro() == 0L && w.doc.getIdDocumentoSeguro() == 44L);
        w = new Mundo();
        w.doc.setEsSeguro(1L);
        seguro(w, true, 7L, null);
        verifica("DCXP: sin esSeguro no cambia", w.doc.getEsSeguro() == 1L);
    }

    private static void asientoPorElTotal() throws Throwable {
        Mundo w = new Mundo();
        w.factura.setEsIntermediario(1L);
        w.factura.setIdProductoIntermediario(7L);
        w.factura.setEstadoSeguro(1L);
        List<DetalleAsiento> lineas = new ArrayList<>();
        PlanCuenta proveedor = new PlanCuenta();
        proveedor.setCuentaContable("2.0.00.01");
        proveedor.setNombre("Por pagar de prueba");
        PersonaCuentaContable persona = new PersonaCuentaContable();
        persona.setPlanCuenta(proveedor);
        AsientoContableServiceImpl asiento = new AsientoContableServiceImpl() {
            @Override
            public Asiento generarAsiento(Long idEmpresa, int tipo, LocalDate fecha, String observaciones, String usuario,
                    List<DetalleAsiento> l, Long modulo, String origen) {
                lineas.addAll(l);
                return new Asiento();
            }
        };
        inyectar(asiento, AsientoContableServiceImpl.class, (p, m, args) -> {
            switch (m.getName()) {
                case "find":
                    return args[0] == FacturaCompra.class ? w.factura : args[0] == ProductoPago.class ? w.producto : null;
                case "selectByTitularRolTipoCuenta":
                    return new ArrayList<>(java.util.Arrays.asList(persona));
                default:
                    return vacio(m.getReturnType());
            }
        });
        asiento.generarAsientoFacturaCompra(5L, 1L, 1, LocalDate.of(2026, 1, 15), "prueba", "usuario.prueba");
        verifica("asiento: dos lineas", lineas.size() == 2);
        verifica("asiento: DEBE total a la cuenta del grupo del producto", lineas.size() == 2
                && lineas.get(0).getValorDebe() == 115.0 && "1.0.00.01".equals(lineas.get(0).getNumeroCuenta()));
        verifica("asiento: HABER total a la cuenta por pagar", lineas.size() == 2
                && lineas.get(1).getValorHaber() == 115.0 && "2.0.00.01".equals(lineas.get(1).getNumeroCuenta()));
    }

    public static void main(String[] args) throws Throwable {
        registro();
        cambioDeMarca();
        marcaDeSeguros();
        asientoPorElTotal();
        System.out.println("SeguroIntermediario: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
