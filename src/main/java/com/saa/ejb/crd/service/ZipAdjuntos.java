package com.saa.ejb.crd.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * ZIP de los adjuntos de una solicitud (puro: solo disco). Cada entrada es «tipo_nombre»; solo se leen archivos que queden dentro de la
 * carpeta de subida; lo que no se pueda incluir se lista en FALTANTES.txt sin abortar la descarga.
 */
public final class ZipAdjuntos {

    public static final String FALTANTES = "FALTANTES.txt";
    private static final int LARGO_MAXIMO = 180;

    private ZipAdjuntos() {
    }

    /** Lo que se sabe de un adjunto antes de leer el disco. */
    public static final class Item {
        public final String tipo;
        public final String nombre;
        public final String ruta;

        public Item(String tipo, String nombre, String ruta) {
            this.tipo = tipo;
            this.nombre = nombre;
            this.ruta = ruta;
        }
    }

    /** Escribe el ZIP directamente en la salida, archivo por archivo. No cierra la salida. */
    public static void escribir(OutputStream salida, String raiz, List<Item> items) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(salida, StandardCharsets.UTF_8);
        Set<String> usados = new HashSet<String>();
        List<String> faltantes = new ArrayList<String>();
        for (Item item : items) {
            String original = nombreOriginal(item);
            Path archivo = dentroDeRaiz(raiz, item.ruta);
            InputStream entrada = null;
            if (archivo != null && Files.isRegularFile(archivo)) {
                try {
                    entrada = Files.newInputStream(archivo);
                } catch (IOException e) {
                    System.out.println("ZipAdjuntos - no se pudo abrir " + archivo + ": " + e.getMessage());
                }
            }
            if (entrada == null) {
                faltantes.add(limpiar(item.tipo, "SIN TIPO") + " | " + original + " | no se encontró el archivo");
                continue;
            }
            try (InputStream in = entrada) {
                zip.putNextEntry(new ZipEntry(nombreEntrada(item.tipo, original, usados)));
                in.transferTo(zip);
                zip.closeEntry();
            }
        }
        if (!faltantes.isEmpty()) {
            zip.putNextEntry(new ZipEntry(FALTANTES));
            zip.write((String.join("\r\n", faltantes) + "\r\n").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        zip.finish();
    }

    /** El archivo, solo si queda dentro de la raíz de subida (las rutas relativas cuelgan de ella); null en cualquier otro caso. */
    public static Path dentroDeRaiz(String raiz, String ruta) {
        if (raiz == null || raiz.trim().isEmpty() || ruta == null || ruta.trim().isEmpty()) {
            return null;
        }
        try {
            Path base = Paths.get(raiz).toAbsolutePath().normalize();
            Path archivo = base.resolve(ruta.trim()).normalize();
            if (!archivo.startsWith(base) || archivo.equals(base)) {
                return null;
            }
            // Un enlace dentro de la raíz no puede sacar la lectura fuera de ella.
            if (Files.exists(archivo) && !archivo.toRealPath().startsWith(base.toRealPath())) {
                return null;
            }
            return archivo;
        } catch (InvalidPathException | IOException e) {
            return null;
        }
    }

    /** «tipo_nombre» sin caracteres inválidos; si se repite (sin distinguir mayúsculas) agrega _2, _3 antes de la extensión. */
    public static String nombreEntrada(String tipo, String original, Set<String> usados) {
        String completo = limpiar(tipo, "SIN TIPO") + "_" + limpiar(original, "archivo");
        int punto = completo.lastIndexOf('.');
        String base = punto > 0 ? completo.substring(0, punto) : completo;
        String extension = punto > 0 ? completo.substring(punto) : "";
        if (extension.length() > 20) {
            base = completo;
            extension = "";
        }
        if (base.length() + extension.length() > LARGO_MAXIMO) {
            base = base.substring(0, LARGO_MAXIMO - extension.length());
        }
        String nombre = base + extension;
        for (int n = 2; !usados.add(nombre.toLowerCase(Locale.ROOT)); n++) {
            nombre = base + "_" + n + extension;
        }
        return nombre;
    }

    private static String nombreOriginal(Item item) {
        String nombre = item.nombre;
        if (nombre == null || nombre.trim().isEmpty()) {
            nombre = item.ruta != null ? item.ruta.substring(Math.max(item.ruta.lastIndexOf('/'), item.ruta.lastIndexOf('\\')) + 1) : null;
        }
        return limpiar(nombre, "archivo");
    }

    private static String limpiar(String texto, String porDefecto) {
        String limpio = texto == null ? "" : texto.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-").trim();
        return limpio.isEmpty() || limpio.equals(".") || limpio.equals("..") ? porDefecto : limpio;
    }
}
