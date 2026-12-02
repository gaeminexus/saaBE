package com.saa.ejb.asoprep.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Avance EN MEMORIA de la aplicacion de pagos de UNA carga Petro (para la pantalla, GET asgn/avanceAplicacionPetro/{idCarga}). Clase pura: sin base, sin transaccion, sin consultas.
 * La aplicacion lo va actualizando con contadores baratos (sin println); el GET lee una copia inmutable ({@link #instantanea()}) desde otro hilo.
 * Los metodos son {@code synchronized}: la contencion es nula (un escritor y lecturas esporadicas).
 */
public final class AvanceAplicacionPetro {

    public static final String EN_CURSO = "EN_CURSO";
    public static final String TERMINADO = "TERMINADO";
    public static final String ERROR = "ERROR";
    public static final String SIN_PROCESO = "SIN_PROCESO";
    public static final String PENDIENTE = "PENDIENTE";
    public static final String HECHO = "HECHO";

    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    /** Un paso de la aplicacion, tal como lo ve la pantalla. */
    public static final class Paso {
        public String codigo;
        public String nombre;
        public String estado = PENDIENTE;
        public Integer total;
        public Integer procesados;
        public Long segundos;
        // internos (no son parte del JSON de la copia: la copia los reemplaza por 'segundos')
        transient long inicioMs;
        transient long finMs;
    }

    /** Copia inmutable (por valores) de lo que el GET devuelve. */
    public static final class Instantanea {
        public Long idCarga;
        public String estado;
        public String inicio;
        public String fin;
        public Long segundos;
        public String usuario;
        public String pasoActual;
        public List<Paso> pasos = new ArrayList<Paso>();
        public int totalParticipes;
        public int participesProcesados;
        public String ultimoParticipe;
        public int pagosCreados;
        public int aportesCreados;
        public int novedades;
        public String mensaje;
    }

    private final Long idCarga;
    private final String usuario;
    private final Clock reloj;
    private final LocalDateTime inicio;
    private final long inicioMs;

    private String estado = EN_CURSO;
    private LocalDateTime fin;
    private long finMs;
    private String mensaje;
    private final List<Paso> pasos = new ArrayList<Paso>();
    private int totalParticipes;
    private int participesProcesados;
    private String ultimoParticipe;
    private int pagosCreados;
    private int aportesCreados;
    private int novedades;

    AvanceAplicacionPetro(Long idCarga, String usuario, Clock reloj) {
        this.idCarga = idCarga;
        this.usuario = usuario;
        this.reloj = reloj;
        this.inicio = LocalDateTime.now(reloj);
        this.inicioMs = reloj.millis();
    }

    public Long getIdCarga() {
        return idCarga;
    }

    public synchronized String getEstado() {
        return estado;
    }

    public synchronized boolean enCurso() {
        return EN_CURSO.equals(estado);
    }

    public String getUsuario() {
        return usuario;
    }

    public LocalDateTime getInicio() {
        return inicio;
    }

    // ------------------------------------------------------------------ pasos

    /** Define los pasos fijos, en su orden, todos PENDIENTE. */
    public synchronized void definirPasos(String[][] codigoYNombre) {
        pasos.clear();
        for (String[] cn : codigoYNombre) {
            Paso p = new Paso();
            p.codigo = cn[0];
            p.nombre = cn[1];
            pasos.add(p);
        }
    }

    /** Publica los pasos de producto justo despues del paso {@code despuesDe}; cada uno {codigo, nombre, total o nulo}. */
    public synchronized void publicarPasosDespuesDe(String despuesDe, List<String[]> productos) {
        int pos = indice(despuesDe) + 1;
        for (String[] pr : productos) {
            Paso p = new Paso();
            p.codigo = pr[0];
            p.nombre = pr[1];
            p.total = pr[2] != null ? Integer.valueOf(pr[2]) : null;
            p.procesados = 0;
            pasos.add(pos++, p);
            if (p.total != null) {
                totalParticipes += p.total.intValue();
            }
        }
    }

    /** Empieza un paso: cierra como HECHO el que estuviera EN_CURSO (los pasos son secuenciales). */
    public synchronized void iniciar(String codigo) {
        long ahora = reloj.millis();
        for (Paso p : pasos) {
            if (EN_CURSO.equals(p.estado)) {
                p.estado = HECHO;
                p.finMs = ahora;
            }
        }
        Paso p = paso(codigo);
        if (p != null) {
            p.estado = EN_CURSO;
            p.inicioMs = ahora;
        }
    }

    /** Fija el total real de un paso de producto (la lista ya cargada) y ajusta el total general. */
    public synchronized void fijarTotal(String codigo, int total) {
        Paso p = paso(codigo);
        if (p != null) {
            if (p.total != null) {
                totalParticipes -= p.total.intValue();
            }
            p.total = Integer.valueOf(total);
            totalParticipes += total;
        }
    }

    /** Un participe termino (aplicado u omitido): suma al paso en curso y al total general. */
    public synchronized void participe(String codigo, String ultimo) {
        participesProcesados++;
        ultimoParticipe = ultimo;
        Paso p = paso(codigo);
        if (p != null) {
            p.procesados = Integer.valueOf((p.procesados != null ? p.procesados.intValue() : 0) + 1);
        }
    }

    public synchronized void pagoCreado() {
        pagosCreados++;
    }

    public synchronized void aportesCreados(int n) {
        aportesCreados += n;
    }

    public synchronized void novedades(int total) {
        novedades = total;
    }

    // ------------------------------------------------------------------ fin

    /** Termino bien: cierra el paso en curso, estado TERMINADO y el resumen que devuelve el POST. */
    public synchronized void terminar(String resumen) {
        if (!enCurso()) {
            return;
        }
        cerrarPasoEnCurso(HECHO);
        estado = TERMINADO;
        mensaje = resumen;
        cerrar();
    }

    /** Fallo: el paso en curso queda ERROR, estado ERROR y el mensaje del error. No pisa un TERMINADO. */
    public synchronized void error(String mensajeError) {
        if (!enCurso()) {
            return;
        }
        cerrarPasoEnCurso(ERROR);
        estado = ERROR;
        mensaje = mensajeError;
        cerrar();
    }

    /** Para el {@code finally} del nucleo: si no llego a TERMINADO ni a ERROR (p. ej. aborto por tiempo de transaccion), queda en ERROR. */
    public synchronized void abortarSiNoTerminado(String mensajeError) {
        error(mensajeError);
    }

    private void cerrarPasoEnCurso(String estadoPaso) {
        long ahora = reloj.millis();
        for (Paso p : pasos) {
            if (EN_CURSO.equals(p.estado)) {
                p.estado = estadoPaso;
                p.finMs = ahora;
            }
        }
    }

    private void cerrar() {
        fin = LocalDateTime.now(reloj);
        finMs = reloj.millis();
    }

    // ------------------------------------------------------------------ lectura

    /** Copia inmutable para el GET. Los segundos de un paso/avance en curso se calculan al momento de leer. */
    public synchronized Instantanea instantanea() {
        long ahora = reloj.millis();
        Instantanea i = new Instantanea();
        i.idCarga = idCarga;
        i.estado = estado;
        i.inicio = inicio.format(ISO);
        i.fin = fin != null ? fin.format(ISO) : null;
        i.segundos = Long.valueOf(((fin != null ? finMs : ahora) - inicioMs) / 1000L);
        i.usuario = usuario;
        String actual = null;
        for (Paso p : pasos) {
            Paso c = new Paso();
            c.codigo = p.codigo;
            c.nombre = p.nombre;
            c.estado = p.estado;
            c.total = p.total;
            c.procesados = p.procesados;
            if (HECHO.equals(p.estado) || ERROR.equals(p.estado)) {
                c.segundos = Long.valueOf((p.finMs - p.inicioMs) / 1000L);
            } else if (EN_CURSO.equals(p.estado)) {
                c.segundos = Long.valueOf((ahora - p.inicioMs) / 1000L);
                actual = p.codigo.startsWith("PRODUCTO_") ? "Aplicando pagos: " + p.codigo.substring("PRODUCTO_".length()) : p.nombre;
            }
            i.pasos.add(c);
        }
        i.pasoActual = actual;
        i.totalParticipes = totalParticipes;
        i.participesProcesados = participesProcesados;
        i.ultimoParticipe = ultimoParticipe;
        i.pagosCreados = pagosCreados;
        i.aportesCreados = aportesCreados;
        i.novedades = novedades;
        i.mensaje = mensaje;
        return i;
    }

    /** La respuesta cuando no hay avance en memoria para la carga. */
    public static Instantanea sinProceso(Long idCarga) {
        Instantanea i = new Instantanea();
        i.idCarga = idCarga;
        i.estado = SIN_PROCESO;
        return i;
    }

    private Paso paso(String codigo) {
        for (Paso p : pasos) {
            if (p.codigo.equals(codigo)) {
                return p;
            }
        }
        return null;
    }

    private int indice(String codigo) {
        for (int k = 0; k < pasos.size(); k++) {
            if (pasos.get(k).codigo.equals(codigo)) {
                return k;
            }
        }
        return pasos.size() - 1;
    }
}
