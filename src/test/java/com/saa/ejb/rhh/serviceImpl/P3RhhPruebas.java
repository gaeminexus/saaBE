package com.saa.ejb.rhh.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.rhh.dao.ConfiguracionNominaDaoService;
import com.saa.ejb.rhh.service.dto.SugerenciasCuentaLiquidacionExterna;
import com.saa.ejb.rhh.service.dto.SugerenciasCuentaLiquidacionExterna.CuentaSugerida;
import com.saa.ejb.rpr.util.TextoBytes;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.rhh.ConfiguracionNomina;
import com.saa.rubros.RhhLineaAsiento;

/**
 * P3-e2, rama rhh: H06 (recorte por BYTES en la carga historica de nomina y de documentos) y H05 puntos 1 y 2 (linea de plantilla nueva y cuenta
 * sugerida por plantilla para la liquidacion de ex trabajadores). Sin base ni framework. Correr: {@code sh tools/pruebas/correr-pruebas-p3rhh.sh}.
 */
public class P3RhhPruebas {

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

    static int bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length;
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

    // ---------------------------------------------------------------- H06

    static void h06() throws Throwable {
        System.out.println("(H06) TextoBytes.truncarBytesSinSufijo y recortar por bytes");
        String nombre = "MÚÑOZ ÁLVAREZ ".repeat(20);   // muchas tildes: mas bytes que caracteres
        String sin = TextoBytes.truncarBytesSinSufijo(nombre, 100);
        verifica("sin sufijo: queda en <= 100 bytes (" + bytes(sin) + ") y NO termina en «...»", bytes(sin) <= 100 && bytes(sin) >= 98 && !sin.endsWith("..."));
        verifica("sin sufijo: es el inicio del texto original (solo se corta la cola)", nombre.startsWith(sin));
        verifica("sin sufijo: no parte un caracter multibyte", new String(sin.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8).equals(sin) && sin.indexOf('\uFFFD') < 0);
        String con = TextoBytes.truncarBytes(nombre, 100);
        verifica("con sufijo (el normal): <= 100 bytes y termina en «...»", bytes(con) <= 100 && con.endsWith("..."));
        String cabe = "GARCÍA PÉREZ";
        verifica("lo que cabe queda identico, con y sin sufijo (la misma cadena)", TextoBytes.truncarBytesSinSufijo(cabe, 100) == cabe && TextoBytes.truncarBytes(cabe, 100) == cabe);
        verifica("nulo queda nulo", TextoBytes.truncarBytesSinSufijo(null, 10) == null);
        verifica("justo en el limite no se corta", "x".repeat(100).equals(TextoBytes.truncarBytesSinSufijo("x".repeat(100), 100)));
        String emojis = "😀".repeat(50);
        String ce = TextoBytes.truncarBytesSinSufijo(emojis, 10);
        verifica("caracteres de 4 bytes: no se parte el par sustituto (8 bytes = 2 emojis)", bytes(ce) == 8 && ce.codePoints().allMatch(cp -> cp == 0x1F600));
        verifica("cortar por caracteres a 100 (lo de antes) pasaba de 100 bytes", nombre.substring(0, 100).getBytes(StandardCharsets.UTF_8).length > 100);

        for (String clase : new String[] { "com.saa.ejb.historico.serviceImpl.CargaHistoricaNominaPasoServiceImpl",
            "com.saa.ejb.historico.serviceImpl.CargaHistoricaDocumentoServiceImpl" }) {
            String corto = clase.substring(clase.lastIndexOf('.') + 1).replace("ServiceImpl", "");
            Class<?>[] t = { String.class, int.class };
            String obs = "Carga historica " + "ñ".repeat(600);
            String r = (String) estatico(clase, "recortar", t, obs, 500);
            verifica(corto + ".recortar: mide en BYTES (<= 500) y termina en «...»", bytes(r) <= 500 && r.endsWith("..."));
            String fits = "Carga historica 2025-07";
            verifica(corto + ".recortar: lo que hoy cabe queda identico", estatico(clase, "recortar", t, fits, 500) == fits);
            verifica(corto + ".recortar: nulo queda nulo", estatico(clase, "recortar", t, null, 500) == null);
            String n = (String) estatico(clase, "recortarSinSufijo", t, nombre, 100);
            verifica(corto + ".recortarSinSufijo: <= 100 bytes y sin «...»", bytes(n) <= 100 && !n.endsWith("..."));
        }

        // La guarda de idempotencia de las planillas: like %traza comprobante N% sobre la observacion truncada a 1900. Con el texto que cabe no cambia.
        String clase = "com.saa.ejb.historico.serviceImpl.CargaHistoricaNominaPasoServiceImpl";
        String traza = "Carga historica PRDN 2025-07 | pago planilla IESS PL-001";
        String guardada = (String) estatico(clase, "recortar", new Class<?>[] { String.class, int.class }, traza + " comprobante 123456", 1900);
        verifica("idempotencia: la observacion guardada sigue conteniendo «traza comprobante N» (el like encuentra lo mismo que antes)", guardada.contains(traza + " comprobante 123456")
                && guardada.equals(traza + " comprobante 123456"));
    }

