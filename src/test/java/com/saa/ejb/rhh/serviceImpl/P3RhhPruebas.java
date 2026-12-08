package com.saa.ejb.rhh.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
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
        return sugerir(plantillaLiquidacion, marcadora, lineas, null);
    }

    static SugerenciasCuentaLiquidacionExterna sugerir(Long plantillaLiquidacion, Long marcadora, Map<Integer, DetallePlantilla> lineas,
            java.time.LocalDate fechaSalida) throws Throwable {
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
        Method m = s.getClass().getMethod("sugerir", Long.class, java.time.LocalDate.class);
        return (SugerenciasCuentaLiquidacionExterna) m.invoke(s, 1236L, fechaSalida);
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
        verifica("desahucio (6) va a la 46 (ya no a la 60, gasto) y el despido (7) sigue a su linea de gasto", de(r, 6) != null && "CTA-ANTERIOR".equals(de(r, 6).getCuentaContable())
                && de(r, 6).getLineaPlantilla() == 46 && de(r, 7) != null && "CTA-DESPIDO".equals(de(r, 7).getCuentaContable())
                && r.getSugerencias().stream().noneMatch(c -> c.getCuentaContable().equals("CTA-DESAHUCIO")));
        verifica("los demas conceptos no tienen sugerencia (1, 8-11, 20-25)", r.getSugerencias().stream().allMatch(c -> java.util.List.of(2, 3, 4, 5, 6, 7).contains(c.getTipoConcepto())));
        verifica("con todo configurado no hay avisos", r.getAvisos().isEmpty());

        Map<Integer, DetallePlantilla> sinLinea = new HashMap<>(todas);
        sinLinea.remove(RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR);
        SugerenciasCuentaLiquidacionExterna r2 = sugerir(166L, 9678L, sinLinea);
        verifica("SIN la linea configurada: 2, 3 y 4 quedan sin sugerencia (vacio, no un numero inventado)", de(r2, 2) == null && de(r2, 3) == null && de(r2, 4) == null);
        verifica("y hay UN aviso que nombra la linea 46", r2.getAvisos().size() == 1 && r2.getAvisos().get(0).contains("línea 46"));
        verifica("el concepto 7 sigue sugerido (su linea es otra)", de(r2, 7) != null && de(r2, 6) == null);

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


    // ---------------------------------------------------------------- H05 (3), opcion B

    static PlanCuenta cuenta(long id, String texto) {
        PlanCuenta pc = new PlanCuenta();
        pc.setCodigo(id);
        pc.setCuentaContable(texto);
        pc.setNombre("N-" + texto);
        return pc;
    }

    static Map<Integer, PlanCuenta> plantillaReparto() {
        Map<Integer, PlanCuenta> m = new HashMap<>();
        m.put(46, cuenta(9001L, "L46"));
        m.put(40, cuenta(9040L, "L40"));
        m.put(41, cuenta(9041L, "L41"));
        m.put(42, cuenta(9042L, "L42"));
        m.put(43, cuenta(9043L, "L43"));
        m.put(45, cuenta(9045L, "L45"));
        return m;
    }

    static void h05b() throws Throwable {
        System.out.println("(H05 3) el reparto contra la provision traida");
        java.time.LocalDate corte = java.time.LocalDate.parse("2025-06-01");
        java.time.LocalDate antes = java.time.LocalDate.of(2025, 5, 20);
        java.time.LocalDate despues = java.time.LocalDate.of(2025, 9, 30);
        verifica("el corte sale de la propiedad y por defecto es 2025-06-01", com.saa.ejb.rhh.util.RepartoLiquidacionExterna.fechaArranqueSaa().equals(corte));
        System.setProperty("saa.rhh.fechaArranqueSaa", "2025-07-01");
        verifica("con la propiedad puesta, el corte cambia", com.saa.ejb.rhh.util.RepartoLiquidacionExterna.fechaArranqueSaa().equals(java.time.LocalDate.of(2025, 7, 1)));
        System.setProperty("saa.rhh.fechaArranqueSaa", "no-es-fecha");
        verifica("una propiedad ilegible vuelve al valor por defecto", com.saa.ejb.rhh.util.RepartoLiquidacionExterna.fechaArranqueSaa().equals(corte));
        System.clearProperty("saa.rhh.fechaArranqueSaa");
        verifica("la validacion esta APAGADA por defecto (saa.rhh.liquidacionExternaContraProvisionTraida)", !com.saa.ejb.rhh.util.RepartoLiquidacionExterna.contraProvisionTraidaActiva());
        System.setProperty("saa.rhh.liquidacionExternaContraProvisionTraida", "true");
        verifica("encendida, la lee", com.saa.ejb.rhh.util.RepartoLiquidacionExterna.contraProvisionTraidaActiva());
        System.clearProperty("saa.rhh.liquidacionExternaContraProvisionTraida");

        Map<Integer, PlanCuenta> pl = plantillaReparto();
        java.util.function.BiFunction<Integer, Object[], String> valida = (tipo, a) ->
            com.saa.ejb.rhh.util.RepartoLiquidacionExterna.validar(tipo, (Long) a[0], (java.time.LocalDate) a[1], corte, pl, new java.util.ArrayList<>());
        // antes del corte: solo la 46
        verifica("salida ANTES del corte, concepto 3 a la 46: pasa", valida.apply(3, new Object[] { 9001L, antes }) == null);
        String e1 = valida.apply(3, new Object[] { 9040L, antes });
        verifica("salida ANTES del corte, concepto 3 a la 40 (la provision del SAA): se rechaza nombrando el concepto y la linea 46",
                e1 != null && e1.contains("Décimo tercer") && e1.contains("línea 46") && !e1.contains("línea 40") && e1.contains("antes del corte"));
        // desde el corte: la 46 o la del SAA de su concepto
        int[][] saa = { { 2, 42 }, { 3, 40 }, { 4, 41 }, { 5, 43 }, { 6, 45 } };
        boolean todo = true;
        for (int[] t : saa) {
            todo &= valida.apply(t[0], new Object[] { pl.get(46).getCodigo(), despues }) == null;
            todo &= valida.apply(t[0], new Object[] { pl.get(t[1]).getCodigo(), despues }) == null;
        }
        verifica("salida DESDE el corte: cada concepto 2-6 acepta la 46 y su linea del SAA (2->42, 3->40, 4->41, 5->43, 6->45)", todo);
        String e2 = valida.apply(3, new Object[] { 9041L, despues });   // el decimo tercero a la linea del decimo cuarto
        verifica("salida DESDE el corte: el decimo tercero a la linea del decimo cuarto (41) se rechaza nombrando las lineas permitidas 46 y 40",
                e2 != null && e2.contains("línea 46") && e2.contains("línea 40") && e2.contains("desde el corte"));
        verifica("una cuenta cualquiera (de otra parte) se rechaza", valida.apply(2, new Object[] { 1234L, despues }) != null && valida.apply(2, new Object[] { null, despues }) != null);
        verifica("los conceptos que no se reparten (1, 7, 20...) pasan con cualquier cuenta", valida.apply(1, new Object[] { 1234L, despues }) == null
                && valida.apply(7, new Object[] { 1234L, antes }) == null && valida.apply(20, new Object[] { 1234L, antes }) == null);
        verifica("sin fecha de salida cuenta como anterior al corte: solo la 46", valida.apply(3, new Object[] { 9001L, null }) == null && valida.apply(3, new Object[] { 9040L, null }) != null);
        verifica("la fecha de salida igual al corte ya es «desde el corte»", valida.apply(3, new Object[] { 9040L, corte }) == null);

        // dos lineas del mismo concepto: una anterior y otra del SAA, ambas pasan
        verifica("dos lineas del mismo concepto (decimo cuarto: parte anterior a la 46 y parte del SAA a la 41) pasan las dos",
                valida.apply(4, new Object[] { 9001L, despues }) == null && valida.apply(4, new Object[] { 9041L, despues }) == null);

        // lineas 43 / 45 sin configurar: no rompe, va un aviso y el concepto solo puede ir a la 46
        Map<Integer, PlanCuenta> sinSaa = plantillaReparto();
        sinSaa.remove(43);
        sinSaa.remove(45);
        List<String> avisos = new java.util.ArrayList<>();
        String okAnterior = com.saa.ejb.rhh.util.RepartoLiquidacionExterna.validar(5, 9001L, despues, corte, sinSaa, avisos);
        verifica("sin la linea 43 (fondos de reserva): la 46 pasa y va un aviso, no se rompe", okAnterior == null && avisos.size() == 1 && avisos.get(0).contains("línea 43"));
        String noOk = com.saa.ejb.rhh.util.RepartoLiquidacionExterna.validar(5, 9043L, despues, corte, sinSaa, new java.util.ArrayList<>());
        verifica("y una cuenta que fue la del SAA queda rechazada (solo la 46)", noOk != null && !noOk.contains("línea 43"));
        Map<Integer, PlanCuenta> sin46 = plantillaReparto();
        sin46.remove(46);
        String falta46 = com.saa.ejb.rhh.util.RepartoLiquidacionExterna.validar(3, 9040L, despues, corte, sin46, new java.util.ArrayList<>());
        verifica("sin la linea 46 configurada no se puede validar: se rechaza con un mensaje claro", falta46 != null && falta46.contains("no tiene configurada la línea 46"));

        // el validador contra la plantilla de verdad (fakes): enviarATesoreria llama a validaRepartoContraProvision
        Object s = Class.forName("com.saa.ejb.rhh.serviceImpl.LiquidacionExternaServiceImpl").getDeclaredConstructor().newInstance();
        poner(s, "configuracionNominaDaoService", falso(ConfiguracionNominaDaoService.class, (n, a) -> {
            if (!n.equals("selectByEmpresa")) return null;
            ConfiguracionNomina c = new ConfiguracionNomina();
            c.setPlantillaLiquidacion(166L);
            c.setCuentaMarcadora(9678L);
            return c;
        }));
        poner(s, "plantillaService", falso(PlantillaService.class, (n, a) -> n.equals("codigoByAlterno") ? Long.valueOf(500L) : null));
        poner(s, "detallePlantillaDaoService", falso(DetallePlantillaDaoService.class, (n, a) -> {
            if (!n.equals("selectByPlantillaYAuxiliar")) return null;
            PlanCuenta pc = pl.get(((Number) a[1]).intValue());
            if (pc == null) return null;
            DetallePlantilla d = new DetallePlantilla();
            d.setPlanCuenta(pc);
            return d;
        }));
        com.saa.model.rhh.LiquidacionExterna lq = new com.saa.model.rhh.LiquidacionExterna();
        lq.setFechaSalida(despues);
        java.util.function.BiFunction<Long, Long, com.saa.model.rhh.DetalleLiquidacionExterna> det = (tipo, idCuenta) -> {
            com.saa.model.rhh.DetalleLiquidacionExterna d = new com.saa.model.rhh.DetalleLiquidacionExterna();
            d.setTipoConcepto(tipo);
            d.setCuentaContable(cuenta(idCuenta, "X"));
            return d;
        };
        Method mv = s.getClass().getDeclaredMethod("validaRepartoContraProvision", com.saa.model.rhh.LiquidacionExterna.class, List.class, Long.class, List.class);
        mv.setAccessible(true);
        List<com.saa.model.rhh.DetalleLiquidacionExterna> buenos = List.of(det.apply(3L, 9001L), det.apply(3L, 9040L), det.apply(1L, 5L));
        mv.invoke(s, lq, buenos, 1236L, new java.util.ArrayList<String>());
        verifica("la liquidacion con DOS lineas del decimo tercero (46 y 40) y un concepto que no se reparte pasa completa", true);
        Throwable rechazo = null;
        try {
            mv.invoke(s, lq, List.of(det.apply(3L, 9001L), det.apply(4L, 9040L)), 1236L, new java.util.ArrayList<String>());
        } catch (InvocationTargetException e) {
            rechazo = e.getCause();
        }
        verifica("una linea del decimo cuarto a la 40 rechaza la liquidacion con IncomeException", rechazo instanceof com.saa.basico.util.IncomeException);

        // sugerencias por fecha de salida
        System.out.println("(H05 3) cuentasSugeridas antes y despues del corte");
        Map<Integer, DetallePlantilla> lineas = new HashMap<>();
        for (Map.Entry<Integer, PlanCuenta> e : pl.entrySet()) {
            DetallePlantilla d = new DetallePlantilla();
            d.setPlanCuenta(e.getValue());
            lineas.put(e.getKey(), d);
        }
        DetallePlantilla l61 = new DetallePlantilla();
        l61.setPlanCuenta(cuenta(9061L, "L61"));
        lineas.put(61, l61);
        SugerenciasCuentaLiquidacionExterna antesR = sugerir(166L, 9678L, lineas, antes);
        verifica("salida antes del corte: cada concepto 2-6 sugiere SOLO la 46 (parte ANTERIOR) y el 7 su linea; salidaDesdeElCorte=false",
                antesR.getSugerencias().stream().filter(c -> c.getTipoConcepto() >= 2 && c.getTipoConcepto() <= 6).allMatch(c -> c.getLineaPlantilla() == 46 && "ANTERIOR".equals(c.getParte()))
                && antesR.getSugerencias().stream().filter(c -> c.getTipoConcepto() >= 2 && c.getTipoConcepto() <= 6).count() == 5
                && de(antesR, 7) != null && "UNICA".equals(de(antesR, 7).getParte()) && !antesR.isSalidaDesdeElCorte());
        SugerenciasCuentaLiquidacionExterna sinFecha = sugerir(166L, 9678L, lineas, null);
        verifica("sin fecha de salida: igual que antes del corte", sinFecha.getSugerencias().size() == antesR.getSugerencias().size());
        SugerenciasCuentaLiquidacionExterna despuesR = sugerir(166L, 9678L, lineas, despues);
        long cuantas = despuesR.getSugerencias().stream().filter(c -> c.getTipoConcepto() >= 2 && c.getTipoConcepto() <= 6).count();
        verifica("salida posterior: cada concepto 2-6 sugiere la 46 Y su linea del SAA (10 sugerencias), y se informa el corte", cuantas == 10 && despuesR.isSalidaDesdeElCorte()
                && "2025-06-01".equals(despuesR.getFechaArranqueSaa()));
        boolean lineas2 = true;
        for (int[] t : saa) {
            final int tipo = t[0], linea = t[1];
            lineas2 &= despuesR.getSugerencias().stream().anyMatch(c -> c.getTipoConcepto() == tipo && c.getLineaPlantilla() == linea && "SAA".equals(c.getParte()))
                    && despuesR.getSugerencias().stream().anyMatch(c -> c.getTipoConcepto() == tipo && c.getLineaPlantilla() == 46 && "ANTERIOR".equals(c.getParte()));
        }
        verifica("las lineas del SAA son 2->42, 3->40, 4->41, 5->43 y 6->45", lineas2);
        verifica("el desahucio (6) ya no va a la 60 y los fondos de reserva (5) si tienen sugerencia", despuesR.getSugerencias().stream().noneMatch(c -> c.getLineaPlantilla() == 60)
                && de(despuesR, 5) != null);
        Map<Integer, DetallePlantilla> sin4345 = new HashMap<>(lineas);
        sin4345.remove(43);
        sin4345.remove(45);
        SugerenciasCuentaLiquidacionExterna rSin = sugerir(166L, 9678L, sin4345, despues);
        verifica("sin las lineas 43 y 45: no se rompe, esos conceptos solo traen la 46 y hay un aviso por cada linea",
                rSin.getSugerencias().stream().filter(c -> c.getTipoConcepto() == 5 || c.getTipoConcepto() == 6).allMatch(c -> "ANTERIOR".equals(c.getParte()))
                && rSin.getAvisos().size() == 2 && rSin.getAvisos().get(0).contains("línea 43") && rSin.getAvisos().get(1).contains("línea 45"));
    }

    public static void main(String[] args) throws Throwable {
        h06();
        h05();
        h05b();
        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
