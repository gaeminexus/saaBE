package com.saa.ejb.cnt.estructura;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * N-1 (D-214): pruebas sin framework de {@link ReglaB17Diciembre} contra las cifras de los renglones del B17 de diciembre 2025 que el SAA generó y la Superintendencia
 * rechazó (60011). Solo códigos de renglón y valores del archivo; sin datos de partícipes. Correr: {@code sh tools/pruebas/correr-pruebas-n1.sh}.
 */
public class ReglaB17DiciembrePruebas {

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

    /** B17 de diciembre 2025 del SAA (rechazado), «codigo=valor;»: 534 renglones, cabecera 535 lineas y suma de control 881057030.13. */
    private static final String RECHAZADO =
        "1=63555246.88;11=24296611.26;1101=4460.32;110105=0;110110=4460.32;1102=24292150.94;110205=24292150.94;" +
        "110210=0;110215=0;1103=0;12=13304730.48;1201=11200000.00;120105=11200000.00;120110=0;120115=0;120120=0;" +
        "120125=0;120130=0;120135=0;120190=0;1202=1869730.48;120205=1401572.78;120210=468157.70;120215=0;120220=0;" +
        "120290=0;1203=0;120305=0;120310=0;120315=0;120320=0;120325=0;1204=0;120405=0;120410=0;120415=0;1205=0;" +
        "120505=0;120510=0;1206=235000.00;120605=0;120610=235000.00;1299=0;129905=0;129910=0;129915=0;129920=0;" +
        "129925=0;129930=0;129990=0;13=16453759.89;1301=6338190.25;1302=0;1303=24483.75;1304=615784.11;1305=2124.70;" +
        "1306=0;1307=0;1308=20685.37;1309=10674933.56;1310=0;1311=606248.28;1312=973341.85;1399=-2802031.98;" +
        "139905=-490271.41;139910=-20503.68;139915=-2291256.89;139990=0;14=1135658.10;1401=308460.71;140105=0;" +
        "140110=308460.71;140115=0;140120=0;140125=0;140130=0;1402=1230231.49;140205=180505.26;140210=4154.28;" +
        "140215=1045571.95;1403=34431.42;140305=0;140310=28166.32;140390=6265.10;1404=221119.63;140405=0;" +
        "140410=221119.63;140415=0;140420=0;140425=0;140430=0;1405=0;140505=0;140510=0;1490=2822790.18;149005=0;" +
        "149010=72334.73;149015=2590905.13;149090=159550.32;1499=-3481375.33;149905=-1230231.49;149910=0;" +
        "149915=-2024262.10;149920=-5688.16;149990=-221193.58;15=7791297.92;1501=540183.26;150105=461082.88;150110=0;" +
        "150115=79100.38;150120=0;1502=7251114.66;150205=0;150210=8527493.09;150299=-1276378.43;1599=0;16=51449.12;" +
        "1601=0;160105=0;160110=0;160115=0;1602=108996.40;160205=71381.17;160210=19763.10;160215=17258.47;160220=0;" +
        "160290=593.66;1699=-57547.28;169905=0;169910=-43314.64;169915=-6897.10;169920=-7335.54;169925=0;169990=0;17=0;" +
        "1701=0;1702=0;1703=0;1704=0;1705=0;1790=0;1799=0;179905=0;179910=0;179915=0;179920=0;179990=0;19=521740.11;" +
        "1901=347572.34;190105=0;190110=263818.45;190115=9144.25;190120=5602.74;190190=69006.90;190199=0;" +
        "1902=176763.10;190205=106260.00;190210=0;190290=70503.10;190299=0;1903=0;190305=0;190310=0;190315=0;190320=0;" +
        "190325=0;190330=0;190335=0;1990=0;199005=0;199090=0;1999=-2595.33;199905=0;199990=-2595.33;2=54286764.94;" +
        "21=50938555.85;2101=18145987.05;210105=16477335.90;210110=719490.83;210115=0;210120=949160.32;" +
        "2102=32792568.80;210205=16918470.08;210210=6595248.36;210215=0;210220=0;210225=9278850.36;22=0;2201=0;" +
        "220105=0;220110=0;220115=0;2202=0;220205=0;220210=0;220215=0;23=2903403.88;2301=2500841.03;230105=9688.61;" +
        "230110=156702.31;230115=2334450.11;2302=0;230205=0;230210=0;2303=0;230305=0;230390=0;2304=42611.48;230405=0;" +
        "230410=0;230490=42611.48;2305=0;2390=359951.37;239005=0;239010=121652.41;239015=0;239020=0;239025=0;" +
        "239030=3137.16;239090=235161.80;24=0;2401=0;2402=0;2403=0;2490=0;25=59905.42;2501=3895.36;2502=48115.51;" +
        "2503=7018.12;2504=876.43;2505=0;2506=0;2507=0;2590=0;29=384899.79;2901=384899.79;290105=332748.29;" +
        "290110=52151.50;290115=0;290120=0;290190=0;2903=0;290305=0;290310=0;2904=0;2990=0;299005=0;299090=0;" +
        "3=9033841.07;31=4276117.17;3101=4276117.17;32=4189213.43;3201=4189213.43;3202=0;33=561.67;3301=313.74;" +
        "3302=247.93;34=567948.80;3401=567948.80;3402=0;3403=0;3404=0;4=3725049.28;41=34419.13;4101=0;410105=0;" +
        "410110=0;410115=0;410120=0;410125=0;410130=0;4102=0;410205=0;410210=0;410215=0;410220=0;410225=0;410230=0;" +
        "4103=33901.18;410305=0;410310=0;410315=14044.89;410320=19856.29;4104=0;410405=0;410410=0;410415=0;4105=517.95;" +
        "410505=0;410510=517.95;410515=0;410520=0;410525=0;410530=0;43=379192.66;4301=379192.66;430105=204753.79;" +
        "430110=0;430115=19612.32;430120=26891.31;430125=981.93;430130=0;430135=83034.84;430140=573.46;430145=35358.88;" +
        "430190=7986.13;44=1977265.57;4401=295634.69;440105=28949.56;440110=0;440115=5801.90;440120=199.33;" +
        "440125=199528.98;440130=42632.41;440190=18522.51;4402=47570.05;440205=16471.78;440210=0;440215=31098.27;" +
        "440220=0;4403=92189.53;440305=0;440310=60610.72;440315=31578.81;440320=0;440390=0;4404=336851.50;" +
        "440405=15160.38;440410=0;440415=0;440420=321691.12;440490=0;4405=1170510.19;440505=133883.08;440510=18975.00;" +
        "440515=1017652.11;440520=0;4406=15400.44;440605=4056.24;440610=11344.20;4407=19109.17;440705=0;440710=2637.60;" +
        "440790=16471.57;45=4818.83;4501=0;450105=0;450110=0;4502=2692.94;450205=0;450210=2692.94;4503=0;4504=2125.89;" +
        "46=65764.48;4601=65764.48;460105=36542.20;460110=24197.16;460190=5025.12;47=1203990.84;4701=192595.47;" +
        "470105=151823.80;470110=0;470115=3319.00;470120=9129.95;470125=19401.38;470130=8921.34;4702=4968.80;470205=0;" +
        "470210=4968.80;4703=0;470390=0;4704=497252.35;470405=120091.80;470410=365.82;470415=376794.73;470490=0;" +
        "4705=509174.22;470505=0;470510=507435.62;470515=0;470520=1738.60;470590=0;4706=0;470605=0;470610=0;4707=0;" +
        "470705=0;470710=0;470715=0;470720=0;470725=0;470790=0;4708=0;470805=0;470890=0;48=59597.77;4801=12063.01;" +
        "4890=47534.76;489005=0;489090=47534.76;5=3959690.15;51=3634027.63;5101=457766.04;510105=293063.53;" +
        "510110=163899.33;510115=0;510120=0;510125=0;510130=803.18;5102=1897390.77;510205=713940.34;510210=2137.54;" +
        "510215=1181312.89;5190=1278870.82;52=0;5201=0;520105=0;520110=0;520115=0;520120=0;520125=0;520130=0;5202=0;" +
        "520205=0;520210=0;520215=0;520220=0;520225=0;520230=0;5203=0;520305=0;520310=0;520315=0;5204=0;520405=0;" +
        "520410=0;520415=0;520420=0;5205=0;5206=0;520605=0;520610=0;520615=0;520620=0;520625=0;520630=0;53=325662.52;" +
        "5301=256585.92;5302=0;5303=0;5390=69076.60;539005=67548.97;539090=1527.63;59=0;7=0;71=2628320.08;7101=0;" +
        "710105=0;710110=0;710115=0;710190=0;7102=0;710205=0;710210=0;710215=0;710290=0;7103=0;710305=0;710310=0;" +
        "710315=0;710390=0;7104=2628320.08;710405=0;710410=2628320.08;710415=0;710490=0;7105=0;710505=0;710510=0;" +
        "710590=0;7190=0;72=2628320.08;7201=0;7202=0;7203=0;7204=2628320.08;7205=0;7290=0;73=71914448.89;" +
        "7301=71914448.89;7302=0;7303=0;7304=0;7390=0;74=71914448.89;7401=71914448.89;740105=35524920.89;" +
        "740110=119000.00;740115=36270528.00;740120=0;740125=0;7402=0;740205=0;740208=0;740211=0;740214=0;740217=0;" +
        "740220=0;740223=0;740226=0;740229=0;740232=0;740235=0;740238=0;740241=0;740244=0;740247=0;740250=0;740253=0;" +
        "740256=0;7403=0;740305=0;740310=0;740315=0;740320=0;740390=0;7404=0;740405=0;740410=0;740415=0;740420=0;" +
        "740425=0;740430=0;7490=0;";


