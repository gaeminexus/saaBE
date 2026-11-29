/**
 * Copyright (c) 2010 Compuseg Cía. Ltda.
 * Av. Amazonas 3517 y Juan Pablo Sanz, Edif Xerox 6to. piso
 * Quito - Ecuador
 * Todos los derechos reservados.
 */
package com.saa.ejb.tsr.parser;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import com.saa.basico.util.IncomeException;
import com.saa.model.tsr.CuentaBancaria;
import com.saa.model.tsr.DetalleExtractoBancario;

/**
 * @author GaemiSoft
 * <p>Mecanica comun a los 11 parsers de estados de cuenta bancarios:</p>
 * <ul>
 * <li>Abre el workbook detectando el formato real por firma de bytes -
 * {@link WorkbookFactory#create(InputStream)} ya hace esto internamente
 * (mira los primeros bytes del archivo), nunca decide por la extension.
 * Esto es lo que permite que el Banco Amazonas funcione aunque su archivo
 * diga ".xls" y en realidad sea un XLSX.</li>
 * <li>Recorre las filas desde la fila de datos que declara cada banco.</li>
 * <li>Deja las filas en orden ascendente por fecha de transaccion siempre,
 * para los 11 bancos por igual, sin importar en que orden vengan en el
 * archivo. Es deliberado: la conciliacion mensual contra contabilidad se hace
 * en orden ascendente por estandar del proyecto. La direccion del archivo se
 * detecta automaticamente (mayoria de pares de fechas consecutivas que suben
 * o bajan) en vez de depender de que cada subclase declarara correctamente su
 * propio orden - un booleano tipo "isOrdenDescendente" por banco resulto ser
 * una fuente de bugs silenciosos (Coop. Alianza traia el archivo descendente
 * sin declararlo, y el saldo inicial derivado se calculaba sobre la fila
 * equivocada). Cuando se detecta descendente se invierte la lista completa en
 * vez de hacer un sort por fecha, porque Manabi y Mutualista Pichincha
 * confirmaron con datos reales que un archivo descendente tambien invierte el
 * orden interno de las transacciones del mismo dia, no solo el orden entre
 * dias.</li>
 * <li>Ejecuta el balance replay: acumula saldoInicial + credito - debito fila
 * a fila y lo compara contra el saldo que reporta el banco en esa fila,
 * señalando cualquier discrepancia como advertencia sin abortar la carga.</li>
 * <li>Arma la fila cruda (todas las celdas separadas por " | ") para el CLOB
 * de auditoria (DEXBCRDO).</li>
 * </ul>
 * <p>Cada subclase solo declara: en que fila empiezan los datos, como mapear
 * una fila a un DetalleExtractoBancario (o null si la fila debe descartarse,
 * ej. filas de "Saldo inicial" que JEP mezcla en la tabla), y si el saldo
 * inicial viene declarado en el encabezado del archivo.</p>
 */
public abstract class AbstractExcelStatementParser implements BankStatementParser {

	/** DEXBDSCR mide 500 BYTES. */
	public static final int LIMITE_DESCRIPCION_DEXB = 500;

	/**
	 * P3-e2 G11: la descripcion de cada linea del extracto se trunca por BYTES UTF-8 (500, DEXBDSCR) para que un concepto largo con tildes no haga
	 * fallar el INSERT con ORA-12899. Si corta, el original va al log.
	 */
	public static String descripcionDeExtracto(String descripcion) {
		String ajustada = com.saa.ejb.rpr.util.TextoBytes.truncarBytes(descripcion, LIMITE_DESCRIPCION_DEXB);
		if (ajustada != descripcion) {
			System.out.println("Extracto: descripcion truncada a " + LIMITE_DESCRIPCION_DEXB + " bytes. Original: " + descripcion);
		}
		return ajustada;
	}

    protected final DataFormatter dataFormatter = new DataFormatter();

