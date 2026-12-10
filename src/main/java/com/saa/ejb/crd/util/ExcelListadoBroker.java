package com.saa.ejb.crd.util;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Excel del listado de seguros para el broker (S19, 2026-12-09): reemplaza al «Reporte de valores insolutos». Hoja 1 «Broker» con EXACTAMENTE las
 * columnas del reporte (encabezado en la fila 1, datos desde la 2, sin títulos ni totales); hoja 2 «Control» con lo que ayuda a auditar.
 */
public final class ExcelListadoBroker {

    public static final String[] COLUMNAS_BROKER = {"Apellido_1", "Apellido_2", "Nombre", "Fecha_Nacmto", "Sexo", "Tipo_Dcmto",
        "Nro_Cedula", "Fecha_Prestamo", "Saldo_Insoluto", "Tipo"};
    private static final DateTimeFormatter DD_MM_YYYY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ExcelListadoBroker() {
    }

    /** Una fila del listado, con lo del broker y lo de control. */
    public static final class Fila {
        public String apellido1 = "";
        public String apellido2 = "";
        public String nombre = "";
        public LocalDate fechaNacimiento;
        public String sexo = "";
        public String cedula = "";
        public LocalDate fechaPrestamo;
        public double saldoInsoluto;
        public String tipo = "";
        // Control
        public String numeroPrestamo = "";
        public Long idInterno;
        public Long estadoPrestamo;
        public String origenBase = "";
        // Bajas (S22)
        public String motivoBaja = "";
        public LocalDate fechaBaja;
        public boolean enListado;
    }

    /** Separa como el FE: token 1 = Apellido_1, token 2 = Apellido_2, el resto = Nombre. */
    public static String[] separarNombre(String completo) {
        List<String> partes = new ArrayList<String>();
        if (completo != null) {
            for (String p : completo.trim().split("\\s+")) {
                if (!p.isEmpty()) {
                    partes.add(p);
                }
            }
        }
        String a1 = partes.size() > 0 ? partes.get(0) : "";
        String a2 = partes.size() > 1 ? partes.get(1) : "";
        String nombre = partes.size() > 2 ? String.join(" ", partes.subList(2, partes.size())) : "";
        return new String[] {a1, a2, nombre};
    }

    /** HOMBRE/M/MASCULINO → M, MUJER/F/FEMENINO → F, otro → el valor en mayúsculas. */
    public static String mapearSexo(String genero) {
        String v = genero == null ? "" : genero.trim().toUpperCase();
        if (v.equals("HOMBRE") || v.equals("M") || v.equals("MASCULINO")) {
            return "M";
        }
        if (v.equals("MUJER") || v.equals("F") || v.equals("FEMENINO")) {
            return "F";
        }
        return v;
    }

    /** Igual que el FE: solo letras y números, en mayúsculas. */
    public static String normalizarCedula(String cedula) {
        return cedula == null ? "" : cedula.replaceAll("[^0-9A-Za-z]", "").trim().toUpperCase();
    }

