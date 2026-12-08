package com.saa.ejb.asoprep.serviceImpl;

import java.io.BufferedReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import com.saa.model.crd.ParticipeXCargaArchivo;

/**
 * Tildes: pruebas sin framework de la deteccion de codificacion de los archivos de Petro ({@link DecodificadorTextoPetro}) y de que el
 * {@link LectorRetornoPetro} lee el mismo archivo igual con la codificacion detectada. Usa el archivo de muestra del repo
 * (docs/logica-negocio/petro, ISO-8859-1). Correr desde la raiz del repo: {@code sh tools/pruebas/correr-pruebas-tildes.sh}.
 */
public class DecodificadorTextoPetroPruebas {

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

    /** El contenido como lo arma leerContenidoArchivo: lineas unidas con salto de linea. */
    private static String comoContenido(String texto) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new StringReader(texto))) {
            String l;
            while ((l = r.readLine()) != null) {
                sb.append(l).append("\n");
            }
        }
        return sb.toString();
    }

    private static boolean hayNombreConEnie(ResultadoLecturaRetornoPetro lectura) {
        for (ParticipeXCargaArchivo p : lectura.getRegistros()) {
            if (p.getNombre() != null && p.getNombre().indexOf('Ñ') >= 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean hayNombreRoto(ResultadoLecturaRetornoPetro lectura) {
        for (ParticipeXCargaArchivo p : lectura.getRegistros()) {
            if (p.getNombre() != null && (p.getNombre().contains("Ã‘") || p.getNombre().contains("Ã\u0091"))) {
                return true;
            }
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        System.out.println("(a) los bytes de a pocos");
        verifica("vacio: texto vacio", "".equals(DecodificadorTextoPetro.decodificar(new byte[0]).getTexto()));
        verifica("nulo: texto vacio", "".equals(DecodificadorTextoPetro.decodificar(null).getTexto()));
        DecodificadorTextoPetro.Resultado ascii = DecodificadorTextoPetro.decodificar("EP 123\nSOLO ASCII".getBytes(StandardCharsets.US_ASCII));
        verifica("solo ASCII: sale igual (UTF-8 valido)", "EP 123\nSOLO ASCII".equals(ascii.getTexto()) && DecodificadorTextoPetro.UTF8.equals(ascii.getCodificacion()));
        DecodificadorTextoPetro.Resultado iso = DecodificadorTextoPetro.decodificar("MUÑOZ AÑO".getBytes(StandardCharsets.ISO_8859_1));
        verifica("ISO-8859-1 con Ñ (byte 0xD1): se lee igual que siempre", "MUÑOZ AÑO".equals(iso.getTexto()) && DecodificadorTextoPetro.ISO_8859_1.equals(iso.getCodificacion()));
        DecodificadorTextoPetro.Resultado utf8 = DecodificadorTextoPetro.decodificar("MUÑOZ AÑO".getBytes(StandardCharsets.UTF_8));
        verifica("el mismo texto en UTF-8 (C3 91): sale con Ñ, no «Ã‘»", "MUÑOZ AÑO".equals(utf8.getTexto()) && DecodificadorTextoPetro.UTF8.equals(utf8.getCodificacion()));
        byte[] conBom = concat(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF }, "MUÑOZ".getBytes(StandardCharsets.UTF_8));
        DecodificadorTextoPetro.Resultado bom = DecodificadorTextoPetro.decodificar(conBom);
        verifica("con BOM UTF-8: sale con Ñ y SIN el BOM", "MUÑOZ".equals(bom.getTexto()) && DecodificadorTextoPetro.UTF8_CON_BOM.equals(bom.getCodificacion()));
        byte[] invalidos = new byte[] { 'A', (byte) 0xC3, 0x28, 'B' }; // 0xC3 seguido de 0x28 no es UTF-8 valido
        DecodificadorTextoPetro.Resultado inv = DecodificadorTextoPetro.decodificar(invalidos);
        verifica("bytes invalidos en UTF-8: cae a ISO-8859-1, sin reemplazar nada", DecodificadorTextoPetro.ISO_8859_1.equals(inv.getCodificacion())
                && "AÃ(B".equals(inv.getTexto()) && inv.getTexto().indexOf('�') < 0);
        byte[] solo0xFF = new byte[] { (byte) 0xFF, (byte) 0xFE };
        verifica("0xFF 0xFE (no es UTF-8 ni BOM UTF-8): ISO-8859-1", DecodificadorTextoPetro.ISO_8859_1.equals(DecodificadorTextoPetro.decodificar(solo0xFF).getCodificacion()));
        verifica("un UTF-8 truncado a la mitad de una letra tambien cae a ISO", DecodificadorTextoPetro.ISO_8859_1.equals(
                DecodificadorTextoPetro.decodificar(new byte[] { 'A', (byte) 0xC3 }).getCodificacion()));

        System.out.println("(b) el archivo de muestra del repo (ISO-8859-1) con el lector de Petro");
        Path muestra = Paths.get("docs/logica-negocio/petro/ASOPREP CONSOLIDADO JUNIO.txt");
        if (!Files.exists(muestra)) {
            System.out.println("  (no se encontro " + muestra + ": correr desde la raiz del repo)");
            System.exit(2);
        }
        byte[] bytesIso = Files.readAllBytes(muestra);
        DecodificadorTextoPetro.Resultado d = DecodificadorTextoPetro.decodificar(bytesIso);
        verifica("la muestra se detecta ISO-8859-1", DecodificadorTextoPetro.ISO_8859_1.equals(d.getCodificacion()));
        String antes = comoContenido(new String(bytesIso, StandardCharsets.ISO_8859_1));
        String despues = comoContenido(d.getTexto());
        verifica("el contenido que recibe el lector es identico al de antes", antes.equals(despues));
        ResultadoLecturaRetornoPetro la = LectorRetornoPetro.leer(antes);
        ResultadoLecturaRetornoPetro ld = LectorRetornoPetro.leer(despues);
        verifica("mismas lineas y misma suma que antes", la.getRegistros().size() == ld.getRegistros().size() && la.getRegistros().size() > 0
                && Math.abs(la.getSumaTotalCargada() - ld.getSumaTotalCargada()) < 1e-9);
        verifica("misma alerta de cuadre que antes", java.util.Objects.equals(la.getAlertaCuadre(), ld.getAlertaCuadre()));
        verifica("la muestra trae nombres con Ñ y se leen con Ñ", hayNombreConEnie(ld) && !hayNombreRoto(ld));

        System.out.println("(c) el mismo archivo convertido a UTF-8 y a UTF-8 con BOM");
        byte[] bytesUtf8 = new String(bytesIso, StandardCharsets.ISO_8859_1).getBytes(StandardCharsets.UTF_8);
        DecodificadorTextoPetro.Resultado du = DecodificadorTextoPetro.decodificar(bytesUtf8);
        verifica("en UTF-8 se detecta UTF-8", DecodificadorTextoPetro.UTF8.equals(du.getCodificacion()));
        ResultadoLecturaRetornoPetro lu = LectorRetornoPetro.leer(comoContenido(du.getTexto()));
        verifica("en UTF-8 sale lo mismo que el original ISO (lineas, suma, alerta)", lu.getRegistros().size() == la.getRegistros().size()
                && Math.abs(lu.getSumaTotalCargada() - la.getSumaTotalCargada()) < 1e-9 && java.util.Objects.equals(lu.getAlertaCuadre(), la.getAlertaCuadre()));
        verifica("en UTF-8 el nombre sale con Ñ y no «Ã‘»", hayNombreConEnie(lu) && !hayNombreRoto(lu));
        // Lo que pasaba antes: leer ese UTF-8 como ISO-8859-1 deja la Ñ rota.
        ResultadoLecturaRetornoPetro leidoComoAntes = LectorRetornoPetro.leer(comoContenido(new String(bytesUtf8, StandardCharsets.ISO_8859_1)));
        verifica("(referencia) con el codigo de antes ese UTF-8 grababa la Ñ rota", hayNombreRoto(leidoComoAntes) && !hayNombreConEnie(leidoComoAntes));
        DecodificadorTextoPetro.Resultado db = DecodificadorTextoPetro.decodificar(concat(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF }, bytesUtf8));
        ResultadoLecturaRetornoPetro lb = LectorRetornoPetro.leer(comoContenido(db.getTexto()));
        verifica("con BOM: se detecta, el BOM no llega al lector y sale lo mismo",
                DecodificadorTextoPetro.UTF8_CON_BOM.equals(db.getCodificacion()) && !db.getTexto().startsWith("﻿")
                && lb.getRegistros().size() == la.getRegistros().size() && Math.abs(lb.getSumaTotalCargada() - la.getSumaTotalCargada()) < 1e-9);
        byte[] conBasura = concat(bytesIso, new byte[] { '\n', (byte) 0xFF, (byte) 0xFE, (byte) 0xC3, 0x28 });
        verifica("la muestra ISO con bytes basura al final se sigue leyendo como ISO-8859-1", DecodificadorTextoPetro.ISO_8859_1.equals(
                DecodificadorTextoPetro.decodificar(conBasura).getCodificacion()));

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }
}
