package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.saa.ejb.crd.service.dto.ResultadoRegla;
import com.saa.rubros.ParametroOtorgamiento;
import com.saa.rubros.ReglaOtorgamientoCodigos;

/**
 * Reglas de otorgamiento parametrizables desde CRD.TPRQ y documentos obligatorios desde CRD.TPDJ (docs/logica-negocio/crd/ANALISIS-REGLAS-OTORGAMIENTO.md).
 * Todo detrás de {@code saa.crd.reglasOtorgamiento} (apagada por defecto = igual que antes). Clase PURA: entra el dato y el valor de la tabla; sale el resultado.
 *
 * <p>Solo se evalúan las reglas IMPLEMENTABLES (ver {@link #EVALUADAS}); las demás filas activas de la tabla salen «no evaluada»: no se inventa semántica.
 * Las semánticas vienen del memorando oficial de crédito del 2026-11-30 salvo donde el comentario diga «supuesto vigente hasta que crédito responda Qn».
 */
public final class ReglaOtorgamiento {

    public static final String PROPIEDAD = "saa.crd.reglasOtorgamiento";

    public static final String ACTIVO = "ACTIVO";
    public static final String JUBILADO = "JUBILADO";

    /** Las reglas que el código sabe evaluar. Las demás filas activas de TPRQ se muestran como NO_EVALUADA. */
    private static final Set<String> EVALUADAS = new HashSet<String>(Arrays.asList(
        ReglaOtorgamientoCodigos.SOLICITUD_PENDIENTE, ReglaOtorgamientoCodigos.MINIMO_APORTACIONES, ReglaOtorgamientoCodigos.PORCENTAJE_ENDEUDAMIENTO,
        ReglaOtorgamientoCodigos.MINIMO_MESES_TRABAJO, ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION,
        ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_HIPOTECARIO_NOVACION, ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_PRENDARIO_NOVACION,
        ReglaOtorgamientoCodigos.EDAD_MAXIMA, ReglaOtorgamientoCodigos.CUOTAS_VENCIDAS, ReglaOtorgamientoCodigos.PLAZO_MAXIMO,
        ReglaOtorgamientoCodigos.MONTO_CUOTA_JUBILADO));

    /** Las que solo aplican a la novación. */
    private static final Set<String> SOLO_NOVACION = new HashSet<String>(Arrays.asList(
        ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION, ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_HIPOTECARIO_NOVACION,
        ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_PRENDARIO_NOVACION));

    /** Solo el partícipe ACTIVO (memo de crédito: al jubilado no aplican). */
    private static final Set<String> SOLO_ACTIVO = new HashSet<String>(Arrays.asList(
        ReglaOtorgamientoCodigos.MINIMO_APORTACIONES, ReglaOtorgamientoCodigos.MINIMO_MESES_TRABAJO, ReglaOtorgamientoCodigos.PORCENTAJE_ENDEUDAMIENTO));

    /** Aplican a todas las operaciones (también a la reestructuración): la edad al vencimiento y el plazo. */
    private static final Set<String> TODAS_LAS_OPERACIONES = new HashSet<String>(Arrays.asList(
        ReglaOtorgamientoCodigos.EDAD_MAXIMA, ReglaOtorgamientoCodigos.PLAZO_MAXIMO));

    /** Los requisitos de la reestructuración que, mientras crédito lo decida (Q16), también se cubren con el requisito validado del mismo código. */
    private static final Set<String> DOCUMENTOS_CON_REQUISITO = new HashSet<String>(Arrays.asList(
        ReglaOtorgamientoCodigos.SOLICITUD_FIRMADA, ReglaOtorgamientoCodigos.DOCUMENTO_CAUSA));

    private ReglaOtorgamiento() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    // ------------------------------------------------------------------ aplicabilidad