    @Override
    public ParsedStatement parse(InputStream archivo, CuentaBancaria cuenta) throws Throwable {
        byte[] bytes = archivo.readAllBytes();
        Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes));
        try {
            Sheet sheet = workbook.getSheetAt(0);

            int indiceEncabezado = buscarFilaEncabezado(sheet, getPrimeraFilaDatos() - 1);
            if (indiceEncabezado < 0) {
                throw new IncomeException("El archivo no corresponde al formato de "
                        + cuenta.getBanco().getNombre() + ". Verifique que haya seleccionado la cuenta "
                        + "bancaria correcta antes de subir el archivo.");
            }
            int primeraFilaDatos = indiceEncabezado + 1;

            List<DetalleExtractoBancario> detalles = new ArrayList<>();
            int ultimaFila = sheet.getLastRowNum();
            for (int i = primeraFilaDatos; i <= ultimaFila; i++) {
                Row row = sheet.getRow(i);
                if (row == null) {
                    continue;
                }
                DetalleExtractoBancario detalle;
                try {
                    detalle = parseRow(row);
                } catch (ExtractoFormatoException e) {
                    // N-9 (b): el helper que detecto la fecha mala no sabe en que fila esta; aqui si (base 1, como la ve el usuario).
                    throw e.conUbicacion(Long.valueOf(row.getRowNum() + 1L), null);
                }
                if (detalle == null) {
                    // La subclase descarto la fila (no es una transaccion real:
                    // fila vacia, "Saldo inicial"/"Saldo Final" de JEP, etc.)
                    continue;
                }
                if (detalle.getFechaTransaccion() == null || (detalle.getDebito() == null
                        && detalle.getCredito() == null && detalle.getSaldo() == null)) {
                    // Red de seguridad: una fila sin fecha o sin ningun dato
                    // financiero nunca es una transaccion real - normalmente
                    // indica una celda BLANK de POI mas alla del rango real de
                    // datos que la subclase no filtro explicitamente (ver el bug
                    // encontrado en JepStatementParser probando contra datos
                    // reales: filas fantasma con fecha 1899-12-31).
                    continue;
                }
                detalle.setCuentaBancaria(cuenta);
                detalle.setFilaCruda(construirFilaCruda(row));
                detalles.add(detalle);
            }

            // Orden ascendente por fecha SIEMPRE, para los 11 bancos, sin
            // depender de que la subclase declare el orden del archivo (ver
            // Javadoc de la clase). Un sort estable por fecha NO sirve aqui:
            // Manabi y Mutualista Pichincha demostraron con datos reales que
            // cuando el banco entrega el archivo en orden descendente, tambien
            // invierte el orden interno de las transacciones del mismo dia (no
            // solo el orden entre dias distintos) - un sort estable dejaria
            // esas filas del mismo dia en el orden equivocado. Por eso se
            // detecta la direccion predominante de las fechas y, si es
            // descendente, se invierte la lista completa (Collections.reverse),
            // que sí revierte correctamente el orden interno de cada dia.
            if (pareceOrdenDescendente(detalles)) {
                Collections.reverse(detalles);
            }

            long numeroFila = 1;
            for (DetalleExtractoBancario d : detalles) {
                d.setNumeroFila(numeroFila++);
            }

            Double saldoInicial = getSaldoInicialDeclarado(sheet);
            if (saldoInicial == null) {
                saldoInicial = getSaldoInicialCapturado();
            }
            if (saldoInicial == null) {
                saldoInicial = derivarSaldoInicial(detalles);
            }

            List<String> advertencias = ejecutarBalanceReplay(saldoInicial, detalles);

            for (DetalleExtractoBancario d : detalles) {
                d.setHash(calcularHashFila(cuenta, d));
            }

            ParsedStatement resultado = new ParsedStatement();
            resultado.setSaldoInicial(saldoInicial);
            resultado.setSaldoFinal(detalles.isEmpty() ? saldoInicial
                    : detalles.get(detalles.size() - 1).getSaldo());
            if (!detalles.isEmpty()) {
                resultado.setFechaDesde(detalles.get(0).getFechaTransaccion());
                resultado.setFechaHasta(detalles.get(detalles.size() - 1).getFechaTransaccion());
            }
            resultado.setDetalles(detalles);
            resultado.setAdvertencias(advertencias);
            resultado.setFormatoDetectado(workbook instanceof HSSFWorkbook ? "XLS" : "XLSX");
            return resultado;
        } finally {
            workbook.close();
        }
    }

    /**
     * Indice (0-based) de la primera fila de datos (la fila siguiente al
     * encabezado de columnas).
     */
    protected abstract int getPrimeraFilaDatos();

    /**
     * Verifica que la fila de encabezado (la anterior a
     * {@link #getPrimeraFilaDatos()}) tenga las columnas esperadas para este
     * banco, en las posiciones que la subclase ya usa para leer datos - ver
     * {@link #columnaContiene(Row, int, String)}. Se ejecuta antes de leer
     * cualquier fila de datos: evita que seleccionar la cuenta bancaria
     * equivocada al subir el archivo produzca un error tecnico confuso, o
     * peor, que el archivo "parsee" sin error pero con datos incorrectos
     * (fechas/montos desalineados de otro banco). Debe comparar por
     * POSICION de columna, no solo buscar la palabra en la fila entera: hay
     * bancos con vocabulario de encabezado casi identico en la misma fila
     * (Guayaquil y Manabi ambos usan "Monto"/"Saldo Total"/"Concepto" en la
     * fila 14), asi que solo la posicion exacta de columna distingue uno de
     * otro de forma confiable.
     */
    protected abstract boolean encabezadoValido(Row filaEncabezado);

    /**
     * Helper para encabezadoValido(): compara sin distinguir mayusculas. Los
     * fragmentos que puedan tener tilde en el archivo real (ej. "Débito")
     * deben pasarse sin la letra acentuada (ej. "bito") para no depender de
     * que el archivo este en la codificacion esperada.
     */
    protected boolean columnaContiene(Row fila, int columna, String fragmento) {
        return getCellString(fila, columna).toLowerCase().contains(fragmento.toLowerCase());
    }

    /**
     * Offsets a probar alrededor del indice esperado del encabezado, en orden de prioridad.
     * Se prueba primero el indice esperado (el caso normal, sin desplazamiento), despues +1 y
     * +2 (una o dos filas EXTRA antes del encabezado -- el caso real medido: Banco Atlantida
     * intercala a veces una fila "Nombre del Cliente :" entre el saldo inicial y el
     * encabezado), y por ultimo -1/-2 por si algun banco alguna vez trae una fila de menos.
     * Se prioriza +1/+2 sobre -1/-2 porque el caso real es contenido AGREGADO antes del
     * encabezado, nunca quitado.
     *
     * <p><b>Por que esto no debilita la proteccion de "banco equivocado":</b> si NINGUNA fila
     * de la ventana pasa {@link #encabezadoValido(Row)}, {@link #parse} lanza exactamente el
     * mismo error de siempre -- la ventana solo tolera un desplazamiento vertical PEQUEÑO y
     * conocido del layout del MISMO banco, no relaja lo que cuenta como encabezado valido.
     * {@code encabezadoValido} sigue comparando por posicion exacta de columna (ver su
     * javadoc), que es lo que de verdad distingue un banco de otro; ampliar la ventana no
     * hace que un archivo de un banco distinto empiece a parecer valido, porque sus columnas
     * en esas posiciones van a seguir sin decir "fecha"/"bito"/"dito" donde este banco los
     * espera.</p>
     */
    private static final int[] OFFSETS_VENTANA_ENCABEZADO = {0, 1, 2, -1, -2};

    /**
     * Busca la fila de encabezado en una ventana alrededor del indice esperado (ver
     * {@link #OFFSETS_VENTANA_ENCABEZADO}), devolviendo el indice (0-based) de la primera que
     * pase {@link #encabezadoValido(Row)}, o -1 si ninguna la pasa.
     */
    private int buscarFilaEncabezado(Sheet sheet, int indiceEsperado) {
        for (int offset : OFFSETS_VENTANA_ENCABEZADO) {
            int indice = indiceEsperado + offset;
            if (indice < 0) {
                continue;
            }
            Row fila = sheet.getRow(indice);
            if (fila != null && encabezadoValido(fila)) {
                return indice;
            }
        }
        return -1;
    }

    /**
     * Convierte una fila en un DetalleExtractoBancario. Debe devolver null si
     * la fila no es una transaccion real (fila vacia, fila de totales, etc.)
     * - en ese caso se descarta sin agregarse al resultado.
     * No es necesario llenar cuentaBancaria, filaCruda, numeroFila ni hash -
     * eso lo completa la clase base.
     */
    protected abstract DetalleExtractoBancario parseRow(Row row) throws Throwable;

    /**
     * Saldo inicial declarado explicitamente en el encabezado del archivo,
     * o null si el banco no lo trae (en cuyo caso se deriva de la primera
     * fila real: saldo - credito + debito).
     */
    protected Double getSaldoInicialDeclarado(Sheet sheet) throws Throwable {
        return null;
    }

    /**
     * Saldo inicial capturado por la subclase al procesar una fila especial
     * (ej. JEP trae una fila "Saldo inicial" dentro de la misma tabla de
     * movimientos, que se descarta como transaccion pero su valor se
     * conserva aqui). Se consulta despues de getSaldoInicialDeclarado() y
     * antes de recurrir a la derivacion automatica.
     */
    protected Double getSaldoInicialCapturado() {
        return null;
    }

    /**
     * Cuenta cuantos pares de filas consecutivas (tal como vienen en el
     * archivo) suben o bajan de fecha, ignorando pares del mismo dia (no
     * aportan señal), y devuelve true si la mayoria baja. Sin transiciones
     * utiles (0 o 1 fila, o archivo con una sola fecha) se asume ascendente
     * por ser el caso mas comun y porque no reordenar es la opcion segura
     * cuando no hay señal.
     */
    private boolean pareceOrdenDescendente(List<DetalleExtractoBancario> detalles) {
        int ascendentes = 0;
        int descendentes = 0;
        for (int i = 1; i < detalles.size(); i++) {
            LocalDate anterior = detalles.get(i - 1).getFechaTransaccion();
            LocalDate actual = detalles.get(i).getFechaTransaccion();
            if (anterior == null || actual == null || anterior.equals(actual)) {
                continue;
            }
            if (actual.isAfter(anterior)) {
                ascendentes++;
            } else {
                descendentes++;
            }
        }
        return descendentes > ascendentes;
    }

    /**
     * Deriva el saldo inicial del periodo a partir de la primera fila real,
     * para los bancos que no declaran un saldo inicial explicito (Amazonas,
     * Manabi, Internacional, Guayaquil, Pacifico, Alianza): saldo de la
     * primera fila menos su credito mas su debito.
     */
    protected double derivarSaldoInicial(List<DetalleExtractoBancario> detalles) {
        if (detalles.isEmpty()) {
            return 0.0;
        }
        DetalleExtractoBancario primera = detalles.get(0);
        double saldo = primera.getSaldo() != null ? primera.getSaldo() : 0.0;
        double debito = primera.getDebito() != null ? primera.getDebito() : 0.0;
        double credito = primera.getCredito() != null ? primera.getCredito() : 0.0;
        return saldo - credito + debito;
    }

    /**
     * Balance replay (ver clase). Si el saldo calculado no coincide con el
     * reportado en una fila, se registra la advertencia y se re-sincroniza
     * con el saldo del banco para que la discrepancia no se arrastre a todas
     * las filas siguientes.
     */
    private List<String> ejecutarBalanceReplay(double saldoInicial, List<DetalleExtractoBancario> detalles) {
        List<String> advertencias = new ArrayList<>();
        double saldoCalculado = saldoInicial;
        for (DetalleExtractoBancario d : detalles) {
            double debito = d.getDebito() != null ? d.getDebito() : 0.0;
            double credito = d.getCredito() != null ? d.getCredito() : 0.0;
            saldoCalculado = saldoCalculado - debito + credito;
            if (d.getSaldo() != null && Math.abs(saldoCalculado - d.getSaldo()) > 0.01) {
                advertencias.add("Fila " + d.getNumeroFila() + " (" + d.getFechaTransaccion() + "): saldo calculado "
                        + String.format("%.2f", saldoCalculado) + " no coincide con saldo reportado "
                        + String.format("%.2f", d.getSaldo()));
                saldoCalculado = d.getSaldo();
            }
        }
        return advertencias;
    }

    private String calcularHashFila(CuentaBancaria cuenta, DetalleExtractoBancario d) throws Throwable {
        String base = cuenta.getCodigo() + "|" + d.getFechaTransaccion() + "|" + d.getDebito() + "|"
                + d.getCredito() + "|" + d.getDescripcion() + "|" + d.getSaldo();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest(base.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : hashBytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    protected String construirFilaCruda(Row row) {
        StringBuilder sb = new StringBuilder();
        short ultimaCol = row.getLastCellNum();
        for (int c = 0; c < ultimaCol; c++) {
            if (sb.length() > 0) {
                sb.append(" | ");
            }
            sb.append(getCellString(row, c));
        }
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // HELPERS DE LECTURA DE CELDAS - a disposicion de las subclases
    // -------------------------------------------------------------------------

    protected String getCellString(Row row, int col) {
        return getCellString(row.getCell(col));
    }

    protected String getCellString(Cell cell) {
        if (cell == null) {
            return "";
        }
        return dataFormatter.formatCellValue(cell).trim();
    }

    /**
     * Valor numerico de una celda que puede venir como NUMERIC nativo o como
     * texto (formateado con "$", separadores de miles, etc.) - usa
     * parseMontoTexto() como fallback generico (coma=miles, punto=decimal).
     */
    protected Double getCellMontoUS(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            return cell.getNumericCellValue();
        }
        String texto = getCellString(cell);
        return texto.isEmpty() ? null : parseMontoTextoUS(texto);
    }

    protected Double getCellMontoEuropeo(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            return cell.getNumericCellValue();
        }
        String texto = getCellString(cell);
        return texto.isEmpty() ? null : parseMontoTextoEuropeo(texto);
    }

    /**
     * Quita "$" y espacios; asume coma como separador de miles (opcional) y
     * punto como separador decimal (convencion US) - ej. "$3,617,432.99".
     * Tambien sirve, sin cambios, para montos en texto plano sin separador
     * de miles (Pacifico, Mutualista Pichincha), ya que remover una coma que
     * no esta presente es una operacion segura.
     */
    protected Double parseMontoTextoUS(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpio = texto.replace("$", "").replace(" ", "").replace(",", "").trim();
        if (limpio.isEmpty()) {
            return null;
        }
        return Double.parseDouble(limpio);
    }

    /**
     * Quita "$" y espacios; punto = separador de miles, coma = decimal
     * (convencion europea/latina) - ej. "$ 2.517,34". Convencion OPUESTA a
     * parseMontoTextoUS() - nunca usar una sobre datos de la otra.
     */
    protected Double parseMontoTextoEuropeo(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpio = texto.replace("$", "").replace(" ", "").replace(".", "").replace(",", ".").trim();
        if (limpio.isEmpty()) {
            return null;
        }
        return Double.parseDouble(limpio);
    }

    /**
     * Fecha en texto ISO, con o sin hora ("2026-06-30" o
     * "2026-06-30 22:44:55.81") - toma solo los primeros 10 caracteres,
     * el campo fechaTransaccion de DEXB es LocalDate, no interesa la hora.
     */
    protected LocalDate parseFechaISO(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String soloFecha = texto.trim();
        if (soloFecha.length() > 10) {
            soloFecha = soloFecha.substring(0, 10);
        }
        return LocalDate.parse(soloFecha, DateTimeFormatter.ISO_LOCAL_DATE);
    }

    /**
     * Expuestos como protected (no private) para que {@link #getCellFechaFlexible} pueda
     * recibir el formato como parametro EXPLICITO desde la subclase -- nunca inferido de la
     * forma del texto, ver el javadoc de {@link #parseFechaMDY}.
     */
    protected static final DateTimeFormatter FORMATO_MDY = DateTimeFormatter.ofPattern("MM/dd/yyyy");
    protected static final DateTimeFormatter FORMATO_DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /**
     * Fecha en texto mm/dd/yyyy - SIEMPRE hardcodeado para el banco que lo
     * use (Coop. Alianza), nunca inferido por la forma del string, porque
     * "03/06/2026" es ambiguo con dd/mm/yyyy.
     */
    protected LocalDate parseFechaMDY(String texto) {
        return fechaDeTexto(texto, PARSER_MDY);
    }

    /** Igual que {@link #parseFechaMDY(String)}; si la fecha no sirve, el error dice la columna (letra de Excel). */
    protected LocalDate parseFechaMDY(String texto, int col) {
        try {
            return fechaDeTexto(texto, PARSER_MDY);
        } catch (ExtractoFormatoException e) {
            throw e.conUbicacion(null, letraColumna(col));
        }
    }

    /**
     * Fecha en texto dd/mm/yyyy (Banco Pacifico).
     */
    protected LocalDate parseFechaDMY(String texto) {
        return fechaDeTexto(texto, PARSER_DMY);
    }

    /** Igual que {@link #parseFechaDMY(String)}; si la fecha no sirve, el error dice la columna (letra de Excel). */
    protected LocalDate parseFechaDMY(String texto, int col) {
        try {
            return fechaDeTexto(texto, PARSER_DMY);
        } catch (ExtractoFormatoException e) {
            throw e.conUbicacion(null, letraColumna(col));
        }
    }

    /**
     * N-9 (b): para LEER. Cada uno conserva su ORDEN FIJO (dia/mes o mes/dia), pero acepta 1 o 2 digitos: {@code 6/1/2026} y
     * {@code 06/01/2026}. {@link #FORMATO_DMY} y {@link #FORMATO_MDY} siguen siendo los de ESCRIBIR (dos digitos): no cambian lo que ya se
     * imprime, por ejemplo la «Fecha real» que anexa Pacifico a la descripcion.
     */
    protected static final DateTimeFormatter PARSER_MDY = DateTimeFormatter.ofPattern("M/d/yyyy");
    protected static final DateTimeFormatter PARSER_DMY = DateTimeFormatter.ofPattern("d/M/yyyy");

    /**
     * Anio minimo y maximo que se aceptan para un serial de Excel: 2000-01-01 a 2100-12-31, seriales 36526 a 73415 (fuera de ahi casi
     * seguro es otro numero, no una fecha: un "2026" suelto daria 1905).
     */
    protected static final int ANIO_MINIMO_SERIAL = 2000;
    protected static final int ANIO_MAXIMO_SERIAL = 2100;

    /** Un entero o un decimal sin signo ni separadores ("45991", "45991.0"): se lee como serial de Excel, no como dia/mes/anio. */
    protected static boolean esSerialTexto(String t) {
        return t != null && t.matches("\\d+(\\.\\d+)?");
    }

    /**
     * Fecha de un serial de Excel con {@link DateUtil} de POI (la misma conversion que ya usa la fecha nativa), solo entre los anios
     * {@link #ANIO_MINIMO_SERIAL} y {@link #ANIO_MAXIMO_SERIAL}; fuera de ahi lanza {@link ExtractoFormatoException} sin ubicacion.
     */
    protected static LocalDate fechaDeSerial(double serial, String textoOriginal) {
        LocalDateTime fechaHora = DateUtil.isValidExcelDate(serial) ? DateUtil.getLocalDateTime(serial) : null;
        if (fechaHora == null || fechaHora.getYear() < ANIO_MINIMO_SERIAL || fechaHora.getYear() > ANIO_MAXIMO_SERIAL) {
            throw new ExtractoFormatoException(null, null, "numero que no es una fecha de Excel valida (anios " + ANIO_MINIMO_SERIAL
                    + " a " + ANIO_MAXIMO_SERIAL + ")", textoOriginal);
        }
        return fechaHora.toLocalDate();
    }

    /**
     * Fecha de un texto con el orden FIJO del formato dado (nunca inferido de la forma del texto: «03/06/2026» es ambiguo), o un serial
     * de Excel si el texto es un entero o decimal. Nulo o en blanco da {@code null}. Lo que no sea ninguna de las dos lanza
     * {@link ExtractoFormatoException} sin ubicacion.
     */
    protected static LocalDate fechaDeTexto(String texto, DateTimeFormatter formato) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String t = texto.trim();
        if (esSerialTexto(t)) {
            return fechaDeSerial(Double.parseDouble(t), t);
        }
        try {
            return LocalDate.parse(t, formato);
        } catch (java.time.format.DateTimeParseException e) {
            throw new ExtractoFormatoException(null, null, "no es una fecha valida (se esperaba " + (formato == PARSER_DMY
                    ? "dia/mes/anio" : formato == PARSER_MDY ? "mes/dia/anio" : "el formato del banco") + " o un numero de fecha de Excel)", t);
        }
    }

    /** Letra de columna de Excel (0 = A). */
    protected static String letraColumna(int col) {
        return org.apache.poi.ss.util.CellReference.convertNumToColString(col);
    }

    /**
     * Fecha nativa de Excel (celda NUMERIC con formato de fecha aplicado).
     */
    protected LocalDate getCellFechaNativa(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) {
            return null;
        }
        double valor = cell.getNumericCellValue();
        LocalDateTime fechaHora = DateUtil.getLocalDateTime(valor);
        return fechaHora.toLocalDate();
    }

    /**
     * Fecha de una celda que puede venir NATIVA (NUMERIC, con formato de fecha aplicado) o
     * como TEXTO ("31/08/2026") -- medido en Banco Atlantida: la misma columna de fecha puede
     * llegar de una forma u otra segun como se generó el archivo, incluso entre exportaciones
     * del mismo banco.
     *
     * <p>El {@code formato} para el caso texto lo decide la SUBCLASE explicitamente
     * ({@link #FORMATO_DMY} o {@link #FORMATO_MDY}), nunca se infiere de la forma del string:
     * "03/06/2026" es ambiguo entre dd/mm y mm/dd, y una fecha mal interpretada no da error,
     * da datos silenciosamente incorrectos -- ver el javadoc de {@link #parseFechaMDY}.</p>
     *
     * @param row		: Fila
     * @param col		: Columna
     * @param formato	: Formato a aplicar SI la celda llega como texto
     * @return			: Fecha, o null si la celda esta vacia o en blanco
     */
    protected LocalDate getCellFechaFlexible(Row row, int col, DateTimeFormatter formato) {
        Cell cell = row.getCell(col);
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        // N-9 (b): las constantes FORMATO_* son las de ESCRIBIR; para leer se usa el equivalente de 1 o 2 digitos, mismo orden fijo.
        DateTimeFormatter paraLeer = formato == FORMATO_DMY ? PARSER_DMY : formato == FORMATO_MDY ? PARSER_MDY : formato;
        try {
            if (cell.getCellType() == CellType.NUMERIC) {
                double serial = cell.getNumericCellValue();
                return fechaDeSerial(serial, String.valueOf(serial));
            }
            String texto = getCellString(cell);
            if (texto.isEmpty()) {
                return null;
            }
            return fechaDeTexto(texto, paraLeer);
        } catch (ExtractoFormatoException e) {
            throw e.conUbicacion(Long.valueOf(row.getRowNum() + 1L), letraColumna(col));
        }
    }
}
