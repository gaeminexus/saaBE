package com.saa.ejb.cxp.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.model.cnt.Asiento;
import com.saa.model.cxp.DocumentoCxp;
import com.saa.model.cxp.FacturaCompra;
import com.saa.model.scp.Empresa;
import com.saa.model.scp.Usuario;
import com.saa.rubros.EstadoAsiento;

import jakarta.persistence.EntityManager;

/**
 * «Anular contabilidad» frente a «Anular» en documentos de compra, sobre los servicios reales con EntityManager, DAO y
 * servicios en memoria. Datos inventados. Sin framework: sale con 1 si algo falla.
 */
public class AnularFacturaCompraPruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private interface Accion {
        void correr() throws Throwable;
    }

    private static boolean rechazaPorAnulada(Accion a) {
        try {
            a.correr();
        } catch (IncomeException e) {
            return String.valueOf(e.getMessage()).startsWith("FACTURA_ANULADA: la factura de compra N° 001-100-000000099");
        } catch (Throwable e) {
            return false;
        }
        return false;
    }

    /** Lo que recibe AsientoService.anulaAsientoDeDocumento, fotografiado en el momento de la llamada. */
    private static final class Anulacion {
        Long estado;
        LocalDateTime fecha;
        String motivo;
        String usuario;
    }

    private static final class Mundo {
        final FacturaCompra factura = new FacturaCompra();
        final Asiento asiento = new Asiento();
        final List<DocumentoCxp> documentos = new ArrayList<>();
        final List<Anulacion> anulaciones = new ArrayList<>();
        final List<String> llamadas = new ArrayList<>();
        final List<com.saa.model.cxp.AplicacionPagoCxp> aplicaciones = new ArrayList<>();
        final List<com.saa.model.cxp.PagoProgramado> pagosProgramados = new ArrayList<>();
        boolean facturaExiste = true;
        com.saa.model.cxp.PagoProgramado pagoDeLaAplicacion;
        boolean exitoDeLasNotas = true;
        Object[] ultimaAnulacionDeNota;
        final ProcesoCargaDocumentosServiceImpl proceso = new ProcesoCargaDocumentosServiceImpl();
        final FacturaCompraServiceImpl facturas = new FacturaCompraServiceImpl();

        Mundo(int estadoAsiento) throws Exception {
            asiento.setCodigo(500L);
            asiento.setEstado(Long.valueOf(estadoAsiento));
            factura.setId(77L);
            factura.setNumero("001-100-000000099");
            factura.setEstado(1L);
            factura.setEstadoEmision(2L);
            factura.setAsiento(asiento);
            inyectar(proceso);
            inyectar(facturas);
        }

        DocumentoCxp documento(long id, long estado) {
            DocumentoCxp d = new DocumentoCxp();
            d.setId(id);
            d.setEstadoDocumento(estado);
            d.setTipoTablaDestino("FACTURA_COMPRA");
            d.setIdDocumentoBD(77L);
            Empresa e = new Empresa();
            e.setCodigo(1L);
            d.setEmpresa(e);
            documentos.add(d);
            return d;
        }

        void inyectar(Object destino) throws Exception {
            for (Field f : destino.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()
                        || f.getType().getName().startsWith("java.")) {
                    continue;
                }
                f.setAccessible(true);
                f.set(destino, f.getType() == com.saa.ejb.cxp.service.FacturaCompraService.class
                    ? facturas : proxy(f.getType()));
            }
        }

        Object proxy(Class<?> tipo) {
            return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { tipo }, dobles(tipo));
        }

        private Object consulta(Class<?> tipo, String texto) {
            return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { tipo }, (p, m, args) -> {
                switch (m.getName()) {
                    case "getResultList":
                        if (texto != null && texto.startsWith("select p from PagoProgramado p")) {
                            return new ArrayList<>(pagosProgramados);
                        }
                        return texto != null && texto.startsWith("select d from DocumentoCxp d")
                            ? new ArrayList<>(documentos) : new ArrayList<>();
                    case "getSingleResult":
                        return Long.valueOf(0L);
                    case "executeUpdate":
                        return 0;
                    default:
                        return m.getReturnType().isInstance(p) ? p : null;
                }
            });
        }

        private InvocationHandler dobles(Class<?> tipo) {
            return (proxy, m, args) -> {
                String n = m.getName();
                llamadas.add(n);
                if (tipo == EntityManager.class) {
                    if (n.equals("find")) {
                        Class<?> c = (Class<?>) args[0];
                        if (c == Usuario.class) {
                            Usuario u = new Usuario();
                            u.setNombre("PRUEBA");
                            return u;
                        }
                        if (c == FacturaCompra.class) {
                            return facturaExiste ? factura : null;
                        }
                        if (c == com.saa.model.cxp.NotaCreditoCompra.class || c == com.saa.model.cxp.NotaDebitoCompra.class
                                || c == com.saa.model.cxp.LiquidacionCompraCompra.class) {
                            Object comprobante = c.getDeclaredConstructor().newInstance();
                            c.getMethod("setEstado", Long.class).invoke(comprobante, 1L);
                            return comprobante;
                        }
                        return c == Asiento.class ? asiento : null;
                    }
                    if (n.equals("createQuery") || n.equals("createNamedQuery")) {
                        return consulta(m.getReturnType(), String.valueOf(args[0]));
                    }
                }
                switch (n) {
                    case "selectById":
                        if (args.length == 2 && args[0] instanceof Long) {
                            if (tipo.getSimpleName().startsWith("DocumentoCxp")) {
                                for (DocumentoCxp d : documentos) {
                                    if (d.getId().equals(args[0])) {
                                        return d;
                                    }
                                }
                            }
                            return tipo.getSimpleName().startsWith("FacturaCompra") ? factura : null;
                        }
                        return null;
                    case "validar":
                        return args[0];
                    case "consultarPorFactura":
                        return Boolean.TRUE.equals(args[1]) ? new ArrayList<>(aplicaciones) : new ArrayList<>();
                    case "selectByAplicacion":
                        return pagoDeLaAplicacion;
                    case "revertirPagoConfirmado":
                        // como el real: PGTR rechazado y sin aplicacion, abono reversado
                        pagoDeLaAplicacion.getAplicacion().setEstado(Long.valueOf(com.saa.rubros.EstadoAplicacionPago.REVERSADO));
                        pagoDeLaAplicacion.setAplicacion(null);
                        pagoDeLaAplicacion.setEstado(Long.valueOf(com.saa.rubros.EstadoPagoProgramado.RECHAZADO));
                        pagosProgramados.remove(pagoDeLaAplicacion);
                        return new java.util.HashMap<String, Object>();
                    case "revertirAplicacion":
                        for (com.saa.model.cxp.AplicacionPagoCxp ap : aplicaciones) {
                            if (args[0].equals(ap.getId())) ap.setEstado(Long.valueOf(com.saa.rubros.EstadoAplicacionPago.REVERSADO));
                        }
                        return new java.util.HashMap<String, Object>();
                    case "anularNotaCreditoCompra":
                    case "anularNotaDebitoCompra":
                    case "anularLiquidacionCompra":
                        ultimaAnulacionDeNota = args.clone();
                        java.util.Map<String, Object> rn = new java.util.HashMap<>();
                        rn.put("exito", exitoDeLasNotas);
                        rn.put("mensaje", "respuesta del servicio de la nota");
                        return rn;
                    case "anulaAsientoDeDocumento":
                        Asiento a = (Asiento) args[0];
                        Anulacion an = new Anulacion();
                        an.estado = a.getEstado();
                        an.fecha = a.getFechaAnulacion();
                        an.motivo = a.getMotivoAnulacion();
                        an.usuario = a.getUsuarioAnulacion();
                        anulaciones.add(an);
                        return a;
                    case "generarAsientoFacturaCompra":
                        return new Asiento();
                    case "save":
                        return args[0];
                    default:
                        Class<?> r = m.getReturnType();
                        if (r == boolean.class) {
                            return false;
                        }
                        if (r == double.class) {
                            return 0.0;
                        }
                        if (r == int.class) {
                            return 0;
                        }
                        if (r == long.class) {
                            return 0L;
                        }
                        return List.class.isAssignableFrom(r) ? new ArrayList<>() : null;
                }
            };
        }
    }

    /** NC, ND y liquidación de compra anuladas por su propio servicio (/ntcc, /ntdc, /lqcc/anular). */
    static final class MundoNota {
        final Object servicio;
        final Object comprobante;
        final Asiento asiento = new Asiento();
        final List<String> llamadas = new ArrayList<>();
        final List<DocumentoCxp> documentos = new ArrayList<>();
        final List<com.saa.model.cxp.AplicacionPagoCxp> aplicaciones = new ArrayList<>();
        final List<com.saa.model.cxp.PagoProgramado> pagosProgramados = new ArrayList<>();
        com.saa.model.cxp.PagoProgramado pagoDeLaAplicacion;
        final String metodoAnular;

        MundoNota(Class<?> tipoServicio, Class<?> tipoComprobante, String metodoAnular, Long estadoAsiento) throws Exception {
            this.metodoAnular = metodoAnular;
            servicio = tipoServicio.getDeclaredConstructor().newInstance();
            comprobante = tipoComprobante.getDeclaredConstructor().newInstance();
            tipoComprobante.getMethod("setId", Long.class).invoke(comprobante, 5L);
            tipoComprobante.getMethod("setEstado", Long.class).invoke(comprobante, 1L);
            tipoComprobante.getMethod("setEstadoEmision", Long.class).invoke(comprobante, 2L);
            asiento.setCodigo(900L);
            asiento.setEstado(estadoAsiento);
            tipoComprobante.getMethod("setAsiento", Asiento.class).invoke(comprobante, asiento);
            for (java.lang.reflect.Field f : tipoServicio.getDeclaredFields()) {
                if (!f.getType().isInterface() || java.lang.reflect.Modifier.isStatic(f.getModifiers())
                        || !(f.getType() == jakarta.persistence.EntityManager.class || f.getType().getName().startsWith("com.saa."))) {
                    continue;
                }
                f.setAccessible(true);
                f.set(servicio, doble(f.getType()));
            }
        }

        Object doble(Class<?> tipo) {
            return java.lang.reflect.Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] { tipo }, (p, metodo, args) -> {
                String nombre = metodo.getName();
                llamadas.add(nombre);
                switch (nombre) {
                    case "selectById":
                        return comprobante;
                    case "find":
                        return asiento;
                    case "validar":
                        return args[0];
                    case "createQuery":
                        String jpql = String.valueOf(args[0]);
                        Class<?> tq = jakarta.persistence.TypedQuery.class;
                        return java.lang.reflect.Proxy.newProxyInstance(tq.getClassLoader(), new Class<?>[] { tq }, (q, mq, aq) -> {
                            if ("getResultList".equals(mq.getName())) {
                                return jpql.startsWith("select p from PagoProgramado")
                                        ? new ArrayList<>(pagosProgramados) : new ArrayList<>(documentos);
                            }
                            return q;
                        });
                    case "selectActivasByDocumento":
                    case "consultarPorLiquidacion":
                        return new ArrayList<>(aplicaciones);
                    case "selectActivasByNotaCredito":
                        return new ArrayList<>();
                    case "selectByAplicacion":
                        return pagoDeLaAplicacion;
                    case "revertirPagoConfirmado":
                        pagoDeLaAplicacion.getAplicacion().setEstado(Long.valueOf(com.saa.rubros.EstadoAplicacionPago.REVERSADO));
                        pagoDeLaAplicacion.setAplicacion(null);
                        pagoDeLaAplicacion.setEstado(Long.valueOf(com.saa.rubros.EstadoPagoProgramado.RECHAZADO));
                        pagosProgramados.remove(pagoDeLaAplicacion);
                        return new java.util.HashMap<String, Object>();
                    default:
                        Class<?> r = metodo.getReturnType();
                        if (r == boolean.class) return false;
                        if (r == int.class) return 0;
                        if (r == long.class) return 0L;
                        if (r == double.class) return 0d;
                        return null;
                }
            });
        }

        DocumentoCxp documento(long id, long estado) {
            DocumentoCxp d = new DocumentoCxp();
            d.setId(id);
            d.setEstadoDocumento(estado);
            documentos.add(d);
            return d;
        }

        Object anula(boolean cascada) throws Exception {
            try {
                return servicio.getClass()
                        .getMethod(metodoAnular, Long.class, String.class, String.class, Long.class, boolean.class)
                        .invoke(servicio, 5L, "la anulo el proveedor", "PRUEBA", 1L, cascada);
            } catch (java.lang.reflect.InvocationTargetException e) {
                return e.getCause();
            }
        }

        Object lee(String campo) throws Exception {
            return comprobante.getClass().getMethod("get" + campo).invoke(comprobante);
        }
    }

    private static void notasYLiquidacion() throws Exception {
        Object[][] tipos = {
            { NotaCreditoCompraServiceImpl.class, com.saa.model.cxp.NotaCreditoCompra.class, "anularNotaCreditoCompra" },
            { NotaDebitoCompraServiceImpl.class, com.saa.model.cxp.NotaDebitoCompra.class, "anularNotaDebitoCompra" },
            { LiquidacionCompraCompraServiceImpl.class, com.saa.model.cxp.LiquidacionCompraCompra.class, "anularLiquidacionCompra" },
        };
        for (Object[] t : tipos) {
            Class<?> s = (Class<?>) t[0];
            Class<?> d = (Class<?>) t[1];
            String anular = (String) t[2];
            String n = d.getSimpleName();

            MundoNota m = new MundoNota(s, d, anular, 1L);
            DocumentoCxp registrado = m.documento(20L, 3L);
            DocumentoCxp pendiente = m.documento(21L, 2L);
            DocumentoCxp revertido = m.documento(22L, 6L);
            Object r = m.anula(false);
            verifica(n + " anular: queda anulada", r instanceof java.util.Map && Long.valueOf(3L).equals(m.lee("EstadoEmision")));
            verifica(n + " anular: los DCXP en 3 y en 2 pasan a 7", registrado.getEstadoDocumento() == 7L && pendiente.getEstadoDocumento() == 7L);
            verifica(n + " anular: el DCXP revertido no se toca", revertido.getEstadoDocumento() == 6L);
            verifica(n + " anular: la observacion lleva el motivo", registrado.getObservacion() != null && registrado.getObservacion().contains("la anulo el proveedor"));
            verifica(n + " anular: informa los documentos", r instanceof java.util.Map
                    && java.util.List.of(20L, 21L).equals(((java.util.Map<?, ?>) r).get("documentosCxpAnulados"))
                    && String.valueOf(((java.util.Map<?, ?>) r).get("mensaje")).endsWith("de la bandeja quedaron anulados."));
            verifica(n + " anular: asiento activo se anula", m.llamadas.contains("anulaAsientoDeDocumento"));

            for (long estadoAsiento : new long[] { 2L, 3L }) {
                MundoNota ya = new MundoNota(s, d, anular, estadoAsiento);
                Object ry = ya.anula(false);
                verifica(n + " anular con asiento en " + estadoAsiento + ": se anula sin tocar el asiento", ry instanceof java.util.Map
                        && Long.valueOf(3L).equals(ya.lee("EstadoEmision"))
                        && !ya.llamadas.contains("anulaAsientoDeDocumento") && ya.asiento.getEstado() == estadoAsiento);
            }
        }

        Class<?> s = LiquidacionCompraCompraServiceImpl.class;
        Class<?> d = com.saa.model.cxp.LiquidacionCompraCompra.class;
        String anular = "anularLiquidacionCompra";

        MundoNota pendiente = new MundoNota(s, d, anular, 1L);
        com.saa.model.cxp.PagoProgramado pp = new com.saa.model.cxp.PagoProgramado();
        pp.setId(812L);
        pp.setEstado(1L);
        pendiente.pagosProgramados.add(pp);
        DocumentoCxp intacto = pendiente.documento(30L, 3L);
        Object rp = pendiente.anula(true);
        verifica("LQ con pago programado pendiente: rechaza", rp instanceof IncomeException
                && "No se puede anular la liquidación de compra 5: tiene 1 pago(s) programado(s) vigente(s) [812 (estado 1)]. Anúlelos primero desde la bandeja de pagos.".equals(((Throwable) rp).getMessage()));
        verifica("LQ con pago programado pendiente: nada anulado", Long.valueOf(2L).equals(pendiente.lee("EstadoEmision"))
                && !pendiente.llamadas.contains("anulaAsientoDeDocumento") && intacto.getEstadoDocumento() == 3L);

        for (boolean loEncuentra : new boolean[] { true, false }) {
            MundoNota m = new MundoNota(s, d, anular, 1L);
            com.saa.model.cxp.AplicacionPagoCxp abono = new com.saa.model.cxp.AplicacionPagoCxp();
            abono.setId(56L);
            abono.setTipoDocPago(Long.valueOf(com.saa.rubros.TipoDocPagoAplicacion.COBRO_DIRECTO));
            abono.setMontoAplicado(100.0);
            com.saa.model.cxp.PagoProgramado confirmado = new com.saa.model.cxp.PagoProgramado();
            confirmado.setId(813L);
            confirmado.setEstado(Long.valueOf(com.saa.rubros.EstadoPagoProgramado.CONFIRMADO));
            confirmado.setAplicacion(abono);
            m.aplicaciones.add(abono);
            m.pagosProgramados.add(confirmado);
            if (loEncuentra) {
                m.pagoDeLaAplicacion = confirmado;
            } else {
                // sin PGTR encontrado solo se reversa la aplicacion; el doble no la muta, asi que se deja ya reversada
                abono.setEstado(Long.valueOf(com.saa.rubros.EstadoAplicacionPago.REVERSADO));
            }
            Object r = m.anula(true);
            String et = "LQ pagada por la bandeja + cascada" + (loEncuentra ? "" : ", PGTR no encontrado por aplicacion");
            verifica(et + ": la LQ queda anulada", r instanceof java.util.Map && Long.valueOf(3L).equals(m.lee("EstadoEmision")));
            verifica(et + ": reversa por el camino que toca", m.llamadas.contains("revertirPagoConfirmado") == loEncuentra
                    && m.llamadas.contains("revertirAplicacion") != loEncuentra);
            if (loEncuentra) {
                verifica(et + ": el PGTR sale de 3", confirmado.getEstado() == com.saa.rubros.EstadoPagoProgramado.RECHAZADO);
            }
        }
    }

    public static void main(String[] args) throws Throwable {
        java.io.PrintStream salida = System.out;
        int activo = EstadoAsiento.ACTIVO;
        int anulado = EstadoAsiento.ANULADO;
        int reversado = EstadoAsiento.REVERSADO;

        // ---- 1. no se genera asiento para una factura anulada
        for (int variante = 0; variante < 2; variante++) {
            String v = variante == 0 ? "emision 3" : "estado inactivo";
            Mundo m = new Mundo(anulado);
            if (variante == 0) {
                m.factura.setEstadoEmision(3L);
            } else {
                m.factura.setEstado(0L);
            }
            m.documento(10L, 2L);
            Long marcaAntes = m.factura.getEsIntermediario();
            verifica("recontabilizar, " + v + ": rechaza", rechazaPorAnulada(() -> m.proceso.recontabilizarDocumento(10L, 1L)));
            verifica("recontabilizarComo, " + v + ": rechaza", rechazaPorAnulada(() -> m.proceso.recontabilizarComo(10L, false, null, null, 1L)));
            verifica("recontabilizarComo, " + v + ": no llego a grabar la marca", java.util.Objects.equals(marcaAntes, m.factura.getEsIntermediario()));
            verifica("contabilizarReembolso, " + v + ": rechaza", rechazaPorAnulada(() -> m.proceso.contabilizarReembolso(77L, 1L, 1L)));
            verifica(v + ": ningun asiento generado", !m.llamadas.contains("generarAsientoFacturaCompra"));
            verifica(v + ": ningun save", !m.llamadas.contains("save"));
        }
        Mundo siete = new Mundo(anulado);
        siete.factura.setEstadoEmision(3L);
        siete.documento(10L, 7L);
        verifica("recontabilizar con el DCXP ya en 7: el mensaje es el de factura anulada", rechazaPorAnulada(() -> siete.proceso.recontabilizarDocumento(10L, 1L)));

        Mundo viva = new Mundo(anulado);
        DocumentoCxp dViva = viva.documento(10L, 2L);
        viva.proceso.recontabilizarDocumento(10L, 1L);
        verifica("recontabilizar una factura viva sigue funcionando", viva.llamadas.contains("generarAsientoFacturaCompra") && dViva.getEstadoDocumento() == 3L);

        // ---- 2. anular la factura saca su DCXP de pendientes
        Mundo m3265 = new Mundo(anulado);
        DocumentoCxp pendiente = m3265.documento(10L, 2L);
        java.util.Map<String, Object> r = m3265.facturas.anularFacturaCompra(77L, "la anulo el proveedor", "PRUEBA", 1L, false);
        verifica("anular con DCXP en 2: exito", Boolean.TRUE.equals(r.get("exito")));
        verifica("anular con DCXP en 2: la factura queda anulada", m3265.factura.getEstadoEmision() == 3L && m3265.factura.getEstado() == 0L);
        verifica("anular con DCXP en 2: el DCXP pasa a 7", pendiente.getEstadoDocumento() == 7L);
        verifica("anular con DCXP en 2: observacion con el motivo", "ANULADO: la factura de compra fue anulada. Motivo: la anulo el proveedor".equals(pendiente.getObservacion()));
        verifica("anular con DCXP en 2: informa el id", java.util.Collections.singletonList(10L).equals(r.get("documentosCxpAnulados")));
        verifica("anular con DCXP en 2: lo dice el mensaje", String.valueOf(r.get("mensaje")).endsWith(" El documento 10 de la bandeja quedó anulado."));
        verifica("anular con el asiento ya anulado: no se vuelve a anular", m3265.anulaciones.isEmpty());

        Mundo registrada = new Mundo(activo);
        DocumentoCxp dTres = registrada.documento(10L, 3L);
        DocumentoCxp dSeis = registrada.documento(11L, 6L);
        dSeis.setObservacion("revertido antes");
        registrada.facturas.anularFacturaCompra(77L, "motivo", "PRUEBA", 1L, false);
        verifica("anular con DCXP en 3: pasa a 7", dTres.getEstadoDocumento() == 7L);
        verifica("un DCXP revertido no se toca", dSeis.getEstadoDocumento() == 6L && "revertido antes".equals(dSeis.getObservacion()));
        verifica("anular con el asiento activo: se anula una vez", registrada.anulaciones.size() == 1);

        Mundo sinDoc = new Mundo(activo);
        java.util.Map<String, Object> rs = sinDoc.facturas.anularFacturaCompra(77L, "motivo", "PRUEBA", 1L, false);
        verifica("sin DCXP: la respuesta no cambia", !rs.containsKey("documentosCxpAnulados") && "Factura de compra N° 001-100-000000099 anulada correctamente.".equals(rs.get("mensaje")));

        Mundo yaReversado = new Mundo(reversado);
        yaReversado.documento(10L, 2L);
        yaReversado.facturas.anularFacturaCompra(77L, "motivo", "PRUEBA", 1L, false);
        verifica("anular la factura con el asiento REVERSADO: no se reversa de nuevo", yaReversado.anulaciones.isEmpty() && yaReversado.asiento.getEstado() == (long) reversado);

        // ---- 3. el asiento queda con fecha y motivo, en los tres llamadores
        LocalDateTime antes = LocalDateTime.now();
        Mundo conta = new Mundo(activo);
        conta.documento(10L, 3L);
        conta.proceso.anularContabilidadDocumento(10L, "  cuenta equivocada  ", 1L);
        verifica("anular contabilidad: una anulacion", conta.anulaciones.size() == 1);
        if (conta.anulaciones.size() == 1) {
            Anulacion a = conta.anulaciones.get(0);
            verifica("anular contabilidad: estado anulado", a.estado == (long) anulado);
            verifica("anular contabilidad: fecha puesta antes de llegar a C17", a.fecha != null && !a.fecha.isBefore(antes));
            verifica("anular contabilidad: motivo del usuario", "cuenta equivocada".equals(a.motivo));
            verifica("anular contabilidad: usuario", "PRUEBA".equals(a.usuario));
        }

        Mundo sinMotivo = new Mundo(activo);
        sinMotivo.documento(10L, 3L);
        sinMotivo.proceso.anularContabilidadDocumento(10L, "   ", 1L);
        verifica("anular contabilidad sin motivo: motivo por defecto", sinMotivo.anulaciones.size() == 1
            && "Anulación de la contabilidad del documento cargado 10".equals(sinMotivo.anulaciones.get(0).motivo));

        Mundo largo = new Mundo(activo);
        largo.documento(10L, 3L);
        largo.proceso.anularContabilidadDocumento(10L, "x".repeat(1500), 1L);
        verifica("un motivo largo se corta a 1000", largo.anulaciones.size() == 1 && largo.anulaciones.get(0).motivo.length() == 1000);

        Mundo revertir = new Mundo(activo);
        revertir.documento(10L, 3L);
        revertir.proceso.revertirDocumento(10L, 1L);
        verifica("revertir: fecha y motivo", revertir.anulaciones.size() == 1 && revertir.anulaciones.get(0).fecha != null
            && "Reversión del documento cargado 10".equals(revertir.anulaciones.get(0).motivo));

        Mundo reembolso = new Mundo(activo);
        reembolso.documento(10L, 3L);
        reembolso.proceso.marcarReembolso(10L, true, 1L);
        verifica("marcar reembolso: fecha y motivo", reembolso.anulaciones.size() == 1 && reembolso.anulaciones.get(0).fecha != null
            && "Cambio de marca de reembolso del documento cargado 10".equals(reembolso.anulaciones.get(0).motivo));

        // ---- C17: un asiento ya reversado o anulado no se vuelve a procesar
        for (int estado : new int[] { reversado, anulado }) {
            Mundo m = new Mundo(estado);
            LocalDateTime fechaPrevia = LocalDateTime.of(2026, 1, 15, 9, 0);
            m.asiento.setFechaAnulacion(fechaPrevia);
            m.asiento.setMotivoAnulacion("motivo original");
            m.documento(10L, 3L);
            m.proceso.revertirDocumento(10L, 1L);
            verifica("asiento en estado " + estado + ": revertir no lo vuelve a anular ni a reversar", m.anulaciones.isEmpty());
            verifica("asiento en estado " + estado + ": conserva estado, fecha y motivo", m.asiento.getEstado() == (long) estado
                && fechaPrevia.equals(m.asiento.getFechaAnulacion()) && "motivo original".equals(m.asiento.getMotivoAnulacion()));
        }

        // ---- 4. anulacion completa desde la bandeja
        for (long estadoDcxp : new long[] { 7L, 2L, 3L }) {
            Mundo m = new Mundo(estadoDcxp == 3L ? activo : anulado);
            DocumentoCxp d = m.documento(10L, estadoDcxp);
            java.util.Map<String, Object> res = m.proceso.marcarDocumentoAnulado(10L, "la anulo el proveedor", 1L, false);
            String et = "anularDocumento con DCXP en " + estadoDcxp + " y factura viva";
            verifica(et + ": anula la factura", m.factura.getEstadoEmision() == 3L && "la anulo el proveedor".equals(m.factura.getMotivoAnulacion()));
            verifica(et + ": deja el DCXP en 7", d.getEstadoDocumento() == 7L);
            verifica(et + ": no es sinCambios", Boolean.FALSE.equals(res.get("sinCambios")));
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> c = (java.util.Map<String, Object>) res.get("comprobanteAnulado");
            verifica(et + ": dice que comprobante anulo", c != null && "FACTURA_COMPRA".equals(c.get("tipo"))
                && Long.valueOf(77L).equals(c.get("id")) && "001-100-000000099".equals(c.get("numero")));
            verifica(et + ": el asiento se anula solo si estaba activo", m.anulaciones.size() == (estadoDcxp == 3L ? 1 : 0));
        }

        Mundo todoAnulado = new Mundo(anulado);
        todoAnulado.factura.setEstadoEmision(3L);
        DocumentoCxp dTodo = todoAnulado.documento(10L, 7L);
        dTodo.setObservacion("la de antes");
        java.util.Map<String, Object> rTodo = todoAnulado.proceso.marcarDocumentoAnulado(10L, "otra vez", 1L, false);
        verifica("idempotente: sinCambios", Boolean.TRUE.equals(rTodo.get("sinCambios")) && !rTodo.containsKey("comprobanteAnulado"));
        verifica("idempotente: no graba ni pisa la observacion", !todoAnulado.llamadas.contains("save") && "la de antes".equals(dTodo.getObservacion()));

        for (long estadoDcxp : new long[] { 6L, 2L }) {
            Mundo m = new Mundo(anulado);
            m.facturaExiste = false;
            DocumentoCxp d = m.documento(10L, estadoDcxp);
            java.util.Map<String, Object> res = m.proceso.marcarDocumentoAnulado(10L, "motivo", 1L, false);
            verifica("DCXP en " + estadoDcxp + " con la fila borrada: se anula el documento sin comprobante",
                d.getEstadoDocumento() == 7L && !res.containsKey("comprobanteAnulado"));
        }

        // misma guarda de movimientos
        com.saa.model.cxp.AplicacionPagoCxp aplicacion = new com.saa.model.cxp.AplicacionPagoCxp();
        aplicacion.setId(55L);
        aplicacion.setTipoDocPago(Long.valueOf(com.saa.rubros.TipoDocPagoAplicacion.COBRO_DIRECTO + 1));
        aplicacion.setMontoAplicado(100.0);
        Mundo conPagos = new Mundo(activo);
        conPagos.aplicaciones.add(aplicacion);
        DocumentoCxp dPagos = conPagos.documento(10L, 7L);
        String mensajePagos = null;
        try {
            conPagos.proceso.marcarDocumentoAnulado(10L, "motivo", 1L, false);
        } catch (IncomeException e) {
            mensajePagos = e.getMessage();
        }
        verifica("con aplicaciones y sin cascada: rechaza con el texto de /fctc/anular", mensajePagos != null
            && mensajePagos.startsWith("No se puede anular la factura de compra 77: tiene 1 movimiento(s) relacionado(s) sin reversar:")
            && mensajePagos.contains("anularEnCascada=true"));
        verifica("con aplicaciones y sin cascada: la factura sigue viva y nada anulado", conPagos.factura.getEstadoEmision() == 2L
            && conPagos.anulaciones.isEmpty() && !conPagos.llamadas.contains("revertirAplicacion"));

        Mundo cascada = new Mundo(activo);
        cascada.aplicaciones.add(aplicacion);
        cascada.documento(10L, 7L);
        java.util.Map<String, Object> rCascada = cascada.proceso.marcarDocumentoAnulado(10L, "motivo", 1L, true);
        verifica("con anularEnCascada: reversa y anula", cascada.llamadas.contains("revertirAplicacion")
            && Integer.valueOf(1).equals(rCascada.get("movimientosReversados")) && cascada.factura.getEstadoEmision() == 3L);

        // pago programado vigente, por los dos endpoints
        com.saa.model.cxp.PagoProgramado pp = new com.saa.model.cxp.PagoProgramado();
        pp.setId(812L);
        pp.setEstado(1L);
        for (int via = 0; via < 2; via++) {
            Mundo m = new Mundo(activo);
            m.pagosProgramados.add(pp);
            m.documento(10L, 7L);
            String msg = null;
            try {
                if (via == 0) {
                    m.facturas.anularFacturaCompra(77L, "motivo", "PRUEBA", 1L, false);
                } else {
                    m.proceso.marcarDocumentoAnulado(10L, "motivo", 1L, true);
                }
            } catch (IncomeException e) {
                msg = e.getMessage();
            }
            String et = via == 0 ? "/fctc/anular" : "/anularDocumento con cascada";
            verifica(et + " con pago programado vigente: rechaza",
                "No se puede anular la factura de compra 77: tiene 1 pago(s) programado(s) vigente(s) [812 (estado 1)]. Anúlelos primero desde la bandeja de pagos.".equals(msg));
            verifica(et + " con pago programado vigente: nada anulado", m.factura.getEstadoEmision() == 2L && m.anulaciones.isEmpty());
        }

        // pagada por la bandeja: con el PGTR enlazado (la cascada va por revertirPagoConfirmado) y sin encontrarlo
        for (boolean loEncuentra : new boolean[] { true, false }) {
            com.saa.model.cxp.AplicacionPagoCxp abono = new com.saa.model.cxp.AplicacionPagoCxp();
            abono.setId(56L);
            abono.setTipoDocPago(Long.valueOf(com.saa.rubros.TipoDocPagoAplicacion.COBRO_DIRECTO));
            abono.setMontoAplicado(100.0);
            abono.setEstado(Long.valueOf(com.saa.rubros.EstadoAplicacionPago.REVERSADO + 1));
            com.saa.model.cxp.PagoProgramado confirmado = new com.saa.model.cxp.PagoProgramado();
            confirmado.setId(813L);
            confirmado.setEstado(Long.valueOf(com.saa.rubros.EstadoPagoProgramado.CONFIRMADO));
            confirmado.setAplicacion(abono);
            Mundo m = new Mundo(activo);
            m.pagosProgramados.add(confirmado);
            m.aplicaciones.add(abono);
            m.pagoDeLaAplicacion = loEncuentra ? confirmado : null;
            m.facturas.anularFacturaCompra(77L, "motivo", "PRUEBA", 1L, true);
            String et = "pagada por la bandeja con cascada" + (loEncuentra ? "" : ", PGTR no encontrado por aplicacion");
            verifica(et + ": se anula", m.factura.getEstadoEmision() == 3L);
            verifica(et + ": reversa por el camino que toca", m.llamadas.contains("revertirPagoConfirmado") == loEncuentra
                && m.llamadas.contains("revertirAplicacion") != loEncuentra);
        }

        // los otros tres tipos van a su propio servicio
        String[][] tipos = { { "NOTA_CREDITO_COMPRA", "anularNotaCreditoCompra" }, { "NOTA_DEBITO_COMPRA", "anularNotaDebitoCompra" },
            { "LIQUIDACION_COMPRA_COMPRA", "anularLiquidacionCompra" } };
        for (String[] t : tipos) {
            Mundo m = new Mundo(anulado);
            DocumentoCxp d = m.documento(10L, 7L);
            d.setTipoTablaDestino(t[0]);
            java.util.Map<String, Object> res = m.proceso.marcarDocumentoAnulado(10L, "motivo nc", 1L, true);
            verifica(t[0] + ": llama a " + t[1], m.llamadas.contains(t[1]) && !m.llamadas.contains("anularFacturaCompra"));
            verifica(t[0] + ": con el mismo motivo, usuario y cascada", m.ultimaAnulacionDeNota != null
                && "motivo nc".equals(m.ultimaAnulacionDeNota[1]) && "PRUEBA".equals(m.ultimaAnulacionDeNota[2])
                && Boolean.TRUE.equals(m.ultimaAnulacionDeNota[4]) && res.containsKey("comprobanteAnulado"));

            Mundo falla = new Mundo(anulado);
            falla.exitoDeLasNotas = false;
            DocumentoCxp df = falla.documento(10L, 2L);
            df.setTipoTablaDestino(t[0]);
            boolean lanzo = false;
            try {
                falla.proceso.marcarDocumentoAnulado(10L, "motivo", 1L, false);
            } catch (IncomeException e) {
                lanzo = "respuesta del servicio de la nota".equals(e.getMessage());
            }
            verifica(t[0] + ": si su servicio no anula, el DCXP no pasa a 7", lanzo && df.getEstadoDocumento() == 2L);

            Mundo conta2 = new Mundo(anulado);
            DocumentoCxp dc = conta2.documento(10L, 3L);
            dc.setTipoTablaDestino(t[0]);
            String msj = String.valueOf(conta2.proceso.anularContabilidadDocumento(10L, "motivo", 1L).get("mensaje"));
            verifica(t[0] + ": anular contabilidad no manda a Recontabilizar", msj.contains("no se puede recontabilizar") && !msj.contains("luego use Recontabilizar"));
        }

        // ---- 5. GET de casos rotos
        Mundo lista = new Mundo(anulado);
        DocumentoCxp roto = lista.documento(1839L, 7L);
        roto.setObservacion("ANULADO: boton viejo");
        List<java.util.Map<String, Object>> filas = lista.proceso.listarAnuladosConComprobanteVivo();
        verifica("GET: sale el 7 con la factura viva", filas.size() == 1 && Long.valueOf(1839L).equals(filas.get(0).get("idDocumentoCxp"))
            && Long.valueOf(77L).equals(filas.get(0).get("idComprobante")) && "001-100-000000099".equals(filas.get(0).get("numero")));
        verifica("GET: no escribe", !lista.llamadas.contains("save") && !lista.llamadas.contains("persist") && !lista.llamadas.contains("merge"));
        lista.factura.setEstadoEmision(3L);
        verifica("GET: no sale con la factura anulada", lista.proceso.listarAnuladosConComprobanteVivo().isEmpty());
        lista.factura.setEstadoEmision(2L);
        lista.facturaExiste = false;
        verifica("GET: no sale ni falla con la fila borrada", lista.proceso.listarAnuladosConComprobanteVivo().isEmpty());

        notasYLiquidacion();

        salida.println("AnularFacturaCompraPruebas: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