    /** Los codigos de TPRQ que el codigo lee como parametro de una regla (no se evaluan solos): hoy el tope de la excepcion de capacidad. */
    private static final Set<String> PARAMETROS = new HashSet<String>(Arrays.asList(ReglaOtorgamientoCodigos.EXCEPCION_CAPACIDAD));

    /** Los codigos alternos de TPRQ que el sistema usa solo, como regla o como parametro (ordenados): el FE los quita de las casillas de requisitos. No incluye los que credito marca a mano. */
    public static java.util.List<String> codigosEvaluados() {
        java.util.Set<String> todos = new HashSet<String>(EVALUADAS);
        todos.addAll(PARAMETROS);
        java.util.List<String> lista = new java.util.ArrayList<String>(todos);
        java.util.Collections.sort(lista);
        return lista;
    }

    /** Solo los que el codigo lee como parametro (subconjunto de {@link #codigosEvaluados()}), ordenados. */
    public static java.util.List<String> codigosParametro() {
        java.util.List<String> lista = new java.util.ArrayList<String>(PARAMETROS);
        java.util.Collections.sort(lista);
        return lista;
    }

    public static boolean evaluable(String codigo) {
        return codigo != null && EVALUADAS.contains(codigo);
    }

    /**
     * Si la regla (evaluable) aplica a la operación (1 nuevo, 2 novación, 3 reestructuración) y a la condición del partícipe ({@code ACTIVO}, {@code JUBILADO} u otra:
     * un cesante no pide crédito, y las reglas quedan «no aplica»).
     */
    public static boolean aplica(String codigo, int operacion, String condicion) {
        return motivoNoAplica(codigo, operacion, condicion) == null;
    }

    /** Por qué la regla no aplica, o {@code null} si aplica. */
    public static String motivoNoAplica(String codigo, int operacion, String condicion) {
        if (!evaluable(codigo)) {
            return "pendiente de definición de crédito";
        }
        if (SOLO_NOVACION.contains(codigo) && operacion != ReglaSolicitud.OPERACION_NOVACION) {
            return "no aplica a " + (operacion == ReglaSolicitud.OPERACION_NUEVO ? "un préstamo nuevo" : "una reestructuración");
        }
        if (!TODAS_LAS_OPERACIONES.contains(codigo) && operacion == ReglaSolicitud.OPERACION_REESTRUCTURACION) {
            return "no aplica a una reestructuración";
        }
        if (SOLO_ACTIVO.contains(codigo) && !ACTIVO.equals(condicion)) {
            return "no aplica al partícipe " + (condicion != null ? condicion.toLowerCase() : "sin condición conocida") + ": es solo del activo";
        }
        if (ReglaOtorgamientoCodigos.MONTO_CUOTA_JUBILADO.equals(codigo) && !JUBILADO.equals(condicion)) {
            return "no aplica al partícipe " + (condicion != null ? condicion.toLowerCase() : "sin condición conocida") + ": es solo del jubilado";
        }
        boolean activoOJubilado = ACTIVO.equals(condicion) || JUBILADO.equals(condicion);
        if (!activoOJubilado && !ReglaOtorgamientoCodigos.SOLICITUD_PENDIENTE.equals(codigo) && !SOLO_NOVACION.contains(codigo)) {
            return "no aplica al partícipe " + (condicion != null ? condicion.toLowerCase() : "sin condición conocida") + ": es del activo y del jubilado";
        }
        return null;
    }

    /** El código de la regla de cuotas pagadas según el tipo de préstamo del ORIGINAL (nombre del tipo de préstamo del producto); {@code null} = tipo no reconocido. */
    public static String codigoCuotasPagadas(String tipoPrestamoOriginal) {
        String t = tipoPrestamoOriginal != null ? tipoPrestamoOriginal.trim().toUpperCase() : "";
        if ("QUIROGRAFARIO".equals(t)) {
            return ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION;
        }
        if ("HIPOTECARIO".equals(t)) {
            return ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_HIPOTECARIO_NOVACION;
        }
        if ("PRENDARIO".equals(t)) {
            return ReglaOtorgamientoCodigos.CUOTAS_PAGADAS_PRENDARIO_NOVACION;
        }
        return null;
    }