    public static byte[] generar(List<Fila> filas) throws Exception {
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            Sheet broker = libro.createSheet("Broker");
            Row enc = broker.createRow(0);
            for (int i = 0; i < COLUMNAS_BROKER.length; i++) {
                enc.createCell(i).setCellValue(COLUMNAS_BROKER[i]);
            }
            int n = 1;
            for (Fila f : filas) {
                Row r = broker.createRow(n++);
                r.createCell(0).setCellValue(f.apellido1);
                r.createCell(1).setCellValue(f.apellido2);
                r.createCell(2).setCellValue(f.nombre);
                r.createCell(3).setCellValue(fecha(f.fechaNacimiento));
                r.createCell(4).setCellValue(f.sexo);
                r.createCell(5).setCellValue("cedula");
                r.createCell(6).setCellValue(f.cedula);
                r.createCell(7).setCellValue(fecha(f.fechaPrestamo));
                r.createCell(8).setCellValue(Math.round(f.saldoInsoluto * 100.0) / 100.0);
                r.createCell(9).setCellValue(f.tipo);
            }

            Sheet control = libro.createSheet("Control");
            String[] titulos = {"Número de préstamo", "ID interno", "Cédula", "Estado del préstamo", "Base", "Origen de la base"};
            Row encC = control.createRow(0);
            for (int i = 0; i < titulos.length; i++) {
                encC.createCell(i).setCellValue(titulos[i]);
            }
            int c = 1;
            double total = 0.0;
            for (Fila f : filas) {
                Row r = control.createRow(c++);
                r.createCell(0).setCellValue(f.numeroPrestamo);
                if (f.idInterno != null) {
                    r.createCell(1).setCellValue(f.idInterno.doubleValue());
                }
                r.createCell(2).setCellValue(f.cedula);
                if (f.estadoPrestamo != null) {
                    r.createCell(3).setCellValue(f.estadoPrestamo.doubleValue());
                }
                r.createCell(4).setCellValue(Math.round(f.saldoInsoluto * 100.0) / 100.0);
                r.createCell(5).setCellValue(f.origenBase);
                total += f.saldoInsoluto;
            }
            Row t = control.createRow(c);
            t.createCell(0).setCellValue("TOTAL (" + filas.size() + " préstamos)");
            t.createCell(4).setCellValue(Math.round(total * 100.0) / 100.0);

            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            libro.write(salida);
            return salida.toByteArray();
        }
    }

    public static final String[] COLUMNAS_BAJAS = {"Apellido_1", "Apellido_2", "Nombre", "Fecha_Nacmto", "Sexo", "Tipo_Dcmto",
        "Nro_Cedula", "Fecha_Prestamo", "Saldo_Insoluto", "Tipo", "Motivo_Baja", "Fecha_Baja"};

    /**
     * S22: el Excel mensual de bajas para el broker. Hoja «Bajas»: las diez columnas del listado más Motivo_Baja y Fecha_Baja (dd/MM/yyyy); encabezado en la fila 1, sin
     * títulos ni totales. Hoja «Control»: número de préstamo, estado, base, motivo, fecha, en listado y una fila de total.
     */
    public static byte[] generarBajas(List<Fila> filas) throws Exception {
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            Sheet bajas = libro.createSheet("Bajas");
            Row enc = bajas.createRow(0);
            for (int i = 0; i < COLUMNAS_BAJAS.length; i++) {
                enc.createCell(i).setCellValue(COLUMNAS_BAJAS[i]);
            }
            int n = 1;
            for (Fila f : filas) {
                Row r = bajas.createRow(n++);
                r.createCell(0).setCellValue(f.apellido1);
                r.createCell(1).setCellValue(f.apellido2);
                r.createCell(2).setCellValue(f.nombre);
                r.createCell(3).setCellValue(fecha(f.fechaNacimiento));
                r.createCell(4).setCellValue(f.sexo);
                r.createCell(5).setCellValue("cedula");
                r.createCell(6).setCellValue(f.cedula);
                r.createCell(7).setCellValue(fecha(f.fechaPrestamo));
                r.createCell(8).setCellValue(Math.round(f.saldoInsoluto * 100.0) / 100.0);
                r.createCell(9).setCellValue(f.tipo);
                r.createCell(10).setCellValue(f.motivoBaja == null ? "" : f.motivoBaja);
                r.createCell(11).setCellValue(fecha(f.fechaBaja));
            }

            Sheet control = libro.createSheet("Control");
            String[] titulos = {"Número de préstamo", "Estado del préstamo", "Base", "Motivo", "Fecha", "En listado"};
            Row encC = control.createRow(0);
            for (int i = 0; i < titulos.length; i++) {
                encC.createCell(i).setCellValue(titulos[i]);
            }
            int c = 1;
            double total = 0.0;
            for (Fila f : filas) {
                Row r = control.createRow(c++);
                r.createCell(0).setCellValue(f.numeroPrestamo);
                if (f.estadoPrestamo != null) {
                    r.createCell(1).setCellValue(f.estadoPrestamo.doubleValue());
                }
                r.createCell(2).setCellValue(Math.round(f.saldoInsoluto * 100.0) / 100.0);
                r.createCell(3).setCellValue(f.motivoBaja == null ? "" : f.motivoBaja);
                r.createCell(4).setCellValue(fecha(f.fechaBaja));
                r.createCell(5).setCellValue(f.enListado ? "Sí" : "No");
                total += f.saldoInsoluto;
            }
            Row t = control.createRow(c);
            t.createCell(0).setCellValue("TOTAL (" + filas.size() + " préstamos)");
            t.createCell(2).setCellValue(Math.round(total * 100.0) / 100.0);

            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            libro.write(salida);
            return salida.toByteArray();
        }
    }

    private static String fecha(LocalDate f) {
        return f == null ? "" : f.format(DD_MM_YYYY);
    }
}
