package com.saa.ejb.cnt.service;

import java.util.HashMap;
import java.util.Map;

import com.saa.ejb.cnt.service.dto.LoteNovedades;
import com.saa.ejb.cnt.service.dto.ResultadoNovedadAutomatica;
import com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica;

/** C25-auto: idempotencia, falla que no tumba el flujo y propiedad apagada. Pruebas puras (almacen en memoria), sin framework: sale con codigo 1 si falla. */
public class ReglaNovedadAutomaticaPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    /** Almacen en memoria: llave empresa/mes/modulo/codigo -> [id, archivo]. */
    private static final class Memoria implements ReglaNovedadAutomatica.Almacen {
        final Map<String, Object[]> filas = new HashMap<String, Object[]>();
        int creaciones = 0;
        int busquedas = 0;
        boolean fallaAlCrear = false;
        long siguiente = 100L;

        private static String llave(Long e, int a, int m, String mo, String c) {
            return e + "/" + a + "-" + m + "/" + mo + "/" + c;
        }

        @Override
        public ReglaNovedadAutomatica.Existente buscar(Long idEmpresa, int anio, int mes, String modulo, String codigo) {
            busquedas++;
            Object[] f = filas.get(llave(idEmpresa, anio, mes, modulo, codigo));
            return f == null ? null : new ReglaNovedadAutomatica.Existente((Long) f[0], (String) f[1]);
        }

        @Override
        public Long crear(Long idEmpresa, String usuario, LoteNovedades lote) throws Exception {
            if (fallaAlCrear) {
                throw new Exception("usuario no válido");
            }
            creaciones++;
            LoteNovedades.Novedad n = lote.getNovedades().get(0);
            int anio = Integer.parseInt(lote.getMes().substring(0, 4));
            int mes = Integer.parseInt(lote.getMes().substring(5, 7));
            filas.put(llave(idEmpresa, anio, mes, n.getModulo(), n.getCodigo()), new Object[] { siguiente, n.getArchivo() });
            return siguiente++;
        }
    }

    private static SolicitudNovedadAutomatica pedido(String clave) {
        SolicitudNovedadAutomatica s = new SolicitudNovedadAutomatica();
        s.setIdEmpresa(1236L);
        s.setAnio(2026);
        s.setMes(7);
        s.setModulo("CREDITO");
        s.setTipo("CONFIRMACION");
        s.setArea("CONTABILIDAD");
        s.setTitulo("Excepción del cierre de cartera 2026-07");
        s.setTexto("TOPE DEL NETEO ⑥ EXCEPTUADO por un usuario: residuo 120.50 sobre el tope 100. Motivo: verificado.");
        s.setPrefijoCodigo("N4B");
        s.setClaveIdempotencia(clave);
        s.setReferenciaManual("corrida 777");
        s.setUsuario("USUARIO1");
        s.getAsientos().add(55L);
        s.getFuentes().add("Corrida de cierre de cartera 777");
        return s;
    }

    public static void main(String[] args) {
        System.out.println("(a) propiedad apagada = como hoy (no se hace nada)");
        System.clearProperty(ReglaNovedadAutomatica.PROPIEDAD);
        verifica("por defecto esta apagada", !ReglaNovedadAutomatica.activa());
        final Memoria m0 = new Memoria();
        ResultadoNovedadAutomatica off = ReglaNovedadAutomatica.ejecutarSeguro(pedido("N4B:corrida:777"), ReglaNovedadAutomatica.activa(), () -> ReglaNovedadAutomatica.crearIdempotente(pedido("N4B:corrida:777"), m0));
        verifica("apagada: resultado desactivada, sin mensaje", off.isDesactivada() && off.getMensaje().isEmpty() && !off.hayNovedad());
        verifica("apagada: el almacen ni se toca", m0.busquedas == 0 && m0.creaciones == 0);
        System.setProperty(ReglaNovedadAutomatica.PROPIEDAD, "true");
        verifica("encendida con true", ReglaNovedadAutomatica.activa());
        System.clearProperty(ReglaNovedadAutomatica.PROPIEDAD);

        System.out.println("(b) idempotencia: la misma clave no crea una segunda");
        final Memoria m = new Memoria();
        SolicitudNovedadAutomatica s = pedido("N4B:corrida:777");
        ResultadoNovedadAutomatica r1 = ReglaNovedadAutomatica.ejecutarSeguro(s, true, () -> ReglaNovedadAutomatica.crearIdempotente(s, m));
        ResultadoNovedadAutomatica r2 = ReglaNovedadAutomatica.ejecutarSeguro(s, true, () -> ReglaNovedadAutomatica.crearIdempotente(s, m));
        ResultadoNovedadAutomatica r3 = ReglaNovedadAutomatica.ejecutarSeguro(s, true, () -> ReglaNovedadAutomatica.crearIdempotente(s, m));
        verifica("la primera crea", r1.isCreada() && r1.getIdNovedad() != null);
        verifica("la segunda y la tercera (reintento, re-proceso) devuelven la misma sin crear", r2.isYaExistia() && r3.isYaExistia() && !r2.isCreada()
                && r2.getIdNovedad().equals(r1.getIdNovedad()) && r3.getIdNovedad().equals(r1.getIdNovedad()));
        verifica("una sola creacion en el almacen", m.creaciones == 1 && m.filas.size() == 1);
        ResultadoNovedadAutomatica otra = ReglaNovedadAutomatica.ejecutarSeguro(s, true, () -> ReglaNovedadAutomatica.crearIdempotente(pedido("N4B:corrida:778"), m));
        verifica("otra clave (otra corrida) crea otra novedad", otra.isCreada() && m.creaciones == 2);

        System.out.println("(c) el codigo y la huella");
        String c1 = ReglaNovedadAutomatica.codigoDe("N4B", "N4B:corrida:777");
        verifica("el codigo es estable y de hasta 10 caracteres", c1.equals(ReglaNovedadAutomatica.codigoDe("N4B", "N4B:corrida:777")) && c1.length() <= 10 && c1.startsWith("N4B"));
        verifica("claves distintas, codigos distintos", !c1.equals(ReglaNovedadAutomatica.codigoDe("N4B", "N4B:corrida:778")));
        verifica("la huella lleva AUTO: y cabe en archivo (100)", ReglaNovedadAutomatica.huellaDe("x").startsWith("AUTO:") && ReglaNovedadAutomatica.huellaDe("x").length() <= 100);

        System.out.println("(d) un codigo ocupado por una novedad AJENA no se toca");
        final Memoria mc = new Memoria();
        mc.filas.put(Memoria.llave(1236L, 2026, 7, "CREDITO", c1), new Object[] { 9L, "OTRA-COSA" });
        ResultadoNovedadAutomatica col = ReglaNovedadAutomatica.ejecutarSeguro(s, true, () -> ReglaNovedadAutomatica.crearIdempotente(s, mc));
        verifica("colision: no creada, con el codigo para abrirla a mano", !col.hayNovedad() && col.getMensaje().contains("no creada") && col.getMensaje().contains("corrida 777"));
        verifica("y no se creo nada", mc.creaciones == 0);

        System.out.println("(e) una falla NO tumba el flujo");
        final Memoria mf = new Memoria();
        mf.fallaAlCrear = true;
        ResultadoNovedadAutomatica fallo = ReglaNovedadAutomatica.ejecutarSeguro(s, true, () -> ReglaNovedadAutomatica.crearIdempotente(s, mf));
        verifica("no lanza; dice «novedad C25 no creada: …; ábrala a mano con el código corrida 777»",
                !fallo.hayNovedad() && fallo.getMensaje().startsWith("novedad C25 no creada: usuario no válido") && fallo.getMensaje().contains("ábrala a mano con el código corrida 777"));
        ResultadoNovedadAutomatica boom = ReglaNovedadAutomatica.ejecutarSeguro(s, true, () -> {
            throw new IllegalStateException("EJBTransactionRolledbackException");
        });
        verifica("una excepcion de runtime tampoco sale", !boom.hayNovedad() && boom.getMensaje().contains("EJBTransactionRolledbackException"));
        ResultadoNovedadAutomatica nulo = ReglaNovedadAutomatica.ejecutarSeguro(s, true, () -> null);
        verifica("un resultado nulo se vuelve «no creada»", nulo.getMensaje().contains("no creada"));

        System.out.println("(f) validaciones del pedido (no lanzan: dicen que no se creo)");
        SolicitudNovedadAutomatica sinClave = pedido("");
        verifica("sin clave de idempotencia", ReglaNovedadAutomatica.validar(sinClave) != null);
        SolicitudNovedadAutomatica malModulo = pedido("k");
        malModulo.setModulo("OTRO");
        verifica("modulo fuera del catalogo", ReglaNovedadAutomatica.validar(malModulo) != null);
        SolicitudNovedadAutomatica malMes = pedido("k");
        malMes.setMes(13);
        verifica("mes 13", ReglaNovedadAutomatica.validar(malMes) != null);
        SolicitudNovedadAutomatica sinUsuario = pedido("k");
        sinUsuario.setUsuario(null);
        verifica("sin usuario", ReglaNovedadAutomatica.validar(sinUsuario) != null);
        final Memoria mv = new Memoria();
        ResultadoNovedadAutomatica inval = ReglaNovedadAutomatica.ejecutarSeguro(sinClave, true, () -> ReglaNovedadAutomatica.crearIdempotente(sinClave, mv));
        verifica("un pedido invalido no toca el almacen", !inval.hayNovedad() && mv.busquedas == 0 && inval.getMensaje().contains("no creada"));
        verifica("un pedido valido pasa", ReglaNovedadAutomatica.validar(pedido("k")) == null);

        System.out.println("(g) el lote que se manda al seguimiento");
        LoteNovedades lote = ReglaNovedadAutomatica.armaLote(s);
        LoteNovedades.Novedad n = lote.getNovedades().get(0);
        verifica("una novedad, mes AAAA-MM, version 1, la empresa", lote.getNovedades().size() == 1 && "2026-07".equals(lote.getMes()) && lote.getVersion() == 1L && lote.getEmpresa() == 1236L);
        verifica("modulo, tipo, area, codigo y huella", "CREDITO".equals(n.getModulo()) && "CONFIRMACION".equals(n.getTipoRespuesta()) && "CONTABILIDAD".equals(n.getArea())
                && n.getCodigo().equals(c1) && n.getArchivo().equals(ReglaNovedadAutomatica.huellaDe("N4B:corrida:777")));
        verifica("un requerimiento (no INFORMATIVA) y el asiento vinculado", n.getRequerimientos().size() == 1 && "CONFIRMACION".equals(n.getRequerimientos().get(0).getTipo())
                && n.getAsientos().size() == 1 && n.getAsientos().get(0).getAsnt() == 55L);
        SolicitudNovedadAutomatica info = pedido("k2");
        info.setTipo("INFORMATIVA");
        verifica("INFORMATIVA no lleva requerimientos", ReglaNovedadAutomatica.armaLote(info).getNovedades().get(0).getRequerimientos().isEmpty());

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