    // ------------------------------------------------------------------ capacidad (regla 4 y su excepción; regla 24 del jubilado)

    /** La fracción que cuenta como capacidad: la de la tabla (valor/100) si la propiedad está encendida y la regla tiene valor positivo; si no, 0,50. */
    public static double porcentajeCapacidad(boolean propiedadActiva, Long valorTabla) {
        if (propiedadActiva && valorTabla != null && valorTabla > 0L) {
            return valorTabla / 100.0;
        }
        return ParametroOtorgamiento.PORCENTAJE_CAPACIDAD_PAGO;
    }

    /** «50» o «62,5»: el porcentaje para los mensajes (coma decimal, sin ceros de más). */
    public static String textoPorcentaje(double fraccion) {
        double p = Math.round(fraccion * 10000.0) / 100.0;
        return p == Math.rint(p) ? String.valueOf((long) p) : String.valueOf(p).replace('.', ',');
    }

    /**
     * Capacidad sobre el INGRESO NETO (memo de crédito, activo): la cuota nueva no pasa del porcentaje del ingreso neto del último rol. El neto del rol ya viene
     * sin los descuentos del rol, incluida la cuota del préstamo que se nova; por eso, en la novación, se SUMA la cuota anterior (se cancela con el nuevo): resta la
     * anterior y suma la nueva.
     */
    public static double capacidadSobreNeto(double fraccion, double ingresoNeto, double cuotaAnteriorQueSeCancela) {
        return capacidadSobreNeto(fraccion, ingresoNeto, cuotaAnteriorQueSeCancela, null);
    }

    /** Igual, restando los egresos del partícipe (null/0 = igual que antes). */
    public static double capacidadSobreNeto(double fraccion, double ingresoNeto, double cuotaAnteriorQueSeCancela, Double egresos) {
        return capacidadConEgresos(fraccion, ingresoNeto + Math.max(0.0, cuotaAnteriorQueSeCancela), egresos);
    }

    /** Los egresos que se restan: null o no positivos = 0 (vacío = comportamiento de siempre). */
    public static double egresosAplicables(Double egresos) {
        return egresos != null && egresos > 0.0 ? egresos : 0.0;
    }

    /**
     * Capacidad = fracción × max(0, base − egresos). Sin egresos (vacío o 0) es EXACTAMENTE fracción × base, como antes (sin recortar a 0, para no cambiar ni el caso raro de una base negativa).
     * La base es la remuneración (rama remuneración), el neto del rol más la cuota que se cancela (rama neto) o la pensión (jubilado).
     */
    public static double capacidadConEgresos(double fraccion, double base, Double egresos) {
        double e = egresosAplicables(egresos);
        return e == 0.0 ? fraccion * base : fraccion * Math.max(0.0, base - e);
    }

    /** Lo que se agrega al mensaje cuando hay egresos: vacío si no hay, para que el texto de siempre no cambie. */
    public static String textoEgresos(Double egresos, String egresosFormateados) {
        return egresosAplicables(egresos) > 0.0 ? "; se descontaron los egresos del partícipe " + egresosFormateados : "";
    }

    public static boolean cuotaCabe(double cuotaNueva, double cuotasQueSeSuman, double capacidad) {
        return cuotaNueva + cuotasQueSeSuman <= capacidad + ParametroOtorgamiento.TOLERANCIA;
    }

    public static String mensajeCapacidadNeto(String f1, String f2, String f3, String f4, double fraccion) {
        return "La cuota " + f1 + " supera la capacidad de pago " + f2 + " (" + textoPorcentaje(fraccion) + " % del ingreso neto " + f3 + " del último rol"
            + (f4 != null ? " más la cuota anterior que se cancela " + f4 : "") + ")";
    }

