package org.gestionComercio.backup;

import org.gestionComercio.dto.backup.ArchivoBackup;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Archivos de la carpeta externa. Cada copia se escribe como ".parcial", se
 * vuelve a leer para comprobar que quedó igual a la original y recién entonces
 * toma su nombre: un archivo ".backup" en la carpeta siempre está completo.
 */
public final class CarpetaExterna {

    private static final int BUFFER = 1024 * 1024;

    private static final Comparator<ArchivoBackup> MAS_NUEVA_PRIMERO =
            Comparator.comparing(ArchivoBackup::fecha).thenComparing(ArchivoBackup::nombre).reversed();

    private CarpetaExterna() {
    }

    /**
     * Copia las automáticas locales que falten, de la más nueva a la más vieja,
     * y después aplica la retención externa.
     *
     * @param alTenerLaUltima recibe la fecha de la copia local más nueva en cuanto está completa afuera
     * @return los archivos viejos borrados
     * @throws IOException si la carpeta no está disponible o no se pudo copiar
     */
    public static List<Path> sincronizar(Path local, Path externa, int conservar,
                                         Consumer<LocalDateTime> alTenerLaUltima) throws IOException {

        // No se crea: si el disco no está conectado o la red no responde, hay que avisarlo.
        if (!Files.isDirectory(externa)) {
            throw new IOException("la carpeta no está disponible");
        }

        List<ArchivoBackup> locales = ArchivosBackup.listar(local).stream()
                .filter(archivo -> !archivo.antesDeRestaurar())
                .toList();

        if (locales.isEmpty()) {
            return List.of();
        }

        Map<String, ArchivoBackup> externas = new HashMap<>();
        ArchivosBackup.listarExternas(externa).forEach(archivo -> externas.put(archivo.nombre(), archivo));

        // Sólo las que van a quedar después de la retención: las demás se borrarían enseguida.
        List<String> quedan = Stream.concat(
                        externas.values().stream(),
                        locales.stream()
                                .map(CarpetaExterna::comoExterna)
                                .filter(archivo -> !externas.containsKey(archivo.nombre())))
                .sorted(MAS_NUEVA_PRIMERO)
                .limit(conservar)
                .map(ArchivoBackup::nombre)
                .toList();

        ArchivoBackup ultima = locales.get(0);

        if (!quedan.contains(ArchivosBackup.nombreExterno(ultima.nombre()))) {
            throw new IOException("la carpeta tiene copias más nuevas que las de esta PC. "
                    + "Use una carpeta sólo para este comercio y revise la fecha de la PC");
        }

        for (ArchivoBackup archivo : locales) {

            String nombre = ArchivosBackup.nombreExterno(archivo.nombre());
            ArchivoBackup existente = externas.get(nombre);

            if (quedan.contains(nombre) && (existente == null || existente.tamanio() != archivo.tamanio())) {
                copiar(archivo.ruta(), externa.resolve(nombre));
            }
            if (archivo == ultima) {
                alTenerLaUltima.accept(ultima.fecha());
            }
        }

        return ArchivosBackup.aplicarRetencionExterna(externa, conservar);
    }

    private static ArchivoBackup comoExterna(ArchivoBackup archivo) {
        return new ArchivoBackup(Path.of(ArchivosBackup.nombreExterno(archivo.nombre())),
                archivo.fecha(), archivo.tamanio(), false);
    }

    static void copiar(Path origen, Path destino) throws IOException {

        Path parcial = destino.resolveSibling(destino.getFileName() + ".parcial");

        try {
            byte[] esperado = escribir(origen, parcial);
            verificar(parcial, Files.size(origen), esperado);
            Files.move(parcial, destino, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            try {
                Files.deleteIfExists(parcial);
            } catch (IOException alBorrar) {
                // Sin acceso a la carpeta: el próximo intento lo vuelve a escribir.
                ex.addSuppressed(alBorrar);
            }
            throw ex;
        }
    }

    /** Copia y devuelve la huella de lo leído del original. */
    private static byte[] escribir(Path origen, Path parcial) throws IOException {

        MessageDigest huella = sha256();

        try (InputStream entrada = Files.newInputStream(origen);
             FileChannel salida = FileChannel.open(parcial, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                     StandardOpenOption.TRUNCATE_EXISTING)) {

            byte[] buffer = new byte[BUFFER];

            for (int leidos = entrada.read(buffer); leidos >= 0; leidos = entrada.read(buffer)) {
                huella.update(buffer, 0, leidos);
                ByteBuffer datos = ByteBuffer.wrap(buffer, 0, leidos);
                while (datos.hasRemaining()) {
                    salida.write(datos);
                }
            }

            // Que esté en el disco y no sólo en la memoria: un pendrive se puede sacar enseguida.
            salida.force(true);
        }

        return huella.digest();
    }

    static void verificar(Path archivo, long tamanio, byte[] esperado) throws IOException {

        MessageDigest huella = sha256();

        try (InputStream entrada = Files.newInputStream(archivo)) {
            byte[] buffer = new byte[BUFFER];
            for (int leidos = entrada.read(buffer); leidos >= 0; leidos = entrada.read(buffer)) {
                huella.update(buffer, 0, leidos);
            }
        }

        if (Files.size(archivo) != tamanio || !MessageDigest.isEqual(huella.digest(), esperado)) {
            throw new IOException("el archivo copiado no quedó igual al original");
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