    // ---------------------------------------------------------------- H05 (1) y (2)

    static Object falso(Class<?> tipo, java.util.function.BiFunction<String, Object[], Object> f) {
        return Proxy.newProxyInstance(P3RhhPruebas.class.getClassLoader(), new Class<?>[] { tipo }, (p, m, a) -> {
            if (m.getName().equals("toString")) return "Falso";
            if (m.getName().equals("hashCode")) return 1;
            if (m.getName().equals("equals")) return p == a[0];
            return f.apply(m.getName(), a == null ? new Object[0] : a);
        });
    }

    static DetallePlantilla linea(long idCuenta, String cuenta, String nombre) {
        PlanCuenta pc = new PlanCuenta();
        pc.setCodigo(idCuenta);
        pc.setCuentaContable(cuenta);
        pc.setNombre(nombre);
        DetallePlantilla d = new DetallePlantilla();
        d.setPlanCuenta(pc);
        return d;
    }

    /** El servicio con una plantilla de liquidacion falsa: lineas por alterno (la cuenta se inventa en la prueba, NO sale del codigo). */
    static SugerenciasCuentaLiquidacionExterna sugerir(Long plantillaLiquidacion, Long marcadora, Map<Integer, DetallePlantilla> lineas) throws Throwable {
        Object s = Class.forName("com.saa.ejb.rhh.serviceImpl.CuentaSugeridaLiquidacionExternaServiceImpl").getDeclaredConstructor().newInstance();
        poner(s, "configuracionNominaDaoService", falso(ConfiguracionNominaDaoService.class, (n, a) -> {
            if (!n.equals("selectByEmpresa")) return null;
            if (plantillaLiquidacion == null && marcadora == null) return null;
            ConfiguracionNomina c = new ConfiguracionNomina();
            c.setPlantillaLiquidacion(plantillaLiquidacion);
            c.setCuentaMarcadora(marcadora);
            return c;
        }));
        poner(s, "plantillaService", falso(PlantillaService.class, (n, a) -> n.equals("codigoByAlterno") ? Long.valueOf(500L + ((Integer) a[0]).longValue()) : null));
        poner(s, "detallePlantillaDaoService", falso(DetallePlantillaDaoService.class, (n, a) -> {
            if (!n.equals("selectByPlantillaYAuxiliar")) return null;
            return lineas.get(a[1]);
        }));
        Method m = s.getClass().getMethod("sugerir", Long.class);
        return (SugerenciasCuentaLiquidacionExterna) m.invoke(s, 1236L);
    }

    static void poner(Object o, String campo, Object valor) throws Exception {
        Field f = o.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(o, valor);
    }

    static CuentaSugerida de(SugerenciasCuentaLiquidacionExterna r, int tipo) {
        return r.getSugerencias().stream().filter(c -> c.getTipoConcepto() == tipo).findFirst().orElse(null);
    }