    public static String mensajeCapacidadPension(String cuota, String vigentes, String capacidad, double fraccion, String pension) {
        return "La cuota " + cuota + " más las cuotas vigentes " + vigentes + " superan la capacidad de pago " + capacidad + " ("
            + textoPorcentaje(fraccion) + " % de la pensión complementaria " + pension + ")";
    }

    /** Hasta el porcentaje {@code topeValor} de la remuneración fija la excepción del Comité puede salvar la capacidad; por encima, no. {@code true} = lo excede. */
    public static boolean excedeTopeExcepcion(Double cuotaNueva, Double remuneracionFija, Long topeValor) {
        if (topeValor == null || topeValor <= 0L || cuotaNueva == null || remuneracionFija == null || remuneracionFija <= 0.0) {
            return false;
        }
        return cuotaNueva > remuneracionFija * topeValor / 100.0 + ParametroOtorgamiento.TOLERANCIA;
    }

    /** El resultado de la regla del endeudamiento (o de la 24 del jubilado) a partir de lo que ya calcula {@code evaluar}; {@code capacidadOk == null} = no se pudo medir. */
    public static ResultadoRegla capacidad(String codigo, String nombre, Long valorTabla, Boolean capacidadOk, Double valorParticipe, String motivoNoMedida, String mensajeCapacidad) {
        if (capacidadOk == null) {
            return noEvaluada(codigo, nombre, valorTabla, valorParticipe, motivoNoMedida);
        }
        return new ResultadoRegla(codigo, nombre, valorTabla, valorParticipe,
            capacidadOk ? ReglaOtorgamientoCodigos.CUMPLE : ReglaOtorgamientoCodigos.NO_CUMPLE, capacidadOk ? null : mensajeCapacidad);
    }

    /** El incumplimiento de la capacidad que ni el Comité salva. */
    public static ResultadoRegla excedeTope(String nombre, Long topeValor, Double cuotaNueva, Double remuneracionFija) {
        double uso = remuneracionFija != null && remuneracionFija > 0.0 && cuotaNueva != null ? Math.round(cuotaNueva / remuneracionFija * 10000.0) / 100.0 : 0.0;
        return new ResultadoRegla(ReglaOtorgamientoCodigos.EXCEPCION_CAPACIDAD, nombre, topeValor, uso, ReglaOtorgamientoCodigos.NO_CUMPLE,
            "la cuota es el " + uso + " % de la remuneración fija; pasa del " + topeValor + " % y ni la excepción del Comité la salva");
    }

    // ------------------------------------------------------------------ reglas implementables

    /** Regla 2. Supuesto vigente hasta que crédito responda Q3: cuenta cualquier solicitud o préstamo en trámite del partícipe, excluyendo la actual. El valor exigido es 0. */
    public static ResultadoRegla solicitudPendiente(String nombre, int enTramite) {
        if (enTramite > 0) {
            return new ResultadoRegla(ReglaOtorgamientoCodigos.SOLICITUD_PENDIENTE, nombre, 0L, (double) enTramite, ReglaOtorgamientoCodigos.NO_CUMPLE,
                "tiene " + enTramite + (enTramite == 1 ? " solicitud o préstamo en trámite" : " solicitudes o préstamos en trámite") + "; no puede tener otra");
        }
        return new ResultadoRegla(ReglaOtorgamientoCodigos.SOLICITUD_PENDIENTE, nombre, 0L, 0.0, ReglaOtorgamientoCodigos.CUMPLE, null);
    }

    /**
     * Los meses SEGUIDOS con aporte hacia atrás desde el último mes cerrado (el mes anterior al de {@code hoy}). Memo de crédito: 6 imposiciones consecutivas.
     * {@code meses} son meses {@code yyyy-MM} con algún aporte.
     */
    public static int mesesConsecutivos(Collection<String> meses, LocalDate hoy) {
        Set<String> con = meses != null ? new HashSet<String>(meses) : new HashSet<String>();
        YearMonth m = YearMonth.from(hoy).minusMonths(1);
        int n = 0;
        while (con.contains(m.toString())) {
            n++;
            m = m.minusMonths(1);
        }
        return n;
    }