    private static ResultadoEstructura desde(String datos) {
        ResultadoEstructura r = new ResultadoEstructura();
        BigDecimal suma = BigDecimal.ZERO;
        int orden = 0;
        for (String par : datos.split(";")) {
            if (par.isEmpty()) {
                continue;
            }
            String[] p = par.split("=");
            LineaEstructura l = new LineaEstructura();
            l.setCodigo(p[0]);
            l.setOrden(orden++);
            l.setVaEnArchivo(true);
            l.setValor(new BigDecimal(p[1]));
            suma = suma.add(l.getValor());
            r.getLineas().add(l);
        }
        r.setSumaControl(suma.setScale(2));
        return r;
    }

    private static Map<String, BigDecimal> valores(ResultadoEstructura r) {
        Map<String, BigDecimal> m = new LinkedHashMap<String, BigDecimal>();
        for (LineaEstructura l : r.getLineas()) {
            m.put(l.getCodigo(), l.getValor());
        }
        return m;
    }

    private static BigDecimal v(Map<String, BigDecimal> m, String c) {
        return m.get(c);
    }

    public static void main(String[] args) {
        System.out.println("(a) cuándo rige");
        verifica("B17 al 31/12", ReglaB17Diciembre.aplica("B17", java.time.LocalDate.of(2025, 12, 31)));
        verifica("B17 al 30/11 no", !ReglaB17Diciembre.aplica("B17", java.time.LocalDate.of(2025, 11, 30)));
        verifica("B17 al 15/12 no", !ReglaB17Diciembre.aplica("B17", java.time.LocalDate.of(2025, 12, 15)));
        verifica("otra estructura al 31/12 no", !ReglaB17Diciembre.aplica("G48", java.time.LocalDate.of(2025, 12, 31)));

        System.out.println("(b) diciembre 2025: del B17 rechazado al aceptado");
        ResultadoEstructura r = desde(RECHAZADO);
        Map<String, BigDecimal> antes = valores(r);
        verifica("534 renglones y suma de control del archivo rechazado 881057030.13", antes.size() == 534 && r.getSumaControl().compareTo(new BigDecimal("881057030.13")) == 0);
        verifica("el rechazado trae 3403 = 0, 34 = 567948.80 y 3 = 9033841.07", v(antes, "3403").signum() == 0 && v(antes, "34").compareTo(new BigDecimal("567948.80")) == 0
                && v(antes, "3").compareTo(new BigDecimal("9033841.07")) == 0);
        boolean aplico = ReglaB17Diciembre.aplicar(r);
        Map<String, BigDecimal> d = valores(r);
        verifica("aplica la regla", aplico);
        verifica("3403 = 234640.87 (5 - 4 = 3959690.15 - 3725049.28)", v(d, "3403").compareTo(new BigDecimal("234640.87")) == 0);
        verifica("34 = 802589.67", v(d, "34").compareTo(new BigDecimal("802589.67")) == 0);
        verifica("3 = 9268481.94", v(d, "3").compareTo(new BigDecimal("9268481.94")) == 0);
        verifica("suma de control 881760952.74", r.getSumaControl().compareTo(new BigDecimal("881760952.74")) == 0);
        verifica("no quita los grupos 4 ni 5", v(d, "4").compareTo(v(antes, "4")) == 0 && v(d, "5").compareTo(v(antes, "5")) == 0 && v(d, "4").signum() > 0);
        verifica("3404 sigue en 0", v(d, "3404").signum() == 0);
        int cambiados = 0;
        for (String c : antes.keySet()) {
            if (antes.get(c).compareTo(d.get(c)) != 0) {
                cambiados++;
            }
        }
        verifica("solo cambian 3403, 34 y 3", cambiados == 3);
        verifica("1 = 2 + 3", v(d, "1").compareTo(v(d, "2").add(v(d, "3"))) == 0);
        verifica("5 - 4 = 3403 - 3404", v(d, "5").subtract(v(d, "4")).compareTo(v(d, "3403").subtract(v(d, "3404"))) == 0);
        verifica("sin advertencias", r.getAdvertencias().isEmpty());

        System.out.println("(c) perdida: va a 3404, 34 y 3 bajan");
        String perdida = RECHAZADO.replace(";5=3959690.15;", ";5=3500000.00;");
        ResultadoEstructura rp = desde(perdida);
        Map<String, BigDecimal> ap = valores(rp);
        verifica("el cambio de 5 quedó en la muestra", v(ap, "5").compareTo(new BigDecimal("3500000.00")) == 0);
        ReglaB17Diciembre.aplicar(rp);
        Map<String, BigDecimal> dp = valores(rp);
        BigDecimal perd = new BigDecimal("3725049.28").subtract(new BigDecimal("3500000.00"));
        verifica("3404 = 4 - 5 y 3403 = 0", v(dp, "3404").compareTo(perd) == 0 && v(dp, "3403").signum() == 0);
        verifica("34 y 3 bajan en la pérdida", v(dp, "34").compareTo(v(ap, "34").subtract(perd)) == 0 && v(dp, "3").compareTo(v(ap, "3").subtract(perd)) == 0);
        verifica("5 - 4 = 3403 - 3404", v(dp, "5").subtract(v(dp, "4")).compareTo(v(dp, "3403").subtract(v(dp, "3404"))) == 0);

        System.out.println("(d) resultado cero: no cambia nada");
        ResultadoEstructura rc = desde(RECHAZADO.replace(";5=3959690.15;", ";5=3725049.28;"));
        BigDecimal sumaAntes = rc.getSumaControl();
        verifica("devuelve true y deja la suma igual", ReglaB17Diciembre.aplicar(rc) && rc.getSumaControl().compareTo(sumaAntes) == 0);

        System.out.println("(e) 3403 ya trae valor (cierre dentro de diciembre): no toca y avisa");
        ResultadoEstructura rv = desde(RECHAZADO.replace(";3403=0;", ";3403=100.00;"));
        verifica("no aplica y avisa", !ReglaB17Diciembre.aplicar(rv) && rv.getAdvertencias().size() == 1 && rv.getAdvertencias().get(0).contains("ya traen"));

        System.out.println("(f) falta un renglón: no toca y avisa");
        ResultadoEstructura rf = desde("1=100.00;2=30.00;3=70.00;4=10.00;5=20.00;");
        verifica("no aplica y avisa", !ReglaB17Diciembre.aplicar(rf) && rf.getAdvertencias().size() == 1 && rf.getAdvertencias().get(0).contains("falta el renglon"));

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
