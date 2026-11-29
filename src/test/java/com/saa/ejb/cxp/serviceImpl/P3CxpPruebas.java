package com.saa.ejb.cxp.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;

import com.saa.model.cxp.FacturaCompra;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoEmisionFacturaCompra;

/**
 * P3-e2, rama cxp/tsr: G05 (factura de compra por numero sin las anuladas), G11 (descripciones por BYTES) y G04 (aviso de los valores de terceros).
 * Sin base ni framework. Correr: {@code sh tools/pruebas/correr-pruebas-p3cxp.sh}.
 */
public class P3CxpPruebas {

    private static int fallos = 0;
    private static int pruebas = 0;

    private static void verifica(String nombre, boolean condicion) {
        pruebas++;
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    static Object estatico(String clase, String metodo, Class<?>[] tipos, Object... args) throws Throwable {
        Method m = Class.forName(clase).getDeclaredMethod(metodo, tipos);
        m.setAccessible(true);
        try {
            return m.invoke(null, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    static Object proxy(Class<?> tipo, java.util.function.BiFunction<String, Object[], Object> f) {
        return Proxy.newProxyInstance(P3CxpPruebas.class.getClassLoader(), new Class<?>[] { tipo }, (p, m, a) -> {
            if (m.getName().equals("toString")) return "Falso";
            if (m.getName().equals("hashCode")) return 1;
            if (m.getName().equals("equals")) return p == a[0];
            return f.apply(m.getName(), a == null ? new Object[0] : a);
        });
    }

    // ------------------------------------------------------------------ G05

    static FacturaCompra factura(String numero, Long estado, Long estadoEmision) {
        FacturaCompra f = new FacturaCompra();
        f.setNumero(numero);
        f.setEstado(estado);
        f.setEstadoEmision(estadoEmision);
        return f;
    }

    static void g05() throws Throwable {
        System.out.println("(G05) selectFacturaByNumero sin las anuladas");
        Class<?> dao = Class.forName("com.saa.ejb.cxp.daoImpl.AplicacionPagoCxpDaoServiceImpl");
        String jpql = (String) estatico(dao.getName(), "jpqlFacturaByNumero", new Class<?>[] { boolean.class, boolean.class }, true, true);
        verifica("el JPQL filtra estado = :activo", jpql.contains("f.estado = :activo"));
        verifica("y estadoEmision nulo o distinto de :anulada (el criterio de selectCarteraFacturasCompra)", jpql.contains("(f.estadoEmision is null or f.estadoEmision <> :anulada)"));
        verifica("sin el 3 suelto en la consulta", !jpql.matches("(?s).*<>\\s*3\\b.*"));
        verifica("con titular y empresa pide los dos parametros", jpql.contains(":idTitular") && jpql.contains(":idEmpresa"));
        String sinFiltros = (String) estatico(dao.getName(), "jpqlFacturaByNumero", new Class<?>[] { boolean.class, boolean.class }, false, false);
        verifica("sin titular ni empresa no los pide, pero el filtro de vigente queda", !sinFiltros.contains(":idTitular") && !sinFiltros.contains(":idEmpresa")
                && sinFiltros.contains(":anulada"));
        verifica("el rubro nuevo vale 3 (ANULADA)", EstadoEmisionFacturaCompra.ANULADA == 3L);

        // Caso anulada + vigente con el mismo numero: un EntityManager falso que aplica los filtros de la consulta segun lo que el JPQL pide.
        List<FacturaCompra> tabla = new ArrayList<>();
        tabla.add(factura("001-001-000000123", Long.valueOf(Estado.ACTIVO), 3L));   // anulada
        tabla.add(factura("001-001-000000123", Long.valueOf(Estado.ACTIVO), null)); // vigente
        tabla.add(factura("001-001-000000123", Long.valueOf(Estado.INACTIVO), null)); // inactiva
        Object dao1 = Class.forName(dao.getName()).getDeclaredConstructor().newInstance();
        Field em = dao1.getClass().getDeclaredField("em");
        em.setAccessible(true);
        em.set(dao1, proxy(jakarta.persistence.EntityManager.class, (n, a) -> {
            if (!n.equals("createQuery")) return null;
            String q = (String) a[0];
            Map<String, Object> params = new HashMap<>();
            return proxy(jakarta.persistence.Query.class, (n2, a2) -> {
                if (n2.equals("setParameter")) { params.put((String) a2[0], a2[1]); return null; }
                if (n2.equals("getResultList")) {
                    List<FacturaCompra> r = new ArrayList<>();
                    for (FacturaCompra f : tabla) {
                        if (!f.getNumero().replace("-", "").equals(params.get("numero"))) continue;
                        if (q.contains(":activo") && !params.get("activo").equals(f.getEstado())) continue;
                        if (q.contains(":anulada") && f.getEstadoEmision() != null && f.getEstadoEmision().equals(params.get("anulada"))) continue;
                        r.add(f);
                    }
                    return r;
                }
                return null;
            });
        }));
        @SuppressWarnings("unchecked")
        List<FacturaCompra> r = (List<FacturaCompra>) dao1.getClass().getMethod("selectFacturaByNumero", String.class, Long.class, Long.class)
                .invoke(dao1, "001001000000123", null, null);
        verifica("anulada + vigente (+ una inactiva) con el mismo numero: devuelve SOLO la vigente (ya no «mas de una factura»)", r.size() == 1
                && r.get(0).getEstadoEmision() == null && Long.valueOf(Estado.ACTIVO).equals(r.get(0).getEstado()));
        tabla.remove(1);
        @SuppressWarnings("unchecked")
        List<FacturaCompra> r2 = (List<FacturaCompra>) dao1.getClass().getMethod("selectFacturaByNumero", String.class, Long.class, Long.class)
                .invoke(dao1, "001001000000123", null, null);
        verifica("si solo hay una anulada (y una inactiva): no devuelve ninguna, y ninguno aplica contra una anulada", r2.isEmpty());
    }

    // ------------------------------------------------------------------ G11

    static void g11() throws Throwable {
        System.out.println("(G11) descripciones por BYTES");
        String mov = "com.saa.ejb.tsr.serviceImpl.MovimientoBancoServiceImpl";
        String corta = "Pago proveedor: ELECTRICA SA";
        verifica("lo que cabe queda igual (la misma cadena)", estatico(mov, "ajustaDescripcion", new Class<?>[] { String.class }, corta) == corta);
        verifica("nulo queda nulo", estatico(mov, "ajustaDescripcion", new Class<?>[] { String.class }, (Object) null) == null);
        StringBuilder sb = new StringBuilder("Pago proveedor: ");
        while (sb.length() < 400) sb.append("MÚÑOZ ÁLVAREZ ñoño áéíóú; ");
        String larga = sb.toString();
        String cortada = (String) estatico(mov, "ajustaDescripcion", new Class<?>[] { String.class }, larga);
        int bytes = cortada.getBytes(StandardCharsets.UTF_8).length;
        verifica("con tildes: queda en <= 200 BYTES (" + bytes + ") y termina en «...»", bytes <= 200 && bytes > 190 && cortada.endsWith("..."));
        verifica("sin partir un caracter multibyte", new String(cortada.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8).equals(cortada) && cortada.indexOf('�') < 0);
        verifica("cortar por caracteres a 200 (lo de antes) pasaba de 200 bytes", larga.substring(0, 200).getBytes(StandardCharsets.UTF_8).length > 200);
        String justo = "x".repeat(200);
        verifica("justo en 200 bytes no se corta", estatico(mov, "ajustaDescripcion", new Class<?>[] { String.class }, justo) == justo);

        String parser = "com.saa.ejb.tsr.parser.AbstractExcelStatementParser";
        String concepto = "TRANSFERENCIA Ñandú " + "ó".repeat(400);
        String c2 = (String) estatico(parser, "descripcionDeExtracto", new Class<?>[] { String.class }, concepto);
        verifica("extracto: DEXBDSCR por bytes (<= 500) y termina en «...»", c2.getBytes(StandardCharsets.UTF_8).length <= 500 && c2.endsWith("..."));
        String ok = "PAGO 123";
        verifica("extracto: lo que cabe queda igual", estatico(parser, "descripcionDeExtracto", new Class<?>[] { String.class }, ok) == ok);
    }

    // ------------------------------------------------------------------ G04

    static Document xml(String campos) throws Exception {
        String x = "<factura><infoAdicional>" + campos + "</infoAdicional></factura>";
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new java.io.ByteArrayInputStream(x.getBytes(StandardCharsets.UTF_8)));
    }

    @SuppressWarnings("unchecked")
    static List<Object[]> leer(Document d, List<String> avisos) throws Throwable {
        Object s = Class.forName("com.saa.ejb.cxp.serviceImpl.ProcesoCargaDocumentosServiceImpl").getDeclaredConstructor().newInstance();
        Method m = s.getClass().getDeclaredMethod("leerValoresTerceros", Document.class, List.class);
        m.setAccessible(true);
        try {
            return (List<Object[]>) m.invoke(s, d, avisos);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    static void g04() throws Throwable {
        System.out.println("(G04) aviso cuando no se leen los terceros");
        List<String> av = new ArrayList<>();
        List<Object[]> v = leer(xml("<campoAdicional nombre=\"CONTRIBUCION BOMBEROS\">2.41</campoAdicional><campoAdicional nombre=\"TASA BASURA\">3,50</campoAdicional>"), av);
        verifica("valores bien formados: se leen y no hay aviso", v.size() == 2 && av.isEmpty());

        av = new ArrayList<>();
        v = leer(xml("<campoAdicional nombre=\"CONTRIBUCION BOMBEROS\">$ 2,41</campoAdicional>"), av);
        verifica("«$ 2,41»: da 0, se pierde y AVISA con el campo y el texto", v.isEmpty() && av.size() == 1 && av.get(0).contains("CONTRIBUCION BOMBEROS") && av.get(0).contains("$ 2,41"));

        av = new ArrayList<>();
        v = leer(xml("<campoAdicional nombre=\"TASA BASURA\">1.234,56</campoAdicional>"), av);
        verifica("«1.234,56»: AVISA", v.isEmpty() && av.size() == 1 && av.get(0).contains("1.234,56"));

        av = new ArrayList<>();
        v = leer(xml("<campoAdicional nombre=\"TASA BASURA\">0.00</campoAdicional><campoAdicional nombre=\"BOMBEROS\"></campoAdicional>"), av);
        verifica("un cero legitimo (0.00) o un campo vacio: no avisa", v.isEmpty() && av.isEmpty());

        av = new ArrayList<>();
        v = leer(xml("<campoAdicional nombre=\"FORMA DE PAGO TERCEROS BOMBEROS\">5.00</campoAdicional><campoAdicional nombre=\"OTRO\">$ 9</campoAdicional>"), av);
        verifica("«forma de pago» y los campos que no son BOMBERO/BASURA no avisan", v.isEmpty() && av.isEmpty());

        av = new ArrayList<>();
        v = leer(null, av);
        verifica("el catch: un documento nulo/roto AVISA con el motivo y no lanza", v.isEmpty() && av.size() == 1 && av.get(0).startsWith("No se pudieron leer los valores de terceros"));

        verifica("sin la lista de avisos tambien funciona (compatibilidad)", leer(xml("<campoAdicional nombre=\"BASURA\">$ 2,41</campoAdicional>"), null).isEmpty());

        String sinDetalle = (String) estatico("com.saa.ejb.cxp.serviceImpl.ProcesoCargaDocumentosServiceImpl", "avisoTercerosSinDetalle", new Class<?>[] { int.class }, 2);
        verifica("valores pero sin detalle de productos: aviso con la cantidad", sinDetalle.contains("2 valor(es) de terceros") && sinDetalle.contains("no tiene detalle de productos"));

        String cls = "com.saa.ejb.cxp.serviceImpl.ProcesoCargaDocumentosServiceImpl";
        Class<?>[] t = { String.class, Object.class };
        String sustento = "Sustento tributario (codSustento) sin resolver: La factura 7 quedo sin codSustento";
        String conc = (String) estatico(cls, "observacionConAvisoTerceros", t, sustento, "El campo X se leyo como 0");
        verifica("la concatenacion NO pisa el aviso del sustento", conc.startsWith(sustento) && conc.contains(" | Valores de terceros: El campo X se leyo como 0"));
        verifica("sin aviso de terceros la observacion queda igual", estatico(cls, "observacionConAvisoTerceros", t, sustento, null) == sustento);
        verifica("sin observacion previa: solo el aviso de terceros", "Valores de terceros: aviso".equals(estatico(cls, "observacionConAvisoTerceros", t, null, "aviso")));
        String enorme = "ñ".repeat(1500);
        String trunc = (String) estatico(cls, "observacionConAvisoTerceros", t, sustento, enorme);
        verifica("truncada por BYTES a 2000 (DCXPOBSR), termina en «...»", trunc.getBytes(StandardCharsets.UTF_8).length <= 2000 && trunc.endsWith("...") && trunc.startsWith(sustento));
    }

    public static void main(String[] args) throws Throwable {
        g05();
        g11();
        g04();
        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