    /** Regla 3 (memo de crédito, solo activo): imposiciones consecutivas hasta el último mes cerrado. */
    public static ResultadoRegla minimoAportaciones(String nombre, Long exigido, int consecutivas) {
        String c = ReglaOtorgamientoCodigos.MINIMO_APORTACIONES;
        if (exigido == null) {
            return noEvaluada(c, nombre, null, (double) consecutivas, "la regla no tiene valor en la tabla");
        }
        if (consecutivas < exigido) {
            return new ResultadoRegla(c, nombre, exigido, (double) consecutivas, ReglaOtorgamientoCodigos.NO_CUMPLE,
                "tiene " + consecutivas + (consecutivas == 1 ? " aportación seguida" : " aportaciones seguidas") + " hasta el último mes cerrado; se exigen " + exigido);
        }
        return new ResultadoRegla(c, nombre, exigido, (double) consecutivas, ReglaOtorgamientoCodigos.CUMPLE, null);
    }

    /**
     * Regla 6 (memo de crédito, solo activo): meses cumplidos desde el ingreso al trabajo. Supuesto vigente hasta que crédito responda Q7: sin fecha de ingreso la
     * regla NO se evalúa (sale un aviso, no un bloqueo).
     */
    public static ResultadoRegla minimoMesesTrabajo(String nombre, Long exigido, LocalDate ingresoTrabajo, LocalDate hoy) {
        String c = ReglaOtorgamientoCodigos.MINIMO_MESES_TRABAJO;
        if (exigido == null) {
            return noEvaluada(c, nombre, null, null, "la regla no tiene valor en la tabla");
        }
        if (ingresoTrabajo == null) {
            return noEvaluada(c, nombre, exigido, null, "el partícipe no tiene fecha de ingreso al trabajo");
        }
        long meses = Math.max(0L, ChronoUnit.MONTHS.between(ingresoTrabajo, hoy));
        if (meses < exigido) {
            return new ResultadoRegla(c, nombre, exigido, (double) meses, ReglaOtorgamientoCodigos.NO_CUMPLE,
                "tiene " + meses + (meses == 1 ? " mes" : " meses") + " de trabajo; se exigen " + exigido);
        }
        return new ResultadoRegla(c, nombre, exigido, (double) meses, ReglaOtorgamientoCodigos.CUMPLE, null);
    }

    /** La racha más larga de cuotas pagadas SEGUIDAS (números de cuota consecutivos). */
    public static int cuotasPagadasSeguidas(Collection<Double> numerosPagados) {
        TreeSet<Long> orden = new TreeSet<Long>();
        if (numerosPagados != null) {
            for (Double n : numerosPagados) {
                if (n != null && n >= 1.0) {
                    orden.add(Math.round(n));
                }
            }
        }
        int mejor = 0;
        int racha = 0;
        Long anterior = null;
        for (Long n : orden) {
            racha = anterior != null && n == anterior + 1 ? racha + 1 : 1;
            mejor = Math.max(mejor, racha);
            anterior = n;
        }
        return mejor;
    }

    /**
     * Reglas 10, 11 y 12 (novación). Memo de crédito para el quirografario: mínimo 6 cuotas SEGUIDAS pagadas del crédito vigente (11 y 12 quedan como estaban: cuotas
     * pagadas). El tipo del original sale del tipo de préstamo de su producto (el mismo dato que ya usa la solicitud para la garantía real), supuesto vigente hasta
     * que crédito responda Q9; una cuota PARCIAL no cuenta como pagada.
     */
    public static ResultadoRegla cuotasPagadas(String codigo, String nombre, Long exigido, int pagadas, boolean seguidas) {
        if (exigido == null) {
            return noEvaluada(codigo, nombre, null, (double) pagadas, "la regla no tiene valor en la tabla");
        }
        if (pagadas < exigido) {
            return new ResultadoRegla(codigo, nombre, exigido, (double) pagadas, ReglaOtorgamientoCodigos.NO_CUMPLE,
                "el préstamo que se nova tiene " + pagadas + (pagadas == 1 ? " cuota pagada" : " cuotas pagadas") + (seguidas ? " seguidas" : "") + "; se exigen " + exigido);
        }
        return new ResultadoRegla(codigo, nombre, exigido, (double) pagadas, ReglaOtorgamientoCodigos.CUMPLE, null);
    }