    static void h05() throws Throwable {
        System.out.println("(H05) la linea nueva y la cuenta sugerida por plantilla");
        verifica("la linea nueva vale 46 (libre: la plantilla del rubro 214 va de 1-7, 10-19, 30-35, 40-45, 50-51, 60-63, 70 y 90)",
                RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR == 46);
        java.util.Set<Integer> usados = new java.util.HashSet<>();
        boolean sinChoque = true;
        for (Field f : RhhLineaAsiento.class.getFields()) {
            if (f.getType() != int.class) continue;
            sinChoque &= usados.add(f.getInt(null));
        }
        verifica("ningun alterno de RhhLineaAsiento se repite (la nueva no choca)", sinChoque);

        Map<Integer, DetallePlantilla> todas = new HashMap<>();
        todas.put(RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR, linea(9001L, "CTA-ANTERIOR", "PROVISION ANTERIOR"));
        todas.put(RhhLineaAsiento.GASTO_DESAHUCIO, linea(9002L, "CTA-DESAHUCIO", "GASTO DESAHUCIO"));
        todas.put(RhhLineaAsiento.GASTO_DESPIDO_INTEMPESTIVO, linea(9003L, "CTA-DESPIDO", "GASTO DESPIDO"));
        // las provisiones del personal ACTIVO (40, 41, 42) tambien estan configuradas: NO deben sugerirse para los conceptos 2, 3 y 4
        todas.put(RhhLineaAsiento.PROVISION_DECIMO_TERCERO_POR_PAGAR, linea(9010L, "CTA-ACTIVO-13", "PROV 13"));
        todas.put(RhhLineaAsiento.PROVISION_DECIMO_CUARTO_POR_PAGAR, linea(9011L, "CTA-ACTIVO-14", "PROV 14"));
        todas.put(RhhLineaAsiento.PROVISION_VACACIONES_POR_PAGAR, linea(9012L, "CTA-ACTIVO-VAC", "PROV VAC"));
        SugerenciasCuentaLiquidacionExterna r = sugerir(166L, 9678L, todas);
        verifica("con la linea configurada: los conceptos 2, 3 y 4 van a la linea nueva", de(r, 2) != null && de(r, 3) != null && de(r, 4) != null
                && de(r, 2).getIdPlanCuenta() == 9001L && de(r, 3).getIdPlanCuenta() == 9001L && de(r, 4).getIdPlanCuenta() == 9001L
                && "CTA-ANTERIOR".equals(de(r, 3).getCuentaContable()) && de(r, 4).getLineaPlantilla() == 46);
        verifica("y NUNCA a las provisiones del personal activo (lineas 40, 41 y 42)", r.getSugerencias().stream().noneMatch(c -> c.getCuentaContable().startsWith("CTA-ACTIVO")));
        verifica("desahucio (6) y despido (7) van a sus lineas de gasto", de(r, 6) != null && "CTA-DESAHUCIO".equals(de(r, 6).getCuentaContable())
                && de(r, 7) != null && "CTA-DESPIDO".equals(de(r, 7).getCuentaContable()));
        verifica("los demas conceptos no tienen sugerencia (1, 5, 8-11, 20-25)", r.getSugerencias().stream().allMatch(c -> java.util.List.of(2, 3, 4, 6, 7).contains(c.getTipoConcepto())));
        verifica("con todo configurado no hay avisos", r.getAvisos().isEmpty());

        Map<Integer, DetallePlantilla> sinLinea = new HashMap<>(todas);
        sinLinea.remove(RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR);
        SugerenciasCuentaLiquidacionExterna r2 = sugerir(166L, 9678L, sinLinea);
        verifica("SIN la linea configurada: 2, 3 y 4 quedan sin sugerencia (vacio, no un numero inventado)", de(r2, 2) == null && de(r2, 3) == null && de(r2, 4) == null);
        verifica("y hay UN aviso que nombra la linea 46", r2.getAvisos().size() == 1 && r2.getAvisos().get(0).contains("linea 46"));
        verifica("los conceptos 6 y 7 siguen sugeridos", de(r2, 6) != null && de(r2, 7) != null);

        Map<Integer, DetallePlantilla> marcada = new HashMap<>(todas);
        marcada.put(RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR, linea(9678L, "MARCADORA", "MARCADORA"));
        SugerenciasCuentaLiquidacionExterna r3 = sugerir(166L, 9678L, marcada);
        verifica("la linea con la cuenta MARCADORA cuenta como no configurada: sin sugerencia y con aviso", de(r3, 3) == null && r3.getAvisos().size() == 1);

        SugerenciasCuentaLiquidacionExterna r4 = sugerir(null, null, todas);
        verifica("sin configuracion de nomina: vacio y un aviso", r4.getSugerencias().isEmpty() && r4.getAvisos().size() == 1);
        SugerenciasCuentaLiquidacionExterna r5 = sugerir(null, 9678L, todas);
        verifica("con configuracion pero sin plantilla de liquidacion: vacio y un aviso", r5.getSugerencias().isEmpty() && r5.getAvisos().size() == 1);

        // Ningun numero de cuenta literal en el codigo que sugiere
        for (String ruta : new String[] { "src/main/java/com/saa/ejb/rhh/serviceImpl/CuentaSugeridaLiquidacionExternaServiceImpl.java",
            "src/main/java/com/saa/ejb/rhh/service/dto/SugerenciasCuentaLiquidacionExterna.java" }) {
            String fuente = new String(Files.readAllBytes(Paths.get(ruta)), StandardCharsets.UTF_8);
            Matcher mm = Pattern.compile("\"[^\"\\n]*\"").matcher(fuente);
            String literalDeCuenta = null;
            while (mm.find()) {
                String lit = mm.group();
                // un literal con un numero de cuenta: digitos con puntos (2.5.02, 2.5.08...) o cuatro digitos seguidos (2514, 2501)
                if (Pattern.compile("\\d\\.\\d|\\d{4}").matcher(lit).find()) { literalDeCuenta = lit; break; }
            }
            verifica(ruta.substring(ruta.lastIndexOf('/') + 1) + ": ningun numero de cuenta literal" + (literalDeCuenta != null ? " [" + literalDeCuenta + "]" : ""), literalDeCuenta == null);
        }
    }

    public static void main(String[] args) throws Throwable {
        h06();
        h05();
        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