    /** Las cuotas pagadas: estado PAGADA (4), con fecha de pago, número ≥ 1. Una cuota parcial (6) no cuenta. */
    public static boolean cuotaPagada(Double numeroCuota, Long estado, boolean tieneFechaPago) {
        return numeroCuota != null && numeroCuota >= 1.0 && estado != null && estado == com.saa.rubros.EstadoCuotaPrestamo.PAGADA && tieneFechaPago;
    }

    /** Edad más años del crédito (plazo/12) al vencimiento. */
    public static double edadAlVencimiento(int edad, long plazoMeses) {
        return edad + plazoMeses / 12.0;
    }

    /**
     * Regla 19 (memo de crédito, activo y jubilado): edad del partícipe + años del crédito (plazo/12) ≤ valor (75): se mide AL VENCIMIENTO (responde Q12). Sin fecha de
     * nacimiento entendible o sin plazo, no se evalúa (aviso).
     */
    public static ResultadoRegla edadMaxima(String nombre, Long exigido, Integer edad, Long plazoMeses) {
        String c = ReglaOtorgamientoCodigos.EDAD_MAXIMA;
        if (exigido == null) {
            return noEvaluada(c, nombre, null, null, "la regla no tiene valor en la tabla");
        }
        if (edad == null) {
            return noEvaluada(c, nombre, exigido, null, "no hay una fecha de nacimiento que se pueda leer");
        }
        if (plazoMeses == null || plazoMeses <= 0L) {
            return noEvaluada(c, nombre, exigido, null, "todavía no hay plazo del crédito");
        }
        double total = Math.round(edadAlVencimiento(edad, plazoMeses) * 100.0) / 100.0;
        if (total > exigido + 1e-9) {
            return new ResultadoRegla(c, nombre, exigido, total, ReglaOtorgamientoCodigos.NO_CUMPLE,
                "tiene " + edad + " años y el crédito dura " + textoNumero(plazoMeses / 12.0) + " años: al vencimiento tendría " + textoNumero(total) + "; el máximo es " + exigido);
        }
        return new ResultadoRegla(c, nombre, exigido, total, ReglaOtorgamientoCodigos.CUMPLE, null);
    }

    /** Regla 21 (memo de crédito, activo y jubilado): «no mantener deudas en mora con el Fondo»: CERO cuotas vencidas, sin días de gracia. */
    public static ResultadoRegla cuotasVencidas(String nombre, int vencidas) {
        String c = ReglaOtorgamientoCodigos.CUOTAS_VENCIDAS;
        if (vencidas > 0) {
            return new ResultadoRegla(c, nombre, 0L, (double) vencidas, ReglaOtorgamientoCodigos.NO_CUMPLE,
                "tiene " + vencidas + (vencidas == 1 ? " cuota vencida" : " cuotas vencidas") + " sin pagar; no puede mantener deudas en mora con el Fondo");
        }
        return new ResultadoRegla(c, nombre, 0L, 0.0, ReglaOtorgamientoCodigos.CUMPLE, null);
    }

    /** Si una cuota impaga cuenta como vencida: su vencimiento ya pasó (sin días de gracia: memo de crédito). */
    public static boolean cuotaVencida(LocalDate vencimiento, LocalDate hoy) {
        return vencimiento != null && vencimiento.isBefore(hoy);
    }

    /** Regla nueva PLAZO_MAXIMO (memo de crédito: 84 cuotas, activo y jubilado). */
    public static ResultadoRegla plazoMaximo(String nombre, Long exigido, Long plazo) {
        String c = ReglaOtorgamientoCodigos.PLAZO_MAXIMO;
        if (exigido == null) {
            return noEvaluada(c, nombre, null, null, "la regla no tiene valor en la tabla");
        }
        if (plazo == null || plazo <= 0L) {
            return noEvaluada(c, nombre, exigido, null, "todavía no hay plazo del crédito");
        }
        if (plazo > exigido) {
            return new ResultadoRegla(c, nombre, exigido, (double) plazo, ReglaOtorgamientoCodigos.NO_CUMPLE, "el plazo es de " + plazo + " cuotas; el máximo es " + exigido);
        }
        return new ResultadoRegla(c, nombre, exigido, (double) plazo, ReglaOtorgamientoCodigos.CUMPLE, null);
    }

    private static String textoNumero(double v) {
        double r = Math.round(v * 100.0) / 100.0;
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r).replace('.', ',');
    }

    // ------------------------------------------------------------------ filas que el código no evalúa

    public static ResultadoRegla noEvaluada(String codigo, String nombre, Long exigido, Double valorParticipe, String motivo) {
        return new ResultadoRegla(codigo, nombre, exigido, valorParticipe, ReglaOtorgamientoCodigos.NO_EVALUADA, motivo);
    }

    /** Una fila activa de la tabla que el código no evalúa (pendiente de definición de crédito o duplicada). */
    public static ResultadoRegla sinDefinicion(String codigo, String nombre, Long exigido) {
        return noEvaluada(codigo, nombre, exigido, null, "pendiente de definición de crédito: todavía no se evalúa");
    }

    /** Una regla evaluable que no aplica a la operación o al partícipe. */
    public static ResultadoRegla noAplica(String codigo, String nombre, Long exigido, String motivo) {
        return noEvaluada(codigo, nombre, exigido, null, motivo);
    }

    /** El mensaje que entra a la evaluación (y bloquea) por una regla incumplida; {@code null} si cumple o no se evaluó. */
    public static String mensaje(ResultadoRegla r) {
        if (r == null || !ReglaOtorgamientoCodigos.NO_CUMPLE.equals(r.estado)) {
            return null;
        }
        return "Regla «" + (r.nombre != null ? r.nombre.trim() : r.codigo) + "»: " + r.motivo + ".";
    }

    /** Un aviso (no bloquea) por una regla que no se pudo medir por falta de un dato del partícipe; {@code null} si no corresponde. */
    public static String aviso(ResultadoRegla r) {
        if (r == null || !ReglaOtorgamientoCodigos.NO_EVALUADA.equals(r.estado) || !evaluable(r.codigo) || r.motivo == null || r.motivo.startsWith("no aplica")) {
            return null;
        }
        return "Regla «" + (r.nombre != null ? r.nombre.trim() : r.codigo) + "» sin evaluar: " + r.motivo + ".";
    }

    /** Con las reglas encendidas los dos requisitos de la reestructuración dejan de exigirse POR NOMBRE (los cubre el adjunto obligatorio o el requisito del mismo código). */
    public static List<String> sinRequisitosPorNombre(List<String> faltan) {
        List<String> resto = new ArrayList<String>();
        String a = "el requisito «" + ReglaSolicitud.REQ_SOLICITUD_FIRMADA + "»";
        String b = "el requisito «" + ReglaSolicitud.REQ_DOCUMENTO_CAUSA + "»";
        for (String f : faltan) {
            if (!a.equals(f) && !b.equals(f)) {
                resto.add(f);
            }
        }
        return resto;
    }

    // ------------------------------------------------------------------ comité

    /**
     * Con {@code saa.crd.reglasOtorgamiento} encendida el usuario es «de comité» si pertenece a CUALQUIER nivel marcado como comité (NVAPCMTE = 1) de cualquier regla
     * de aprobación activa: una solicitud chica cae en la regla del Jefe de Crédito, que no tiene nivel comité, y de otro modo nadie podría registrar la excepción.
     * {@code usuariosDeNivelesComite} son los usuarios de todos esos niveles.
     */
    public static boolean usuarioEnAlgunNivelComite(Long idUsuario, Collection<Long> usuariosDeNivelesComite) {
        return idUsuario != null && usuariosDeNivelesComite != null && usuariosDeNivelesComite.contains(idUsuario);
    }

    // ------------------------------------------------------------------ documentos obligatorios

    /** Un tipo de adjunto con marca de obligatorio (CRD.TPDJ). {@code aplicacion}: A = activo, J = jubilado, T (o vacío) = todos. */
    public static final class Documento {
        public final Long id;
        public final String codigo;
        public final String nombre;
        public final boolean obligatorioNuevo;
        public final boolean obligatorioNovacion;
        public final boolean obligatorioReestructuracion;
        public final String aplicacion;

        public Documento(Long id, String codigo, String nombre, boolean obligatorioNuevo, boolean obligatorioNovacion, boolean obligatorioReestructuracion, String aplicacion) {
            this.id = id;
            this.codigo = codigo;
            this.nombre = nombre;
            this.obligatorioNuevo = obligatorioNuevo;
            this.obligatorioNovacion = obligatorioNovacion;
            this.obligatorioReestructuracion = obligatorioReestructuracion;
            this.aplicacion = aplicacion;
        }

        public boolean obligatorioEn(int operacion) {
            return operacion == ReglaSolicitud.OPERACION_NOVACION ? obligatorioNovacion
                : operacion == ReglaSolicitud.OPERACION_REESTRUCTURACION ? obligatorioReestructuracion : obligatorioNuevo;
        }

        /** Si el documento se exige a este partícipe según su condición: T (o vacío) a todos, A al activo, J al jubilado. */
        public boolean aplicaA(String condicion) {
            String a = aplicacion != null ? aplicacion.trim().toUpperCase() : "T";
            if ("A".equals(a)) {
                return ACTIVO.equals(condicion);
            }
            if ("J".equals(a)) {
                return JUBILADO.equals(condicion);
            }
            return true;
        }
    }

    /** {@code true} si el requisito validado del mismo código cubre el documento (solo «SOLICITUD FIRMADA» y «DOCUMENTO DE LA CAUSA»; transición Q16). */
    public static boolean cubiertoPorRequisito(Documento d, Set<String> requisitosValidadosPorCodigo) {
        return d != null && d.codigo != null && DOCUMENTOS_CON_REQUISITO.contains(d.codigo) && requisitosValidadosPorCodigo != null
            && requisitosValidadosPorCodigo.contains(d.codigo);
    }

    /**
     * Lo que falta de los documentos obligatorios de la operación para la condición del partícipe. Un documento está presente si hay un adjunto activo de ese tipo
     * ({@code tiposAdjuntoPresentes}, por id de tipo) o, para los dos de la reestructuración, el requisito validado del mismo código.
     */
    public static List<String> documentosFaltantes(int operacion, String condicion, List<Documento> obligatorios, Set<Long> tiposAdjuntoPresentes,
            Set<String> requisitosValidadosPorCodigo) {
        List<String> faltan = new ArrayList<String>();
        if (obligatorios == null) {
            return faltan;
        }
        for (Documento d : obligatorios) {
            if (!d.obligatorioEn(operacion) || !d.aplicaA(condicion)) {
                continue;
            }
            boolean presente = tiposAdjuntoPresentes != null && tiposAdjuntoPresentes.contains(d.id);
            if (!presente && !cubiertoPorRequisito(d, requisitosValidadosPorCodigo)) {
                faltan.add("el adjunto «" + (d.nombre != null ? d.nombre.trim() : d.codigo) + "»");
            }
        }
        return faltan;
    }
}
